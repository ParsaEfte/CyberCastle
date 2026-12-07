package org.example.ai;

import com.jme3.asset.DesktopAssetManager;
import com.jme3.math.ColorRGBA;
import com.jme3.math.Vector3f;
import com.jme3.renderer.Camera;
import com.jme3.renderer.ViewPort;
import com.jme3.scene.Geometry;
import com.jme3.scene.Node;
import com.jme3.scene.shape.Box;
import org.example.ai.navigation.ArenaNavigation;
import org.example.ai.navigation.NavigationGrid;
import org.example.ai.navigation.PathScheduler;
import org.example.arsenal.GarageProfile;
import org.example.arsenal.TankRegistry;
import org.example.arsenal.WeaponRegistry;
import org.example.audio.SoundManager;
import org.example.entities.Tank3D;
import org.example.game.EncounterRun;
import org.example.game.TankCombatManager;
import org.example.gunner.TurretAim;
import org.example.items.InventoryService;
import org.example.items.InventoryStore;
import org.example.items.ItemRegistry;
import org.example.map.MapManager;
import org.example.map.MapRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class EnemySystemsTest {
    private final MapRegistry maps = new MapRegistry();
    private final ItemRegistry items = ItemRegistry.load();
    private final WeaponRegistry weapons = WeaponRegistry.load(items);
    private final TankRegistry tanks = TankRegistry.load(weapons);
    private final java.util.Set<String> ids = maps.definitions().stream().map(map -> map.id()).collect(Collectors.toSet());
    private final EnemyRegistry registry = EnemyRegistry.load(tanks, weapons, items, ids);
    @TempDir Path temp;

    @Test
    void rejectsUnknownWeaponsRepeatedElitesAndOutOfOrderBossPhases() throws Exception {
        String source;
        try (var stream = getClass().getResourceAsStream("/Encounters/enemies.json")) {
            assertNotNull(stream);
            source = new String(stream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
        reject(source.replaceFirst("\"primary\": \"autocannon\"", "\"primary\": \"invalid\""));
        reject(source.replace("\"SHIELDED\"", "\"ARMORED\""));
        reject(source.replace("\"threshold\": 0.68", "\"threshold\": 1"));
        assertEquals(8, registry.enemies().size());
        assertEquals(3, registry.bosses().size());
        assertTrue(registry.difficulty("nightmare").eliteChance() > registry.difficulty("easy").eliteChance());
        assertTrue(registry.difficulty("easy").delay() > registry.difficulty("hard").delay());
    }

    private void reject(String config) {
        assertThrows(IllegalArgumentException.class, () -> EnemyRegistry.read(new StringReader(config), tanks, weapons, items, ids));
    }

    @Test
    void perceptionRespectsRangeAndFieldOfViewAndExpiresMemory() {
        var eye = new Vector3f(0, 0, 0);
        var forward = new Vector3f(0, 0, -1);
        assertTrue(Perception.canSee(eye, forward, new Vector3f(2, 0, -4), 8, 90));
        assertFalse(Perception.canSee(eye, forward, new Vector3f(2, 0, 4), 8, 90));
        assertFalse(Perception.canSee(eye, forward, new Vector3f(0, 0, -9), 8, 90));
        Perception perception = new Perception();
        var report = new Vector3f(2, 0, -4);
        perception.observe(report, 2, 4);
        perception.loseSight();
        report.x = 40;
        assertFalse(perception.visible());
        assertEquals(2, perception.position(5).x);
        assertNull(perception.position(6));
        perception.alert(new Vector3f(1, 0, 5), 7, 0.8f);
        assertNotNull(perception.position(7.5f));
        assertNull(perception.position(8));
    }

    @Test
    void aSampleRemainsUsableBetweenScansWithoutRenewingHiddenMemory() {
        var perception = new Perception();
        perception.observe(new Vector3f(3, 0, 0), 0, 0.5f);
        assertEquals(3, perception.position(0.7f).x);
        perception.loseSight();
        assertNull(perception.position(0.7f));
        perception.alert(new Vector3f(4, 0, 0), 0.8f, 0.85f);
        perception.alert(new Vector3f(5, 0, 0), 0.8f, 0.85f);
        assertEquals(4, perception.position(1.2f).x);
        assertNull(perception.position(1.7f));
    }

    @Test
    void transitionsAreLockedAndRecoveryIsFinite() {
        var machine = new EnemyStateMachine();
        assertTrue(machine.transition(EnemyStateMachine.State.PATROL, 1));
        assertFalse(machine.transition(EnemyStateMachine.State.ENGAGE, 1.1f));
        assertTrue(machine.transition(EnemyStateMachine.State.RECOVER, 1.2f));
        assertFalse(machine.transition(EnemyStateMachine.State.PATROL, 1.9f));
        assertTrue(machine.transition(EnemyStateMachine.State.INVESTIGATE, 2.2f));
        assertTrue(machine.transition(EnemyStateMachine.State.DISABLED, 2.3f));
        assertTrue(machine.transition(EnemyStateMachine.State.DESTROYED, 2.4f));
        assertFalse(machine.transition(EnemyStateMachine.State.IDLE, 8));
        var stuck = new StuckRecovery();
        assertFalse(stuck.update(0.5f, true, Vector3f.ZERO));
        assertTrue(stuck.update(0.5f, true, Vector3f.ZERO));
        assertFalse(stuck.update(0.95f, true, new Vector3f(2, 0, 0)));
        assertFalse(stuck.update(1f, false, new Vector3f(2, 0, 0)));
    }

    @Test
    void astarDetoursSmoothsAndRejectsAnUnreachableComponent() {
        NavigationGrid grid = wall(true);
        var a = new Vector3f(2, 0, 2);
        var b = new Vector3f(9, 0, 2);
        assertFalse(grid.direct(a, b));
        var path = grid.path(a, b, 300);
        assertFalse(path.isEmpty());
        assertTrue(path.size() < 12);
        assertTrue(path.stream().anyMatch(point -> point.z >= 7));
        Vector3f previous = a;
        for (Vector3f point : path) {
            assertTrue(grid.direct(previous, point));
            previous = point;
        }
        assertTrue(wall(false).path(a, b, 300).isEmpty());
        assertTrue(grid.path(a, b, 1).isEmpty());
    }

    private static NavigationGrid wall(boolean gap) {
        NavigationGrid.Clearance clear = (x, z) -> Math.abs(x - 5) > 0.6f || gap && z > 7;
        return new NavigationGrid(0, 0, 12, 1, clear, (x, z, nx, nz) -> {
            for (int i = 0; i <= 20; i++) {
                if (!clear.clear(x + (nx - x) * i / 20f, z + (nz - z) * i / 20f)) return false;
            }
            return true;
        }, (x, z) -> 0, 0.3f);
    }

    @Test
    void schedulerDeduplicatesAndCapsFrameWork() {
        var scheduler = new PathScheduler<Integer>();
        var paths = new ArrayList<List<Vector3f>>();
        var grid = wall(true);
        for (int i = 0; i < 6; i++) {
            scheduler.request(i, grid, new Vector3f(2, 0, 2), new Vector3f(9, 0, 2), paths::add);
            scheduler.request(i, grid, new Vector3f(2, 0, 2), new Vector3f(3, 0, 2), paths::add);
        }
        assertEquals(6, scheduler.pending());
        scheduler.update();
        assertEquals(2, paths.size());
        assertEquals(List.of(new Vector3f(3, 0, 2)), paths.getFirst());
        assertEquals(4, scheduler.pending());
        assertTrue(scheduler.p95Millis() >= 0);
        scheduler.cancel(2);
        scheduler.clear();
        assertEquals(0, scheduler.pending());
    }

    @Test
    void equalEndpointHeightsDoNotHideASteepRidge() {
        var grid = new NavigationGrid(0, 0, 8, 2, (x, z) -> true, (x, z, nx, nz) -> true,
                (x, z) -> Math.max(0, 1 - Math.abs(x - 3)), 0.3f);
        var west = new Vector3f(2, 0, 2);
        var east = new Vector3f(4, 0, 2);
        assertFalse(grid.direct(west, east));
        assertTrue(grid.path(west, east, 100).isEmpty());
    }

    @Test
    void arenaGridsIncludeBothSpawnClearancesAndRealCover() {
        var assets = new DesktopAssetManager(true);
        var manager = new MapManager(assets, new Node(), new ViewPort("nav", new Camera(640, 480)));
        for (var definition : maps.definitions()) {
            var arena = manager.activate(definition);
            var nav = new ArenaNavigation(arena);
            for (boolean wide : new boolean[]{false, true}) {
                var grid = nav.grid(wide);
                int open = 0;
                for (int i = 0; i < grid.size(); i++) if (grid.open(i)) open++;
                assertTrue(open > 100 && open < grid.size(), definition.id() + " navigable and blocked cells");
                for (int i = 0; i < 4; i++) {
                    int cell = grid.cellNear(arena.spawn().get(i).position(), 4, 0, false);
                    assertTrue(cell >= 0, definition.id() + " spawn " + i);
                }
            }
            if (!definition.legacy()) {
                var center = definition.props().getFirst().footprint();
                assertFalse(arena.navigation().canMove(center.x(), center.z(), center.x(), center.z(), 1.52f));
            }
        }
        manager.clear();
    }

    @Test
    void squadSharesPositionCopiesAndEnforcesItsOwnBudget() {
        var squads = new SquadController();
        squads.join(1);
        squads.join(1);
        squads.join(2);
        assertEquals(2, squads.members(1));
        Vector3f point = new Vector3f(4, 0, 10);
        squads.report(1, Vector3f.ZERO, point, 0);
        point.x = 99;
        assertEquals(4, squads.alert(1, Vector3f.ZERO, 15, 0.4f).location().x);
        assertNull(squads.alert(1, new Vector3f(16, 0, 0), 15, 0.4f));
        assertNull(squads.alert(2, Vector3f.ZERO, 15, 0.4f));
        assertNull(squads.alert(1, Vector3f.ZERO, 15, 1));
        assertTrue(squads.mayFire(1, 1, 1));
        squads.fired(1);
        assertFalse(squads.mayFire(1, 1.1f, 1));
        assertTrue(squads.mayFire(2, 1.1f, 1));
        assertTrue(squads.mayFire(1, 1.8f, 1));
        squads.leave(1);
        squads.leave(1);
        assertEquals(0, squads.members(1));
    }

    @Test
    void supportShieldsOneInjuredAllyPerCooldownAndDirectorReleasesDestroyedAgents() {
        var assets = new DesktopAssetManager(true);
        var root = new Node();
        var manager = new MapManager(assets, root, new ViewPort("support", new Camera(640, 480)));
        var arena = manager.activate(maps.definitions().stream().filter(map -> map.id().equals("desert-outpost"))
                .findFirst().orElseThrow());
        var combat = new TankCombatManager(assets, root, new SoundManager(assets, root, false));
        var director = new EnemyDirector(registry, registry.difficulty("normal"), new ArenaNavigation(arena),
                arena, combat, true, new Random(11), (id, position) -> fail("Unexpected reinforcements"));
        var anchor = arena.spawn().get(0).position();
        var first = new Tank3D("First", anchor.add(-2, 0, 0), ColorRGBA.Red, assets, root);
        var second = new Tank3D("Second", anchor.add(2, 0, 0), ColorRGBA.Red, assets, root);
        var support = new Tank3D("Support", anchor, ColorRGBA.Green, assets, root);
        combat.getAllTanks().addAll(List.of(first, second, support));
        director.add(first, registry.enemy("assault-tank"), null, null);
        director.add(second, registry.enemy("assault-tank"), null, null);
        var supportDefinition = registry.enemy("support-tank");
        director.add(support, supportDefinition, null, null);
        root.updateGeometricState();
        first.takeDamage(0.5f, 1);
        second.takeDamage(0.5f, 1);
        director.update(0.01f);
        assertEquals(0.8f, first.vitals().shield() + second.vitals().shield(), 0.001f);
        Tank3D shielded = first.vitals().shield() > 0 ? first : second;
        Tank3D waiting = shielded == first ? second : first;
        shielded.vitals().heal(1);
        director.update(supportDefinition.supportCooldown() - 0.25f);
        assertEquals(0, shielded.vitals().shield());
        assertEquals(0, waiting.vitals().shield());
        director.update(0.30f);
        assertEquals(0.8f, waiting.vitals().shield(), 0.001f);

        support.takeDamage(100, 1);
        director.update(0.01f);
        assertNull(director.member(support));
        assertEquals(supportDefinition.loot(), director.loot(support));
        director.clear();
        assertEquals(0, director.metrics().agents());
        assertEquals(0, director.metrics().pending());
        assertEquals(0, director.squads.members(1));
        assertEquals("wreck", director.loot(support));
        manager.clear();
    }

    @Test
    void arenaCollisionBreaksPerceptionUntilTheTargetIsExposedAgain() {
        var assets = new DesktopAssetManager(true);
        var root = new Node();
        var manager = new MapManager(assets, root, new ViewPort("perception", new Camera(640, 480)));
        var arena = manager.activate(maps.definitions().stream().filter(map -> map.id().equals("desert-outpost"))
                .findFirst().orElseThrow());
        var combat = new TankCombatManager(assets, root, new SoundManager(assets, root, false));
        var definition = registry.enemy("assault-tank");
        combat.initCombatants(2, arena, definition.chassis(), GarageProfile.defaults().active(), definition.primary(),
                definition.secondary(), registry, new EncounterRun.Selection(EncounterRun.Mode.SURVIVAL, "normal", ""), 0);
        var player = combat.getLocalPlayerTank();
        var playerPosition = player.getPosition();
        var location = playerPosition.add(player.getForwardVector().mult(6));
        location.y = arena.terrain().heightAt(location.x, location.z);
        var enemy = new Tank3D("Observer", location, ColorRGBA.Red, assets, root);
        enemy.setInitialYaw(TurretAim.bearing(playerPosition.subtract(location)));
        combat.getAllTanks().add(enemy);
        var director = combat.director();
        director.add(enemy, definition, null, null);
        var agent = director.debugAgents().getFirst();
        root.updateGeometricState();
        director.update(0.1f);
        assertTrue(agent.visible());

        var wall = new Geometry("Staged perception cover", new Box(1.5f, 2f, 1.5f));
        wall.setLocalTranslation(location.add(playerPosition).multLocal(0.5f));
        arena.collision().attachChild(wall);
        root.updateGeometricState();
        director.update(0.3f);
        assertFalse(agent.visible());
        assertEquals(playerPosition, agent.rememberedTarget(director.gameplayTime()));
        director.update(definition.memory() + 0.1f);
        assertNull(agent.rememberedTarget(director.gameplayTime()));

        wall.removeFromParent();
        root.updateGeometricState();
        director.update(0.3f);
        assertTrue(agent.visible());
        combat.clearBattle();
        manager.clear();
    }

    @Test
    void bossPhasesNeverReverseAndCooldownRequiresVisibleRelease() {
        var boss = new BossController(registry.boss("cyber-overlord"));
        assertTrue(boss.health(0.60f));
        assertEquals("scout-drone", boss.reinforcement());
        assertNull(boss.reinforcement());
        assertFalse(boss.health(0.92f));
        assertEquals(1, boss.phase());
        boss.update(20, true, 1);
        assertTrue(boss.windingUp());
        boss.update(4, false, 1);
        assertFalse(boss.released());
        boss.update(20, true, 1);
        boss.update(4, true, 1);
        assertTrue(boss.released());
        boss.update(0.016f, true, 1);
        assertFalse(boss.released());
        assertTrue(boss.health(0.24f));
        assertEquals("support-tank", boss.reinforcement());
    }

    @Test
    void waveCompletionHonorsIntermissionsAndClaimsRewardExactlyOnce() {
        var run = new EncounterRun(registry, new EncounterRun.Selection(EncounterRun.Mode.SURVIVAL, "normal", ""));
        assertTrue(run.update(1, 0).isEmpty());
        assertEquals(2, run.update(5, 0).size());
        assertTrue(run.update(20, 1).isEmpty());
        assertFalse(run.completed());
        assertEquals(3, run.update(5, 0).size());
        assertEquals(1, run.cleared());
        assertEquals(3, run.update(5, 0).size());
        assertTrue(run.update(0.2f, 0).isEmpty());
        assertTrue(run.completed());
        assertEquals(3, run.cleared());
        assertEquals("survival-reward", run.claimReward());
        assertNull(run.claimReward());
    }

    @Test
    void encounterRecordPreservesGearAndCommitsOnlyOnVictory() throws Exception {
        Path save = temp.resolve("profile.json");
        var service = new InventoryService(items, new InventoryStore(save));
        assertTrue(service.difficulty("hard"));
        service.begin();
        service.pickup(items.get("scrap"), 3);
        service.survivalProgress(2);
        var before = new InventoryStore(save).load(items).loadout();
        assertEquals("hard", before.encounters().difficulty());
        assertEquals(2, before.encounters().bestSurvival());
        assertEquals(0, before.inventory().count("scrap"));
        service.encounterVictory("frost-sentinel", 3);
        assertTrue(service.secure());
        var after = new InventoryStore(save).load(items).loadout();
        assertTrue(after.encounters().defeatedBosses().contains("frost-sentinel"));
        assertEquals(3, after.inventory().count("scrap"));
        assertEquals("assault", after.garage().active().tank());
    }
}
