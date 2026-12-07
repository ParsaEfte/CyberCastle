package org.example.core;

import com.jme3.math.Vector2f;
import com.jme3.system.AppSettings;
import org.example.game.TankCombatManager;
import org.example.ui.MenuManager;
import java.util.Arrays;

public final class CombatBenchmark extends Main3DApp {
    private static final int WARMUP_END = 364;
    private static final int MEASURED_FRAMES = 1800;
    private int frame;
    private long start;
    private long previous;
    private long peak;
    private int activeLoot;
    private MenuManager menu;
    private final boolean stability = Boolean.getBoolean("cybercastle.benchmark.stability");
    private final int cycleSeconds = Math.clamp(Integer.getInteger("cybercastle.benchmark.cycleSeconds", 15), 5, 600);
    private final int totalCycles = Math.clamp(Integer.getInteger("cybercastle.benchmark.cycles", 3), 1, 60);
    private long cycleStart;
    private int cycleFrames;
    private int battleSceneChildren = -1;
    private long nextReset;
    private int cycles;
    private TankCombatManager combat;
    private final boolean boss = Boolean.getBoolean("cybercastle.benchmark.boss");
    private final int stress = Integer.getInteger("cybercastle.ai.stress", 0);
    private final boolean garage = Boolean.getBoolean("cybercastle.benchmark.garage");
    private final double[] times = new double[MEASURED_FRAMES];
    public static void main(String[] args) {
        System.setProperty("cybercastle.inventory.memory", "true");
        System.setProperty("cybercastle.dev", "true");
        System.setProperty("cybercastle.ai.seed", "46021");
        CombatBenchmark app = new CombatBenchmark();
        AppSettings config = new AppSettings(true);
        config.setResolution(1280,720);
        config.setSamples(4);
        config.setVSync(false);
        config.setFrameRate(-1);
        config.setAudioRenderer(null);
        app.setSettings(config);
        app.setShowSettings(false);
        app.setPauseOnLostFocus(false);
        app.start();
    }
    @Override public void simpleInitApp() {
        super.simpleInitApp();
        setDisplayFps(false);
        setDisplayStatView(false);
    }
    @Override public void simpleUpdate(float tpf) {
        super.simpleUpdate(tpf);
        if (frame == 4) {
            try {
                var field = Main3DApp.class.getDeclaredField("menuManager");
                field.setAccessible(true);
                menu = (MenuManager) field.get(this);
                var manager = Main3DApp.class.getDeclaredField("combatManager");
                manager.setAccessible(true);
                combat = (TankCombatManager) manager.get(this);
                if (garage) {
                    if (!menu.handleClick(new Vector2f(640,275))) throw new IllegalStateException("Garage opening failed");
                } else if (boss) {
                    if (!menu.handleClick(new Vector2f(720,402))
                            || !menu.handleClick(new Vector2f(640,425))) throw new IllegalStateException("Boss selection failed");
                } else {
                    if (!menu.handleClick(new Vector2f(640,350))) throw new IllegalStateException("Battle selection failed");
                    enterDesert();
                }
                startCycle();
            } catch (ReflectiveOperationException error) { throw new RuntimeException(error); }
        }
        if (stability) {
            cycleFrames++;
            if (nextReset != 0 && System.nanoTime() >= nextReset) cycleArena(tpf);
            frame++;
            return;
        }
        if (frame == 10 && Boolean.getBoolean("cybercastle.benchmark.lootHeavy")) {
            onAction("DevStress", true, tpf);
        }
        if (frame == WARMUP_END) {
            var loot = (com.jme3.scene.Node) rootNode.getChild("World loot");
            activeLoot = loot == null ? 0 : loot.getQuantity();
            start = previous = System.nanoTime();
        }
        if (frame > WARMUP_END && frame <= WARMUP_END + times.length) {
            long now = System.nanoTime();
            times[frame - WARMUP_END - 1] = (now - previous) / 1e6;
            previous = now;
            if (frame % 60 == 0) {
                Runtime runtime = Runtime.getRuntime();
                peak = Math.max(peak, runtime.totalMemory() - runtime.freeMemory());
            }
            if (frame == WARMUP_END + times.length) {
                Arrays.sort(times);
                System.out.printf("BENCH %s: %.2f FPS, median %.2f ms, p95 %.2f ms, p99 %.2f ms, sampled peak heap %.1f MiB, active loot %d%n",
                    garage ? "Garage, Assault preview" : boss ? "Industrial Complex, Iron Behemoth"
                            : "Desert Outpost, target tank count " + Math.max(4, stress),
                    times.length * 1e9 / (now - start), times[times.length / 2 - 1],
                    times[(int) (times.length * 0.95) - 1], times[(int) (times.length * 0.99) - 1],
                    peak / 1048576d, activeLoot);
                var ai = combat.aiMetrics();
                if (ai != null) {
                    System.out.printf("AI %d active, %.2f ms navigation, %d paths, %.3f ms mean path, %.3f ms p95 path, %.3f ms mean AI update, %d pending%n",
                            ai.agents(), ai.navigationMs(), ai.paths(), ai.meanPathMs(), ai.p95PathMs(),
                            ai.meanAiMs(), ai.pending());
                }
                stop();
            }
        }
        frame++;
    }

    private void enterDesert() {
        if (!menu.handleClick(new Vector2f(785,430)) || !menu.handleClick(new Vector2f(810,360))) {
            throw new IllegalStateException("Desert selection failed");
        }
    }

    private void cycleArena(float tpf) {
        Runtime runtime = Runtime.getRuntime();
        int nodes = rootNode.getQuantity();
        if (battleSceneChildren < 0) battleSceneChildren = nodes;
        if (nodes != battleSceneChildren) throw new IllegalStateException("Root scene children accumulated");
        long now = System.nanoTime();
        var oldDirector = combat.director();
        System.out.printf("STABILITY cycle %d, root children %d, heap %.1f MiB, %.0f FPS, %s%n",
                cycles + 1, nodes, (runtime.totalMemory() - runtime.freeMemory()) / 1048576d,
                cycleFrames * 1e9 / (now - cycleStart), combat.aiMetrics());
        onAction("Back", true, tpf);
        var battle = (com.jme3.scene.Node) rootNode.getChild("Combatants and effects");
        if (combat.aiMetrics() != null || !combat.getAllTanks().isEmpty() || battle.getQuantity() != 0
                || !oldDirector.debugAgents().isEmpty() || oldDirector.metrics().pending() != 0) {
            throw new IllegalStateException("Combat state retained after returning to selection");
        }
        if (++cycles == totalCycles) {
            System.out.printf("STABILITY PASS, %d %d-second battle cycles%n", cycles, cycleSeconds);
            stop();
        } else {
            enterDesert();
            startCycle();
        }
    }

    private void startCycle() {
        cycleStart = System.nanoTime();
        nextReset = cycleStart + cycleSeconds * 1_000_000_000L;
        cycleFrames = 0;
    }
}
