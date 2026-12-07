package org.example.core;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Logger;

public final class UserData {
    private static final Logger LOG = Logger.getLogger(UserData.class.getName());

    private UserData() {}

    public static Path directory() {
        return directory(Path.of(System.getProperty("user.home")), System.getProperty("os.name"), System.getenv());
    }

    static Path directory(Path home, String os, Map<String, String> environment) {
        String platform = os.toLowerCase(Locale.ROOT);
        if (platform.startsWith("windows")) {
            return absoluteOr(environment.get("LOCALAPPDATA"), home.resolve("AppData/Local")).resolve("CyberCastle");
        }
        if (platform.startsWith("mac")) return home.resolve("Library/Application Support/CyberCastle");
        return absoluteOr(environment.get("XDG_DATA_HOME"), home.resolve(".local/share")).resolve("CyberCastle");
    }

    private static Path absoluteOr(String value, Path fallback) {
        if (value == null || value.isBlank()) return fallback;
        Path candidate = Path.of(value);
        return candidate.isAbsolute() ? candidate : fallback;
    }

    public static Path file(String name) {
        return migrate(Path.of(System.getProperty("user.home")).resolve(".cyber-castle"), directory(), name);
    }

    static Path migrate(Path legacyDirectory, Path directory, String name) {
        Path current = directory.resolve(name);
        Path legacy = legacyDirectory.resolve(name);
        if (Files.exists(current) || !Files.isRegularFile(legacy)) return current;
        try {
            Files.createDirectories(directory);
            Path temporary = Files.createTempFile(directory, ".profile-", ".tmp");
            try {
                Files.copy(legacy, temporary, StandardCopyOption.REPLACE_EXISTING);
                Files.move(temporary, current);
            } finally {
                Files.deleteIfExists(temporary);
            }
            return current;
        } catch (FileAlreadyExistsException alreadyMigrated) {
            return current;
        } catch (IOException error) {
            LOG.warning("Could not copy " + name + " to the new profile directory: " + error.getMessage());
            return legacy;
        }
    }
}
