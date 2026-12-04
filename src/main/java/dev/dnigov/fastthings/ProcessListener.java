package dev.dnigov.fastthings;

import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BrewingStartEvent;
import org.bukkit.event.inventory.FurnaceBurnEvent;
import org.bukkit.event.inventory.FurnaceStartSmeltEvent;

final class ProcessListener implements Listener {
    private final FastThings plugin;
    ProcessListener(FastThings plugin) { this.plugin = plugin; }
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void brew(BrewingStartEvent event) {
        int ticks = plugin.speeds().brewTicks(event.getBrewingTime());
        event.setBrewingTime(ticks);
        event.setRecipeBrewTime(ticks);
    }
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void smelt(FurnaceStartSmeltEvent event) { event.setTotalCookTime(plugin.speeds().cookTicks(event.getTotalCookTime())); }
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void fuel(FurnaceBurnEvent event) {
        if (plugin.speeds().scaleFuel() && plugin.speeds().smelting() != 1)
            event.setBurnTime(plugin.speeds().fuelTicks(event.getBurnTime(), recipeTicks(event)));
    }
    private int recipeTicks(FurnaceBurnEvent event) {
        org.bukkit.block.Furnace furnace = (org.bukkit.block.Furnace) event.getBlock().getState();
        org.bukkit.inventory.ItemStack input = furnace.getInventory().getSmelting();
        if (input != null) {
            java.util.Iterator<org.bukkit.inventory.Recipe> recipes = plugin.getServer().recipeIterator();
            while (recipes.hasNext()) {
                org.bukkit.inventory.Recipe recipe = recipes.next();
                boolean matchesType = switch (event.getBlock().getType()) {
                    case BLAST_FURNACE -> recipe instanceof org.bukkit.inventory.BlastingRecipe;
                    case SMOKER -> recipe instanceof org.bukkit.inventory.SmokingRecipe;
                    default -> recipe instanceof org.bukkit.inventory.FurnaceRecipe;
                };
                if (matchesType && recipe instanceof org.bukkit.inventory.CookingRecipe<?> cooking
                        && cooking.getInputChoice().test(input)) return cooking.getCookingTime();
            }
        }
        return event.getBlock().getType() == org.bukkit.Material.FURNACE ? 200 : 100;
    }
}
