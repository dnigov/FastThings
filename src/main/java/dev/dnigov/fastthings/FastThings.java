package dev.dnigov.fastthings;

import java.io.IOException;
import java.io.File;
import java.util.List;
import java.util.Locale;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

public final class FastThings extends JavaPlugin {
    private SpeedSettings speeds;
    private HopperListener hopper;
    SpeedSettings speeds() { return speeds; }
    @Override public void onEnable() {
        saveDefaultConfig();
        try { speeds = read(); }
        catch (IllegalArgumentException e) { getLogger().severe("Invalid config: " + e.getMessage()); getServer().getPluginManager().disablePlugin(this); return; }
        hopper = new HopperListener(this);
        getServer().getPluginManager().registerEvents(new ProcessListener(this), this);
        getServer().getPluginManager().registerEvents(hopper, this);
    }
    private YamlConfiguration load() {
        YamlConfiguration yaml = new YamlConfiguration();
        try { yaml.load(new File(getDataFolder(), "config.yml")); }
        catch (IOException | org.bukkit.configuration.InvalidConfigurationException e) {
            throw new IllegalArgumentException("Cannot read config.yml: " + e.getMessage());
        }
        return yaml;
    }
    private SpeedSettings read() {
        YamlConfiguration yaml = load();
        Object fuel = yaml.get("scale-fuel-with-smelting", true);
        if (!(fuel instanceof Boolean)) throw new IllegalArgumentException("scale-fuel-with-smelting must be true or false.");
        return new SpeedSettings(value(yaml, "brewing"), value(yaml, "smelting"), value(yaml, "hopper"), (Boolean) fuel);
    }
    private double value(YamlConfiguration yaml, String key) {
        try { return SpeedSettings.parse(String.valueOf(yaml.get("speeds." + key, 1.0))); }
        catch (IllegalArgumentException e) { throw new IllegalArgumentException("speeds." + key + ": " + e.getMessage()); }
    }
    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("fastthings.admin")) { sender.sendMessage("You need fastthings.admin to use this command."); return true; }
        try {
            if (args.length == 1 && args[0].equalsIgnoreCase("info")) {
                sender.sendMessage("Fast Things: brewing=" + speeds.brewing() + "x, smelting=" + speeds.smelting() + "x, hopper=" + speeds.hopper() + "x; scale fuel=" + speeds.scaleFuel());
            } else if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
                SpeedSettings next = read();
                speeds = next; hopper.reset(); reloadConfig();
                sender.sendMessage("Fast Things config reloaded. New cycles use the new speeds.");
            } else if (args.length == 3 && args[0].equalsIgnoreCase("set")) {
                SpeedSettings.Kind kind;
                try { kind = SpeedSettings.Kind.parse(args[1]); }
                catch (IllegalArgumentException e) { throw new IllegalArgumentException("Choose brewing, smelting or hopper."); }
                SpeedSettings next = speeds.with(kind, SpeedSettings.parse(args[2]));
                File file = new File(getDataFolder(), "config.yml");
                YamlConfiguration yaml = load();
                yaml.set("speeds." + kind.name().toLowerCase(Locale.ROOT), next.get(kind));
                try { yaml.save(file); } catch (IOException e) { sender.sendMessage("Could not save config.yml; speed was not changed."); getLogger().warning(e.toString()); return true; }
                speeds = next; hopper.reset(); reloadConfig();
                sender.sendMessage("Set " + kind.name().toLowerCase(Locale.ROOT) + " to " + next.get(kind) + "x and saved config.yml. New cycles use it now.");
            } else sender.sendMessage("Usage: /" + label + " <info|reload|set <brewing|smelting|hopper> <0.1-100[x]>>");
        } catch (IllegalArgumentException e) { sender.sendMessage(e.getMessage() + " Current speeds unchanged."); }
        return true;
    }
    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("fastthings.admin")) return List.of();
        List<String> choices = args.length == 1 ? List.of("info", "reload", "set")
                : args[0].equalsIgnoreCase("set") && args.length == 2 ? List.of("brewing", "smelting", "hopper")
                : args[0].equalsIgnoreCase("set") && args.length == 3 ? List.of("1", "2.5", "10x") : List.of();
        return choices.stream().filter(s -> s.startsWith(args[args.length - 1].toLowerCase(Locale.ROOT))).toList();
    }
}
