package org.example.arsenal;

import org.example.items.ItemRegistry;

import java.io.Reader;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.example.arsenal.ArsenalData.*;
import static org.example.arsenal.WeaponDefinition.*;

public final class WeaponRegistry {
    private final Map<String, WeaponDefinition> weapons = new LinkedHashMap<>();

    public static WeaponRegistry load(ItemRegistry items) {
        return new WeaponRegistry(loadJson("weapons"), items);
    }

    public static WeaponRegistry read(Reader reader, ItemRegistry items) {
        return new WeaponRegistry(readJson(reader), items);
    }

    private WeaponRegistry(com.google.gson.JsonObject root, ItemRegistry items) {
        for (var entry : root.getAsJsonArray("weapons")) {
            var data = entry.getAsJsonObject();
            String id = id(data, "id");
            Set<String> ammo = Set.copyOf(strings(data, "ammo"));
            for (String item : ammo) require(items.get(item) != null && items.get(item).round() != null,
                    "Unknown round " + item);
            float use = number(data, "consumption", 0, 8);
            float heat = number(data, "heat", 0, 100);
            float cooling = number(data, "cooling", 0, 200);
            float emp = number(data, "empDuration", 0, 8);
            float slow = number(data, "empSlow", 0, 0.65f);
            float battery = number(data, "energy", 0, 70);
            var category = Category.valueOf(text(data, "category"));
            var mode = Mode.valueOf(text(data, "mode"));
            String color = text(data, "color");
            String audio = text(data, "audio");
            require(color.matches("#[0-9a-fA-F]{6}") && Set.of("shoot", "silent").contains(audio), "Invalid weapon visuals or audio");
            require(use == (int) use && (use > 0) == !ammo.isEmpty(), "Invalid ammo consumption");
            require((heat == 0 || cooling > 0) && (emp > 0) == (slow > 0), "Invalid heat or EMP profile");
            float capacity = number(data, "heatCapacity", 1, 200);
            require(heat <= capacity, "A single shot exceeds heat capacity");
            require(battery > 0 || use > 0, "Weapon must define an ammo or energy source");
            WeaponDefinition weapon = new WeaponDefinition(id, text(data, "name"), text(data, "description"), category, mode,
                    number(data, "damage", 0.10f, 5), number(data, "reload", 0.20f, 8), number(data, "speed", 8, 150),
                    number(data, "lifetime", 0.1f, 12), number(data, "range", 4, 220), ammo, (int) use, battery,
                    heat, capacity, cooling, number(data, "recovery", 0.15f, 0.8f), number(data, "recoil", 0, 0.35f),
                    number(data, "splash", 0, 8), number(data, "penetration", 0, 1), number(data, "critical", 1, 1.6f),
                    emp, slow, number(data, "closeDamage", 0.3f, 1), color, audio, data.get("trail").getAsBoolean());
            require(weapons.putIfAbsent(id, weapon) == null, "Duplicate weapon " + id);
        }
        require(weapons.containsKey(STANDARD.id()), "Missing standard cannon");
    }

    public WeaponDefinition get(String id) { return weapons.get(id); }
    public List<WeaponDefinition> all() { return List.copyOf(weapons.values()); }
}
