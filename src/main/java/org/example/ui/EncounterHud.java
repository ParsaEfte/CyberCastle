package org.example.ui;

import com.jme3.asset.AssetManager;
import com.jme3.font.BitmapText;
import com.jme3.math.ColorRGBA;
import com.jme3.renderer.Camera;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import org.example.entities.Tank3D;
import org.example.game.EncounterRun;
import org.example.game.TankCombatManager;
import org.example.gunner.AimResolver;

import java.util.Locale;

public final class EncounterHud {
    private final Node root = new Node("Encounter HUD");
    private final Node bossPanel = new Node("Boss health");
    private final Geometry health;
    private final BitmapText title;
    private final BitmapText wave;
    private final BitmapText warning;
    private final BitmapText identity;
    private final BitmapText debug;
    private final Geometry warningPlate;
    private final Geometry wavePlate;
    private final Geometry debugPlate;
    private String phaseColor;
    private float timer;

    public EncounterHud(AssetManager assets, Node gui) {
        BattleUi ui = new BattleUi(assets);
        bossPanel.attachChild(ui.quad("Boss panel", 402, 36, -201, -32, 0, BattleUi.INK));
        bossPanel.attachChild(ui.quad("Boss bar channel", 380, 5, -190, -25, 1, new ColorRGBA(0.20f, 0.19f, 0.22f, 1)));
        health = ui.quad("Boss hull", 380, 5, -190, -25, 2, BattleUi.RED);
        bossPanel.attachChild(health);
        title = ui.label(15, BattleUi.WHITE);
        bossPanel.attachChild(title);
        root.attachChild(bossPanel);
        wave = ui.label(17, BattleUi.CYAN);
        warning = ui.label(19, BattleUi.AMBER);
        identity = ui.label(14, BattleUi.CYAN);
        debug = ui.label(13, BattleUi.GREEN);
        wavePlate = ui.quad("Wave status background", 1, 23, 0, 0, 1, BattleUi.INK);
        root.attachChild(wavePlate);
        warningPlate = ui.quad("Warning background", 1, 25, 0, 0, 1, BattleUi.INK);
        root.attachChild(warningPlate);
        debugPlate = ui.quad("AI diagnostics background", 1, 34, 0, 0, 1, BattleUi.INK);
        root.attachChild(debugPlate);
        for (BitmapText label : new BitmapText[]{wave, warning, identity, debug}) root.attachChild(label);
        gui.attachChild(root);
        visible(false);
    }

    public void visible(boolean visible) {
        BattleUi.visible(root, visible);
        timer = 0;
    }

    public void update(float seconds, Camera camera, TankCombatManager combat, AimResolver.Solution sight, boolean debugEnabled) {
        timer -= seconds;
        if (timer > 0) return;
        timer = 0.10f;
        float center = camera.getWidth() / 2f;
        float height = camera.getHeight();
        var run = combat.encounter();
        var boss = combat.director().boss();
        Tank3D tank = combat.director().bossTank();
        BattleUi.visible(bossPanel, boss != null && tank != null && tank.isAlive());
        if (boss != null && tank != null && tank.isAlive()) {
            bossPanel.setLocalTranslation(center, height - 79, 3);
            bossPanel.setLocalScale(Math.min(1, camera.getWidth() / 590f));
            health.setLocalScale(Math.max(0.001f, tank.getHealth() / tank.vitals().maximum()), 1, 1);
            if (!boss.current().color().equals(phaseColor)) {
                phaseColor = boss.current().color();
                health.getMaterial().setColor("Color", TankCombatManager.color(phaseColor));
            }
            center(title, String.format(Locale.ROOT, "%s  /  PHASE %d  /  %s",
                    tank.getName(), boss.phase() + 1, boss.current().label()), 0, -2, 4);
        }
        String text = "";
        if (run.selection().mode() == EncounterRun.Mode.SURVIVAL) {
            text = run.completed() ? "SURVIVAL COMPLETE" : run.preparing()
                    ? String.format(Locale.ROOT, "WAVE %d / %d    NEXT IN %.0fs", run.waves() + 1, run.totalWaves(), Math.ceil(run.preparation()))
                    : "WAVE " + run.waves() + " / " + run.totalWaves() + "    HOSTILES " + combat.remainingEnemies()
                    + (combat.pendingWaveEnemies() == 0 ? "" : "    INBOUND " + combat.pendingWaveEnemies());
        } else if (run.completed() && run.selection().mode() == EncounterRun.Mode.BOSS) text = "BOSS DEFEATED";
        center(wave, text, center, height - 85, 4);
        BattleUi.visible(wavePlate, !text.isEmpty());
        wavePlate.setLocalTranslation(center - wave.getLineWidth() / 2 - 11, height - 104, 3);
        wavePlate.setLocalScale(Math.max(1, wave.getLineWidth() + 22), 1, 1);
        String threat = combat.director().warning();
        center(warning, threat, center, height * 0.70f, 5);
        BattleUi.visible(warningPlate, !threat.isEmpty());
        warningPlate.setLocalTranslation(center - warning.getLineWidth() / 2 - 12, height * 0.70f - 19, 4);
        warningPlate.setLocalScale(Math.max(1, warning.getLineWidth() + 24), 1, 1);

        Tank3D contact = sight == null ? null : sight.contact();
        String label = contact != null && contact.isAlive() && !sight.obstructed() ? combat.director().label(contact) : "";
        center(identity, label, center, height * 0.55f, 4);
        BattleUi.visible(debugPlate, debugEnabled);
        if (debugEnabled) {
            var metrics = combat.aiMetrics();
            var states = new StringBuilder();
            var agents = combat.director().debugAgents();
            for (int i = 0; i < Math.min(3, agents.size()); i++) {
                var agent = agents.get(i);
                if (i > 0) states.append("  |  ");
                states.append(agent.label()).append(' ').append(agent.state()).append(" SQUAD ").append(agent.squad());
            }
            debug.setText(String.format(Locale.ROOT, "AI %d  Queue %d  Paths %d  CPU %.3f ms  Grid %.1f ms%n%s",
                    metrics.agents(), metrics.pending(), metrics.paths(), metrics.meanAiMs(), metrics.navigationMs(), states));
            debug.setLocalTranslation(22, height - 97, 5);
            debugPlate.setLocalTranslation(16, height - 127, 4);
            debugPlate.setLocalScale(debug.getLineWidth() + 12, 1, 1);
        } else debug.setText("");
    }

    private static void center(BitmapText label, String text, float x, float y, float z) {
        label.setText(text);
        label.setLocalTranslation(x - label.getLineWidth() / 2f, y, z);
    }
}
