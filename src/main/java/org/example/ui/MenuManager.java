package org.example.ui;

import org.example.core.ReleaseInfo;

import com.jme3.asset.AssetManager;
import com.jme3.font.BitmapFont;
import com.jme3.font.BitmapText;
import com.jme3.material.Material;
import com.jme3.material.RenderState;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector2f;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.shape.Quad;
import com.jme3.system.AppSettings;
import org.example.audio.SoundManager;
import org.example.ai.EnemyRegistry;
import org.example.game.EncounterRun;
import java.util.function.Supplier;
import java.util.function.Consumer;
import org.example.map.MapDefinition;

import java.util.ArrayList;
import java.util.List;

public class MenuManager {

    private final AssetManager assetManager;
    private final Node guiNode;
    private final AppSettings settings;
    private final SoundManager soundManager;
    private static final int MAPS_PER_PAGE = 6;
    private final List<MapDefinition> maps;
    @FunctionalInterface
    public interface StartEncounter { void start(MapDefinition map, int count, EncounterRun.Selection selection); }

    private final StartEncounter onStartBattle;
    private final EnemyRegistry encounters;
    private final Supplier<String> difficulty;
    private final Consumer<String> changeDifficulty;
    private EncounterRun.Mode mode = EncounterRun.Mode.BATTLE;
    private final Runnable onExit;
    private final Runnable onGarage;
    private Runnable backAction;
    private int mapPage;

    private Node menuGuiNode;
    private final List<ClickableButton> menuButtons = new ArrayList<>();
    private final BitmapFont defaultFont;

    private record ClickableButton(float x, float y, float width, float height, Runnable onClick) {
        public boolean contains(float px, float py) {
            return px >= x && px <= x + width && py >= y && py <= y + height;
        }
    }

    public MenuManager(AssetManager assetManager, Node guiNode, AppSettings settings, SoundManager soundManager,
                       List<MapDefinition> maps, StartEncounter onStartBattle, Runnable onExit, Runnable onGarage,
                       EnemyRegistry encounters, Supplier<String> difficulty, Consumer<String> changeDifficulty) {
        this.assetManager = assetManager;
        this.guiNode = guiNode;
        this.settings = settings;
        this.soundManager = soundManager;
        this.maps = List.copyOf(maps);
        this.onStartBattle = onStartBattle;
        this.encounters = encounters;
        this.difficulty = difficulty;
        this.changeDifficulty = changeDifficulty;
        this.onExit = onExit;
        this.onGarage = onGarage;
        this.defaultFont = assetManager.loadFont("Interface/Fonts/Default.fnt");
    }

