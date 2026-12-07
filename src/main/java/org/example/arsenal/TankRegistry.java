package org.example.arsenal;

import org.example.items.ItemDefinition.Effect;
import org.example.items.ItemDefinition.EffectType;
import org.example.items.ItemDefinition.Slot;

import java.io.Reader;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.example.arsenal.ArsenalData.*;
import static org.example.arsenal.TankDefinition.*;

public final class TankRegistry {
    private final Map<String, TankDefinition> tanks = new LinkedHashMap<>();
    private final UpgradePreview upgrade;

    public record UpgradePreview(float hull, float armor, float damage, float reload, float speed,
                                 float traverse, float radar, float heat, float cooling, float battery) {}

    public static TankRegistry load(WeaponRegistry weapons) { return new TankRegistry(loadJson("tanks"), weapons); }
    public static TankRegistry read(Reader reader, WeaponRegistry weapons) { return new TankRegistry(readJson(reader), weapons); }

    private TankRegistry(com.google.gson.JsonObject root, WeaponRegistry weapons) {
        java.util.Set<String> abilities = new java.util.HashSet<>();
        for (var element : root.getAsJsonArray("tanks")) {
            var data = element.getAsJsonObject();
            String id = id(data, "id");
            var b = data.getAsJsonObject("base");
            var base = new Base(number(b, "hull", 1, 8), number(b, "armor", 0, 0.5f),
                    number(b, "speed", 3, 13), number(b, "reverse", 1, 8), number(b, "acceleration", 6, 100),
                    number(b, "steering", 1, 5), number(b, "traverse", 65, 600), number(b, "minPitch", -35, -4),
                    number(b, "maxPitch", 8, 65), number(b, "damage", 0.45f, 1.8f),
                    number(b, "reload", 0.15f, 1.5f), number(b, "radar", 14, 100),
                    number(b, "battery", 75, 180), number(b, "regen", 5, 65), number(b, "energyResistance", 0, 0.6f));
            var a = data.getAsJsonObject("ability");
            float duration = number(a, "duration", 0.2f, 16);
            Ability ability = new Ability(id(a, "id"), text(a, "name"), text(a, "description"),
                    new Effect(EffectType.valueOf(text(a, "type")), number(a, "amount", 0.1f, 3f),
                            duration, number(a, "cooldown", duration, 90)));
            require(abilities.add(ability.id()), "Duplicate ability " + ability.id());
            require(Set.of(EffectType.BOOST, EffectType.RELOAD, EffectType.SHIELD, EffectType.EXPLOSIVE, EffectType.ENERGY)
                    .contains(ability.effect().type()), "Invalid tank ability type");
            var v = data.getAsJsonObject("visual");
            var visual = new Visual(text(v, "model"), number(v, "width", 0.70f, 1),
                    number(v, "length", 0.70f, 1.05f), number(v, "height", 0.72f, 1.24f),
                    number(v, "turret", 0.65f, 1.3f), number(v, "barrel", 0.74f, 1.65f));
            require(visual.model().equals("procedural") || visual.model().startsWith("Models/")
                    && TankRegistry.class.getResource("/" + visual.model()) != null, "Missing tank model " + visual.model());
            Set<Slot> slots = strings(data, "equipment").stream().map(Slot::valueOf).collect(Collectors.toUnmodifiableSet());
            Set<WeaponDefinition.Category> categories = strings(data, "weapons").stream().map(WeaponDefinition.Category::valueOf)
                    .collect(Collectors.toUnmodifiableSet());
            long compatible = weapons.all().stream().filter(weapon -> categories.contains(weapon.category())).count();
            require(compatible >= 2, "Two compatible weapons required for " + id);
            var tank = new TankDefinition(id, text(data, "name"), text(data, "description"),
                    Chassis.valueOf(text(data, "class")), base, slots, categories, ability, visual);
            require(tanks.putIfAbsent(id, tank) == null, "Duplicate tank " + id);
        }
        require(tanks.containsKey(LEGACY.id()), "Missing default Assault chassis");
        var u = root.getAsJsonObject("upgradePreview");
        upgrade = new UpgradePreview(number(u, "hull", 0, 2), number(u, "armor", 0, 0.2f),
                number(u, "damage", 0, 0.4f), number(u, "reload", -0.5f, 0), number(u, "speed", 0, 0.5f),
                number(u, "traverse", 0, 0.5f), number(u, "radar", 0, 0.5f),
                number(u, "heat", 0, 40), number(u, "cooling", 0, 40), number(u, "battery", 0, 50));
    }

    public TankDefinition get(String id) { return tanks.get(id); }
    public TankDefinition selected(String id) { return tanks.getOrDefault(id, tanks.get(LEGACY.id())); }
    public List<TankDefinition> all() { return List.copyOf(tanks.values()); }
    public UpgradePreview upgrade() { return upgrade; }
}
