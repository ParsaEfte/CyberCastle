package org.example.arsenal;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.example.items.ItemDefinition.Slot;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Set;

import static org.example.arsenal.GarageProfile.*;

public final class GarageCodec {
    private GarageCodec() {}

    public static GarageProfile read(JsonObject data) {
        var active = readSetup(data.getAsJsonObject("active"));
        var presets = new LinkedHashMap<String, Preset>();
        for (var entry : data.getAsJsonObject("presets").entrySet()) {
            if (!entry.getKey().matches("[a-z][a-z0-9-]{1,39}:[0-2]") || presets.size() >= 48) continue;
            try {
                var value = entry.getValue().getAsJsonObject();
                var setup = readSetup(value.getAsJsonObject("setup"));
                if (!entry.getKey().startsWith(setup.tank() + ":")) continue;
                var modules = new java.util.EnumMap<Slot, String>(Slot.class);
                value.getAsJsonObject("equipment").entrySet().forEach(module ->
                        modules.put(Slot.valueOf(module.getKey()), module.getValue().getAsString()));
                var bindings = new ArrayList<String>();
                for (var binding : value.getAsJsonArray("hotbar")) bindings.add(binding.getAsString());
                if (bindings.size() != 5) continue;
                presets.put(entry.getKey(), new Preset(setup, modules, bindings,
                        value.has("ammo") ? value.get("ammo").getAsString() : ""));
            } catch (RuntimeException ignored) {
                // A malformed preset does not invalidate the active setup or the inventory.
            }
        }
        var tanks = readSet(data.getAsJsonArray("tanks"));
        var weapons = readSet(data.getAsJsonArray("weapons"));
        tanks.add("assault");
        weapons.add("standard-cannon");
        weapons.add("autocannon");
        return new GarageProfile(active, presets, tanks, weapons);
    }

    public static JsonObject write(GarageProfile profile) {
        JsonObject data = new JsonObject();
        data.add("active", writeSetup(profile.active()));
        data.add("tanks", writeSet(profile.tanks()));
        data.add("weapons", writeSet(profile.weapons()));
        JsonObject presets = new JsonObject();
        profile.presets().forEach((key, preset) -> {
            JsonObject entry = new JsonObject();
            entry.add("setup", writeSetup(preset.setup()));
            JsonObject equipment = new JsonObject();
            preset.equipment().forEach((slot, item) -> equipment.addProperty(slot.name(), item));
            entry.add("equipment", equipment);
            JsonArray hotbar = new JsonArray();
            preset.hotbar().forEach(hotbar::add);
            entry.add("hotbar", hotbar);
            entry.addProperty("ammo", preset.ammunition());
            presets.add(key, entry);
        });
        data.add("presets", presets);
        return data;
    }

    private static Setup readSetup(JsonObject data) {
        return new Setup(data.get("tank").getAsString(), data.get("primary").getAsString(), data.get("secondary").getAsString(),
                Paint.valueOf(data.get("paint").getAsString()), Math.clamp(data.get("turret").getAsInt(), 0, 2),
                Math.clamp(data.get("barrel").getAsInt(), 0, 2));
    }

    private static JsonObject writeSetup(Setup setup) {
        JsonObject data = new JsonObject();
        data.addProperty("tank", setup.tank());
        data.addProperty("primary", setup.primary());
        data.addProperty("secondary", setup.secondary());
        data.addProperty("paint", setup.paint().name());
        data.addProperty("turret", setup.turret());
        data.addProperty("barrel", setup.barrel());
        return data;
    }

    private static Set<String> readSet(JsonArray data) {
        Set<String> values = new HashSet<>();
        if (data != null) {
            for (var entry : data) {
                if (values.size() >= 64) break;
                String value = entry.getAsString();
                if (value.matches("[a-z][a-z0-9-]{1,39}")) values.add(value);
            }
        }
        return values;
    }

    private static JsonArray writeSet(Set<String> values) {
        JsonArray array = new JsonArray();
        values.stream().sorted().forEach(array::add);
        return array;
    }
}
