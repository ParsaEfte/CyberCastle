package org.example.ui;

import com.jme3.asset.AssetManager;
import com.jme3.font.BitmapText;
import com.jme3.math.ColorRGBA;
import com.jme3.renderer.Camera;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import org.example.entities.Tank3D;
import org.example.game.LootManager;
import org.example.items.Inventory;
import org.example.items.InventoryService;
import org.example.items.ItemDefinition;
import org.example.items.TankStats;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BiPredicate;

import static org.example.items.ItemDefinition.*;

public final class InventoryView {
    private static final float WIDTH = 1120;
    private static final float HEIGHT = 650;
    private static final int PAGE_SIZE = 24;
    private static final ColorRGBA CELL = new ColorRGBA(0.10f, 0.17f, 0.22f, 1);
    private static final ColorRGBA SELECTED = new ColorRGBA(0.16f, 0.29f, 0.32f, 1);

    private record Region(float x, float y, float width, float height, Runnable action, int hover) {
        boolean contains(float px, float py) { return px >= x && px <= x + width && py >= y && py <= y + height; }
    }

    private final BattleUi ui;
    private final Node gui;
    private final Node overlay = new Node("Inventory overlay");
    private final InventoryService items;
    private final BiPredicate<Integer, Integer> drop;
    private final List<Region> regions = new ArrayList<>();
    private Tank3D tank;
    private int selected = -1;
    private int hover = -1;
    private Slot gear;
    private int page;
    private int filter = -1;
    private boolean transferring;
    private int width;
    private int height;
    private long revision = -1;
    private String previousMessage;
    private String feedback = "";
    private float scale;
    private float offsetX;
    private float offsetY;
    private boolean dirty;

    public InventoryView(AssetManager assets, Node gui, InventoryService items, BiPredicate<Integer, Integer> drop) {
        ui = new BattleUi(assets);
        this.gui = gui;
        this.items = items;
        this.drop = drop;
    }

    public void show(Tank3D tank, Camera camera) {
        this.tank = tank;
        selected = hover = -1;
        gear = null;
        page = 0;
        transferring = false;
        feedback = "";
        dirty = true;
        gui.attachChild(overlay);
        update(camera);
    }

    public void hide() {
        overlay.removeFromParent();
        overlay.detachAllChildren();
        regions.clear();
        tank = null;
    }

    public void update(Camera camera) {
        if (tank == null) return;
        String notice = items.notice();
        if (!dirty && revision == items.revision() && width == camera.getWidth() && height == camera.getHeight()
                && notice.equals(previousMessage)) return;
        width = camera.getWidth();
        height = camera.getHeight();
        scale = Math.min(width / WIDTH, height / HEIGHT);
        offsetX = (width - WIDTH * scale) / 2f;
        offsetY = (height - HEIGHT * scale) / 2f;
        overlay.setLocalTranslation(offsetX, offsetY, 20);
        overlay.setLocalScale(scale);
        revision = items.revision();
        previousMessage = notice;
        dirty = false;
        rebuild();
    }

    public void pointer(float screenX, float screenY) {
        Region region = region(screenX, screenY);
        int next = region == null ? -1 : region.hover();
        if (next != hover) {
            hover = next;
            dirty = true;
        }
    }

    public boolean click(float x, float y, boolean rightClick) {
        if (tank == null) return false;
        Region region = region(x, y);
        if (region == null) return false;
        if (rightClick) {
            if (region.hover() > -100 || region.hover() < -104) return false;
            items.assign(-100 - region.hover(), null);
            feedback = "Hotbar assignment cleared";
        } else {
            if (region.action() == null) return false;
            region.action().run();
        }
        dirty = true;
        return true;
    }

    private Region region(float screenX, float screenY) {
        if (tank == null) return null;
        float x = (screenX - offsetX) / scale;
        float y = (screenY - offsetY) / scale;
        for (Region region : regions) if (region.contains(x, y)) return region;
        return null;
    }

