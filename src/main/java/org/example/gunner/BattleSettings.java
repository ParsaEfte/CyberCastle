package org.example.gunner;

import org.example.core.UserData;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;
import java.util.logging.Logger;

public record BattleSettings(float sensitivity, boolean invertY, float fov, float opticalSensitivity,
                             float turretSpeed, float elevationSpeed, float minElevation, float maxElevation,
                             float shake, boolean showBarrel, boolean minimapVisible, boolean playerUp,
                             float radarRange, float minimapZoom, boolean debugSpawns, List<Float> zoomLevels) {

    public BattleSettings {
        zoomLevels = List.copyOf(zoomLevels);
    }

    public static BattleSettings load() {
        Properties data = new Properties();
        String override = System.getProperty("cybercastle.settings");
        Path file = override == null ? UserData.file("battle.properties") : Path.of(override);
        if (Files.isRegularFile(file)) {
            try (var input = Files.newInputStream(file)) {
                data.load(input);
            } catch (IOException | IllegalArgumentException error) {
                Logger.getLogger(BattleSettings.class.getName()).warning("Could not read " + file + ": " + error.getMessage());
                data.clear();
            }
        }
        return from(data);
    }

    public static BattleSettings from(Properties data) {
        float first = value(data, "zoom.low", 1, 1, 2);
        float second = value(data, "zoom.medium", 2, 1.1f, 4);
        float third = value(data, "zoom.high", 4, 2, 8);
        List<Float> levels = first < second && second < third ? List.of(first, second, third) : List.of(1f, 2f, 4f);
        return new BattleSettings(
                value(data, "mouse.sensitivity", 0.18f, 0.025f, 1),
                enabled(data, "mouse.invertY", false), value(data, "camera.fov", 68, 45, 100),
                value(data, "optics.sensitivity", 0.8f, 0.15f, 1),
                value(data, "turret.degreesPerSecond", 310, 35, 720),
                value(data, "cannon.degreesPerSecond", 200, 25, 480),
                value(data, "cannon.minElevation", -17, -35, -2),
                value(data, "cannon.maxElevation", 35, 5, 65),
                value(data, "camera.shake", 0.5f, 0, 1), enabled(data, "camera.barrelVisible", true),
                enabled(data, "minimap.visible", true), enabled(data, "minimap.playerUp", false),
                value(data, "radar.range", 42, 8, 160), value(data, "minimap.zoom", 1, 0.45f, 4),
                enabled(data, "map.debugSpawns", false), levels);
    }

    private static boolean enabled(Properties data, String key, boolean fallback) {
        String value = data.getProperty(key, "").strip();
        if ("true".equalsIgnoreCase(value)) return true;
        if ("false".equalsIgnoreCase(value)) return false;
        return fallback;
    }

    private static float value(Properties data, String key, float fallback, float min, float max) {
        try {
            float value = Float.parseFloat(data.getProperty(key, Float.toString(fallback)));
            if (Float.isFinite(value) && value >= min && value <= max) return value;
        } catch (NumberFormatException ignored) {
            // Invalid entries use the documented default.
        }
        return fallback;
    }
}
