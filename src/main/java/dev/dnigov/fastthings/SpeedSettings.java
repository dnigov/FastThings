package dev.dnigov.fastthings;

import java.util.Locale;

/** Pure settings and timing module. Tick durations round up, never below one tick. */
public record SpeedSettings(double brewing, double smelting, double hopper, boolean scaleFuel) {
    public static final double MIN = 0.1, MAX = 100;
    public enum Kind { BREWING, SMELTING, HOPPER;
        public static Kind parse(String text) { return valueOf(text.toUpperCase(Locale.ROOT)); }
    }
    public SpeedSettings { validate(brewing); validate(smelting); validate(hopper); }
    public static double parse(String text) {
        String value = text.toLowerCase(Locale.ROOT);
        try { return validate(Double.parseDouble(value.endsWith("x") ? value.substring(0, value.length()-1) : value)); }
        catch (NumberFormatException e) { throw new IllegalArgumentException("Speed must be a number from 0.1 to 100 (for example 2.5 or 10x)."); }
    }
    public static double validate(double speed) {
        if (!Double.isFinite(speed) || speed < MIN || speed > MAX)
            throw new IllegalArgumentException("Speed must be a finite number from 0.1 to 100.");
        return speed;
    }
    public double get(Kind kind) { return switch (kind) { case BREWING -> brewing; case SMELTING -> smelting; case HOPPER -> hopper; }; }
    public SpeedSettings with(Kind kind, double value) {
        return new SpeedSettings(kind == Kind.BREWING ? value : brewing, kind == Kind.SMELTING ? value : smelting,
                kind == Kind.HOPPER ? value : hopper, scaleFuel);
    }
    public int brewTicks(int vanilla) { return ticks(vanilla, brewing); }
    public int cookTicks(int recipe) { return ticks(recipe, smelting); }
    public int fuelTicks(int vanilla, int recipeTicks) {
        if (!scaleFuel) return vanilla;
        // Use the rounded recipe duration, not just the multiplier: e.g. 99x rounds
        // a 200-tick recipe to 3 ticks, so coal needs 24 ticks, not 17, for eight items.
        return Math.max(1, (int) Math.ceil((double) vanilla * cookTicks(recipeTicks) / recipeTicks));
    }
    private static int ticks(int original, double speed) { return Math.max(1, (int) Math.ceil(original / speed)); }
    /** Stateful fractional rounding, isolated per hopper action. Keeps long-run rates exact. */
    public static final class TransferClock {
        private double cooldownCarry, batchCarry;
        public Transfer next(double speed) {
            validate(speed);
            double interval = Math.max(1, 8 / speed);
            int cooldown = (int) interval;
            cooldownCarry += interval - cooldown;
            if (cooldownCarry >= 1 - 1e-9) { cooldown++; cooldownCarry--; }
            double amount = Math.max(1, speed / 8);
            int batch = (int) amount;
            batchCarry += amount - batch;
            if (batchCarry >= 1 - 1e-9) { batch++; batchCarry--; }
            return new Transfer(cooldown, batch);
        }
    }
    public record Transfer(int cooldown, int batch) { }
}
