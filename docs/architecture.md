# Architecture

Target: Paper API 1.21.11 (compile), Java 21 bytecode. Tested on Paper 1.21.11 and 26.3.

| Class | Job |
|---|---|
| `features/manage/Loader` | load or unload exactly one plugin and clean up what Paper leaves behind |
| `features/manage/PaperInternals` | the only reflection into the server |
| `features/manage/Operations` | dependency order, update swap, rollback, leak check |
| `features/manage/Leftovers` | what a plugin leaves running or registered with Java: threads, pools, timers, caches, hooks |
| `features/manage/Detach` | what an add-on leaves inside the plugins it depends on, and permissions added from code |
| `features/manage/LogHooks` | the plugin's filters and handlers on both logging systems |
| `features/manage/Jars` | reading jars and plugin folders |
| `features/manage/Analyzer` | risk rating from the jar |
| `features/manage/PaperPlugins` | loads `paper-plugin.yml` jars, which Paper refuses at runtime |
| `features/modrinth/Modrinth` | search, dependency lookup, hash-matched update check, verified download |
| `features/modrinth/Installer` | download all, then place, then load in order; shared by commands and menu |
| `features/manage/Tested` | results of real tests, from `tested.json` |
| `features/manage/History` | last changes, kept in `history.log` |
| `listeners/UpdateWatch` | a minute of error watching after an update, through Paper's `ServerExceptionEvent` |
| `listeners/FindCompleteListener` | live Modrinth search in `/hw find` suggestions, off the main thread |
| `features/gui/Look` | the menu's icons, colours and wording |
| `features/gui/Dialogs` | the main menu, in native dialogs |
| `features/gui/Menus` | the chest menu, for old clients and `/hw chest` |

Paper's `disablePlugin` already removes listeners, tasks, services, channels, chunk tickets and lifecycle
handlers, and closes the classloader. Hotwired removes the rest: plugin lists, commands, permissions,
recipes, boss bars, menus, serializable classes, and what the three cleanup classes above cover.
Every cleanup step is independent: one failing is logged and the rest still run.

## Order that matters
- A reload constructs every plugin in the group, then enables them, as a server start does.
- Bukkit's `loadPlugin` already calls `onLoad` on Paper. Never call it again.
- Paper sends command lists on two background threads. They are held while commands change.
- Before a load, the jar is rewritten, its libraries fetched and old material support set up in the background.
- Before unloading, commands already built for players are sent, then Paper's command threads are held.

- An unloaded plugin's classes stay readable (from a copy of its jar) for about two seconds, until its group has stopped and its threads are gone.
- Plugins in `start-together` (WorldGuard, Skript) restart with an add-on, because they only take add-ons while starting.
- Paper's watchdog is held off for up to five minutes during an operation; some plugins download files while loading.

## Paper plugins
Paper's runtime loader throws for them, but only after storing them. `PaperPlugins` steps over that one check, fills in
what was skipped, and lets Paper's own loader continue. Bootstrappers run too, but registries are frozen by then.
This depends on Paper's internals and can break with a Paper update.

## Dialog rules
- Every button checks the permission again and looks the plugin up by name.
- A button works once. Filters sent by the client are checked against the known lists.
- Slow work shows a waiting screen first; a cancelled one never pops back up.

## Finding a leak
`tools/sweep/sweep.py` dumps the heap when old code survives, and `LeakPath.java` prints what holds it.

Menus and leak checks hold plugin **names**, never `Plugin` objects, so Hotwired doesn't keep old code alive.

## Testing
`tools/sweep/quick.py` passes many plugins through servers that stay up; `report.py` turns the results into the README
table and the menu's `tested.json`, with plain reasons from `notes.json`. `sweep.py` is slower and finds leaks.
Servers are shared, so an error can come from an earlier plugin: check the jar named in the stack trace.
Findings are in `sweep-bugs.md`.
`tools/playtest/dialogs.js` covers the dialog menu (installs SkBee and Skript from Modrinth; remove them after.
Its error watch test needs the jars from `breaker/build.sh`).
`tools/playtest/playtest.js` covers the chest menu (needs Alpha and Beta from `chain/build.sh`).
`tools/playtest/rollback.js` covers updates that break themselves or a dependent, and undo (see `chain/build.sh`).
Commands, update, rollback and Modrinth update were run by hand over RCON on 2026-12-31, before the sweep.

Not tested: `auto-apply-updates`, a server with players mid-action, many large plugins running together.
