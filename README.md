# Durability Guard

A client-side Fabric mod that stops you from breaking your tools. Any action that would take a tool below 1 durability is blocked, and a red screen edge like the world border warning tells you when a tool runs low.

In-game texts are available in German and English.

## Requirements

- Minecraft 26.3
- Fabric Loader 0.19.0 or newer
- Fabric API
- Java 25

The server does not need the mod.

## Installation

Download the jar from the [latest release](https://github.com/FelixTPG/DurabilityGuard/releases/latest) and copy it into your `mods` folder.

## Features

### Protection

An action is blocked if it would leave the tool with less than 1 durability. This covers:

- mining and attacking, including spear jabs
- right-clicking blocks, such as stripping logs, tilling, lighting fires or carving pumpkins
- using the item, such as drawing a bow, throwing a trident, raising a shield or casting a fishing rod
- right-clicking mobs with shears, flint and steel, a brush or an axe

Everything that does not wear the tool keeps working: opening chests, breaking torches and flowers, placing blocks from the offhand and reeling in a fishing rod.

If the cost depends on the outcome, the worst case counts. A fishing rod is already blocked at 5 durability, because reeling in a mob costs that much.

### Warning

The red edge appears when a tool in either hand runs low. It grows stronger with every use and pulses once the tool is blocked. With the default settings it starts at 4 % of the maximum durability, but never above 50 or below 5 uses left:

| Material | Warning starts at |
|---|---|
| Netherite, diamond | 50 |
| Iron | 10 |
| Wood, gold | 5 |

### Exceptions

The mod ignores:

- items with a maximum durability of 1, which adventure maps and escape rooms use on purpose
- items with `can_break` or `can_place_on`
- Adventure, Creative and Spectator mode
- armor and elytra

### Toggle key

*Toggle tool protection* in the controls menu turns the protection off and on. It has no key by default, and the protection is always on again after a restart.

## Configuration

`config/durability-guard.json` is created on the first start. Changes apply after a restart.

| Option | Default | Description |
|---|---|---|
| `protectionEnabled` | `true` | Block actions that would break a tool |
| `minimumDurability` | `1` | Durability a tool never drops below |
| `warningEnabled` | `true` | Show the red edge |
| `warnAtDurability` | `50` | Upper limit for the start of the warning |
| `warnAtPercent` | `4.0` | Start of the warning in percent of the maximum durability |
| `warnAtLeast` | `5` | Lower limit for the start of the warning |
| `warningStrength` | `1.0` | Intensity of the red edge, 0 to 1 |
| `exemptMaxDurability` | `1` | Ignore items with at most this maximum durability |
| `exemptAdventureItems` | `true` | Ignore items with `can_break` or `can_place_on` |
| `exemptAdventureMode` | `true` | Do nothing in Adventure mode |
| `showActionBar` | `true` | Show a message when an action is blocked |

## Limitations

- A shield loses durability depending on the damage it blocks. A strong hit can still break one that has more than 1 durability left.
- Tools from other mods are protected through their vanilla components. Custom right-click actions that cost more than 1 durability are not recognized.

## How it works

Durability is charged by the server, so the mod stops an action before the client sends its packet. The client does not know the cost in advance, which is why the rules of Minecraft 26.3 are repeated in [`ToolGuard`](src/main/java/dev/xilef/durabilityguard/ToolGuard.java). They have to be checked again for every new Minecraft version.

## Development

Building needs JDK 25 or newer. The jar ends up in `build/libs`:

```bash
./gradlew build
```

This also runs the tests, which send clicks through the real Minecraft client code and check whether a packet would reach the server.

Every push to `main` that changes more than Markdown files is tested, built and published as a new release. The patch version counts up on its own. For a bigger step, raise `mod_version` in `gradle.properties`.
