package org.example.ai;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import org.example.arsenal.TankDefinition;
import org.example.arsenal.TankRegistry;
import org.example.arsenal.WeaponDefinition;
import org.example.arsenal.WeaponRegistry;
import org.example.items.ItemRegistry;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class EnemyRegistry {
    public enum Style { RECON, LINE, DEFENDER, SNIPER, ROCKET, SUPPORT, HUNTER, COMMAND }
    public enum EliteKind { ARMORED, SHIELDED, OVERCHARGED, RAPID_FIRE, REGENERATING, ENHANCED_RADAR }
    public enum Special { SHOCKWAVE, CRYO, OVERDRIVE }

    public record Enemy(String id, String label, TankDefinition chassis, WeaponDefinition primary,
                        WeaponDefinition secondary, Style style, float hull, float armor, float movement, float damage,
                        float radius, float fov, float perception, float reaction, float memory, float detectionCooldown, float decision,
                        float accuracy, float preferred, float attackInterval, float transitionScale, boolean chassisAbility,
                        float supportRange, float supportCooldown,
                        String loot, int rating, String color) {}
    public record Difficulty(String id, String label, float delay, float accuracy, float hull, float damage,
                             float decisions, float eliteChance, int attackSlots, float bossCooldown,
                             float bonusLoot, int extraWaveTanks, float formationSpacing) {}
    public record Elite(EliteKind kind, String label, float armor, float shield, float damage,
                        float reload, float regeneration, float radius, String loot, String color) {}
    public record Phase(float threshold, String label, float windup, float period, Special special,
                        String weapon, String reinforcement, String color) {}
    public record Boss(String id, String label, String arena, String enemy, float hull, List<Phase> phases,
                       String reward) {}
    public record Wave(List<String> enemies, float preparation) {}
    public record Survival(List<Wave> waves, String reward, int cap) {}

    private final Map<String, Enemy> enemies = new LinkedHashMap<>();
    private final Map<String, Difficulty> difficulties = new LinkedHashMap<>();
    private final Map<String, Boss> bosses = new LinkedHashMap<>();
    private final List<Elite> elites;
    private final Survival survival;
    private final WeaponRegistry weapons;

    public static EnemyRegistry load(TankRegistry tanks, WeaponRegistry weapons, ItemRegistry items, Set<String> maps) {
        String override = System.getProperty("cybercastle.encounters.path");
        if (override != null && !override.isBlank()) {
            try (Reader reader = Files.newBufferedReader(Path.of(override), StandardCharsets.UTF_8)) {
                return read(reader, tanks, weapons, items, maps);
            } catch (IOException | IllegalArgumentException error) {
                System.getLogger(EnemyRegistry.class.getName()).log(System.Logger.Level.WARNING,
                        "Using bundled encounters because the override could not be loaded: " + error.getMessage());
            }
        }
        var stream = EnemyRegistry.class.getResourceAsStream("/Encounters/enemies.json");
        if (stream == null) throw new IllegalStateException("Missing encounter definitions");
        try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return read(reader, tanks, weapons, items, maps);
        } catch (IOException error) {
            throw new IllegalArgumentException("Unable to load encounters", error);
        }
    }

    public static EnemyRegistry read(Reader reader, TankRegistry tanks, WeaponRegistry weapons, ItemRegistry items,
                                     Set<String> maps) {
        try {
            JsonReader input = new JsonReader(reader);
            var parsed = new Gson().getAdapter(JsonElement.class).read(input).getAsJsonObject();
            require(input.peek() == JsonToken.END_DOCUMENT, "Unexpected encounter data");
            return new EnemyRegistry(parsed, tanks, weapons, items, maps);
        } catch (IOException | RuntimeException error) {
            throw new IllegalArgumentException("Invalid encounter definitions: " + error.getMessage(), error);
        }
    }

    private EnemyRegistry(JsonObject root, TankRegistry tanks, WeaponRegistry weapons, ItemRegistry items, Set<String> maps) {
        this.weapons = weapons;
        for (var entry : root.getAsJsonArray("enemies")) {
            JsonObject data = entry.getAsJsonObject();
            String id = id(data, "id");
            TankDefinition chassis = tanks.get(id(data, "chassis"));
            WeaponDefinition primary = weapons.get(id(data, "primary"));
            WeaponDefinition secondary = weapons.get(id(data, "secondary"));
            require(chassis != null && primary != null && secondary != null && primary != secondary
                    && chassis.weapons().contains(primary.category()) && chassis.weapons().contains(secondary.category()),
                    "Incompatible enemy chassis or weapons: " + id);
            Style style = Style.valueOf(text(data, "style"));
            boolean usesAbility = data.has("chassisAbility") ? flag(data, "chassisAbility")
                    : style == Style.DEFENDER || style == Style.HUNTER || style == Style.RECON;
            var next = new Enemy(id, text(data, "label"), chassis, primary, secondary, style,
                    number(data, "hull", 0.4f, 3f), number(data, "armor", 0, 2.5f),
                    number(data, "movement", 0.3f, 1.5f), number(data, "damage", 0.2f, 2),
                    number(data, "radius", 6, 125), number(data, "fov", 40, 350),
                    number(data, "perception", 0.1f, 2), number(data, "reaction", 0.05f, 5),
                    number(data, "memory", 0.5f, 30),
                    data.has("detectionCooldown") ? number(data, "detectionCooldown", 0.1f, 10) : 1.2f,
                    number(data, "decision", 0.12f, 3), number(data, "accuracy", 0.1f, 10), number(data, "preferred", 4, 75),
                    data.has("attackInterval") ? number(data, "attackInterval", 0.5f, 8) : 1.24f,
                    data.has("transitionScale") ? number(data, "transitionScale", 0.6f, 3) : 1,
                    usesAbility,
                    number(data, "supportRange", 0, 35), number(data, "supportCooldown", 2, 60),
                    loot(items, data, "loot"), integer(data, "rating", 1, 10), color(data));
            require(enemies.putIfAbsent(id, next) == null, "Duplicate enemy " + id);
        }
        require(enemies.size() >= 8 && enemies.containsKey("assault-tank"), "Missing starting enemy roster");
        for (var entry : root.getAsJsonArray("difficulties")) {
            var data = entry.getAsJsonObject();
            String id = id(data, "id");
            var difficulty = new Difficulty(id, text(data, "label"), number(data, "delay", 0.4f, 2),
                    number(data, "accuracy", 0.4f, 2), number(data, "hull", 0.6f, 1.6f),
                    number(data, "damage", 0.4f, 1.4f), number(data, "decisions", 0.5f, 2),
                    number(data, "eliteChance", 0, 0.8f), integer(data, "attackSlots", 1, 5),
                    number(data, "bossCooldown", 0.65f, 1.65f), number(data, "bonusLoot", 0, 1),
                    integer(data, "extraWaveTanks", 0, 3), number(data, "formationSpacing", 1.5f, 6f));
            require(difficulties.putIfAbsent(id, difficulty) == null, "Duplicate difficulty");
        }
        require(difficulties.keySet().containsAll(Set.of("easy", "normal", "hard", "nightmare")), "Missing difficulty");
        var variants = new ArrayList<Elite>();
        var kinds = java.util.EnumSet.noneOf(EliteKind.class);
        for (var entry : root.getAsJsonArray("elites")) {
            var data = entry.getAsJsonObject();
            var kind = EliteKind.valueOf(text(data, "kind"));
            require(kinds.add(kind), "Duplicate elite modifier");
            variants.add(new Elite(kind, text(data, "label"), number(data, "armor", 0, 0.25f),
                    number(data, "shield", 0, 1.5f), number(data, "damage", 0, 0.35f),
                    number(data, "reload", 0.65f, 1), number(data, "regeneration", 0, 0.25f),
                    number(data, "radius", 1, 1.65f), loot(items, data, "loot"), color(data)));
        }
        require(!variants.isEmpty(), "Missing elite modifiers");
        elites = List.copyOf(variants);
        for (var entry : root.getAsJsonArray("bosses")) {
            var data = entry.getAsJsonObject();
            String id = id(data, "id");
            String arena = id(data, "arena");
            String enemy = id(data, "enemy");
            require(maps.contains(arena) && enemies.containsKey(enemy), "Unknown boss arena or chassis profile");
            var phases = new ArrayList<Phase>();
            float previous = 1.01f;
            for (var member : data.getAsJsonArray("phases")) {
                var stage = member.getAsJsonObject();
                float fraction = number(stage, "threshold", 0.1f, 1);
                require(fraction < previous && (!phases.isEmpty() || fraction == 1), "Boss thresholds must decrease from 1");
                previous = fraction;
                String reinforcement = stage.has("reinforcement") ? id(stage, "reinforcement") : null;
                require(reinforcement == null || enemies.containsKey(reinforcement), "Unknown reinforcement");
                String weapon = id(stage, "weapon");
                require(weapons.get(weapon) != null, "Unknown boss special weapon");
                phases.add(new Phase(fraction, text(stage, "label"), number(stage, "windup", 0.65f, 4),
                        number(stage, "period", 3, 40), Special.valueOf(text(stage, "special")), weapon,
                        reinforcement, color(stage)));
            }
            require(phases.size() >= 2 && phases.size() <= 5, "Boss requires multiple phases");
            require(bosses.putIfAbsent(id, new Boss(id, text(data, "label"), arena, enemy,
                    number(data, "hull", 4, 30), List.copyOf(phases), loot(items, data, "reward"))) == null, "Duplicate boss");
        }
        require(bosses.size() >= 3, "Missing bosses");
        var rules = root.getAsJsonObject("survival");
        var waves = new ArrayList<Wave>();
        int cap = integer(rules, "cap", 2, 31);
        for (var entry : rules.getAsJsonArray("waves")) {
            var wave = entry.getAsJsonObject();
            var members = new ArrayList<String>();
            for (var member : wave.getAsJsonArray("enemies")) {
                String id = member.getAsString();
                require(enemies.containsKey(id), "Unknown wave enemy " + id);
                members.add(id);
            }
            require(!members.isEmpty() && members.size() <= cap, "Invalid wave size");
            waves.add(new Wave(List.copyOf(members), number(wave, "preparation", 0, 20)));
        }
        require(waves.size() >= 2 && waves.size() <= 12, "Invalid wave count");
        survival = new Survival(List.copyOf(waves), loot(items, rules, "reward"), cap);
    }

    private static String loot(ItemRegistry items, JsonObject data, String field) {
        String table = id(data, field);
        require(items.catalog().loot().containsKey(table), "Unknown loot table " + table);
        return table;
    }

    private static String color(JsonObject data) {
        String value = text(data, "color");
        require(value.matches("#[0-9a-fA-F]{6}"), "Invalid enemy color");
        return value;
    }

    private static String id(JsonObject data, String field) {
        String value = text(data, field);
        require(value.matches("[a-z][a-z0-9-]{1,39}"), "Invalid " + field);
        return value;
    }

    private static String text(JsonObject data, String field) {
        var value = data.get(field);
        require(value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()
                && !value.getAsString().isBlank() && value.getAsString().length() < 80, "Invalid " + field);
        return value.getAsString();
    }

    private static float number(JsonObject data, String field, float min, float max) {
        var value = data.get(field);
        require(value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber(), "Invalid " + field);
        float n = value.getAsFloat();
        require(Float.isFinite(n) && n >= min && n <= max, "Invalid " + field);
        return n;
    }

    private static int integer(JsonObject data, String field, int min, int max) {
        float value = number(data, field, min, max);
        require(value == (int) value, "Invalid integer " + field);
        return (int) value;
    }

    private static boolean flag(JsonObject data, String field) {
        var value = data.get(field);
        require(value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean(), "Invalid " + field);
        return value.getAsBoolean();
    }

    private static void require(boolean valid, String message) { if (!valid) throw new IllegalArgumentException(message); }
    public Enemy enemy(String id) { return enemies.get(id); }
    public List<Enemy> enemies() { return List.copyOf(enemies.values()); }
    public Difficulty difficulty(String id) { return difficulties.getOrDefault(id, difficulties.get("normal")); }
    public List<Difficulty> difficulties() { return List.copyOf(difficulties.values()); }
    public Boss boss(String id) { return bosses.get(id); }
    public List<Boss> bosses() { return List.copyOf(bosses.values()); }
    public List<Elite> elites() { return elites; }
    public Survival survival() { return survival; }
    public WeaponDefinition weapon(String id) { return weapons.get(id); }
}
