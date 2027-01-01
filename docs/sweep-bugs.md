# Plugin sweep: bugs found while hotwiring

One plugin at a time on Paper 1.21.11 with a bot online: hot load, reload, unload, load again;
then a normal start, unload, load, reload. Harness: `tools/sweep/`.

## Hotwired bugs (fixed)

| Found with | Bug | Fix |
|---|---|---|
| ViaBackwards | reloading a pair enabled the dependency before the add-on had loaded | load all, then enable all |
| ViaBackwards | an add-on's tasks scheduled under another plugin kept running | cancel tasks by the code they run |
| ViaBackwards | **every hot-loaded plugin had `onLoad` called twice** (Paper already calls it) | removed the extra call |
| WorldEdit, Chunky | thread pools (often bStats) left running after disable kept the old plugin loaded | `Leftovers` shuts them down |
| Simple Voice Chat | the JDK keeps some stopped pools, which still pointed at the plugin's thread factory | replace the factory after shutdown |
| Simple Voice Chat | Paper keeps cancelled scheduler tasks until their due tick | remove them on unload |
| WorldEdit | help topic factories are never removed by Paper | remove them on unload |
| BlueMap | shared ForkJoin threads kept the plugin's loader as their context loader | reset it on unload |
| DiscordSRV | reading the plugin's data after disable threw and left it half unloaded | copy first; every cleanup step is independent |
| BlueMap | its own ForkJoin pool was left running | shut it down |
| BlueMap | delayed jobs stayed queued; Bukkit's scheduler kept the last task | drop delayed jobs; run an empty task |
| BlueMap | JVM shutdown hooks were left registered | remove them on unload |
| DiscordSRV | its command survived unload, owned by a different instance | match commands by plugin name |
| DiscordSRV | Paper's startup record of the plugin stayed (also listed by `/plugins`) | remove it on unload |
| ImageFrame | image codecs (and, likewise, database drivers and security providers) stayed registered with Java | deregister them on unload |
| LuckPerms | code in a loader nested inside the plugin's was not recognised as the plugin's | check the whole loader chain |
| ViaVersion | netty cached plugin classes on each network thread | drop those caches on unload |
| packetevents | hooks on the listening socket and close callbacks stayed; after a failed load, joining players hit `zip file closed` | remove them on unload |
| FastAsyncWorldEdit | a listener on Java's memory monitor stayed registered | remove it on unload |
| FastAsyncWorldEdit | player metadata stayed, so the reloaded copy threw `ClassCastException` | remove the plugin's metadata on unload |
| CoreProtect | first hot load froze the server ~20 s downloading its libraries | fetch them on a background thread first |
| VexBot | idle thread pools with no threads were never found, and Java's cleaner kept them | find them through the cleaner and stop them |
| VoxyServerSide | Paper's rewriter cached a handle to the plugin's private class loader | drop it on unload |
| mclogs | a config file watcher thread that ignores interrupts kept running | close what it waits on |
| LifeStealZ | an error tracker stayed installed as Java's default error handler | put the previous handler back |
| ChunkyBorder | its handlers stayed in Chunky's event system (called after unload, doubled by a reload) | remove an add-on's entries from its dependencies |
| LagFixer | its renderer stayed on in-game maps | remove the plugin's renderers on unload |
| SkinsRestorer, GrimAC, TabTPS | `ConcurrentModificationException` while Paper sent command lists | hold Paper's sending threads until the command tree is rebuilt, then send again |
| Multiverse-Inventories | Core kept the add-on's service container under its name, so it could not enable again | drop what a dependency filed under the add-on's name |
| Multiverse-Inventories | permissions registered from code stayed, so enabling again threw | collect the ones the plugin holds and remove them |
| Multiverse-Inventories | Core kept the add-on's class loader for translations | remove it with the add-on's other entries |
| Multiverse-Inventories | a bStats job in Core's pool kept the add-on | cancel that one job |
| QuickShop-Hikari | a `java.util.Timer` thread kept running | cancel its tasks and end the thread |
| QuickShop-Hikari | a filter stayed on a `java.util.logging` logger | remove it and restore the previous one |
| Orebfuscator | a Java Flight Recorder listener stayed registered | remove it |
| BetterRTP | its file log handler stayed on the logger after a reload | remove handlers whose formatter or filter is the plugin's, and close them |
| AlwaysOnline (any plugin without `api-version`) | first load froze the server ~14 s on Paper's legacy material setup | run that setup in the background before loading |
| TabTPS | a command list already built was sent in the middle of the unload | send those first, then hold |
| TabTPS | on a slow server the hold ended before commands were rebuilt | hold for up to a minute, not five seconds |
| GSit | cleanup stopped at a class whose optional dependency is missing | skip that class and go on |
| Skript, SkBee | Paper rewrote the jar on the main thread at first load (8 s on a busy machine) | rewrite it in the background first |
| all Paper plugins | refused, and the sweep counted that as a pass | load them through Paper's own loader; refusals now fail the sweep |
| GrimAC | replaced the server's list of listening sockets with its own class | put a plain list back on unload |
| TAB | its packet handler stayed in connected players' pipelines | remove the plugin's handlers on unload |
| squaremap | management (JMX) beans stayed registered | unregister them on unload |
| ImageFrame | every load ran a full datapack reload, stalling the server | only for plugins that register lifecycle events, and on the next tick |
| DiscordSRV | console log filters stayed on the server's logger | remove them on unload |
| DiscordSRV | queued jobs wrapped in JDK classes weren't recognised | unwrap them |
| DiscordSRV | a plugin that had disabled itself could not be unloaded | read its permissions from the jar |
| Geyser | per-thread caches on server threads held the plugin's objects | clear them on unload |

