package org.example.map;

import com.google.gson.JsonElement;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class MapRegistry {

    private final Map<String, MapDefinition> definitions = new LinkedHashMap<>();

    public MapRegistry() {
        MapLoader loader = new MapLoader();
        try (InputStream index = MapRegistry.class.getResourceAsStream("/Maps/index.json")) {
            if (index == null) throw new IllegalArgumentException("Missing /Maps/index.json");
            for (JsonElement entry : MapLoader.readJson(
                    new InputStreamReader(index, StandardCharsets.UTF_8)).getAsJsonArray()) {
                MapDefinition definition = loader.load(entry.getAsString());
                if (definitions.putIfAbsent(definition.id(), definition) != null) {
                    throw new IllegalArgumentException("Duplicate map ID: " + definition.id());
                }
            }
        } catch (IOException e) {
            throw new IllegalArgumentException("Cannot read map index", e);
        }
        if (definitions.isEmpty()) throw new IllegalArgumentException("Map index is empty");
    }

    public List<MapDefinition> definitions() {
        return List.copyOf(definitions.values());
    }
}
