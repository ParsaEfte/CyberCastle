package org.example.ui;

import com.jme3.asset.AssetManager;
import com.jme3.font.BitmapText;
import com.jme3.math.ColorRGBA;
import com.jme3.renderer.Camera;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import org.example.entities.Tank3D;
import org.example.arsenal.WeaponRuntime;
import org.example.game.LootManager;
import org.example.items.InventoryService;
import org.example.items.ItemDefinition;

import java.util.Locale;

public final class InventoryHud {
    private final Node root = new Node("Combat inventory HUD");
    private final Node hotbar = new Node("Quick-access hotbar");
    private final Node readout = new Node("Loot and supplies");
    private final BitmapText[] slots = new BitmapText[5];
    private final Geometry[] cooldown = new Geometry[5];
    private final BitmapText ammo;
    private final BitmapText status;
    private final BitmapText prompt;
    private final BitmapText notice;
    private final BitmapText debug;
    private final Node systems = new Node("Combat systems");
    private final BitmapText ability;
    private final BitmapText alternate;
    private final Geometry promptPlate;
    private final Geometry noticePlate;
    private float timer;
    private int width;
    private int height;

    public InventoryHud(AssetManager assets, Node gui) {
        BattleUi ui = new BattleUi(assets);
        for (int i = 0; i < slots.length; i++) {
            int x = -174 + i * 70;
            hotbar.attachChild(ui.quad("Quick slot", 65, 36, x, 0, 0, BattleUi.INK));
            slots[i] = label(ui, hotbar, 13, x + 5, 28);
            cooldown[i] = ui.quad("Item cooldown", 55, 2, x + 5, 5, 1, BattleUi.CYAN);
            hotbar.attachChild(cooldown[i]);
        }
        readout.attachChild(ui.quad("Supply panel", 222, 42, 0, 0, 0, BattleUi.INK));
        ammo = label(ui, readout, 14, 8, 36);
        status = label(ui, readout, 12, 8, 17);
        promptPlate = ui.quad("Interaction backdrop", 1, 21, 0, 0, 4, BattleUi.INK);
        noticePlate = ui.quad("Notification backdrop", 1, 21, 0, 0, 4, BattleUi.INK);
        root.attachChild(promptPlate);
        root.attachChild(noticePlate);
        prompt = label(ui, root, 16, 0, 0);
        notice = label(ui, root, 15, 0, 0);
        debug = label(ui, root, 13, 0, 0);
        systems.attachChild(ui.quad("Systems backdrop", 231, 43, 0, 0, 0, BattleUi.INK));
        alternate = label(ui, systems, 12, 8, 36);
        ability = label(ui, systems, 12, 8, 17);
        root.attachChild(systems);
        root.attachChild(hotbar);
        root.attachChild(readout);
        gui.attachChild(root);
        visible(false);
    }

    public void visible(boolean visible) {
        BattleUi.visible(root, visible);
        timer = 0;
    }

