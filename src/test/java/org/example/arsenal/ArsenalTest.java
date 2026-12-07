package org.example.arsenal;

import com.jme3.asset.DesktopAssetManager;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector3f;
import com.jme3.renderer.Camera;
import com.jme3.renderer.ViewPort;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.shape.Box;
import org.example.entities.Bullet3D;
import org.example.entities.Tank3D;
import org.example.gunner.TurretAim;
import org.example.items.InventoryService;
import org.example.items.InventoryStore;
import org.example.items.ItemDefinition;
import org.example.items.ItemRegistry;
import org.example.items.TankVitals;
import org.example.ui.TankGarage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.example.arsenal.GarageProfile.*;
import static org.example.arsenal.WeaponRuntime.Readiness;
import static org.junit.jupiter.api.Assertions.*;

class ArsenalTest {
    private final ItemRegistry items = ItemRegistry.load();
    private final WeaponRegistry weapons = WeaponRegistry.load(items);
    private final TankRegistry tanks = TankRegistry.load(weapons);
    @TempDir Path temp;

    @Test
    void validationRejectsUnknownAmmoDuplicateIdsAndInvalidElevation() throws Exception {
        String gun = source("weapons");
        String chassis = source("tanks");
        assertEquals(7, weapons.all().size());
        assertEquals(5, tanks.all().size());
        assertThrows(IllegalArgumentException.class, () -> WeaponRegistry.read(
                new StringReader(gun.replace("\"standard\"", "\"missing-round\"")), items));
        assertThrows(IllegalArgumentException.class, () -> WeaponRegistry.read(
                new StringReader(gun.replace("\"id\": \"heavy-cannon\"", "\"id\": \"standard-cannon\"")), items));
        assertThrows(IllegalArgumentException.class, () -> TankRegistry.read(
                new StringReader(chassis.replace("\"minPitch\": -20", "\"minPitch\": 20")), weapons));
    }

    @Test
    void classesAndEquipmentCombineWithoutChangingLegacyAssaultValues() {
        var service = service(null);
        var garage = new GarageLoadouts(tanks, weapons, service);
        assertEquals(8, service.stats(garage.tank().base()).forChassis(garage.tank().base()).speed());
        assertTrue(garage.selectTank(tanks.get("titan")));
        assertTrue(garage.equip(ItemDefinition.Slot.ARMOR, "armor-plate"));
        var result = service.stats(garage.tank().base()).forChassis(garage.tank().base());
        assertEquals(4.5f, result.hull());
        assertEquals(0.35f, result.armor(), 0.001f);
        assertTrue(result.speed() < 8);
        assertEquals(0.35f, service.stats(garage.tank().base()).armor(), 0.001f);
    }

    @Test
    void tankChangeReturnsIncompatibleOwnedGearAndRejectsUnsupportedWeapons() {
        var service = service(null);
        var garage = new GarageLoadouts(tanks, weapons, service);
        service.begin();
        service.pickup(items.get("cannon"), 1);
        assertTrue(service.secure());
        service.end(new TankVitals());
        assertTrue(garage.equip(ItemDefinition.Slot.CANNON, "cannon"));
        assertTrue(garage.selectTank(tanks.get("scout")));
        assertNull(service.loadout().equipment(ItemDefinition.Slot.CANNON));
        assertEquals(1, service.loadout().inventory().count("cannon"));
        assertFalse(garage.equip(ItemDefinition.Slot.CANNON, "cannon"));
        assertFalse(garage.compatible(tanks.get("scout"), garage.profile()).contains(weapons.get("rocket-launcher")));
    }

    @Test
    void weaponSwitchPreservesPerSlotTimersAndHeat() {
        WeaponRuntime runtime = new WeaponRuntime(weapons.get("autocannon"), weapons.get("heavy-cannon"), tanks.get("assault").base());
        assertTrue(runtime.fire(0.80f));
        runtime.switchWeapon();
        assertEquals(Readiness.SWITCHING, runtime.readiness());
        runtime.update(0.14f, 0);
        assertTrue(runtime.fire(1.5f));
        runtime.switchWeapon();
        runtime.update(0.20f, 0);
        assertEquals(Readiness.RELOADING, runtime.readiness());
        assertTrue(runtime.heat() > 0);
        runtime.update(0.5f, 0);
        assertEquals(Readiness.READY, runtime.readiness());
        runtime.switchWeapon();
        runtime.update(0.2f, 0);
        assertEquals(Readiness.RELOADING, runtime.readiness());
    }

