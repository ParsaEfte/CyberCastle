package org.example.ai;

import com.jme3.math.Vector3f;

import java.util.HashMap;
import java.util.Map;

public final class SquadController {
    static final float ALERT_MEMORY = 0.85f;
    public record Alert(Vector3f source, Vector3f location, float time) {}
    private static final class Squad {
        int members;
        int attacks;
        float window;
        Alert alert;
    }
    private final Map<Integer, Squad> squads = new HashMap<>();

    public void join(int squad) { squads.computeIfAbsent(squad, key -> new Squad()).members++; }

    public void leave(int id) {
        Squad squad = squads.get(id);
        if (squad != null && --squad.members == 0) squads.remove(id);
    }

    public void report(int id, Vector3f source, Vector3f location, float now) {
        Squad squad = squads.get(id);
        if (squad != null) squad.alert = new Alert(source.clone(), location.clone(), now);
    }

    public Alert alert(int id, Vector3f receiver, float range, float now) {
        Squad squad = squads.get(id);
        if (squad == null || squad.alert == null) return null;
        Alert alert = squad.alert;
        if (now >= alert.time() + ALERT_MEMORY || receiver.distanceSquared(alert.source()) > range * range) return null;
        return new Alert(alert.source().clone(), alert.location().clone(), alert.time());
    }

    public boolean mayFire(int id, float now, int limit) {
        Squad squad = squads.get(id);
        if (squad == null) return true;
        if (now >= squad.window) {
            squad.attacks = 0;
            squad.window = now + 0.46f;
        }
        return squad.attacks < limit;
    }

    public void fired(int id) {
        Squad squad = squads.get(id);
        if (squad != null) squad.attacks++;
    }

    public int members(int id) { return squads.containsKey(id) ? squads.get(id).members : 0; }
}