    public void update(float seconds, Camera camera, InventoryService items, Tank3D tank, LootManager loot,
                       WeaponRuntime guns, String pickupKey, String abilityKey, boolean developer) {
        if (width != camera.getWidth() || height != camera.getHeight()) {
            width = camera.getWidth();
            height = camera.getHeight();
            float scale = Math.clamp(width / 980f, 0.55f, 1f);
            hotbar.setLocalScale(scale);
            hotbar.setLocalTranslation(width / 2f, 31, 5);
            readout.setLocalScale(scale);
            readout.setLocalTranslation(22, 94, 5);
            systems.setLocalScale(scale);
            systems.setLocalTranslation(width - 22 - 231 * scale, 32, 5);
        }
        timer -= seconds;
        if (timer > 0) return;
        timer = 0.10f;
        var loadout = items.loadout();
        ItemDefinition selected = items.registry().get(loadout.ammunition());
        var weapon = guns.current();
        int rounds = selected == null || !weapon.ammo().contains(selected.id()) ? 0 : loadout.inventory().count(selected.id());
        if (weapon.energy() > 0) ammo.setText(String.format(Locale.ROOT, "ENERGY %.0f/%.0f  /  HEAT %.0f%%", guns.energy(), guns.capacity(), guns.heat() * 100f));
        else ammo.setText((rounds == 0 ? "RESERVE PLASMA" : selected.icon() + " AMMO  " + rounds)
                + (weapon.heat() > 0 ? String.format(Locale.ROOT, "  /  HEAT %.0f%%", guns.heat() * 100f) : ""));
        alternate.setText("Q  " + guns.alternate().name().toUpperCase(Locale.ROOT));
        var power = tank.definition().ability();
        float duration = items.abilityRemaining(power);
        float cooldownTime = items.effects().cooldown(power.effect().type());
        ability.setText(abilityKey + "  " + power.name().toUpperCase(Locale.ROOT) + "  "
                + (duration > 0 ? String.format(Locale.ROOT, "ACTIVE %.0fs", Math.ceil(duration))
                : cooldownTime > 0 ? String.format(Locale.ROOT, "%.0fs", Math.ceil(cooldownTime)) : "READY"));
        ability.setColor(duration > 0 ? BattleUi.AMBER : BattleUi.CYAN);
        StringBuilder active = new StringBuilder();
        if (tank.empActive()) active.append("EMP  ");
        if (tank.vitals().shield() > 0) active.append(String.format(Locale.ROOT, "SHIELD %.1f", tank.vitals().shield()));
        for (var effect : ItemDefinition.EffectType.values()) {
            float remaining = items.effects().remaining(effect);
            if (remaining > 0 && effect != ItemDefinition.EffectType.SHIELD) {
                if (!active.isEmpty()) active.append("  /  ");
                active.append(effect == ItemDefinition.EffectType.REPAIR_OVER_TIME ? "REPAIR" : effect.name());
                active.append(" ").append((int) Math.ceil(remaining)).append("s");
            }
        }
        readout.getChild("Supply panel").setLocalScale(Math.max(1, active.length() / 30f), 1, 1);
        status.setText(active.isEmpty() ? "SUPPORT SYSTEMS READY" : active.toString());

        for (int i = 0; i < slots.length; i++) {
            ItemDefinition item = items.registry().get(loadout.hotbar(i));
            int count = item == null ? 0 : loadout.inventory().count(item.id());
            boolean loaded = rounds > 0 && item == selected;
            slots[i].setText((i + 1) + "  " + (item == null ? "-" : item.icon() + " " + count));
            slots[i].setColor(count == 0 ? ColorRGBA.Gray : loaded ? BattleUi.AMBER
                    : LootManager.color(items.registry(), item.rarity()));
            float progress = item == null || item.effect() == null ? 1f : items.effects().progress(item.effect().type());
            cooldown[i].setLocalScale(progress, 1, 1);
            BattleUi.visible(cooldown[i], count > 0 && (loaded || progress < 1));
        }

        LootManager.Prompt candidate = loot.prompt();
        String interaction = candidate == null ? "" : pickupKey + " PICK UP  " + candidate.item().name()
                + " ×" + candidate.quantity() + "  /  " + candidate.item().rarity();
        centered(prompt, interaction, height * 0.39f, candidate == null ? BattleUi.WHITE
                : LootManager.color(items.registry(), candidate.item().rarity()));
        ItemDefinition notification = items.noticeItem();
        centered(notice, items.notice(), height * 0.31f,
                notification == null ? BattleUi.AMBER : LootManager.color(items.registry(), notification.rarity()));
        backdrop(promptPlate, prompt, !interaction.isEmpty());
        backdrop(noticePlate, notice, !items.notice().isEmpty());
        centered(debug, developer ? "DEV  LOOT " + loot.count() + "   " + tank.stats() : "", height * 0.17f, BattleUi.CYAN);
    }

    private static void backdrop(Geometry geometry, BitmapText text, boolean visible) {
        BattleUi.visible(geometry, visible);
        if (!visible) return;
        var position = text.getLocalTranslation();
        geometry.setLocalTranslation(position.x - 7, position.y - 17, 4);
        geometry.setLocalScale(text.getLineWidth() + 14, 1, 1);
    }

    private static BitmapText label(BattleUi ui, Node node, float size, float x, float y) {
        BitmapText text = ui.label(size, BattleUi.WHITE);
        text.setLocalTranslation(x, y, 3);
        node.attachChild(text);
        return text;
    }

    private void centered(BitmapText text, String value, float y, ColorRGBA color) {
        text.setText(value);
        text.setColor(color);
        text.setLocalTranslation((width - text.getLineWidth()) / 2f, y, 6);
    }
}