    public void showMainMenu() {
        clearMenu();
        backAction = onExit;
        mode = EncounterRun.Mode.BATTLE;

        float screenW = settings.getWidth();
        float screenH = settings.getHeight();

        addBackgroundOverlay(screenW, screenH);

        float cardW = 560f;
        float cardH = 430f;
        float cardX = (screenW - cardW) / 2f;
        float cardY = (screenH - cardH) / 2f;

        createGlassCard(cardX, cardY, cardW, cardH, new ColorRGBA(0.0f, 0.85f, 1.0f, 0.7f));

        BitmapText titleText = new BitmapText(defaultFont, false);
        titleText.setSize(defaultFont.getCharSet().getRenderedSize() * 2.8f);
        titleText.setText("CYBER CASTLE");
        titleText.setColor(new ColorRGBA(0.0f, 0.95f, 1.0f, 1.0f));
        titleText.setLocalTranslation(cardX + 90, cardY + cardH - 45, 2);
        menuGuiNode.attachChild(titleText);

        BitmapText subTitle = new BitmapText(defaultFont, false);
        subTitle.setSize(defaultFont.getCharSet().getRenderedSize() * 1.15f);
        subTitle.setText("TACTICAL 3D TANK ARENA  /  v" + ReleaseInfo.VERSION);
        subTitle.setColor(new ColorRGBA(0.6f, 0.75f, 0.9f, 1.0f));
        subTitle.setLocalTranslation(cardX + 160, cardY + cardH - 100, 2);
        menuGuiNode.attachChild(subTitle);

        createCyberButton(
                cardX + (cardW - 320) / 2f,
                cardY + 180f,
                320f,
                54f,
                "START BATTLE",
                new ColorRGBA(0.0f, 0.9f, 1.0f, 1.0f),
                this::showMapSelectMenu
        );

        createCyberButton(cardX + (cardW - 320) / 2f, cardY + 110f, 320f, 48f,
                "TANK GARAGE", new ColorRGBA(0.39f, 0.73f, 0.78f, 1f), onGarage);

        createCyberButton(cardX + 120f, cardY + 245f, 154f, 35f, "SURVIVAL",
                new ColorRGBA(0.45f, 0.87f, 0.68f, 1), () -> {
                    mode = EncounterRun.Mode.SURVIVAL;
                    showMapSelectMenu();
                });
        createCyberButton(cardX + 286f, cardY + 245f, 154f, 35f, "BOSS CHALLENGE",
                new ColorRGBA(0.98f, 0.62f, 0.42f, 1), this::showBossMenu);
        createCyberButton(cardX + 175f, cardY + 20f, 210f, 35f,
                "DIFFICULTY  " + encounters.difficulty(difficulty.get()).label(),
                new ColorRGBA(0.42f, 0.65f, 0.78f, 1), () -> {
                    var choices = encounters.difficulties();
                    int index = choices.indexOf(encounters.difficulty(difficulty.get()));
                    changeDifficulty.accept(choices.get((index + 1) % choices.size()).id());
                    showMainMenu();
                });
        BitmapText guide = new BitmapText(defaultFont, false);
        guide.setSize(defaultFont.getCharSet().getRenderedSize() * 1.05f);
        guide.setText("Controls: W/S - Speed | A/D - Steer | SPACE / Click - Fire | N - Mute");
        guide.setColor(new ColorRGBA(0.45f, 0.6f, 0.75f, 1.0f));
        guide.setLocalTranslation(cardX + 25, cardY + 70, 2);
        menuGuiNode.attachChild(guide);

        guiNode.attachChild(menuGuiNode);
    }

    public void showBattlefieldSelection() {
        mode = EncounterRun.Mode.BATTLE;
        showMapSelectMenu();
    }

    private void showBossMenu() {
        clearMenu();
        backAction = this::showMainMenu;
        float x = (settings.getWidth() - 600) / 2f;
        float y = (settings.getHeight() - 400) / 2f;
        ColorRGBA accent = new ColorRGBA(0.98f, 0.62f, 0.42f, 1);
        addBackgroundOverlay(settings.getWidth(), settings.getHeight());
        createGlassCard(x, y, 600, 400, accent);
        addCenteredLabel("BOSS CHALLENGES", x + 300, y + 358, 2.2f, accent);
        int row = 0;
        for (var boss : encounters.bosses()) {
            MapDefinition map = maps.stream().filter(arena -> arena.id().equals(boss.arena())).findFirst().orElseThrow();
            createCyberButton(x + 90, y + 243 - row++ * 60, 420, 44, boss.label() + "  /  " + map.name(), accent,
                    () -> {
                        onStartBattle.start(map, 2, new EncounterRun.Selection(EncounterRun.Mode.BOSS, difficulty.get(), boss.id()));
                        clearMenu();
                    });
        }
        createCyberButton(x + 222, y + 32, 156, 40, "< BACK", accent, backAction);
        guiNode.attachChild(menuGuiNode);
    }

