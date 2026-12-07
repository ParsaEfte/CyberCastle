package org.example.items;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;

import static org.example.items.ItemDefinition.*;
import static org.junit.jupiter.api.Assertions.*;

class ItemEconomyTest {
    private final ItemRegistry registry = ItemRegistry.load();
    @TempDir Path directory;

    @Test
    void validatesCatalogSchemaAndRejectsBadReferences() throws IOException {
        assertTrue(registry.items().size() >= 20);
        for (var rarity : Rarity.values()) assertNotNull(registry.color(rarity));
        assertEquals(24, registry.catalog().capacity());
        String json;
        try (var stream = getClass().getResourceAsStream("/Items/catalog.json")) {
            assertNotNull(stream);
            json = new String(stream.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
        }
        reject(json.replace("\"capacity\": 24", "\"capacity\": 0"));
        reject(json.replace("\"maxStack\": 36", "\"maxStack\": \"36\""));
        reject(json.replaceFirst("\"id\": \"he\"", "\"id\": \"standard\""));
        reject(json.replace("\"id\": \"scrap\",\n        \"weight\"", "\"id\": \"missing\",\n        \"weight\""));
        reject(json.replace("\"armorPiercing\": 0.85", "\"armorPiercing\": 3.85"));
    }

    private static void reject(String json) {
        assertThrows(IllegalArgumentException.class, () -> ItemRegistry.read(new StringReader(json)));
    }

    @Test
    void insertionMergesAndReturnsOnlyTheAmountThatFits() {
        Inventory inventory = new Inventory(2);
        ItemDefinition ammo = registry.get("standard");
        assertEquals(34, inventory.insert(ammo, 34));
        assertEquals(38, inventory.insert(ammo, 60));
        assertEquals(72, inventory.count("standard"));
        assertEquals(0, inventory.insert(ammo, 1));
        assertFalse(inventory.remove("standard", 73));
        assertFalse(inventory.remove(0, -1));
        assertTrue(inventory.remove("standard", 37));
        assertEquals(35, inventory.count("standard"));
        assertEquals(1, inventory.occupied());
    }

    @Test
    void transferAndSplitMaintainQuantitiesAndRejectOverflowAtomically() {
        Inventory inventory = new Inventory(3);
        inventory.insert(registry.get("standard"), 30);
        assertTrue(inventory.split(0, registry));
        assertEquals(15, inventory.get(1).quantity());
        assertTrue(inventory.transfer(0, 1, 15, registry));
        inventory.insert(registry.get("standard"), 12);
        assertFalse(inventory.transfer(0, 1, 12, registry));
        assertEquals(42, inventory.count("standard"));
        assertTrue(inventory.transfer(1, 0, 6, registry));
        inventory.sort(registry);
        assertEquals(42, inventory.count("standard"));
    }

    @Test
    void replacementPreviewsAndRepeatedEquipsDoNotDuplicateModifiers() {
        InventoryService service = memory();
        int plate = indexOf(service, "armor-plate");
        assertFalse(service.equip(plate, Slot.ENGINE));
        assertEquals(0.15f, service.preview(registry.get("armor-plate")).armor(), 0.001f);
        assertTrue(service.equip(plate, Slot.ARMOR));
        assertFalse(service.equip(plate, Slot.ARMOR));
        assertEquals(0.15f, service.stats().armor(), 0.001f);
        service.pickup(registry.get("armor-reinforced"), 1);
        assertTrue(service.equip(indexOf(service, "armor-reinforced"), Slot.ARMOR));
        assertEquals(0.30f, service.stats().armor(), 0.001f);
        assertEquals(1, service.loadout().inventory().count("armor-plate"));
        assertTrue(service.unequip(Slot.ARMOR));
        assertEquals(TankStats.BASE, service.stats());
    }

    @Test
    void unequipWithFullInventoryLeavesEquipmentAndItemsInPlace() {
        InventoryService service = memory();
        assertTrue(service.equip(indexOf(service, "armor-plate"), Slot.ARMOR));
        service.pickup(registry.get("loader"), 45);
        assertEquals(24, service.loadout().inventory().occupied());
        assertFalse(service.unequip(Slot.ARMOR));
        assertEquals("armor-plate", service.loadout().equipment(Slot.ARMOR));
    }

    @Test
    void repairClampsHullAndDoesNotConsumeAtFullHealthOrDuringCooldown() {
        InventoryService service = memory();
        TankVitals vitals = new TankVitals();
        int kits = service.loadout().inventory().count("repair-small");
        assertFalse(service.useHotbar(0, vitals));
        vitals.damage(0.25f, 0, 0);
        assertTrue(service.useHotbar(0, vitals));
        assertEquals(TankVitals.MAX_HULL, vitals.hull());
        assertEquals(kits - 1, service.loadout().inventory().count("repair-small"));
        vitals.damage(1, 0, 0);
        assertFalse(service.useHotbar(0, vitals));
        service.update(4, vitals);
        assertTrue(service.useHotbar(0, vitals));
    }

    @Test
    void shieldAbsorbsThenExpiresAndArmorPiercingReducesMitigation() {
        InventoryService service = memory();
        TankVitals vitals = new TankVitals();
        assertTrue(service.useHotbar(1, vitals));
        assertEquals(2, vitals.shield());
        vitals.damage(0.75f, 0, 0);
        assertEquals(3, vitals.hull());
        assertEquals(1.25f, vitals.shield());
        service.update(8, vitals);
        assertEquals(0, vitals.shield());
        assertFalse(service.useHotbar(1, vitals));
        assertEquals(0.7f, vitals.damage(1, 0.3f, 0), 0.001f);
        assertEquals(0.97f, vitals.damage(1, 0.3f, 0.9f), 0.001f);
    }

    @Test
    void temporaryStatsExpireAndCannotBeStackedOrCarriedAcrossBattles() {
        InventoryService service = memory();
        TankVitals vitals = new TankVitals();
        assertTrue(service.use("engine-booster", vitals));
        assertEquals(1.32f, service.stats().speed(), 0.001f);
        assertFalse(service.use("engine-booster", vitals));
        service.update(6, vitals);
        assertEquals(1f, service.stats().speed());
        assertFalse(service.use("engine-booster", vitals));
        service.update(6, vitals);
        assertTrue(service.use("engine-booster", vitals));
        service.end(vitals);
        service.begin();
        assertEquals(TankStats.BASE, service.stats());
        assertEquals(0, service.effects().cooldown(EffectType.BOOST));
    }

    @Test
    void hotbarReferencesInventoryAndReservePreventsDepletionSoftlock() {
        InventoryService service = memory();
        TankVitals vitals = new TankVitals();
        assertFalse(service.assign(0, "armor-plate"));
        assertFalse(service.assign(0, "repair-large"));
        assertTrue(service.assign(0, "ap"));
        assertTrue(service.useHotbar(0, vitals));
        for (int i = 0; i < 4; i++) assertEquals(registry.get("ap").round(), service.fireRound());
        assertFalse(service.useHotbar(0, vitals));
        assertEquals("ap", service.loadout().hotbar(0));
        assertEquals(InventoryService.RESERVE, service.fireRound());
    }

    @Test
    void seededLootIsRepeatableAndRespectsEachStackLimit() {
        Random one = new Random(7);
        Random two = new Random(7);
        for (int i = 0; i < 100; i++) {
            var a = registry.roll("wreck", one);
            assertEquals(a, registry.roll("wreck", two));
            assertTrue(a.quantity() <= registry.get(a.id()).maxStack());
        }
    }

    @Test
    void victoryCommitsItemsSlotsAndAssignmentsForTheNextRun() {
        Path path = directory.resolve("profile.json");
        InventoryService service = service(path);
        assertEquals(3, service.pickup(registry.get("scrap"), 3));
        assertTrue(service.equip(indexOf(service, "loader"), Slot.LOADER));
        assertTrue(service.assign(0, "ap"));
        assertTrue(service.secure());
        service.pickup(registry.get("scrap"), 2);
        InventoryService restored = service(path);
        assertEquals(5, restored.loadout().inventory().count("scrap"));
        assertEquals("loader", restored.loadout().equipment(Slot.LOADER));
        assertEquals("ap", restored.loadout().hotbar(0));
        assertEquals(0.78f, restored.stats().reload(), 0.001f);
    }

    @Test
    void abandonmentKeepsSpentSuppliesDeductedAndCannotLaunderDrops() {
        Path path = directory.resolve("profile.json");
        InventoryService service = service(path);
        service.fireRound();
        service.pickup(registry.get("scrap"), 5);
        var dropped = service.drop(indexOf(service, "armor-plate"), 1);
        assertNotNull(dropped);
        service.pickup(registry.get(dropped.id()), dropped.quantity());
        service.end(new TankVitals());
        service.begin();
        assertEquals(17, service.loadout().inventory().count("standard"));
        assertEquals(0, service.loadout().inventory().count("scrap"));
        assertEquals(0, service.loadout().inventory().count("armor-plate"));
        assertEquals(0, service(path).loadout().inventory().count("armor-plate"));
    }

    @Test
    void defeatRollsBackSalvageAndProtectsDurableEquipmentWhenDroppingIt() {
        Path path = directory.resolve("profile.json");
        InventoryService service = service(path);
        assertTrue(service.equip(indexOf(service, "loader"), Slot.LOADER));
        assertTrue(service.secure());
        service.begin();
        assertTrue(service.unequip(Slot.LOADER));
        assertNotNull(service.drop(indexOf(service, "loader"), 1));
        service.pickup(registry.get("electronics"), 6);
        service.defeat(new TankVitals());
        assertNull(service.loadout().equipment(Slot.LOADER));
        assertEquals(0, service.loadout().inventory().count("electronics"));
        assertEquals(0, service(path).loadout().inventory().count("loader"));
    }

    @Test
    void malformedAndUnknownSaveEntriesRecoverWithoutCreatingUnknownItems() throws IOException {
        Path path = directory.resolve("profile.json");
        Files.writeString(path, "{ truncated");
        var recovered = new InventoryStore(path).load(registry);
        assertTrue(recovered.warning().contains("unreadable"));
        assertEquals(18, recovered.loadout().inventory().count("standard"));
        try (var files = Files.list(directory)) {
            assertTrue(files.anyMatch(file -> file.getFileName().toString().startsWith("inventory-corrupt-")));
        }
        Files.writeString(path, """
                {"version":1,"capacity":24,"slots":[{"id":"unknown","quantity":2},{"id":"scrap","quantity":3}],
                 "equipment":{"RADAR":"loader"},"hotbar":["ghost"],"ammo":"ghost"}
                """);
        var loaded = new InventoryStore(path).load(registry);
        assertEquals(3, loaded.loadout().inventory().count("scrap"));
        assertEquals(0, loaded.loadout().inventory().count("unknown"));
        assertNull(loaded.loadout().hotbar(0));
        assertNull(loaded.loadout().equipment(Slot.RADAR));
        assertFalse(loaded.warning().isBlank());
    }

    @Test
    void saveFailureLeavesAmmunitionAndVictoryUncommitted() throws IOException {
        Path blocked = directory.resolve("file");
        Files.writeString(blocked, "exists");
        InventoryService service = service(blocked.resolve("profile.json"));
        assertEquals(InventoryService.RESERVE, service.fireRound());
        assertEquals(18, service.loadout().inventory().count("standard"));
        assertFalse(service.secure());
    }

    private InventoryService memory() { return service(null); }
    private InventoryService service(Path path) { return new InventoryService(registry, new InventoryStore(path)); }

    static int indexOf(InventoryService service, String id) {
        var inventory = service.loadout().inventory();
        for (int i = 0; i < inventory.capacity(); i++) {
            if (inventory.get(i) != null && id.equals(inventory.get(i).id())) return i;
        }
        return -1;
    }
}
