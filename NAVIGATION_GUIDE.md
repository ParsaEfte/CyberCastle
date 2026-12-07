# Battlefield navigation

Outdoor grids sample the heightfield every 2 metres and reuse the map's swept collider for obstacles and bounds. Links enforce a gradient limit and footprint clearance. The standard and Titan grids have separate clearances and slope limits. Cyber Castle rasterizes horizontal slices of its existing collision triangles at 25 cm, expands those pixels by a hull radius, and links samples spaced at 75 cm.

The graph prelabels connected regions. A* uses cardinal neighbors, then reduces waypoints using swept clearance and sampled slope checks. Tanks can skip a nearby intermediate waypoint when they have a clear path to the next one. Requests keep each agent's latest goal and are processed on the game thread, up to two searches and 820 expansions per search each frame. The scheduler can return a safe partial route when a bounded search makes progress. Dynamic tanks use local steering, and a tank that stops making progress can briefly reverse and turn.

For new maps, place usable spawns away from walls and leave wide routes between major areas. Inspect F11 from a playable start and test both standard and Titan movement. This planar grid represents a single driveable surface and needs a different representation for stacked decks. A large maze can require multiple short routes when a long A* request runs out of budget.
