package org.example.arsenal;

import org.example.items.ItemDefinition.Slot;
import java.util.List;
import java.util.Map;
import java.util.Set;

public record GarageProfile(Setup active, Map<String, Preset> presets, Set<String> tanks, Set<String> weapons) {
    public GarageProfile {
        presets = Map.copyOf(presets);
        tanks = Set.copyOf(tanks);
        weapons = Set.copyOf(weapons);
    }

    public enum Paint {
        DESERT("#C49A65"), FOREST("#538968"), URBAN("#879BAA"), ARCTIC("#DDE8EC"),
        INDUSTRIAL("#B65A3D"), CYBER("#33B5E5");

        private final String hex;
        Paint(String hex) { this.hex = hex; }
        public String hex() { return hex; }
    }

    public record Setup(String tank, String primary, String secondary, Paint paint, int turret, int barrel) {}
    public record Preset(Setup setup, Map<Slot, String> equipment, List<String> hotbar, String ammunition) {
        public Preset {
            equipment = Map.copyOf(equipment);
            hotbar = List.copyOf(hotbar);
        }
    }

    public static GarageProfile defaults() {
        return new GarageProfile(new Setup("assault", "standard-cannon", "autocannon", Paint.CYBER, 0, 0),
                Map.of(), Set.of("scout", "assault", "titan", "artillery", "phantom"),
                Set.of("standard-cannon", "autocannon", "heavy-cannon", "plasma-cannon", "laser-cannon", "rocket-launcher", "emp-launcher"));
    }

    public static String key(String tank, int index) { return tank + ":" + index; }

    public GarageProfile select(Setup setup) { return new GarageProfile(setup, presets, tanks, weapons); }

    public GarageProfile capture(int index, Preset preset) {
        var next = new java.util.HashMap<>(presets);
        next.put(key(active.tank(), index), preset);
        return new GarageProfile(active, next, tanks, weapons);
    }
}
