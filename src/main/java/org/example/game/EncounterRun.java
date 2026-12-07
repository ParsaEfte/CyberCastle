package org.example.game;

import org.example.ai.EnemyRegistry;

import java.util.ArrayList;
import java.util.List;

public final class EncounterRun {
    public enum Mode { BATTLE, SURVIVAL, BOSS }
    public record Selection(Mode mode, String difficulty, String boss) {
        public static Selection battle(String difficulty) { return new Selection(Mode.BATTLE, difficulty, ""); }
    }

    private final EnemyRegistry registry;
    private final Selection selection;
    private final EnemyRegistry.Difficulty difficulty;
    private int waves;
    private int cleared;
    private float preparation;
    private boolean awaiting;
    private boolean completed;
    private boolean rewardClaimed;

    public EncounterRun(EnemyRegistry registry, Selection selection) {
        this.registry = registry;
        this.selection = selection;
        difficulty = registry.difficulty(selection.difficulty());
        awaiting = selection.mode() == Mode.SURVIVAL;
        preparation = awaiting ? registry.survival().waves().getFirst().preparation() : 0;
    }

    public List<String> update(float seconds, int remaining) {
        if (completed) return List.of();
        if (selection.mode() != Mode.SURVIVAL) {
            completed = remaining == 0;
            return List.of();
        }
        if (!awaiting) {
            if (remaining > 0) return List.of();
            cleared = waves;
            if (waves >= totalWaves()) {
                completed = true;
                return List.of();
            }
            awaiting = true;
            preparation = registry.survival().waves().get(waves).preparation();
        }
        preparation = Math.max(0, preparation - seconds);
        if (preparation > 0) return List.of();
        awaiting = false;
        var result = new ArrayList<>(registry.survival().waves().get(waves++).enemies());
        int additions = Math.min(difficulty.extraWaveTanks(), registry.survival().cap() - result.size());
        if (additions > 0) {
            int rating = waves + difficulty.extraWaveTanks();
            var reserve = registry.enemies().stream().filter(enemy -> enemy.rating() <= rating)
                    .sorted(java.util.Comparator.comparingInt(EnemyRegistry.Enemy::rating).reversed()).toList();
            for (int i = 0; i < additions && !reserve.isEmpty(); i++) {
                result.add(reserve.get((waves + i) % reserve.size()).id());
            }
        }
        return List.copyOf(result);
    }

    public String claimReward() {
        if (!completed || rewardClaimed) return null;
        rewardClaimed = true;
        return switch (selection.mode()) {
            case BATTLE -> null;
            case SURVIVAL -> registry.survival().reward();
            case BOSS -> registry.boss(selection.boss()).reward();
        };
    }

    public Selection selection() { return selection; }
    public EnemyRegistry.Difficulty difficulty() { return difficulty; }
    public boolean completed() { return completed; }
    public boolean preparing() { return awaiting; }
    public float preparation() { return preparation; }
    public int cleared() { return cleared; }
    public int waves() { return waves; }
    public int totalWaves() { return registry.survival().waves().size(); }
}
