package org.example.map;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.TypeAdapter;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

import static org.example.map.MapDefinition.*;

public final class MapLoader {

    private static final TypeAdapter<JsonElement> JSON = new Gson().getAdapter(JsonElement.class);

    public MapDefinition load(String id) {
        require(id.matches("[a-z][a-z0-9-]*"), "Invalid map ID");
        String path = "/Maps/" + id + ".json";
        try (InputStream input = MapLoader.class.getResourceAsStream(path)) {
            require(input != null, "Missing definition");
            MapDefinition map = parse(new InputStreamReader(input, StandardCharsets.UTF_8));
            require(map.id().equals(id), "ID must match filename");
            return map;
        } catch (IOException | RuntimeException e) {
            throw new IllegalArgumentException(path + ": " + e.getMessage(), e);
        }
    }

    public MapDefinition parse(Reader reader) {
        JsonObject data = readJson(reader).getAsJsonObject();
        require(number(data, "version", 1, 1) == 1, "Unsupported map version");
        String id = string(data, "id");
        require(id.matches("[a-z][a-z0-9-]*"), "Invalid map ID");
        boolean legacy = id.equals("cyber-castle");
        float size = legacy ? 0 : number(data, "size", 48, 256);
        require(size % 4 == 0, "Size must be a multiple of 4");
        JsonObject environment = field(data, "environment").getAsJsonObject();
        Environment lighting = new Environment(color(environment, "sky"), color(environment, "sunlight"),
                color(environment, "ambient"), number(environment, "fogDistance", 0, 400),
                environment.has("fogDensity") ? number(environment, "fogDensity", 0.05f, 2f) : 0.58f);

        Terrain terrain = legacy ? null : terrain(field(data, "terrain").getAsJsonObject());
        List<Spawn> spawns = list(data, "spawns", 4, item -> new Spawn(
                type(item, "role", Role.class), coordinate(item, "x"), coordinate(item, "z"),
                number(item, "yaw", -360, 360)));
        require(spawns.size() == 4 && spawns.getFirst().role() == Role.PLAYER
                        && spawns.subList(1, 4).stream().allMatch(spawn -> spawn.role() == Role.ENEMY),
                "Expected one player spawn followed by three enemy spawns");
        for (int i = 0; i < spawns.size(); i++) {
            for (Spawn other : spawns.subList(0, i)) {
                Spawn spawn = spawns.get(i);
                require(Math.hypot(spawn.x() - other.x(), spawn.z() - other.z()) >= 5,
                        "Spawn separation must be at least 5 m");
            }
        }

        List<Prop> props = list(data, "props", 256, item -> new Prop(
                type(item, "kind", Kind.class), area(item), number(item, "height", 0.6f, 35),
                color(item, "color")));
        List<Area> roads = list(data, "roads", 32, MapLoader::area);
        List<Marker> markers = list(data, "markers", 48, item -> new Marker(
                type(item, "kind", MarkerKind.class), string(item, "name"),
                coordinate(item, "x"), coordinate(item, "z")));
        MapDefinition map = new MapDefinition(id, string(data, "name"), string(data, "description"),
                legacy, (int) size, terrain, lighting, spawns, props, roads, markers);

        if (!legacy) {
            float half = size / 2;
            for (Prop prop : props) validateArea(prop.footprint(), half);
            for (Area road : roads) validateArea(road, half);
            NavigationManager navigation = new NavigationManager(map);
            navigation.validateConnections(spawns, markers);
            new TerrainManager(map).validateSlopes();
        } else {
            require(props.isEmpty() && roads.isEmpty() && markers.isEmpty(), "Legacy map uses the original maze");
        }
        return map;
    }

    static JsonElement readJson(Reader reader) {
        JsonReader input = new JsonReader(reader);
        try {
            JsonElement value = JSON.read(input);
            require(input.peek() == JsonToken.END_DOCUMENT, "Unexpected data after JSON");
            return value;
        } catch (IOException error) {
            throw new IllegalArgumentException("Invalid JSON: " + error.getMessage(), error);
        }
    }

    private static Terrain terrain(JsonObject data) {
        Rgb color = color(data, "color");
        if (!data.has("heightmap")) {
            return new Terrain(color, number(data, "relief", 0, 8),
                    number(data, "wavelength", 8, 70), number(data, "phase", -20, 20), List.of());
        }
        JsonArray grid = field(data, "heightmap").getAsJsonArray();
        require(grid.size() >= 2 && grid.size() <= 33, "Heightmap must have 2–33 rows");
        List<List<Float>> heights = new ArrayList<>();
        int width = grid.get(0).getAsJsonArray().size();
        require(width >= 2 && width <= 33, "Heightmap must have 2–33 columns");
        for (JsonElement row : grid) {
            JsonArray values = row.getAsJsonArray();
            require(values.size() == width, "Heightmap rows must have the same width");
            List<Float> elevations = new ArrayList<>();
            for (JsonElement value : values) elevations.add(number(value, "height", -8, 8));
            heights.add(elevations);
        }
        return new Terrain(color, 0, 1, 0, heights);
    }

    private static void validateArea(Area area, float half) {
        require(Math.abs(area.x()) + area.width() / 2 <= half
                        && Math.abs(area.z()) + area.depth() / 2 <= half,
                "Road or prop extends past map boundary");
    }

    private static Area area(JsonObject item) {
        return new Area(coordinate(item, "x"), coordinate(item, "z"),
                number(item, "width", 0.5f, 256), number(item, "depth", 0.5f, 256));
    }

    private static float coordinate(JsonObject object, String key) {
        return number(object, key, -128, 128);
    }

    private static <T> List<T> list(JsonObject data, String key, int limit, Function<JsonObject, T> convert) {
        if (!data.has(key)) return List.of();
        JsonArray array = field(data, key).getAsJsonArray();
        require(array.size() <= limit, key + " contains too many entries");
        List<T> entries = new ArrayList<>();
        for (JsonElement item : array) entries.add(convert.apply(item.getAsJsonObject()));
        return entries;
    }

    private static <T extends Enum<T>> T type(JsonObject object, String key, Class<T> target) {
        return Enum.valueOf(target, string(object, key).toUpperCase(Locale.ROOT));
    }

    private static Rgb color(JsonObject data, String key) {
        JsonArray channels = field(data, key).getAsJsonArray();
        require(channels.size() == 3, key + " must have three RGB channels");
        return new Rgb(number(channels.get(0), key, 0, 1.5f),
                number(channels.get(1), key, 0, 1.5f), number(channels.get(2), key, 0, 1.5f));
    }

    private static String string(JsonObject data, String key) {
        JsonElement element = field(data, key);
        require(element.isJsonPrimitive() && element.getAsJsonPrimitive().isString(), key + " must be text");
        String value = element.getAsString().strip();
        require(!value.isEmpty() && value.length() <= 100, key + " must contain 1–100 characters");
        return value;
    }

    private static float number(JsonObject data, String key, float min, float max) {
        return number(field(data, key), key, min, max);
    }

    private static float number(JsonElement element, String key, float min, float max) {
        require(element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber(), key + " must be numeric");
        float value = element.getAsFloat();
        require(Float.isFinite(value) && value >= min && value <= max, key + " outside [" + min + ", " + max + "]");
        return value;
    }

    private static JsonElement field(JsonObject object, String key) {
        JsonElement value = object.get(key);
        require(value != null && !value.isJsonNull(), "Missing field " + key);
        return value;
    }

    private static void require(boolean valid, String message) {
        if (!valid) throw new IllegalArgumentException(message);
    }
}
