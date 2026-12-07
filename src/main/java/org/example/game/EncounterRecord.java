package org.example.game;

import java.util.HashSet;
import java.util.Set;

public record EncounterRecord(String difficulty, int bestSurvival, Set<String> defeatedBosses) {
    public EncounterRecord {
        if (difficulty == null || !Set.of("easy", "normal", "hard", "nightmare").contains(difficulty)) difficulty = "normal";
        bestSurvival = Math.clamp(bestSurvival, 0, 1000);
        defeatedBosses = Set.copyOf(defeatedBosses);
    }

    public static EncounterRecord defaults() { return new EncounterRecord("normal", 0, Set.of()); }
    public EncounterRecord difficulty(String choice) { return new EncounterRecord(choice, bestSurvival, defeatedBosses); }
    public EncounterRecord survival(int wave) {
        return new EncounterRecord(difficulty, Math.max(wave, bestSurvival), defeatedBosses);
    }
    public EncounterRecord boss(String id) {
        Set<String> next = new HashSet<>(defeatedBosses);
        next.add(id);
        return new EncounterRecord(difficulty, bestSurvival, next);
    }
}
