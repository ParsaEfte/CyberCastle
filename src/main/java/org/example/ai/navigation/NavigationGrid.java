package org.example.ai.navigation;

import com.jme3.math.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

public final class NavigationGrid {
    @FunctionalInterface
    public interface Clearance { boolean clear(float x, float z); }

    @FunctionalInterface
    public interface Passage { boolean clear(float x, float z, float nextX, float nextZ); }

    @FunctionalInterface
    public interface Height { float at(float x, float z); }

    private static final int[] DX = {1, -1, 0, 0};
    private static final int[] DZ = {0, 0, 1, -1};
    private final float minX;
    private final float minZ;
    private final int side;
    private final float step;
    private final Clearance clearance;
    private final Passage passage;
    private final Height height;
    private final float grade;
    private final byte[] edges;
    private final boolean[] open;
    private final float[] elevations;
    private final int[] component;
    private final int[] previous;
    private final int[] visited;
    private final int[] costs;
    private int search;

    public NavigationGrid(float minX, float minZ, float size, float step, Clearance clearance,
                          Passage passage, Height height, float grade) {
        this.minX = minX;
        this.minZ = minZ;
        this.step = step;
        this.clearance = clearance;
        this.passage = passage;
        this.height = height;
        this.grade = grade;
        side = 1 + (int) (size / step);
        open = new boolean[side * side];
        edges = new byte[open.length];
        elevations = new float[open.length];
        previous = new int[open.length];
        visited = new int[open.length];
        costs = new int[open.length];
        component = new int[open.length];
        for (int i = 0; i < open.length; i++) {
            open[i] = clearance.clear(x(i), z(i));
            elevations[i] = height.at(x(i), z(i));
        }
        // Each undirected edge is checked once and shared by every search on this grid.
        for (int i = 0; i < open.length; i++) {
            if (!open[i]) continue;
            for (int direction = 0; direction < DX.length; direction += 2) {
                int next = neighbor(i, direction);
                if (next >= 0 && open[next] && direct(x(i), z(i), x(next), z(next))) {
                    edges[i] |= (byte) (1 << direction);
                    edges[next] |= (byte) (1 << (direction + 1));
                }
            }
        }
        labelComponents();
    }

    private void labelComponents() {
        int[] queue = new int[open.length];
        int label = 0;
        for (int i = 0; i < open.length; i++) {
            if (!open[i] || component[i] != 0) continue;
            component[i] = ++label;
            queue[0] = i;
            int end = 1;
            for (int start = 0; start < end; start++) {
                int current = queue[start];
                for (int d = 0; d < DX.length; d++) {
                    if ((edges[current] & (1 << d)) == 0) continue;
                    int next = neighbor(current, d);
                    if (component[next] == 0) {
                        component[next] = label;
                        queue[end++] = next;
                    }
                }
            }
        }
    }

    private int neighbor(int index, int direction) {
        int x = index % side + DX[direction];
        int z = index / side + DZ[direction];
        return x < 0 || z < 0 || x >= side || z >= side ? -1 : x + z * side;
    }

    public int cellNear(Vector3f point, int ringLimit, int requiredComponent, boolean connectFromPoint) {
        int centerX = Math.round((point.x - minX) / step);
        int centerZ = Math.round((point.z - minZ) / step);
        int best = -1;
        float bestSquare = Float.POSITIVE_INFINITY;
        for (int z = Math.max(0, centerZ - ringLimit); z <= Math.min(side - 1, centerZ + ringLimit); z++) {
            for (int x = Math.max(0, centerX - ringLimit); x <= Math.min(side - 1, centerX + ringLimit); x++) {
                int index = x + z * side;
                if (!open[index] || edges[index] == 0 || requiredComponent != 0 && component[index] != requiredComponent) continue;
                float dx = x(index) - point.x;
                float dz = z(index) - point.z;
                float square = dx * dx + dz * dz;
                if (square < bestSquare && (!connectFromPoint || linkFrom(point, index))) {
                    best = index;
                    bestSquare = square;
                }
            }
        }
        return best;
    }

    private boolean linkFrom(Vector3f point, int index) {
        return direct(point.x, point.z, x(index), z(index));
    }

