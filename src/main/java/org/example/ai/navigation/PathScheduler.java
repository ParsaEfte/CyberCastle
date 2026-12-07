package org.example.ai.navigation;

import com.jme3.math.Vector3f;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.function.Consumer;

public final class PathScheduler<K> {
    private record Request(NavigationGrid grid, Vector3f from, Vector3f to, Consumer<List<Vector3f>> accept) {}
    private final LinkedHashMap<K, Request> requests = new LinkedHashMap<>();
    private final long[] samples = new long[1024];
    private int measured;
    private long total;

    public void request(K agent, NavigationGrid grid, Vector3f from, Vector3f to, Consumer<List<Vector3f>> accept) {
        requests.put(agent, new Request(grid, from.clone(), to.clone(), accept));
    }

    public void update() {
        for (int i = 0; i < 2 && !requests.isEmpty(); i++) {
            Request request = requests.pollFirstEntry().getValue();
            long start = System.nanoTime();
            List<Vector3f> path = request.grid().path(request.from(), request.to(), 820, true);
            long elapsed = System.nanoTime() - start;
            samples[measured++ % samples.length] = elapsed;
            total += elapsed;
            request.accept().accept(path);
        }
    }

    public void cancel(K agent) { requests.remove(agent); }
    public void clear() { requests.clear(); }
    public int pending() { return requests.size(); }
    public int measured() { return measured; }
    public double averageMillis() { return measured == 0 ? 0 : (double) total / measured / 1e6; }
    public double p95Millis() {
        int count = Math.min(measured, samples.length);
        if (count == 0) return 0;
        long[] sorted = Arrays.copyOf(samples, count);
        Arrays.sort(sorted);
        return sorted[(int) Math.ceil(count * 0.95) - 1] / 1e6;
    }
}