    @Test
    void energySpendsAndRegeneratesWhileOverheatRecoversBelowThreshold() {
        WeaponRuntime runtime = new WeaponRuntime(weapons.get("laser-cannon"), weapons.get("plasma-cannon"),
                tanks.get("assault").base());
        assertTrue(runtime.fire(0.1f));
        assertEquals(71, runtime.energy(), 0.01f);
        runtime.update(0.1f, 0);
        assertTrue(runtime.fire(0.1f));
        runtime.update(0.1f, 0);
        assertTrue(runtime.fire(0.1f));
        assertEquals(Readiness.OVERHEATED, runtime.readiness());
        runtime.update(1f, 0);
        assertEquals(Readiness.OVERHEATED, runtime.readiness());
        runtime.update(2f, 0.5f);
        assertEquals(Readiness.READY, runtime.readiness());
        assertTrue(runtime.heat() <= 0.43f);
        assertTrue(runtime.energy() <= runtime.capacity());
        WeaponRuntime battery = new WeaponRuntime(weapons.get("emp-launcher"), weapons.get("standard-cannon"), tanks.get("assault").base());
        assertTrue(battery.fire(0.1f));
        battery.update(0.1f, 0);
        assertTrue(battery.fire(0.1f));
        battery.update(0.1f, 0);
        assertEquals(Readiness.LOW_ENERGY, battery.readiness());
    }

    @Test
    void incompatibleAmmoUsesReserveAndEnergyGunsDoNotSpendShells() {
        var service = service(null);
        assertTrue(service.use("ap", new TankVitals()));
        assertEquals(InventoryService.RESERVE, service.fireRound(weapons.get("autocannon")));
        assertEquals(4, service.loadout().inventory().count("ap"));
        assertEquals(1f, service.fireRound(weapons.get("plasma-cannon")).damage());
        assertEquals(4, service.loadout().inventory().count("ap"));
        assertEquals(items.get("ap").round(), service.fireRound(weapons.get("heavy-cannon")));
        assertEquals(3, service.loadout().inventory().count("ap"));
    }

    @Test
    void hullFacingControlsArmorAndRearCriticalWithoutTurretInput() {
        var p = new DamageProfile(2, 0.4f, 3, true, 1.3f, 0, 0, 0.6f);
        var front = p.direct(1, 20, 0.2f, 0.1f);
        var side = p.direct(0, 20, 0.2f, 0.1f);
        var rear = p.direct(-1, 20, 0.2f, 0.1f);
        assertTrue(front.armor() > side.armor() && side.armor() > rear.armor());
        assertTrue(rear.damage() > side.damage());
        assertTrue(p.direct(0, 1, 0.2f, 0).damage() < p.direct(0, 20, 0.2f, 0).damage());
        TankVitals vitals = new TankVitals(4.5f);
        vitals.temporaryShield(2);
        vitals.damage(front.damage(), front.armor(), front.penetration());
        assertEquals(4.5f, vitals.hull());
        assertThrows(IllegalArgumentException.class, () -> new TankVitals(Float.NaN));
    }

    @Test
    void everyAbilitySharesTimedEffectRulesAndExpires() {
        for (TankDefinition tank : tanks.all()) {
            var service = service(null);
            service.begin();
            var vitals = new TankVitals(tank.base().hull());
            assertTrue(service.activate(tank.ability(), vitals), tank.id());
            assertTrue(service.effects().remaining(tank.ability().effect().type()) > 0);
            assertFalse(service.activate(tank.ability(), vitals));
            service.update(tank.ability().effect().duration(), vitals);
            assertEquals(0, service.effects().remaining(tank.ability().effect().type()));
            assertFalse(service.activate(tank.ability(), vitals));
            service.update(tank.ability().effect().cooldown(), vitals);
            assertTrue(service.activate(tank.ability(), vitals));
            service.end(vitals);
            assertEquals(0, vitals.shield());
            assertEquals(0, service.effects().remaining(tank.ability().effect().type()));
        }
    }

    @Test
    void phaseFourSaveMigratesAndGaragePresetsNeverDuplicateOwnedItems() throws Exception {
        Path path = temp.resolve("profile.json");
        Files.writeString(path, """
                {"version":1,"capacity":24,"slots":[{"id":"turbo","quantity":1},{"id":"he","quantity":3}],
                 "equipment":{"ARMOR":"armor-plate"},"hotbar":["he"],"ammo":"he"}
                """);
        var service = service(path);
        var garage = new GarageLoadouts(tanks, weapons, service);
        assertEquals("assault", garage.active().tank());
        assertEquals("armor-plate", service.loadout().equipment(ItemDefinition.Slot.ARMOR));
        assertTrue(garage.equip(ItemDefinition.Slot.ENGINE, "turbo"));
        assertTrue(garage.configure(new Setup("assault", "standard-cannon", "laser-cannon", Paint.ARCTIC, 2, 1)));
        assertTrue(garage.savePreset(1));
        assertTrue(garage.equip(ItemDefinition.Slot.ENGINE, null));
        assertEquals(1, service.loadout().inventory().count("turbo"));
        assertTrue(garage.loadPreset(1));
        assertTrue(garage.loadPreset(1));
        assertEquals(0, service.loadout().inventory().count("turbo"));
        assertEquals("turbo", service.loadout().equipment(ItemDefinition.Slot.ENGINE));
        var reloaded = service(path);
        assertEquals(Paint.ARCTIC, reloaded.loadout().garage().active().paint());
        assertEquals(2, reloaded.loadout().garage().active().turret());
        assertEquals("laser-cannon", reloaded.loadout().garage().active().secondary());
        assertEquals("he", reloaded.loadout().hotbar(0));
        assertEquals(3, reloaded.loadout().inventory().count("he"));
        assertTrue(Files.readString(path).contains("\"version\":2"));
        service.begin();
        assertTrue(service.unequip(ItemDefinition.Slot.ENGINE));
        for (int i = 0; i < service.loadout().inventory().capacity(); i++) {
            var stack = service.loadout().inventory().get(i);
            if (stack != null && stack.id().equals("turbo")) assertNotNull(service.drop(i, 1));
        }
        service.end(new TankVitals());
        assertFalse(garage.loadPreset(1), "Preset cannot recreate gear that was dropped");
        assertNull(service.loadout().equipment(ItemDefinition.Slot.ENGINE));
    }