    public List<Vector3f> path(Vector3f from, Vector3f to, int expansionLimit) {
        return path(from, to, expansionLimit, false);
    }

    List<Vector3f> path(Vector3f from, Vector3f to, int expansionLimit, boolean allowPartial) {
        int start = cellNear(from, 3, 0, true);
        int end = cellNear(to, 2, 0, false);
        if (start < 0 || end < 0 || component[start] != component[end] || expansionLimit <= 0) return List.of();
        if (clearance.clear(to.x, to.z) && direct(from, to)) return List.of(to.clone());
        if (start == end) return List.of(position(end));
        if (++search == 0) {
            Arrays.fill(visited, 0);
            search = 1;
        }
        record Candidate(int cell, int cost, int estimate) {}
        var frontier = new PriorityQueue<Candidate>(Comparator.comparingInt(Candidate::estimate)
                .thenComparing(Comparator.comparingInt(Candidate::cost).reversed()).thenComparingInt(Candidate::cell));
        visited[start] = search;
        costs[start] = 0;
        frontier.add(new Candidate(start, 0, heuristic(start, end)));
        int expansions = 0;
        int closest = start;
        while (!frontier.isEmpty() && expansions < expansionLimit) {
            Candidate candidate = frontier.remove();
            int cell = candidate.cell();
            if (costs[cell] != candidate.cost()) continue;
            if (cell == end) return smooth(from, construct(start, end));
            if (heuristic(cell, end) < heuristic(closest, end)) closest = cell;
            expansions++;
            for (int d = 0; d < DX.length; d++) {
                if ((edges[cell] & (1 << d)) == 0) continue;
                int next = neighbor(cell, d);
                int gradeCost = Math.round(Math.abs(elevations[cell] - elevations[next]) * 3);
                int cost = candidate.cost() + 10 + gradeCost;
                if (visited[next] == search && cost >= costs[next]) continue;
                visited[next] = search;
                previous[next] = cell;
                costs[next] = cost;
                frontier.add(new Candidate(next, cost, cost + heuristic(next, end)));
            }
        }
        if (allowPartial && closest != start) return smooth(from, construct(start, closest));
        return List.of();
    }

    private int heuristic(int i, int j) {
        return 10 * (Math.abs(i % side - j % side) + Math.abs(i / side - j / side));
    }

    private List<Vector3f> construct(int start, int end) {
        var route = new ArrayList<Vector3f>();
        for (int i = end; i != start; i = previous[i]) route.add(position(i));
        route.add(position(start));
        Collections.reverse(route);
        return route;
    }

    private List<Vector3f> smooth(Vector3f start, List<Vector3f> raw) {
        var route = new ArrayList<Vector3f>();
        Vector3f anchor = start;
        int at = 0;
        while (at < raw.size()) {
            int best = at;
            for (int i = Math.min(raw.size() - 1, at + 10); i > at; i--) {
                if (direct(anchor, raw.get(i))) { best = i; break; }
            }
            anchor = raw.get(best);
            if (anchor.distanceSquared(start) > 0.06f || best == raw.size() - 1) route.add(anchor);
            at = best + 1;
        }
        return List.copyOf(route);
    }

    public boolean direct(Vector3f from, Vector3f to) {
        return direct(from.x, from.z, to.x, to.z);
    }

    private boolean direct(float x, float z, float toX, float toZ) {
        if (!passage.clear(x, z, toX, toZ)) return false;
        float length = (float) Math.hypot(toX - x, toZ - z);
        int samples = Math.max(1, (int) Math.ceil(2 * length / step));
        float last = height.at(x, z);
        for (int i = 1; i <= samples; i++) {
            float t = (float) i / samples;
            float y = height.at(x + (toX - x) * t, z + (toZ - z) * t);
            if (Math.abs(y - last) > grade * length / samples + 0.001f) return false;
            last = y;
        }
        return true;
    }

    public Vector3f position(int index) { return new Vector3f(x(index), elevations[index], z(index)); }
    public int component(int index) { return index < 0 ? 0 : component[index]; }
    public boolean open(int index) { return open[index] && edges[index] != 0; }
    public int size() { return open.length; }
    public float x(int index) { return minX + index % side * step; }
    public float z(int index) { return minZ + index / side * step; }
}
