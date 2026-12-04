package dev.dnigov.fastthings;

import java.util.HashMap;
import java.util.Map;
import org.bukkit.Location;
import org.bukkit.block.Hopper;
import org.bukkit.block.BlockState;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/** Vanilla chooses the route and fires protection events. Never changes the native event's item. */
final class HopperListener implements Listener {
    private final FastThings plugin;
    private boolean extending;
    private final Map<Key, SpeedSettings.TransferClock> clocks = new HashMap<>();
    private record Key(Location location, boolean push) { }
    HopperListener(FastThings plugin) { this.plugin = plugin; }
    void reset() { clocks.clear(); }
    @EventHandler public void unload(ChunkUnloadEvent event) {
        clocks.keySet().removeIf(k -> k.location().getWorld().equals(event.getWorld())
                && (k.location().getBlockX() >> 4) == event.getChunk().getX()
                && (k.location().getBlockZ() >> 4) == event.getChunk().getZ());
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void move(InventoryMoveItemEvent event) {
        if (extending) return;
        if (!(event.getInitiator().getHolder() instanceof Hopper hopper)) return; // Minecarts intentionally unchanged.
        double speed = plugin.speeds().hopper();
        if (speed == 1) return;
        Location location = hopper.getLocation();
        boolean push = event.getInitiator().equals(event.getSource());
        SpeedSettings.Transfer plan = clocks.computeIfAbsent(new Key(location, push), ignored -> new SpeedSettings.TransferClock()).next(speed);
        Inventory source = event.getSource(), target = event.getDestination();
        ItemStack exemplar = event.getItem().clone();
        // Native code restores the removed stack when a transfer fails. Work only AFTER it returns.
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (event.isCancelled()) return;
            if (!location.getWorld().isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4)) return;
            BlockState current = location.getBlock().getState();
            if (!(current instanceof Hopper live)) return;
            // Do not wake redstone-disabled hoppers or retain stale inventories after block replacement.
            if (!((org.bukkit.block.data.type.Hopper) live.getBlockData()).isEnabled()) return;
            live.setTransferCooldown(plan.cooldown());
            live.update(false, false);
            if (plan.batch() > 1 && valid(source) && valid(target))
                extra(source, target, exemplar, plan.batch() - 1, location);
        });
    }
    private static boolean valid(Inventory inventory) {
        if (inventory.getHolder() instanceof org.bukkit.block.Container block) {
            Location l = block.getLocation();
            return l.getWorld().isChunkLoaded(l.getBlockX() >> 4, l.getBlockZ() >> 4)
                    && l.getBlock().getState() instanceof org.bukkit.block.Container current
                    && current.getInventory().equals(inventory);
        }
        if (inventory.getHolder() instanceof org.bukkit.block.DoubleChest chest)
            return validChest(chest.getLeftSide()) && validChest(chest.getRightSide());
        return false;
    }
    private static boolean validChest(org.bukkit.inventory.InventoryHolder holder) {
        if (!(holder instanceof org.bukkit.block.Chest chest)) return false;
        Location l = chest.getLocation();
        return l.getWorld().isChunkLoaded(l.getBlockX() >> 4, l.getBlockZ() >> 4)
                && l.getBlock().getState() instanceof org.bukkit.block.Chest current
                && current.getBlockInventory().equals(chest.getBlockInventory());
    }
    private static int[] slots(Inventory inventory, boolean insert, Location hopper) {
        int size = inventory.getSize();
        switch (inventory.getType()) {
            case FURNACE, BLAST_FURNACE, SMOKER -> {
                if (!insert) return new int[]{2};
                Location at = inventory.getLocation();
                return new int[]{at != null && hopper.getBlockY() > at.getBlockY() ? 0 : 1};
            }
            case BREWING -> {
                if (!insert) return new int[]{0,1,2};
                Location at = inventory.getLocation();
                return at != null && hopper.getBlockY() > at.getBlockY() ? new int[]{3} : new int[]{0,1,2,4};
            }
            case CHEST, BARREL, SHULKER_BOX, HOPPER, DISPENSER, DROPPER -> { }
            default -> { return new int[0]; } // Unknown sided inventory: native transfer only, never bypass its rules.
        }
        int[] slots = new int[size];
        for (int i = 0; i < size; i++) slots[i] = i;
        return slots;
    }
    private void extra(Inventory source, Inventory target, ItemStack item, int budget, Location hopper) {
        // Only extend stacks already accepted by vanilla: preserves sided insertion/item filters.
        // Atomic main-thread debit/credit; no Inventory.addItem leftovers to lose or duplicate.
        for (int from : slots(source, false, hopper)) {
            ItemStack stack = source.getItem(from);
            if (stack == null || !stack.isSimilar(item)) continue;
            for (int to : slots(target, true, hopper)) {
                ItemStack destination = target.getItem(to);
                boolean empty = destination == null || destination.getType().isAir();
                if (empty) {
                    switch (target.getType()) {
                        case CHEST, BARREL, SHULKER_BOX, HOPPER, DISPENSER, DROPPER -> {
                            destination = item.clone();
                        }
                        default -> { continue; }
                    }
                }
                if (!destination.isSimilar(item)) continue;
                int count = Math.min(budget, Math.min(stack.getAmount(), Math.min(destination.getMaxStackSize(), target.getMaxStackSize()) - (empty ? 0 : destination.getAmount())));
                if (count <= 0) continue;
                ItemStack proposed = item.clone(); proposed.setAmount(count);
                InventoryMoveItemEvent extraEvent = new InventoryMoveItemEvent(source, proposed, target,
                        source.getLocation() != null && source.getLocation().equals(hopper));
                extending = true;
                try { plugin.getServer().getPluginManager().callEvent(extraEvent); }
                finally { extending = false; }
                if (extraEvent.isCancelled() || !proposed.equals(extraEvent.getItem())) return;
                // A protection listener may itself have edited either inventory.
                ItemStack afterSource = source.getItem(from), afterTarget = target.getItem(to);
                if (!stack.equals(afterSource)) return;
                if (empty ? afterTarget != null && !afterTarget.getType().isAir()
                        : !destination.equals(afterTarget)) return;
                ItemStack credit = destination.clone(); credit.setAmount((empty ? 0 : credit.getAmount()) + count);
                ItemStack debit = stack.clone(); debit.setAmount(debit.getAmount() - count);
                source.setItem(from, debit.getAmount() == 0 ? null : debit);
                target.setItem(to, credit);
                stack = debit;
                budget -= count;
                if (budget == 0 || stack.getAmount() == 0) break;
            }
            if (budget == 0) return;
        }
    }
}
