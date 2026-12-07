package org.example.core;

import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

final class ReleaseVerification {
    private static Path report;
    private static boolean startup;
    private static int frames;

    private ReleaseVerification() {}

    static boolean configure(String[] args) {
        if (args.length != 1 || !("--verify-runtime".equals(args[0]) || "--verify-startup".equals(args[0]))) {
            return false;
        }
        String destination = System.getenv("CYBERCASTLE_SMOKE_REPORT");
        if (destination == null || destination.isBlank()) {
            throw new IllegalArgumentException("Verification requires CYBERCASTLE_SMOKE_REPORT");
        }
        report = Path.of(destination);
        if (Runtime.version().feature() != 21) throw new IllegalStateException("Expected Java 21");
        if (GLFW.glfwGetVersionString() == null) throw new IllegalStateException("GLFW native library unavailable");
        startup = "--verify-startup".equals(args[0]);
        if (startup) {
            System.setProperty("cybercastle.inventory.memory", "true");
            System.setProperty("cybercastle.settings", report.resolveSibling("smoke-battle.properties").toString());
            return false;
        }
        write("RUNTIME");
        return true;
    }

    static boolean startupRequested() { return startup; }

    static boolean frame() { return startup && ++frames == 3; }

    static void stopped() {
        if (startup && frames >= 3) write("STARTUP");
    }

    private static void write(String state) {
        try {
            Files.writeString(report, state + " " + ReleaseInfo.VERSION + " | "
                    + System.getProperty("os.arch") + " | " + Runtime.version() + " | "
                    + System.getProperty("java.vendor") + "\n");
        } catch (IOException error) {
            throw new IllegalStateException("Could not write release verification", error);
        }
    }
}
