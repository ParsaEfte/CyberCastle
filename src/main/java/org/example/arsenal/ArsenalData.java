package org.example.arsenal;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

final class ArsenalData {
    private static final Gson JSON = new Gson();

    static JsonObject loadJson(String name) {
        try (InputStream stream = ArsenalData.class.getResourceAsStream("/Arsenal/" + name + ".json")) {
            if (stream == null) throw new IllegalArgumentException("Missing arsenal file " + name);
            return readJson(new InputStreamReader(stream, StandardCharsets.UTF_8));
        } catch (IOException error) {
            throw new IllegalArgumentException("Cannot read " + name, error);
        }
    }

    static JsonObject readJson(Reader reader) {
        try {
            JsonReader input = new JsonReader(reader);
            JsonElement value = JSON.getAdapter(JsonElement.class).read(input);
            require(input.peek() == JsonToken.END_DOCUMENT, "Unexpected data after JSON");
            return value.getAsJsonObject();
        } catch (IOException | RuntimeException error) {
            throw new IllegalArgumentException("Invalid arsenal JSON", error);
        }
    }

    static String text(JsonObject data, String field) {
        JsonElement element = data.get(field);
        require(element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isString(),
                "Expected text for " + field);
        String value = element.getAsString().strip();
        require(!value.isEmpty() && value.length() <= 150, "Invalid " + field);
        return value;
    }

    static String id(JsonObject data, String field) {
        String id = text(data, field);
        require(id.matches("[a-z][a-z0-9-]{1,39}"), "Invalid ID " + id);
        return id;
    }

    static float number(JsonObject data, String field, float min, float max) {
        JsonElement element = data.get(field);
        require(element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber(),
                "Expected number for " + field);
        float value = element.getAsFloat();
        require(Float.isFinite(value) && value >= min && value <= max, field + " outside [" + min + ", " + max + "]");
        return value;
    }

    static List<String> strings(JsonObject data, String field) {
        List<String> result = new ArrayList<>();
        for (JsonElement element : data.getAsJsonArray(field)) {
            require(element.isJsonPrimitive() && element.getAsJsonPrimitive().isString(), "Invalid " + field + " entry");
            require(!result.contains(element.getAsString()), "Duplicate " + field + " entry");
            result.add(element.getAsString());
        }
        return List.copyOf(result);
    }

    static void require(boolean valid, String error) {
        if (!valid) throw new IllegalArgumentException(error);
    }
}