    @Test
    void corruptGarageEntryKeepsInventoryRecords() throws Exception {
        Path path = temp.resolve("damaged-garage.json");
        Files.writeString(path, """
                {"version":2,"capacity":24,"slots":[{"id":"scrap","quantity":7}],"equipment":{},"hotbar":[],"garage":{}}
                """);
        var loaded = new InventoryStore(path).load(items);
        assertEquals(7, loaded.loadout().inventory().count("scrap"));
        assertEquals("assault", loaded.loadout().garage().active().tank());
        assertTrue(loaded.warning().contains("Inventory retained"));
    }

    @Test
    void sharedBeamResolvesCoverBeforeEnemiesAndEmpExpires() {
        var assets = new DesktopAssetManager(true);
        var world = new Node("test world");
        var walls = new Node("walls");
        Geometry wall = new Geometry("cover", new Box(0.2f, 1, 1));
        wall.setLocalTranslation(2, 0.7f, 0);
        walls.attachChild(wall);
        world.attachChild(walls);
        Tank3D victim = new Tank3D("Victim", new Vector3f(4, 0, 0), ColorRGBA.Red, assets, world);
        world.updateGeometricState();
        WeaponDefinition laser = weapons.get("laser-cannon");
        var blocked = projectile(assets, world, laser);
        assertNull(blocked.update(0.016f, walls, List.of(victim), new ArrayList<>(), null, assets, null));
        assertEquals(1.8f, blocked.getLastHitPoint().x, 0.001f);
        assertEquals(3, victim.getHealth());
        wall.removeFromParent();
        world.updateGeometricState();
        var clear = projectile(assets, world, laser);
        assertTrue(clear.update(0.016f, walls, List.of(victim), new ArrayList<>(), null, assets, null).damaged());
        assertTrue(victim.getHealth() < 3);

        Tank3D empTarget = new Tank3D("EMP", new Vector3f(4, 0, 0), ColorRGBA.Red, assets, world);
        var emp = projectile(assets, world, weapons.get("emp-launcher"));
        assertTrue(emp.update(0.2f, walls, List.of(empTarget), new ArrayList<>(), null, assets, null).damaged());
        assertTrue(empTarget.empActive());
        assertTrue(empTarget.controlMultiplier() < 1);
        empTarget.update(5, null, null);
        assertFalse(empTarget.empActive());
    }

    @Test
    void everyChassisHasALiveMuzzleAndGarageReleasesBothRoots() {
        var assets = new DesktopAssetManager(true);
        var world = new Node("world");
        for (TankDefinition tank : tanks.all()) {
            Tank3D entity = new Tank3D("Test", Vector3f.ZERO, ColorRGBA.White, assets, world, tank, 2, 2);
            entity.setInitialYaw(1.3f);
            entity.setGunAim(0.1f, 0.25f);
            Vector3f bore = entity.getMuzzlePosition().subtract(entity.getCannonPivot()).normalizeLocal();
            assertTrue(bore.dot(TurretAim.direction(0.1f, 0.25f)) > 0.999f, tank.id());
            entity.getTankNode().removeFromParent();
        }
        var gui = new Node("gui");
        var camera = new Camera(1280, 720);
        var view = new ViewPort("garage", camera);
        var service = service(null);
        TankGarage garage = new TankGarage(assets, world, gui, camera, view, new GarageLoadouts(tanks, weapons, service), service, () -> {});
        for (int i = 0; i < 2; i++) {
            garage.enter();
            garage.update(1f);
            assertNotNull(world.getChild("Garage hangar"));
            assertNotNull(gui.getChild("Tank Garage UI"));
            garage.leave();
            assertEquals(0, world.getQuantity());
            assertEquals(0, gui.getQuantity());
            assertTrue(view.getProcessors().isEmpty());
        }
    }

    private InventoryService service(Path path) { return new InventoryService(items, new InventoryStore(path)); }

    private static Bullet3D projectile(DesktopAssetManager assets, Node world, WeaponDefinition weapon) {
        return new Bullet3D(new Vector3f(0, 0.4f, 0), Vector3f.UNIT_X, ColorRGBA.White, null, assets, world,
                weapon, DamageProfile.shot(weapon, new ItemDefinition.Round(1, 0, 0), 1, 0, 0));
    }

    private static String source(String name) throws Exception {
        try (var input = ArsenalTest.class.getResourceAsStream("/Arsenal/" + name + ".json")) {
            return new String(input.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
    }
}
