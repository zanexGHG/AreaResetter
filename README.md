# AreaResetter

A thread-safe area resetting plugin for [Paper](https://papermc.io/) and [Folia](https://papermc.io/software/folia) servers.
Tracks every block change inside a defined region and restores it on demand or on a configurable schedule.

**Authors:** zanexGHG, Fynn
**Minimum server version:** Paper 1.20.6+

---

## Features

- Define named areas with an in-game wand (no WorldEdit required)
- Tracks block breaks, placements, explosions, burns, and fades
- Manual reset per area or all at once
- Configurable auto-reset scheduler
- Folia compatible (uses `RegionScheduler` / `AsyncScheduler`)
- Configurable messages via `messages.yml` with full MiniMessage support

## Usage

| Command | Alias | Description |
|---|---|---|
| `/arearesetter wand` | `/ar wand` | Receive the selection wand |
| `/arearesetter create <name>` | `/ar create <name>` | Create area from current wand selection |
| `/arearesetter delete <name>` | `/ar delete <name>` | Delete an area |
| `/arearesetter reset [name]` | `/ar reset [name]` | Reset one or all areas |
| `/arearesetter list` | `/ar list` | List all defined areas |
| `/arearesetter info <name>` | `/ar info <name>` | Show details for an area |
| `/arearesetter edit <name>` | `/ar edit <name>` | Re-select bounds for an existing area |
| `/arearesetter save <name>` | `/ar save <name>` | Apply the new wand selection as updated bounds |
| `/arearesetter set <name> <key> <value>` | `/ar set <name> <key> <value>` | Change a per-area setting (`auto-reset`, `schedule`, `max-changes`, `cache-area`, `tracking`) |
| `/arearesetter debug` | `/ar debug` | Print stats and toggle a live action-bar overlay |
| `/arearesetter highlight <name>` | `/ar highlight <name>` | Toggle particle outline for an area |

## Permissions

| Node | Default | Description |
|---|---|---|
| `arearesetter.admin` | op | Grants all AreaResetter permissions |
| `arearesetter.wand` | op | Use the selection wand |
| `arearesetter.create` | op | Create new areas |
| `arearesetter.delete` | op | Delete areas |
| `arearesetter.reset` | op | Reset areas manually |
| `arearesetter.list` | op | List all areas |
| `arearesetter.info` | op | View area details |
| `arearesetter.set` | op | Change per-area settings |
| `arearesetter.edit` | op | Edit area bounds (also used by `/ar save`) |
| `arearesetter.debug` | op | View debug info and stats overlay |
| `arearesetter.highlight` | op | Highlight areas with particles |

## How to Build

```bash
./gradlew build
```

Output: `build/libs/AreaResetter-<version>.jar`

## Developer API

AreaResetter exposes a public API so other plugins can query areas and trigger resets.

### Dependency (build.gradle)

```groovy
repositories {
    maven {
        url = uri('https://maven.pkg.github.com/zanexGHG/AreaResetter')
        credentials {
            username = project.findProperty('gpr.user') ?: System.getenv('GITHUB_ACTOR')
            password = project.findProperty('gpr.key')  ?: System.getenv('GITHUB_TOKEN')
        }
    }
}

dependencies {
    compileOnly 'dev.zanex:arearesetter:1.0.0'
}
```

### plugin.yml

```yaml
softdepend: [ AreaResetter ]
```

### Usage

```java
if(Bukkit.getPluginManager().isPluginEnabled("AreaResetter")) {
    AreaResetterAPI api = AreaResetterAPI.get();

    // Query
    boolean inside = api.isInsideAnyArea(player.getLocation());
    int pending = api.getChangeCount("spawn");

    // Reset
    api.resetArea("spawn").thenAccept(count -> getLogger().info("Restored " + count + " block(s)."));
}
```

See `AreaResetterAPI` Javadoc for the full surface area.

## License

AreaResetter is licensed under the AreaResetter Public License v1.0, a GPLv3-based custom license.

You may use, modify, and redistribute AreaResetter under the license terms, but you may not use it on Pay2Win Minecraft servers. A Pay2Win server is one where players can pay real money, directly or indirectly, for gameplay advantages over other players, including through paid currencies, gems, coins, crate keys, ranks, kits, commands, or similar systems.

Cosmetic-only monetization and lobby-only perks such as `/fly` in a non-gameplay lobby are allowed same as any other non gameplay impacting payable feature.

## Contribute
If you want to contribute, please create a PR to the development branch. It will be looked at and rebased or merged if it gets approved.
For any questions or suggestions, feel free to open an issue.

## Additional credits
- **Co-Authored** in CodeWithMe by Fynn.
- **Comments**, **JavaDocs** and **Documentation** by Claude-Code.