    public void showMapSelectMenu() {
        clearMenu();
        backAction = this::showMainMenu;
        float screenW = settings.getWidth();
        float screenH = settings.getHeight();
        float x = (screenW - 640) / 2f;
        float y = (screenH - 420) / 2f;
        ColorRGBA accent = new ColorRGBA(0.24f, 0.82f, 0.98f, 1f);
        addBackgroundOverlay(screenW, screenH);
        createGlassCard(x, y, 640, 420, accent);
        addCenteredLabel(mode == EncounterRun.Mode.SURVIVAL ? "SURVIVAL  /  SELECT ARENA" : "SELECT BATTLEFIELD", x + 320, y + 370, 2.2f, accent);

        int start = mapPage * MAPS_PER_PAGE;
        int end = Math.min(start + MAPS_PER_PAGE, maps.size());
        for (int i = start; i < end; i++) {
            int offset = i - start;
            MapDefinition map = maps.get(i);
            createCyberButton(x + 35 + (offset % 2) * 295, y + 270 - (offset / 2) * 62,
                    275, 48, map.name(), accent, () -> {
                        if (mode == EncounterRun.Mode.SURVIVAL) launchGame(map, 2);
                        else showPlayerSelectMenu(map);
                    });
        }

        if (mapPage > 0) {
            createCyberButton(x + 35, y + 35, 155, 44, "< PREVIOUS", accent, () -> {
                mapPage--;
                showMapSelectMenu();
            });
        }
        if (end < maps.size()) {
            createCyberButton(x + 450, y + 35, 155, 44, "NEXT >", accent, () -> {
                mapPage++;
                showMapSelectMenu();
            });
        }
        createCyberButton(x + 242, y + 35, 156, 44, "< BACK", accent, backAction);
        guiNode.attachChild(menuGuiNode);
    }

    private void showPlayerSelectMenu(MapDefinition map) {
        clearMenu();
        backAction = this::showMapSelectMenu;

        float screenW = settings.getWidth();
        float screenH = settings.getHeight();

        addBackgroundOverlay(screenW, screenH);

        float cardW = 600f;
        float cardH = 440f;
        float cardX = (screenW - cardW) / 2f;
        float cardY = (screenH - cardH) / 2f;

        createGlassCard(cardX, cardY, cardW, cardH, new ColorRGBA(0.7f, 0.3f, 1.0f, 0.7f));

        BitmapText title = new BitmapText(defaultFont, false);
        title.setSize(defaultFont.getCharSet().getRenderedSize() * 2.2f);
        title.setText("SELECT TANK COUNT");
        title.setColor(new ColorRGBA(0.85f, 0.45f, 1.0f, 1.0f));
        title.setLocalTranslation(cardX + 110, cardY + cardH - 45, 2);
        menuGuiNode.attachChild(title);

        BitmapText sub = new BitmapText(defaultFont, false);
        sub.setSize(defaultFont.getCharSet().getRenderedSize() * 1.1f);
        sub.setText(map.name());
        sub.setColor(new ColorRGBA(0.7f, 0.8f, 0.9f, 1.0f));
        sub.setLocalTranslation(cardX + (cardW - sub.getLineWidth()) / 2f, cardY + cardH - 105, 2);
        menuGuiNode.attachChild(sub);
        addCenteredLabel(map.description(), cardX + cardW / 2, cardY + cardH - 140, 0.9f, sub.getColor());

        createCyberButton(cardX + 60, cardY + 190, 140, 52, "2 TANKS", new ColorRGBA(0.2f, 0.8f, 1.0f, 1f), () -> launchGame(map, 2));
        createCyberButton(cardX + 230, cardY + 190, 140, 52, "3 TANKS", new ColorRGBA(1.0f, 0.75f, 0.2f, 1f), () -> launchGame(map, 3));
        createCyberButton(cardX + 400, cardY + 190, 140, 52, "4 TANKS", new ColorRGBA(1.0f, 0.25f, 0.4f, 1f), () -> launchGame(map, 4));

        createCyberButton(cardX + (cardW - 180) / 2f, cardY + 70, 180, 44, "<- BACK", new ColorRGBA(0.5f, 0.6f, 0.7f, 1f), backAction);

        guiNode.attachChild(menuGuiNode);
    }

