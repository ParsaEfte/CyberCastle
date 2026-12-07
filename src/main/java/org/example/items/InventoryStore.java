package org.example.items;

import com.google.gson.Gson;
import org.example.arsenal.GarageCodec;
import org.example.game.EncounterRecord;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import static org.example.items.ItemDefinition.Slot;

public final class InventoryStore {
    private static final Gson JSON = new Gson();
    private final Path path;

    public record Loaded(Loadout loadout, String warning) {}

    /** A null path provides an in-memory profile for tests and developer sessions. */
    public InventoryStore(Path path) { this.path = path == null ? null : path.toAbsolutePath(); }

    public Loaded load(ItemRegistry registry) {
        if (path == null || !Files.exists(path)) return new Loaded(defaults(registry), "");
        try (var reader = Files.newBufferedReader(path)) {
            JsonReader input = new JsonReader(reader);
            JsonObject data = JSON.getAdapter(JsonElement.class).read(input).getAsJsonObject();
            int version = data.get("version").getAsBigDecimal().intValueExact();
            if (input.peek() != JsonToken.END_DOCUMENT || (version != 1 && version != 2)) {
                throw new IllegalArgumentException("Invalid save version or trailing data");
            }
            int capacity = Math.clamp(data.get("capacity").getAsInt(), registry.catalog().capacity(), 48);
            Loadout profile = new Loadout(capacity);
            boolean skipped = false;
            var slots = data.getAsJsonArray("slots");
            if (slots.size() > capacity) throw new IllegalArgumentException("Invalid saved slots");
            for (int i = 0; i < slots.size(); i++) {
                JsonElement entry = slots.get(i);
                if (entry.isJsonNull()) continue;
                JsonObject slot = entry.getAsJsonObject();
                Inventory.Stack stack = new Inventory.Stack(slot.get("id").getAsString(),
                        slot.get("quantity").getAsBigDecimal().intValueExact());
                ItemDefinition item = registry.get(stack.id());
                if (item == null || stack.quantity() > item.maxStack()) { skipped = true; continue; }
                profile.inventory().put(i, stack);
            }
            var equipped = data.getAsJsonObject("equipment");
            for (var entry : equipped.entrySet()) {
                ItemDefinition item = registry.get(entry.getValue().getAsString());
                if (item != null && item.slot() != null && item.slot().name().equals(entry.getKey())) {
                    profile.restoreEquipment(item.slot(), item.id());
                } else skipped = true;
            }
            var hotbar = data.getAsJsonArray("hotbar");
            for (int i = 0; i < Math.min(5, hotbar.size()); i++) {
                if (hotbar.get(i).isJsonNull()) continue;
                ItemDefinition item = registry.get(hotbar.get(i).getAsString());
                if (item == null || !item.hotbarCompatible()) skipped = true;
                else profile.assign(i, item.id());
            }
            if (data.has("ammo") && !data.get("ammo").isJsonNull()) {
                ItemDefinition item = registry.get(data.get("ammo").getAsString());
                if (item != null && item.round() != null) profile.select(item.id());
                else skipped = true;
            }
            if (version == 2) {
                try {
                    JsonObject records = data.getAsJsonObject("encounters");
                    if (records != null) {
                        var ids = new java.util.HashSet<String>();
                        for (var entry : records.getAsJsonArray("defeatedBosses")) {
                            String id = entry.getAsString();
                            if (ids.size() < 64 && id.matches("[a-z][a-z0-9-]{1,39}")) ids.add(id);
                        }
                        profile.encounters(new EncounterRecord(records.get("difficulty").getAsString(),
                                records.get("bestSurvival").getAsInt(), ids));
                    }
                } catch (RuntimeException error) {
                    skipped = true;
                }
                try {
                    profile.garage(GarageCodec.read(data.getAsJsonObject("garage")));
                } catch (RuntimeException error) {
                    return new Loaded(profile, "Garage data unreadable. Inventory retained and default setup loaded.");
                }
            }
            return new Loaded(profile, skipped ? "Some saved item entries were unavailable" : "");
        } catch (IOException | RuntimeException error) {
            String warning = "Inventory save unreadable. Starting supplies loaded.";
            try {
                Path backup = Files.createTempFile(path.getParent(), "inventory-corrupt-", ".json");
                Files.copy(path, backup, StandardCopyOption.REPLACE_EXISTING);
                warning += " A copy was retained.";
            } catch (IOException backupError) {
                warning += " Backup unavailable.";
            }
            return new Loaded(defaults(registry), warning);
        }
    }

    public void save(Loadout loadout) throws IOException {
        if (path == null) return;
        JsonObject data = new JsonObject();
        data.addProperty("version", 2);
        data.add("garage", GarageCodec.write(loadout.garage()));
        JsonObject records = new JsonObject();
        records.addProperty("difficulty", loadout.encounters().difficulty());
        records.addProperty("bestSurvival", loadout.encounters().bestSurvival());
        var bosses = new com.google.gson.JsonArray();
        loadout.encounters().defeatedBosses().stream().sorted().forEach(bosses::add);
        records.add("defeatedBosses", bosses);
        data.add("encounters", records);
        data.addProperty("capacity", loadout.inventory().capacity());
        var slots = new com.google.gson.JsonArray();
        for (int i = 0; i < loadout.inventory().capacity(); i++) {
            var stack = loadout.inventory().get(i);
            JsonObject entry = null;
            if (stack != null) {
                entry = new JsonObject();
                entry.addProperty("id", stack.id());
                entry.addProperty("quantity", stack.quantity());
            }
            slots.add(entry);
        }
        data.add("slots", slots);
        JsonObject equipment = new JsonObject();
        for (Slot slot : Slot.values()) {
            String id = loadout.equipment(slot);
            if (id != null) equipment.addProperty(slot.name(), id);
        }
        data.add("equipment", equipment);
        var hotbar = new com.google.gson.JsonArray();
        for (int i = 0; i < 5; i++) hotbar.add(loadout.hotbar(i));
        data.add("hotbar", hotbar);
        data.addProperty("ammo", loadout.ammunition());
        Files.createDirectories(path.getParent());
        Path temporary = Files.createTempFile(path.getParent(), "inventory-", ".tmp");
        try {
            Files.writeString(temporary, JSON.toJson(data));
            try {
                Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException error) {
                Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static Loadout defaults(ItemRegistry registry) {
        Loadout result = new Loadout(registry.catalog().capacity());
        // Stable ordering keeps the first inventory consistent across runs.
        registry.catalog().starting().entrySet().stream().sorted(java.util.Map.Entry.comparingByKey())
                .forEach(entry -> result.inventory().insert(registry.get(entry.getKey()), entry.getValue()));
        for (int i = 0; i < registry.catalog().hotbar().size(); i++) result.assign(i, registry.catalog().hotbar().get(i));
        for (ItemDefinition item : registry.items()) {
            if (item.round() != null && result.inventory().count(item.id()) > 0) {
                result.select(item.id());
                break;
            }
        }
        return result;
    }
}
