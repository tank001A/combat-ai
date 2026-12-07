# Universal Combat AI (Fabric, Minecraft 26.3)

One shared combat brain per bot. The eight disciplines (Mace, Spear Mace, Elytra Spear, Diamond SMP,
SMP, UHC, Netherite Pot, Diamond Pot) contribute rules, techniques and affinities to it; they never
get separate brains. See spec sections 28.1-28.9.

## Layout
- `dev.combatai.core` - pure Java, no Minecraft dependency, fully tested.
  - `UniversalCombatBrain` - evaluate -> filter -> score -> choose -> report -> learn loop
  - `ProficiencyTable` - independent skills; transfer speeds learning, capped floor, no instant mastery
  - `OpponentMemory` - shared across weapons/disciplines; low confidence on few samples; decay + TTL
  - `Technique` / `Techniques` - requirements (weapon, equipment, items, rules, movement state)
  - `Trainer` - simulated experience so specialists emerge from play, not hardcoded numbers
- `dev.combatai.fabric` - thin 26.3 adapter. **Not yet compiled against 26.3** (see below).

## Build and test (needs JDK 25)
There is no Gradle wrapper yet: install Gradle once and run `gradle wrapper`, or just use `gradle`.
    gradle check            # builds and runs the acceptance tests
    gradle acceptanceTests  # tests only
    gradle runServer        # dev server

GitHub Actions (`.github/workflows/build.yml`) builds every push and publishes the log to the `ci-logs` branch.

The core and tests also run without Gradle on any JDK 21+:
    javac -d out $(find src -name '*.java' -not -path '*fabric*')
    java -cp out dev.combatai.core.AcceptanceTests

## Mace PvP (v0.2, from the 38-transcript Mace corpus)
Techniques: density_swap_smash, breach_swap, stun_slam, shield_drain, ground_backstab, elytra_dive_bomb,
elytra_backstab, detap, alien_launch, b_hop, elytra_preservation, pearl_catch, diagonal_pearl_catch,
pearl_grapple, pearl_chase, wind_charge_cancel, lunge_swap, air_repot, totem_reequip (plus plain
mace_smash and wind_charge_launch). Sourced constants live in `MaceRules` (conflicts between videos noted
there; the mace cooldown figure is disputed). Utility/risk numbers are still estimates.

## Known gaps
- Fabric adapter and build files are unverified against 26.3; version numbers are in `gradle.properties`.
- Bot spawning and turning Decisions into real input (movement, attacks, item use) is not implemented.
- Healing potions are approximated as any splash potion. Breach/density mace, Lunge, wind burst level, strength/speed buffs and opponent pearls are not yet detected in the adapter.
- Training simulator learns fast (specialists reach ~1.00 mastery of practised skills); real learning curves are not calibrated.
- Basic sword techniques are not yet researched; `sword_crit_combo` is still a placeholder.
- Discipline rule defaults (`Discipline.java`) approximate common servers; adjust for yours.
- Brain state is in memory only; persistence across restarts is not implemented.
