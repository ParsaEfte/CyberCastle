package org.example.ai;

import com.jme3.math.Vector3f;
import org.example.ai.navigation.ArenaNavigation;
import org.example.ai.navigation.PathScheduler;
import org.example.entities.Tank3D;
import org.example.game.TankCombatManager;
import org.example.map.MapManager;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.BiConsumer;

public final class EnemyDirector {
    public record Metrics(int agents, int pending, int paths, double navigationMs,
                          double meanPathMs, double p95PathMs, double meanAiMs) {}

    final EnemyRegistry registry;
    final EnemyRegistry.Difficulty difficulty;
    final ArenaNavigation navigation;
    final MapManager.ActiveMap map;
    final SquadController squads = new SquadController();
    final PathScheduler<EnemyAgent> paths = new PathScheduler<>();
    final NearbyTanks nearby = new NearbyTanks();
    final Random random;
    final TankCombatManager combat;
    final boolean teams;
    private final List<EnemyAgent> active = new ArrayList<>();
    private final Map<Tank3D, EnemyAgent> members = new IdentityHashMap<>();
    private final Map<Tank3D, String> wreckLoot = new IdentityHashMap<>();
    private final List<Reinforcement> requested = new ArrayList<>();
    private final BiConsumer<String, Vector3f> reinforce;
    private record Reinforcement(String id, Vector3f position) {}
    private float time;
    private long cpu;
    private int frames;
    private int nextAgentId;

    public EnemyDirector(EnemyRegistry registry, EnemyRegistry.Difficulty difficulty, ArenaNavigation navigation,
                         MapManager.ActiveMap map, TankCombatManager combat, boolean teams, Random random,
                         BiConsumer<String, Vector3f> reinforce) {
        this.registry = registry;
        this.difficulty = difficulty;
        this.navigation = navigation;
        this.map = map;
        this.combat = combat;
        this.teams = teams;
        this.random = random;
        this.reinforce = reinforce;
    }

    public void add(Tank3D tank, EnemyRegistry.Enemy enemy, EnemyRegistry.Elite elite, EnemyRegistry.Boss boss) {
        int index = nextAgentId++;
        int team = teams ? 1 : index + 1;
        var agent = new EnemyAgent(tank, enemy, elite, boss, team, index, this, time);
        members.put(tank, agent);
        active.add(agent);
        squads.join(team);
    }

    public void update(float seconds) {
        long start = System.nanoTime();
        time += seconds;
        nearby.update(combat.getAllTanks());
        var iterator = active.iterator();
        while (iterator.hasNext()) {
            var agent = iterator.next();
            if (!agent.tank().isAlive()) {
                agent.destroy(time);
                squads.leave(agent.squad());
                paths.cancel(agent);
                members.remove(agent.tank());
                wreckLoot.put(agent.tank(), agent.loot());
                iterator.remove();
            } else agent.update(seconds, time);
        }
        paths.update();
        for (var entry : requested) reinforce.accept(entry.id(), entry.position());
        requested.clear();
        cpu += System.nanoTime() - start;
        frames++;
    }

    boolean ally(EnemyAgent self, Tank3D tank) {
        var other = members.get(tank);
        return other != null && other.squad() == self.squad();
    }

    EnemyAgent member(Tank3D tank) { return members.get(tank); }

    void reinforce(String id, Vector3f position) {
        if (id != null && active.size() + requested.size() < 12) requested.add(new Reinforcement(id, position.clone()));
    }

    public String label(Tank3D tank) {
        var member = members.get(tank);
        return member == null ? "" : member.label();
    }

    public String loot(Tank3D tank) {
        var member = members.get(tank);
        return member == null ? wreckLoot.getOrDefault(tank, "wreck") : member.loot();
    }

    public void clear() {
        for (var agent : active) {
            agent.destroy(time);
            squads.leave(agent.squad());
        }
        paths.clear();
        active.clear();
        members.clear();
        wreckLoot.clear();
        requested.clear();
        nearby.clear();
    }

    public Tank3D bossTank() {
        for (var agent : active) if (agent.boss() != null) return agent.tank();
        return null;
    }

    public BossController boss() {
        Tank3D tank = bossTank();
        return tank == null ? null : members.get(tank).boss();
    }

    public String warning() {
        for (var agent : active) {
            String warning = agent.warning();
            if (!warning.isEmpty()) return warning;
        }
        return "";
    }

    public List<EnemyAgent> debugAgents() { return List.copyOf(active); }
    public float gameplayTime() { return time; }
    public ArenaNavigation navigation() { return navigation; }
    public Metrics metrics() {
        return new Metrics(active.size(), paths.pending(), paths.measured(), navigation.generationMillis(),
                paths.averageMillis(), paths.p95Millis(), frames == 0 ? 0 : (double) cpu / frames / 1e6);
    }
}