    private void launchGame(MapDefinition map, int count) {
        onStartBattle.start(map, count, new EncounterRun.Selection(mode, difficulty.get(), ""));
        clearMenu();
    }

    public void back() {
        backAction.run();
    }

    private void addCenteredLabel(String label, float x, float y, float scale, ColorRGBA color) {
        BitmapText text = new BitmapText(defaultFont, false);
        text.setSize(defaultFont.getCharSet().getRenderedSize() * scale);
        text.setText(label);
        text.setColor(color);
        text.setLocalTranslation(x - text.getLineWidth() / 2f, y, 3);
        menuGuiNode.attachChild(text);
    }

    public boolean handleClick(Vector2f clickPos) {
        for (ClickableButton btn : menuButtons) {
            if (btn.contains(clickPos.x, clickPos.y)) {
                if (soundManager != null) {
                    soundManager.playShoot();
                }
                btn.onClick().run();
                return true;
            }
        }
        return false;
    }

    public void clearMenu() {
        if (menuGuiNode != null) {
            menuGuiNode.removeFromParent();
        }
        menuGuiNode = new Node("MenuGuiNode");
        menuButtons.clear();
    }

    private void createGlassCard(float x, float y, float w, float h, ColorRGBA glowColor) {
        Geometry card = new Geometry("Card", new Quad(w, h));
        Material mat = new Material(assetManager, "Common/MatDefs/Misc/Unshaded.j3md");
        mat.setColor("Color", new ColorRGBA(0.06f, 0.08f, 0.14f, 0.94f));
        card.setMaterial(mat);
        card.setLocalTranslation(x, y, 1);
        menuGuiNode.attachChild(card);

        Geometry border = new Geometry("CardBorder", new Quad(w + 4, h + 4));
        Material borderMat = new Material(assetManager, "Common/MatDefs/Misc/Unshaded.j3md");
        borderMat.setColor("Color", glowColor);
        border.setMaterial(borderMat);
        border.setLocalTranslation(x - 2, y - 2, 0.5f);
        menuGuiNode.attachChild(border);
    }

    private void createCyberButton(float x, float y, float w, float h, String text, ColorRGBA color, Runnable action) {
        Geometry btn = new Geometry("Btn_" + text, new Quad(w, h));
        Material mat = new Material(assetManager, "Common/MatDefs/Misc/Unshaded.j3md");
        mat.setColor("Color", color);
        btn.setMaterial(mat);
        btn.setLocalTranslation(x, y, 2);
        menuGuiNode.attachChild(btn);

        BitmapText txt = new BitmapText(defaultFont, false);
        txt.setSize(defaultFont.getCharSet().getRenderedSize() * 1.25f);
        txt.setText(text);
        txt.setColor(new ColorRGBA(0.04f, 0.05f, 0.08f, 1.0f));

        float textX = x + (w - txt.getLineWidth()) / 2f;
        float textY = y + (h + txt.getLineHeight()) / 2f - 4;
        txt.setLocalTranslation(textX, textY, 3);
        menuGuiNode.attachChild(txt);

        menuButtons.add(new ClickableButton(x, y, w, h, action));
    }

    private void addBackgroundOverlay(float w, float h) {
        Geometry bg = new Geometry("MenuDimmer", new Quad(w, h));
        Material mat = new Material(assetManager, "Common/MatDefs/Misc/Unshaded.j3md");
        mat.setColor("Color", new ColorRGBA(0.04f, 0.05f, 0.09f, 0.85f));
        mat.getAdditionalRenderState().setBlendMode(RenderState.BlendMode.Alpha);
        bg.setMaterial(mat);
        menuGuiNode.attachChild(bg);
    }
}
