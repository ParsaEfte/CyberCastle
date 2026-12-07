package org.example.map;

import java.util.List;

public record MapDefinition(
        String id, String name, String description, boolean legacy,
        int size, Terrain terrain, Environment environment,
        List<Spawn> spawns, List<Prop> props, List<Area> roads,
        List<Marker> markers
) {
    public MapDefinition {
        spawns = List.copyOf(spawns);
        props = List.copyOf(props);
        roads = List.copyOf(roads);
        markers = List.copyOf(markers);
    }

    public record Terrain(Rgb color, float relief, float wavelength, float phase,
                          List<List<Float>> heightmap) {
        public Terrain {
            heightmap = heightmap.stream().map(List::copyOf).toList();
        }
    }

    public record Environment(Rgb sky, Rgb sunlight, Rgb ambient, float fogDistance, float fogDensity) {}
    public record Rgb(float red, float green, float blue) {}
    public record Spawn(Role role, float x, float z, float yawDegrees) {}
    public enum Role { PLAYER, ENEMY }
    public record Prop(Kind kind, Area footprint, float height, Rgb color) {}
    public enum Kind { BUILDING, BUNKER, ROCK, TREE, CONTAINER, PIPE }
    public record Area(float x, float z, float width, float depth) {
        public boolean contains(float pointX, float pointZ, float margin) {
            return Math.abs(pointX - x) <= width / 2f + margin
                    && Math.abs(pointZ - z) <= depth / 2f + margin;
        }
    }
    public record Marker(MarkerKind kind, String name, float x, float z) {}
    public enum MarkerKind { LANDMARK, LOOT, OBJECTIVE }
}
