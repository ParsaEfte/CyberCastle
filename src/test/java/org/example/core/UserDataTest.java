package org.example.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class UserDataTest {
    @TempDir Path home;

    @Test
    void selectsNativeProfileDirectoryAndRejectsRelativeOverrides() {
        var local = home.resolve("App Data é");
        assertEquals(local.resolve("CyberCastle"), UserData.directory(home, "Windows 11", Map.of("LOCALAPPDATA", local.toString())));
        assertEquals(home.resolve("Library/Application Support/CyberCastle"), UserData.directory(home, "Mac OS X", Map.of()));
        assertEquals(local.resolve("CyberCastle"), UserData.directory(home, "Linux", Map.of("XDG_DATA_HOME", local.toString())));
        assertEquals(home.resolve(".local/share/CyberCastle"), UserData.directory(home, "Linux", Map.of("XDG_DATA_HOME", "relative")));
    }

    @Test
    void copiesLegacySaveWithoutReplacingPlayerChanges() throws Exception {
        Path legacy = Files.createDirectory(home.resolve(".cyber-castle"));
        Path destination = home.resolve("App Data é/CyberCastle");
        Path oldSave = legacy.resolve("inventory.json");
        String original = "{\"version\":2,\"inventory\":{}}";
        Files.writeString(oldSave, original);

        Path migrated = UserData.migrate(legacy, destination, "inventory.json");
        assertEquals(destination.resolve("inventory.json"), migrated);
        assertEquals(original, Files.readString(migrated));
        Files.writeString(migrated, "new progress");
        assertEquals(migrated, UserData.migrate(legacy, destination, "inventory.json"));
        assertEquals("new progress", Files.readString(migrated));
        assertEquals(original, Files.readString(oldSave));
    }
}
