package org.example.core;

import java.io.IOException;
import java.util.Properties;

public final class ReleaseInfo {
    public static final String VERSION = version();

    private ReleaseInfo() {}

    private static String version() {
        var properties = new Properties();
        try (var input = ReleaseInfo.class.getResourceAsStream("/cybercastle-build.properties")) {
            if (input != null) properties.load(input);
            String version = properties.getProperty("version", "");
            return version.matches("[0-9]+\\.[0-9]+\\.[0-9]+") ? version : "development";
        } catch (IOException error) {
            return "development";
        }
    }
}
