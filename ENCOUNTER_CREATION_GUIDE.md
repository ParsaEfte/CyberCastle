# Encounters and difficulty

The standard battle keeps the battlefield and tank-count menu. Survival uses the `survival` record in `src/main/resources/Encounters/enemies.json`. Set `cap`, a `reward` loot table, and a sequence of `waves`. Each wave contains enemy IDs and a `preparation` interval in seconds. Authored spawns supply candidates subject to footprint clearance, separation, and the encounter cap. A wave completes once its living enemies are gone. Boss Challenge selects a boss definition and loads its arena.

The Easy, Normal, Hard, and Nightmare profiles specify reaction and decision multipliers, aim error, hull, damage, elite probability, simultaneous attacks, boss cooldown, possible bonus salvage, extra wave opponents, and formation spacing in metres.

Victory signals are consumed once per run. Reward crates use normal collection rules. Battlefield salvage remains provisional until victory. The existing version 2 save now stores optional encounter metadata for difficulty, best Survival wave, and defeated boss IDs. Older saves default to Normal with empty records.

When a wave spawn is temporarily blocked, pending enemies are retried and shown as inbound on the HUD. Victory rewards reserve one extra world-loot slot and retry placement while the player remains in the arena. Collect the crate before leaving. All three modes use a connected fight lane in Cyber Castle because the original authored starts are split by existing walls.