    private void rebuild() {
        overlay.detachAllChildren();
        regions.clear();
        panel(-offsetX / scale, -offsetY / scale, width / scale, height / scale, new ColorRGBA(0.02f, 0.045f, 0.065f, 1));
        label("FIELD INVENTORY", 25, 30, 620, BattleUi.WHITE);
        label("TAB / ESC   RETURN      M   TACTICAL MAP", 14, 745, 614, BattleUi.CYAN);
        var inventory = items.loadout().inventory();
        label("CARGO   " + inventory.occupied() + " / " + inventory.capacity(), 17, 30, 571, BattleUi.CYAN);
        button("FILTER  " + (filter < 0 ? "ALL" : Category.values()[filter].name()), 207, 545, 165, () -> {
            filter = filter + 1 == Category.values().length ? -1 : filter + 1;
            selected = -1;
            transferring = false;
        });
        button("SORT", 385, 545, 80, () -> { items.sort(); selected = -1; transferring = false; });
        if (inventory.capacity() > PAGE_SIZE) button("PAGE " + (page + 1), 477, 545, 87, () -> {
            page = (page + 1) % ((inventory.capacity() + PAGE_SIZE - 1) / PAGE_SIZE);
            selected = -1;
        });
        for (int i = 0; i < PAGE_SIZE; i++) {
            int index = i + page * PAGE_SIZE;
            if (index >= inventory.capacity()) break;
            drawSlot(index, 30 + i % 6 * 91, 468 - i / 6 * 63);
        }

        label("EQUIPPED MODULES", 17, 602, 571, BattleUi.CYAN);
        for (Slot slot : Slot.values()) {
            float x = 602 + slot.ordinal() % 2 * 245;
            float y = 468 - slot.ordinal() / 2 * 63;
            panel(x, y, 233, 55, gear == slot ? SELECTED : CELL);
            label(slot.name(), 12, x + 8, y + 49, BattleUi.CYAN);
            ItemDefinition item = items.registry().get(items.loadout().equipment(slot));
            label(item == null ? "Empty" : item.name(), 14, x + 8, y + 26, item == null ? BattleUi.WHITE : tint(item));
            regions.add(new Region(x, y, 233, 55, () -> {
                gear = slot;
                selected = -1;
                transferring = false;
            }, -1));
        }

        ItemDefinition detail = hoveredOrSelected();
        panel(30, 105, 534, 158, BattleUi.INK);
        label("ITEM INTEL", 13, 42, 250, BattleUi.CYAN);
        if (detail == null) label("Select an item or equipment slot", 16, 42, 219, BattleUi.WHITE);
        else {
            label(detail.icon() + "   " + detail.name(), 19, 42, 224, tint(detail));
            label(detail.rarity() + " / " + detail.category()
                    + (detail.slot() == null ? "" : " / " + detail.slot()), 13, 42, 198, tint(detail));
            int lineY = 171;
            for (String line : wrap(detail.description(), 68)) {
                label(line, 14, 42, lineY, BattleUi.WHITE);
                lineY -= 18;
            }
            String mechanics = mechanics(detail);
            label(mechanics, 13, 42, 125, BattleUi.CYAN);
        }
        panel(602, 105, 478, 158, BattleUi.INK);
        label("TANK TELEMETRY", 13, 614, 250, BattleUi.CYAN);
        stats(items.stats(tank.definition().base()), "CURRENT", 223);
        if (detail != null && detail.slot() != null) stats(items.preview(detail, tank.definition().base()), "IF EQUIPPED", 166);

        button(transferring ? "PICK DESTINATION" : "TRANSFER", 30, 64, 128, () -> {
            if (selectedStack() != null) transferring = !transferring;
        });
        button("SPLIT", 164, 64, 67, () -> action(selected >= 0 && items.split(selected), "Stack split", "Select a stack and free slot"));
        button("DROP", 237, 64, 67, () -> {
            Inventory.Stack stack = selectedStack();
            action(stack != null && drop.test(selected, stack.quantity()), "Dropped into the battlefield", "No clear drop position");
        });
        button("USE", 310, 64, 65, () -> {
            Inventory.Stack stack = selectedStack();
            action(stack != null && items.use(stack.id(), tank.vitals()), "Item activated", "Item cannot be used now");
        });
        button(gear != null ? "UNEQUIP" : "EQUIP", 381, 64, 90, this::equip);
        label("Select cargo, then click a hotbar slot. Right-click a slot to clear.", 13, 30, 48, BattleUi.WHITE);
        String status = feedback.isBlank() ? items.notice() : feedback;
        label(status, 14, 30, 24, BattleUi.AMBER);

        for (int index = 0; index < 5; index++) {
            int bar = index;
            float x = 602 + index * 97;
            ItemDefinition item = items.registry().get(items.loadout().hotbar(index));
            panel(x, 22, 90, 58, CELL);
            label(Integer.toString(index + 1), 12, x + 6, 73, BattleUi.CYAN);
            label(item == null ? "—" : item.icon() + "  ×" + inventory.count(item.id()), 15, x + 6, 51,
                    item == null ? BattleUi.WHITE : tint(item));
            if (item != null && item.effect() != null) {
                float cooldown = items.effects().cooldown(item.effect().type());
                label(cooldown > 0 ? String.format(Locale.ROOT, "%.1fs", cooldown) : "READY", 11, x + 6, 34, BattleUi.CYAN);
            }
            regions.add(new Region(x, 22, 90, 58, () -> {
                var stack = selectedStack();
                action(stack != null && items.assign(bar, stack.id()), "Hotbar assigned", "Select a consumable or ammunition");
            }, -100 - index));
        }
    }

