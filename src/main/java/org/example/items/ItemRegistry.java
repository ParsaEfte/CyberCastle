package org.example.items;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.EnumMap;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.example.items.ItemDefinition.*;

public final class ItemRegistry {
    private static final Gson JSON = new Gson();
    private final Map<String, ItemDefinition> items = new LinkedHashMap<>();
    private final Catalog catalog;

    public record Weight(String id, int weight, int min, int max) {}
    public record Catalog(List<ItemDefinition> items, Map<Rarity, String> colors, Map<String, List<Weight>> loot,
                          Map<String, Integer> starting, List<String> hotbar, int capacity, float pickupDistance,
                          float lootRadarRange, float despawnSeconds, Map<Stat, Limit> limits) {}
    public record Limit(float minimum, float maximum) {}

    public static ItemRegistry load() {
        String override = System.getProperty("cybercastle.items.catalog");
        if (override != null) {
            try (Reader reader = Files.newBufferedReader(Path.of(override))) {
                return read(reader);
            } catch (IOException | RuntimeException error) {
                java.util.logging.Logger.getLogger(ItemRegistry.class.getName())
                        .warning("Item catalog override rejected. Using built-in data: " + error.getMessage());
            }
        }
        var stream = ItemRegistry.class.getResourceAsStream("/Items/catalog.json");
        if (stream == null) throw new IllegalStateException("Missing item catalog");
        try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return read(reader);
        } catch (IOException error) {
            throw new IllegalStateException("Could not read item catalog", error);
        }
    }

    public static ItemRegistry read(Reader reader) {
        try {
            JsonReader input = new JsonReader(reader);
            JsonElement value = JSON.getAdapter(JsonElement.class).read(input);
            require(input.peek() == JsonToken.END_DOCUMENT, "Unexpected catalog data");
            return new ItemRegistry(parse(value.getAsJsonObject()));
        } catch (IOException | RuntimeException error) {
            throw new IllegalArgumentException("Invalid item catalog: " + error.getMessage(), error);
        }
    }

    private static Catalog parse(JsonObject root) {
        List<ItemDefinition> items = new ArrayList<>();
        for (JsonElement element : root.getAsJsonArray("items")) {
            JsonObject item = element.getAsJsonObject();
            Map<Stat, Float> mods = new EnumMap<>(Stat.class);
            if (item.has("modifiers")) item.getAsJsonObject("modifiers").entrySet()
                    .forEach(entry -> mods.put(Stat.valueOf(entry.getKey()), numeric(entry.getValue()).floatValue()));
            JsonObject effect = item.getAsJsonObject("effect");
            JsonObject round = item.getAsJsonObject("round");
            items.add(new ItemDefinition(string(item, "id"), string(item, "name"), string(item, "description"),
                    Category.valueOf(string(item, "category")), Rarity.valueOf(string(item, "rarity")),
                    integer(item, "maxStack"), string(item, "icon"),
                    item.has("worldModel") ? string(item, "worldModel") : null,
                    item.has("slot") ? Slot.valueOf(string(item, "slot")) : null, mods,
                    effect == null ? null : new Effect(EffectType.valueOf(string(effect, "type")),
                            number(effect, "amount"), number(effect, "duration"), number(effect, "cooldown")),
                    round == null ? null : new Round(number(round, "damage"), number(round, "armorPiercing"),
                            number(round, "splash")),
                    item.has("value") ? integer(item, "value") : 0));
        }
        Map<Rarity, String> colors = new EnumMap<>(Rarity.class);
        root.getAsJsonObject("colors").entrySet().forEach(entry -> colors.put(Rarity.valueOf(entry.getKey()), entry.getValue().getAsString()));
        Map<Stat, Limit> limits = new EnumMap<>(Stat.class);
        root.getAsJsonObject("limits").entrySet().forEach(entry -> {
            JsonObject bounds = entry.getValue().getAsJsonObject();
            limits.put(Stat.valueOf(entry.getKey()), new Limit(number(bounds, "minimum"), number(bounds, "maximum")));
        });
        Map<String, List<Weight>> loot = new LinkedHashMap<>();
        for (var entry : root.getAsJsonObject("loot").entrySet()) {
            List<Weight> weights = new ArrayList<>();
            for (JsonElement element : entry.getValue().getAsJsonArray()) {
                JsonObject weight = element.getAsJsonObject();
                weights.add(new Weight(string(weight, "id"), integer(weight, "weight"), integer(weight, "min"), integer(weight, "max")));
            }
            loot.put(entry.getKey(), List.copyOf(weights));
        }
        Map<String, Integer> starting = new LinkedHashMap<>();
        JsonObject supplies = root.getAsJsonObject("starting");
        for (String id : supplies.keySet()) starting.put(id, integer(supplies, id));
        List<String> hotbar = new ArrayList<>();
        for (JsonElement element : root.getAsJsonArray("hotbar")) hotbar.add(element.getAsString());
        return new Catalog(List.copyOf(items), Map.copyOf(colors), Map.copyOf(loot), Map.copyOf(starting),
                List.copyOf(hotbar), integer(root, "capacity"), number(root, "pickupDistance"),
                number(root, "lootRadarRange"), number(root, "despawnSeconds"), Map.copyOf(limits));
    }

    private static String string(JsonObject object, String field) {
        JsonElement element = object.get(field);
        require(element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isString(), "Invalid " + field);
        return element.getAsString();
    }

    private static Number numeric(JsonElement element) {
        require(element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber(), "Expected number");
        return element.getAsNumber();
    }

    private static float number(JsonObject object, String field) { return numeric(object.get(field)).floatValue(); }
    private static int integer(JsonObject object, String field) {
        double value = numeric(object.get(field)).doubleValue();
        require(Double.isFinite(value) && value == (int) value, "Invalid integer " + field);
        return (int) value;
    }

    private ItemRegistry(Catalog catalog) {
        this.catalog = catalog;
        require(catalog != null && catalog.items() != null && !catalog.items().isEmpty(), "Missing items");
        require(catalog.capacity() >= 8 && catalog.capacity() <= 48, "Capacity must be 8–48");
        require(between(catalog.pickupDistance(), 1, 10) && between(catalog.lootRadarRange(), 0, 256)
                && between(catalog.despawnSeconds(), 0, 1800), "Invalid loot ranges");
        for (ItemDefinition item : catalog.items()) {
            require(item != null && item.id() != null && item.id().matches("[a-z][a-z0-9-]{1,39}"), "Invalid ID");
            require(items.putIfAbsent(item.id(), item) == null, "Duplicate item " + item.id());
            require(text(item.name(), 40) && text(item.description(), 140) && text(item.icon(), 5)
                    && item.category() != null && item.rarity() != null, "Missing display data for " + item.id());
            require(item.maxStack() >= 1 && item.maxStack() <= 999 && item.value() >= 0, "Invalid stack or value");
            if (item.worldModel() != null) {
                require(item.worldModel().startsWith("Models/") && !item.worldModel().contains("..")
                        && ItemRegistry.class.getResource("/" + item.worldModel()) != null, "Missing world model");
            }
            int behaviors = (item.slot() == null ? 0 : 1) + (item.effect() == null ? 0 : 1)
                    + (item.round() == null ? 0 : 1);
            require(behaviors == (item.category() == Category.MATERIAL ? 0 : 1), "Invalid behavior for " + item.id());
            require((item.round() != null) == (item.category() == Category.AMMUNITION), "Invalid ammo definition");
            require(item.slot() != null || item.modifiers().isEmpty(), "Modifiers require an equipment slot");
            if (item.slot() != null) {
                require(item.maxStack() == 1 && !item.modifiers().isEmpty(), "Equipment must be unique and functional");
                item.modifiers().forEach((stat, amount) -> require(stat != null && between(amount, -0.75f, 4)
                        && amount != 0, "Invalid equipment modifier"));
            }
            if (item.round() != null) {
                require(between(item.round().damage(), 0.25f, 4) && between(item.round().armorPiercing(), 0, 1)
                        && between(item.round().splash(), 0, 6), "Invalid round profile");
            }
            if (item.effect() != null) {
                Effect effect = item.effect();
                require(effect.type() != null && between(effect.amount(), 0.01f, 5)
                        && between(effect.duration(), 0, 90) && between(effect.cooldown(), effect.duration(), 120)
                        && (effect.type() == EffectType.HEAL ? effect.duration() == 0 : effect.duration() > 0),
                        "Invalid effect for " + item.id());
            }
        }
        for (Rarity rarity : Rarity.values()) {
            String color = catalog.colors().get(rarity);
            require(color != null && color.matches("#[0-9a-fA-F]{6}"), "Invalid rarity color");
        }
        for (Stat stat : Stat.values()) {
            Limit limit = catalog.limits().get(stat);
            require(limit != null && between(limit.minimum(), 0, 8)
                    && between(limit.maximum(), limit.minimum(), 8)
                    && (stat == Stat.SHIELD || stat == Stat.ARMOR || limit.minimum() > 0), "Invalid stat limits");
        }
        require(catalog.limits().get(Stat.ARMOR).maximum() < 1, "Armor must allow some hull damage");
        Inventory starter = new Inventory(catalog.capacity());
        catalog.starting().forEach((id, quantity) ->
                require(quantity > 0 && starter.insert(requireItem(id), quantity) == quantity, "Invalid starting supplies"));
        require(catalog.hotbar().size() <= 5, "Invalid default hotbar");
        for (String id : catalog.hotbar()) require(requireItem(id).hotbarCompatible(), "Invalid default hotbar item");
        require(catalog.loot().keySet().containsAll(Set.of("wreck", "field", "crate")), "Missing loot tables");
        for (List<Weight> entries : catalog.loot().values()) {
            require(!entries.isEmpty() && entries.size() <= 256, "Invalid loot table size");
            for (Weight weight : entries) {
                require(weight.weight() > 0 && weight.weight() <= 10000 && weight.min() > 0
                        && weight.max() >= weight.min() && weight.max() <= requireItem(weight.id()).maxStack(),
                        "Invalid loot entry");
            }
        }
    }

    public Inventory.Stack roll(String table, Random random) {
        List<Weight> entries = catalog.loot().get(table);
        if (entries == null) throw new IllegalArgumentException("Unknown loot table " + table);
        int target = random.nextInt(entries.stream().mapToInt(Weight::weight).sum());
        for (Weight entry : entries) {
            target -= entry.weight();
            if (target < 0) return new Inventory.Stack(entry.id(), random.nextInt(entry.min(), entry.max() + 1));
        }
        throw new IllegalStateException("Empty loot roll");
    }

    public ItemDefinition get(String id) { return items.get(id); }
    public List<ItemDefinition> items() { return List.copyOf(items.values()); }
    public Catalog catalog() { return catalog; }
    public String color(Rarity rarity) { return catalog.colors().get(rarity); }

    private ItemDefinition requireItem(String id) {
        ItemDefinition item = get(id);
        require(item != null, "Unknown item " + id);
        return item;
    }

    private static boolean text(String text, int limit) { return text != null && !text.isBlank() && text.length() <= limit; }
    private static boolean between(float value, float min, float max) { return Float.isFinite(value) && value >= min && value <= max; }
    private static void require(boolean valid, String message) { if (!valid) throw new IllegalArgumentException(message); }
}
