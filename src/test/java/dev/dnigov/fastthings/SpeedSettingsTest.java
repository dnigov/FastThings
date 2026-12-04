package dev.dnigov.fastthings;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.*;

class SpeedSettingsTest {
    @ParameterizedTest @ValueSource(strings = {"0", "-1", "NaN", "Infinity", "100.01", "0.09", "hello", "", "10xx", "1e999"})
    void rejectsInvalidSpeeds(String text) { assertThrows(IllegalArgumentException.class, () -> SpeedSettings.parse(text)); }
    @ParameterizedTest @ValueSource(strings = {"10", "10x", "10X", "1e1"})
    void parsesMultiplier(String text) { assertEquals(10, SpeedSettings.parse(text)); }
    @Test void independentSettings() {
        var s = new SpeedSettings(1, 2, 3, true).with(SpeedSettings.Kind.BREWING, 2.5);
        assertEquals(2.5, s.brewing()); assertEquals(2, s.smelting()); assertEquals(3, s.hopper());
    }
    @Test void scalesEachRecipesOwnTime() {
        var s = new SpeedSettings(10, 10, 10, true);
        assertEquals(40, s.brewTicks(400)); assertEquals(20, s.cookTicks(200));
        assertEquals(10, s.cookTicks(100)); assertEquals(7, s.cookTicks(70));
        assertEquals(160, s.fuelTicks(1600, 200));
    }
    @Test void slowAndFractional() {
        var s = new SpeedSettings(0.1, 2.5, 1, true);
        assertEquals(4000, s.brewTicks(400)); assertEquals(80, s.cookTicks(200));
        assertEquals(640, s.fuelTicks(1600, 200));
    }
    @Test void fuelCanRemainVanilla() { assertEquals(1600, new SpeedSettings(1, 100, 1, false).fuelTicks(1600, 200)); }
    @Test void minimumOneTickAndRoundUp() { assertEquals(1, new SpeedSettings(100, 100, 1, true).cookTicks(3)); assertEquals(3, new SpeedSettings(3, 3, 1, true).cookTicks(7)); }
    @ParameterizedTest @ValueSource(doubles = {0.1, 0.5, 1, 2.5, 8, 9, 10, 16, 100})
    void hopperAverageRate(double speed) {
        var clock = new SpeedSettings.TransferClock(); int ticks = 0, items = 0;
        for (int i = 0; i < 10000; i++) { var p = clock.next(speed); assertTrue(p.cooldown() >= 1); ticks += p.cooldown(); items += p.batch(); }
        assertEquals(speed / 8, (double) items / ticks, 0.0001);
    }
    @ParameterizedTest @ValueSource(doubles = {0.1, 0.7, 1, 2.5, 3, 9, 10, 99, 100})
    void coalAlwaysFundsEightRoundedRecipes(double speed) {
        var s = new SpeedSettings(1, speed, 1, true);
        assertEquals(8 * s.cookTicks(200), s.fuelTicks(1600, 200));
        assertEquals(16 * s.cookTicks(100), s.fuelTicks(1600, 100));
    }
    @Test void constructorValidatesEverySetting() {
        assertThrows(IllegalArgumentException.class, () -> new SpeedSettings(0,1,1,true));
        assertThrows(IllegalArgumentException.class, () -> new SpeedSettings(1,0,1,true));
        assertThrows(IllegalArgumentException.class, () -> new SpeedSettings(1,1,0,true));
    }
}