    private void drawSlot(int index, float x, float y) {
        Inventory.Stack stack = items.loadout().inventory().get(index);
        ItemDefinition item = stack == null ? null : items.registry().get(stack.id());
        boolean matching = item != null && (filter < 0 || item.category().ordinal() == filter);
        panel(x, y, 84, 55, selected == index || hover == index ? SELECTED : CELL);
        label(Integer.toString(index + 1), 11, x + 5, y + 51, BattleUi.CYAN);
        if (matching) {
            panel(x + 5, y + 8, 3, 25, tint(item));
            label(item.icon(), 17, x + 13, y + 32, tint(item));
            label("×" + stack.quantity(), 12, x + 51, y + 24, BattleUi.WHITE);
        }
        if (matching || stack == null || transferring) {
            regions.add(new Region(x, y, 84, 55, () -> select(index), matching ? index : -1));
        }
    }

    private void select(int index) {
        if (transferring && selected != index) {
            var stack = selectedStack();
            action(stack != null && items.transfer(selected, index, stack.quantity()), "Stack transferred", "Stacks cannot be combined here");
            transferring = false;
        }
        selected = index;
        gear = null;
    }

    private void equip() {
        if (gear != null) {
            action(items.unequip(gear), "Module unequipped", "No equipped module or inventory full");
            return;
        }
        var stack = selectedStack();
        ItemDefinition item = stack == null ? null : items.registry().get(stack.id());
        action(item != null && item.slot() != null && items.equip(selected, item.slot()), "Module equipped", "Select a compatible module");
    }

    private ItemDefinition hoveredOrSelected() {
        Inventory.Stack stack = hover >= 0 ? items.loadout().inventory().get(hover) : selectedStack();
        if (stack != null) return items.registry().get(stack.id());
        return gear == null ? null : items.registry().get(items.loadout().equipment(gear));
    }

    private Inventory.Stack selectedStack() { return selected < 0 ? null : items.loadout().inventory().get(selected); }
    private void action(boolean success, String yes, String no) { feedback = success ? yes : no; }

    private void stats(TankStats stats, String prefix, int y) {
        label(String.format(Locale.ROOT, "%s  SPD %.2fx   STEER %.2fx   ARMOR %.0f%%", prefix,
                stats.speed(), stats.steering(), stats.armor() * 100), 13, 614, y, BattleUi.WHITE);
        label(String.format(Locale.ROOT, "DMG %.2fx   LOAD %.2fx   SERVO %.2fx   RADAR %.2fx   SHIELD %.1f",
                stats.damage(), stats.reload(), stats.traverse(), stats.radar(), stats.shield()), 13, 614, y - 22, BattleUi.CYAN);
    }

    private String mechanics(ItemDefinition item) {
        if (item.effect() != null) {
            var effect = item.effect();
            return String.format(Locale.ROOT, "%s  %.2f   DURATION %.0fs   COOLDOWN %.0fs",
                    effect.type(), effect.amount(), effect.duration(), effect.cooldown());
        }
        if (item.round() != null) return String.format(Locale.ROOT, "DAMAGE %.2f   PEN %.0f%%   SPLASH %.1fm",
                item.round().damage(), item.round().armorPiercing() * 100, item.round().splash());
        return item.slot() == null ? "STORED SALVAGE" : "EQUIPMENT  /  " + item.slot();
    }

    private static List<String> wrap(String text, int limit) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split("\\s+")) {
            if (line.length() + word.length() > limit && !line.isEmpty()) {
                lines.add(line.toString());
                line.setLength(0);
            }
            if (!line.isEmpty()) line.append(' ');
            line.append(word);
        }
        if (!line.isEmpty()) lines.add(line.toString());
        return lines;
    }

    private ColorRGBA tint(ItemDefinition item) { return LootManager.color(items.registry(), item.rarity()); }
    private void panel(float x, float y, float w, float h, ColorRGBA color) {
        Geometry geometry = ui.quad("Inventory panel", w, h, x, y, 0, color);
        overlay.attachChild(geometry);
    }
    private void label(String text, float size, float x, float y, ColorRGBA color) {
        BitmapText label = ui.label(size, color);
        label.setText(text);
        label.setLocalTranslation(x, y, 2);
        overlay.attachChild(label);
    }
    private void button(String text, float x, float y, float width, Runnable action) {
        panel(x, y, width, 27, CELL);
        label(text, 13, x + 7, y + 20, BattleUi.CYAN);
        regions.add(new Region(x, y, width, 27, action, -1));
    }
}