## Mass test, 2027-01-01 (497 plugins)

| Seen with | Bug | Fix |
|---|---|---|
| DiscordSRV, 6 others | a plugin that had switched itself off broke the cleanup of other plugins | its permissions are read safely |
| ProtectionStones, UltraSetHome, SkQuery | loaded after WorldGuard or Skript, too late to register | `start-together` restarts both |
| WorldGuardExtraFlags | its code was closed before WorldGuard had stopped | classes stay readable until the group has stopped |
| BeastWithdraw | downloads files while loading, and the watchdog killed the server | the watchdog is held during an operation |
| ItemJoin | maps were left with no renderer | the normal one is put back |
| CrazyCrates, emotecraft | permissions added from code were left behind | found by name in the jar |
| CommandAPI, EasyArmorStands | bootstrapper ran before its class access was set up | set it up first; CommandAPI still needs a restart |
| ExcellentEnchants, 5 others | seemed to load, without their registry entries | restart only |

## Plugin behaviour Hotwired can't fix

| Plugin | What happens | Cause |
|---|---|---|
| Simple Voice Chat | logs that it does not support reloads | its own check; restart-only by default |
| DiscordSRV | one load stalled the server 10 s (seen once) | inside Paper's remapper; loading is on the main thread |
| ViaBackwards, ViaRewind | can't be loaded while the server runs, not even by reloading ViaVersion | ViaVersion finishes setting up inside its own `onLoad` on a running server; restart-only by default, which also blocks reloading ViaVersion while they're installed |
| LuckPerms | old code can stay after unload | its watchdog thread (ends by itself) and its permission injection; restart-only by default |
| packetevents | fails to enable while players are online | its own limitation; restart-only by default |
| GrimAC | its bundled packetevents fails to start while players are online | its own limitation; restart-only by default |
| Multiverse-Inventories | old code stays, and `/mv` may still hold its subcommands after unload | registered deep inside Core's command framework; it does load, unload and reload |
| QuickShop-Hikari | first load can freeze the server for over 10 s | its own database setup in `onEnable` |
| ItemEdit | first load can freeze the server for over 10 s | writing its own config files in `onEnable` |
| EssentialsX and other soft dependents | a plugin already running does not hook one loaded after it (no Vault economy until Essentials is reloaded) | `softdepend` is only read when a plugin enables; `/hw reload` the dependent |
| AlwaysOnline | refuses to enable | switches itself off on offline-mode servers |
| GUIShop | errors while disabling | its `onDisable` needs packetevents, which it doesn't declare |
| ClickMobs | logs `Failed to deploy resource` on Windows | its own bug: also happens on a plain restart |
| Essentials | logs an error telling you not to reload when it is disabled on a running server | its own check; it otherwise reloads and unloads cleanly |
| SkinsRestorer | logs that reloading it is unsupported when loaded a second time | its own check, harmless to Hotwired |
| voicechat-discord | fails to enable again after unload | its native library can't load twice, and it stays registered inside Voice Chat; restart-only by default |
| Geyser | old code can stay after unload | native library (libdatachannel) holds a JNI global; flagged as careful, restart-only by default |
| WorldEdit | old code freed only when memory runs short | soft or weak caches, not a leak |
