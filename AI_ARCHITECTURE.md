# Enemy AI architecture

`EnemyDirector` runs on the jMonkeyEngine update thread. It updates a bucketed index of nearby tanks, advances live agents, services queued paths, and applies deferred reinforcement requests. Agents send steering and aim commands to `Tank3D`. The normal combat pass updates movement and calls the existing projectile and damage path. Active AI, requests, transient effects, and UI clear with the battle. Static navigation is reused by arena.

Each agent has a timed state machine, local perception memory, navigation goal and path, and independent weapon runtime. Perception checks faction, radius, field of view, and world geometry at staggered intervals. A shot is subject to fresh world and ally clearance. Damage can trigger a bearing-based investigation. Squad alerts are range-limited and expire from the time of the report. An agent uses the last sight sample between scans and discards it when hidden contact memory expires.

| State | Role |
| --- | --- |
| Idle and Patrol | Wait or find another nearby drivable point |
| Investigate and Pursue | Move toward remembered or currently visible contact |
| Engage | Aim, check reaction delay, and request a shot |
| Reposition and Seek cover | Choose an offset or screened approach |
| Retreat and Recover | Open distance or reverse and steer clear |
| Disabled and Destroyed | Respect EMP or leave the active set |

Player settings that pause combat also pause AI and encounter clocks. Team encounters share alerts, spread destinations, offer nearby allies temporary shields, and limit concurrent fire. The standard battle remains a free-for-all. Enemy weapons use independent reload, energy, and heat state. Normal AI movement avoids nearby allies with steering, so several tanks can take time to sort themselves out in a narrow corridor.

Development diagnostics are gated by `cybercastle.dev`. F11 displays local grid samples, routes, state and squad counts, and AI timing. Benchmarks report capped recent path timings and cumulative AI update CPU time for the run. See [navigation](NAVIGATION_GUIDE.md).
