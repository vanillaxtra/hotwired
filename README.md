# Hotwired

Reload, update, load and unload plugins while a Paper server is running.
When a swap isn't safe, it says so and leaves it for the next restart.

Needs Paper 1.21.11 or newer (tested on 1.21.11 and 26.3) and Java 21+.
It runs ordinary Spigot and Bukkit plugins, but the server itself must be Paper, not Spigot.

## Install
Put the jar in `plugins/` and restart once. Then use `/hotwired` (alias `/hw`).

## Commands
Permission: `hotwired.admin` (default op). Loading a jar runs its code, so give it out carefully.

| Command | What it does |
|---|---|
| `/hw` or `/hotwire` | Menu with buttons (in game) or list (console) |
| `/hw chest` | The older chest menu. Clients before 1.21.6 get it automatically |
| `/hw info <plugin>` | Whether it can be swapped, and what reloads with it |
| `/hw reload <plugin>` | Unload and load it again, with everything that depends on it |
| `/hw reload` | Re-read Hotwired's own config |
| `/hw apply [plugin]` | Swap in jars waiting in `plugins/update/` |
| `/hw unload <plugin>` | Stop it until the next restart |
| `/hw disable <plugin>` | Stop it and keep it off (renames the jar to `.jar.disabled`) |
| `/hw load <name>` / `enable` | Start a jar that isn't running |
| `/hw check` | Look for newer versions on Modrinth (matched by file hash) |
| `/hw update <plugin>` | Download that update and apply it |
| `/hw undo <plugin>` | Go back to the version you had before the last change. Again returns to the newer one |
| `/hw find <text>` | Search Modrinth, with suggestions as you type |
| `/hw install <modrinth-slug> [version]` | Download a new plugin and what it requires, and load them |

## The menu
`/hotwire` opens real buttons, no client mod needed. The first screen shows how many plugins run, how many have
updates, and what changed last.
- **My plugins:** reload, update, change version, go back to the last one, stop or turn off.
- **Get plugins:** popular ones from Modrinth, by category or search. You see what an install brings in before you agree.
- **History:** the last changes, also in `plugins/Hotwired/history.log`.

The game only sends a menu's search box when you press a button, so for results while you type use `/hw find`.
Installing can be turned off with `modrinth.allow-install` in `config.yml`.

## Updating a plugin
Drop the new jar in `plugins/update/` and run `/hw apply`. The old jar is kept in
`plugins/Hotwired/backups/`. If the new one fails to enable, or a plugin that
needs it does, the old one is put back.

For a minute after an update, Hotwired watches for errors from that plugin and the ones that restarted with it.
If there is one, admins get a message with an undo button.

## What the colours mean
- **Green:** tested, and reloads live.
- **Yellow:** tested, and reloads live but can log an error.
- **Red:** needs a restart.
- **White:** not tested yet. Point at "Why?" to see what was found in its jar.

Tests were done with one version of each plugin, so a newer one can behave differently. After a swap, Hotwired warns
if the old code is still in memory. That means restart when convenient.

## Limits
- A plugin already running doesn't hook a soft dependency loaded after it. `/hw reload` that plugin.
- Some plugins can't be swapped at all, and are restart-only by default (`restart-only` in `config.yml`).
  What was found with popular plugins is in `docs/sweep-bugs.md`.
- Plugins that keep their own references to another plugin, without declaring a dependency, keep the old one.
- A plugin's in-memory state is lost unless it saves it when disabled.
- A data reload runs after each change (`reload-data`), which can pause servers with large datapacks.
- New config keys from a Hotwired update are not written into your existing `config.yml`; defaults apply.

## Tested plugins
Each was loaded, used, reloaded, unloaded and loaded again on a running Paper 1.21.11 server with a player online.
"Works" means no errors and no old code left behind. It doesn't mean every feature was tried.

<!-- plugins:start -->
497 plugins. ✅ Works: 359, 🟡 Works, old code stays: 52, 🟡 Works, logs errors: 19, 🔴 Needs a restart: 23, ⚪ Doesn't run on the test server: 44.

| Plugin | From | Result | Note |
|---|---|---|---|
| ActionHealth | SpigotMC | ✅ Works |  |
| AdvancedBan | SpigotMC | ✅ Works |  |
| AdvancedPortals | Modrinth | ✅ Works |  |
| AdvancedRegionMarket | GitHub | ✅ Works |  |
| AdvancedReplay | SpigotMC | 🟡 Works, logs errors | Logs an error because ProtocolLib 5.4.0 doesn't fully support 1.21.11 |
| AdvancedServerList | Hangar | 🟡 Works, old code stays |  |
| AdvancedTeleport | SpigotMC | ✅ Works |  |
| ajAntiXray | SpigotMC | ✅ Works |  |
| ajLeaderboards | SpigotMC | ✅ Works |  |
| ajParkour | SpigotMC | ✅ Works |  |
| Akropolis | Hangar | ✅ Works |  |
| All-In-One-VeinMiner-TreeFeller | Modrinth | ✅ Works |  |
| AlwaysOnline | Modrinth | ⚪ Doesn't run on the test server | Only for servers in online mode; the test server is offline |
| AngelChest | SpigotMC | ✅ Works |  |
| AnimatedScoreboard | SpigotMC | ✅ Works |  |
| Anti-AutoTotem | Modrinth | 🔴 Needs a restart | Uses packetevents, which needs a restart |
| AntiCheatReplay | SpigotMC | ⚪ Doesn't run on the test server | Needs BetterReplay |
| AntiCreeper | SpigotMC | ✅ Works |  |
| AntiRedstoneClock-Remastered | Hangar | 🟡 Works, old code stays |  |
| AntiWorldFly | SpigotMC | ✅ Works |  |
| ArmoredElytra | SpigotMC | ✅ Works |  |
| ArmorHider | Modrinth | ✅ Works |  |
| ArmorStandEditor | Hangar | ✅ Works |  |
| ArmorStandTools | SpigotMC | ✅ Works |  |
| AttributeSwapFixer | Modrinth | ✅ Works |  |
| AuctionHouse | Modrinth | ✅ Works |  |
| AuraMobs | SpigotMC | ✅ Works |  |
| AuraSkills | Modrinth | 🟡 Works, old code stays |  |
| AuthMe | Modrinth | 🟡 Works, old code stays |  |
| AuthVH | SpigotMC | ✅ Works |  |
| AutoPickup | SpigotMC | ✅ Works |  |
| Autorank | SpigotMC | 🟡 Works, logs errors | Logs errors of its own about missing player files |
| AutoSmelt_LTS | SpigotMC | ✅ Works |  |
| AutoTreeChop | Modrinth | ✅ Works |  |
| AxGraves | Modrinth | ✅ Works |  |
| AxInventoryRestore | Hangar | 🟡 Works, old code stays |  |
| AxiomPaper | Modrinth | 🟡 Works, old code stays |  |
| AxTrade | Hangar | ✅ Works |  |
| Back | SpigotMC | ✅ Works |  |
| BackpackPlus | Modrinth | 🟡 Works, old code stays |  |
| BanItem | SpigotMC | ✅ Works |  |
| BankPlus | SpigotMC | ✅ Works |  |
| BattleLock | Hangar | ✅ Works |  |
| BeastWithdraw | SpigotMC | ✅ Works |  |
| BeautyQuests | SpigotMC | 🟡 Works, old code stays |  |
| BedWars | SpigotMC | ✅ Works |  |
| Bending | Hangar | 🟡 Works, old code stays |  |
| BentoBox | Hangar | 🟡 Works, old code stays |  |
| BentoBox-AOneBlock | Hangar | ⚪ Doesn't run on the test server | A BentoBox add-on: it goes in BentoBox's own folder |
| BentoBox-BSkyBlock | Hangar | 🟡 Works, old code stays |  |
| BetterChairs | Hangar | ✅ Works |  |
| BetterHud | Hangar | ✅ Works |  |
| BetterModel | Hangar | ✅ Works |  |
| BetterReplay | Modrinth | 🔴 Needs a restart | Uses packetevents, which needs a restart |
| BetterRTP | Hangar | ✅ Works |  |
| BetterStructures | Modrinth | ✅ Works |  |
| BetterTalismans | SpigotMC | ⚪ Doesn't run on the test server | Needs the NBTAPI plugin |
| BetterTeams | SpigotMC | ✅ Works |  |
| BigDoors | SpigotMC | ✅ Works |  |
| BlissGems | Modrinth | ✅ Works |  |
| BlockLocker | SpigotMC | ✅ Works |  |
| BlockParticles | Modrinth | 🟡 Works, old code stays |  |
| BlockRegen | SpigotMC | ✅ Works |  |
| BlueMap | Modrinth | 🟡 Works, logs errors | Needs its download accepted in core.conf; logs an error if stopped while loading |
| BlueSlimeCore | Hangar | ✅ Works |  |
| Bolt | Hangar | ✅ Works |  |
| Bookshelf | Hangar | ✅ Works |  |
| BottledExp | SpigotMC | ✅ Works |  |
| BreweryX | Hangar | ✅ Works |  |
| Brutal_Nightmare_-_Insane_Difficulty | Modrinth | ✅ Works |  |
| BuildBattle | SpigotMC | ✅ Works |  |
| BuildPaste | Modrinth | ✅ Works |  |
| CalcMod | Modrinth | ✅ Works |  |
| CarbonChat | Hangar | ✅ Works |  |
| Carz | SpigotMC | ✅ Works |  |
| CataMines | SpigotMC | ✅ Works |  |
| CatoAPI | Modrinth | ⚪ Doesn't run on the test server | Fails on a normal start of the test server too |
| CCTV | SpigotMC | ✅ Works |  |
| Challenges | SpigotMC | ✅ Works |  |
| Characters | Hangar | 🔴 Needs a restart | Adds to the game's registries, which only works while the server starts |
| ChatColor2 | SpigotMC | ✅ Works |  |
| ChatControlPlugin | Hangar | ✅ Works |  |
| ChatEx | SpigotMC | ✅ Works |  |
| ChatFeelings | SpigotMC | 🟡 Works, old code stays |  |
| ChatItem | SpigotMC | ✅ Works |  |
| ChessCraft | Hangar | 🟡 Works, old code stays |  |
| ChestShop | SpigotMC | ✅ Works |  |
| ChestSort | SpigotMC | ✅ Works |  |
| chestsort-plus | Hangar | ✅ Works |  |
| ChromaTag | Hangar | ✅ Works |  |
| Chunksmith | Modrinth | ✅ Works |  |
| Chunky | Modrinth | ✅ Works |  |
| ChunkyBorder | Modrinth | ✅ Works |  |
| CitizensGUI | SpigotMC | ⚪ Doesn't run on the test server | Needs Citizens |
| ClansLite | Hangar | 🟡 Works, old code stays |  |
| ClearInventory | SpigotMC | ⚪ Doesn't run on the test server | The download is broken: its plugin.yml points to a class that isn't there |
| ClearLag | Modrinth | ✅ Works |  |
| ClearLagTimer | SpigotMC | ⚪ Doesn't run on the test server | Needs ClearLagg |
| ClickMobs | Modrinth | 🟡 Works, logs errors | Can't rewrite its language file on Windows while it is open |
| ClickTpa | SpigotMC | ✅ Works |  |
| ClickVillagers | Modrinth | ✅ Works |  |
| ClientID | Modrinth | ✅ Works |  |
| Clumps | Modrinth | ✅ Works |  |
| CMILib | SpigotMC | ✅ Works |  |
| Coins | SpigotMC | 🟡 Works, logs errors | Needs Vault and an economy plugin |
| CombatLog | Modrinth | ✅ Works |  |
| CombatPlus | SpigotMC | ✅ Works |  |
| CommandAPI | Hangar | 🔴 Needs a restart | Only works when it starts with the server |
| Commander | Hangar | ✅ Works |  |
| CommandPanels | Hangar | ✅ Works |  |
| CommandTimer | GitHub | ✅ Works |  |
| CommandWhitelist | Modrinth | ✅ Works |  |
| Concerto | Modrinth | ✅ Works |  |
| ConditionalEvents | SpigotMC | ✅ Works |  |
| Coordinates | Hangar | ✅ Works |  |
| CoreProtect | Modrinth | ✅ Works |  |
| CrackShot | SpigotMC | ✅ Works |  |
| CrazyAuctions | Modrinth | 🟡 Works, old code stays |  |
| CrazyCrates | Modrinth | ✅ Works |  |
| CrazyEnchantments | Modrinth | ✅ Works |  |
| CubeNex | SpigotMC | ✅ Works |  |
| CustomEnchantments3 | SpigotMC | ✅ Works |  |
| CustomItems | Modrinth | ✅ Works |  |
| CustomizablePlayerModels | Modrinth | ✅ Works |  |
| CustomJoinMessages | SpigotMC | ✅ Works |  |
| CustomOreGen | SpigotMC | ✅ Works |  |
| CustomRecipes | SpigotMC | ✅ Works |  |
| CustomStructures | SpigotMC | ✅ Works |  |
| DailyRewards | Modrinth | ✅ Works |  |
| DamageIndicator | Hangar | ✅ Works |  |
| DeathChest | SpigotMC | ✅ Works |  |
| DeathMessages | SpigotMC | ✅ Works |  |
| DecentHolograms | Modrinth | ✅ Works |  |
| DeluxeHub | SpigotMC | ✅ Works |  |
| DeluxeMenus | Modrinth | ✅ Works |  |
| DeluxeTags | SpigotMC | ✅ Works |  |
| DHSupport | Hangar | ✅ Works |  |
| DiceFurniture | SpigotMC | ⚪ Doesn't run on the test server | Needs FurnitureLib |
| DiscordRelay | Hangar | ✅ Works |  |
| DiscordSRV | Modrinth | ✅ Works |  |
| DonateCase | Modrinth | 🟡 Works, old code stays |  |
| DragonSlayer | SpigotMC | ✅ Works |  |
| DreamDisplays | Modrinth | 🟡 Works, old code stays |  |
| DropHead | Modrinth | ✅ Works |  |
| dtlTraders | SpigotMC | ⚪ Doesn't run on the test server | Needs Citizens |
| Duels | Modrinth | ✅ Works |  |
| DynamicShop | SpigotMC | ⚪ Doesn't run on the test server | Doesn't start on 1.21.11: it fails while reading item names |
| EasyArmorStands | Hangar | 🟡 Works, logs errors | Can log one error from its own background work after a reload |
| EasyPrefix | SpigotMC | ✅ Works |  |
| EconomyShopGUI | Modrinth | ✅ Works |  |
| Elevator | SpigotMC | ✅ Works |  |
| emotecraft | Modrinth | ✅ Works |  |
| EnchantGui | SpigotMC | ✅ Works |  |
| EnchantsSquared | SpigotMC | ✅ Works |  |
| EntityClearer | Modrinth | ✅ Works |  |
| EpicRename | SpigotMC | ✅ Works |  |
| Essentials | Modrinth | 🟡 Works, logs errors | Logs its own warning about reloads |
| EssentialsChat | Modrinth | ✅ Works |  |
| EssentialsKitGUI | SpigotMC | ✅ Works |  |
| EssentialsSpawn | Modrinth | ✅ Works |  |
| EssentialsWarpGUI | SpigotMC | ✅ Works |  |
| EternalCore | Hangar | ✅ Works |  |
| Eunomia | Modrinth | ✅ Works |  |
| ExcellentCrates | Modrinth | ⚪ Doesn't run on the test server | Needs packetevents or ProtocolLib for its holograms |
| ExcellentEnchants | Hangar | 🔴 Needs a restart | Adds to the game's registries, which only works while the server starts |
| ExecutableItems | Modrinth | ⚪ Doesn't run on the test server | Needs the SCore plugin |
| Factions | GitHub | ✅ Works |  |
| FakePlayerPlugin | Hangar | ✅ Works |  |
| FallenKingdom | SpigotMC | ✅ Works |  |
| FancyHolograms | Modrinth | ✅ Works |  |
| FancyNpcs | Modrinth | ✅ Works |  |
| FarmControl | SpigotMC | ✅ Works |  |
| FastAsyncWorldEdit | Modrinth | ✅ Works |  |
| FastCraft | SpigotMC | ✅ Works |  |
| FasterCrystals | Hangar | 🔴 Needs a restart | Uses packetevents, which needs a restart |
| FeatherMorph | Modrinth | 🟡 Works, logs errors | Says itself that it doesn't support reloads |
| FileCleaner | Hangar | ✅ Works |  |
| FokusAPI | Modrinth | ✅ Works |  |
| FrameDupe | SpigotMC | ✅ Works |  |
| FreedomChat | Modrinth | ✅ Works |  |
| FurnitureLib | Modrinth | ⚪ Doesn't run on the test server | Needs ProtocolLib |
| FurnitureMaker | SpigotMC | ⚪ Doesn't run on the test server | Needs FurnitureLib |
| GadgetsMenu | SpigotMC | ✅ Works |  |
| getCase | SpigotMC | ✅ Works |  |
| getClan | SpigotMC | 🟡 Works, old code stays |  |
| getCustomItem | SpigotMC | 🟡 Works, old code stays |  |
| Geyser-Spigot | Modrinth | ✅ Works |  |
| GeyserUpdater | Modrinth | 🟡 Works, old code stays |  |
| global_spectator_vc | Modrinth | ✅ Works |  |
| Graves | SpigotMC | ✅ Works |  |
| GraveStonesPlus | SpigotMC | 🟡 Works, logs errors | Logs an error of its own each time it is stopped |
| GriefPrevention | Modrinth | ✅ Works |  |
| GrimAC | Modrinth | 🟡 Works, logs errors | Logs an error if stopped while still saving |
| GroupManager | SpigotMC | 🟡 Works, old code stays |  |
| GSit | Modrinth | 🟡 Works, old code stays |  |
| GUIShop | Modrinth | 🟡 Works, logs errors | Logs an error of its own when stopped |
| GWarp | SpigotMC | ✅ Works |  |
| HamsterAPI | Modrinth | ✅ Works |  |
| HeadDB | SpigotMC | ⚪ Doesn't run on the test server | Needs Paper 26.1.2 or newer |
| headpats-sync-plugin | Modrinth | ✅ Works |  |
| HeadsPluginAPI | GitHub | 🟡 Works, logs errors | Logs database errors if stopped while it is still downloading heads |
| HeadsPlus | SpigotMC | ✅ Works |  |
| HoloMobHealth | Hangar | 🟡 Works, old code stays |  |
| HuskHomes | Modrinth | ✅ Works |  |
| iDisguise | SpigotMC | ✅ Works |  |
| ImageFrame | Modrinth | ✅ Works |  |
| Images | SpigotMC | ✅ Works |  |
| InfernalMobs | SpigotMC | ✅ Works |  |
| Infuse | Modrinth | ✅ Works |  |
| InstantRestock | Modrinth | ✅ Works |  |
| InstaRestock | Modrinth | ✅ Works |  |
| InteractionVisualizer | Hangar | ✅ Works |  |
| InteractiveChat | Modrinth | ⚪ Doesn't run on the test server | Needs ProtocolLib |
| InteractiveChatDiscordSrvAddon | Hangar | ⚪ Doesn't run on the test server | Needs InteractiveChat and DiscordSRV |
| InventoryRollbackPlus | Modrinth | ✅ Works |  |
| InvisibleItemFrames | SpigotMC | ✅ Works |  |
| Invsee | Modrinth | ✅ Works |  |
| InvSeePlusPlus | Modrinth | ✅ Works |  |
| IridiumSkyblock | SpigotMC | 🔴 Needs a restart | Generates its own worlds |
| ItemEdit | Modrinth | ✅ Works |  |
| ItemEditor | SpigotMC | ✅ Works |  |
| ItemJoin | Modrinth | ✅ Works |  |
| ItemTag | Modrinth | ✅ Works |  |
| Jetpacks | Hangar | ⚪ Doesn't run on the test server | Needs Nova |
| Jobs | SpigotMC | ✅ Works |  |
| JukeBox | SpigotMC | ✅ Works |  |
| JumpPads | SpigotMC | ✅ Works |  |
| JustEnoughRecipes | Hangar | ✅ Works |  |
| JustTPA | Modrinth | ✅ Works |  |
| KeepChunks | SpigotMC | ✅ Works |  |
| KGenerators | SpigotMC | ✅ Works |  |
| KitPvP | SpigotMC | ✅ Works |  |
| Kryptonite | Hangar | 🔴 Needs a restart | Detects a reload and refuses to start |
| LagFixer | Modrinth | ✅ Works |  |
| LeashablePlayers | Modrinth | ✅ Works |  |
| LegacyFreecam | Modrinth | ✅ Works |  |
| LetMeDespawn | Modrinth | ✅ Works |  |
| LevelledMobs | Hangar | ✅ Works |  |
| LibertyBans | Hangar | 🟡 Works, old code stays |  |
| LibsDisguises | SpigotMC | 🔴 Needs a restart | Says it can't handle reloads; restart instead |
| LifeSteal | Modrinth | ✅ Works |  |
| LifestealPlusPlus | Modrinth | ✅ Works |  |
| LifeStealZ | Modrinth | ✅ Works |  |
| LiveKit | SpigotMC | 🟡 Works, old code stays |  |
| LodServerSupport | Modrinth | ✅ Works |  |
| loginPassword | Hangar | 🔴 Needs a restart | Adds to the game's registries, which only works while the server starts |
| LoginSecurity | SpigotMC | ✅ Works |  |
| Logistics | Hangar | ⚪ Doesn't run on the test server | Needs Nova |
| LoneLibs | GitHub | ✅ Works |  |
| LootChest | SpigotMC | ✅ Works |  |
| Lottery | SpigotMC | ✅ Works |  |
| LPC | SpigotMC | ✅ Works |  |
| LuckPerms | Modrinth | 🟡 Works, old code stays |  |
| LuckTab | SpigotMC | ✅ Works |  |
| LumberJack | SpigotMC | ✅ Works |  |
| LWC | SpigotMC | ⚪ Doesn't run on the test server | This version is for Minecraft 26.1 and newer |
| Machines | Hangar | ⚪ Doesn't run on the test server | Needs Nova |
| magnetic | Modrinth | 🔴 Needs a restart | Adds to the game's registries, which only works while the server starts |
| Maintenance | GitHub | ⚪ Doesn't run on the test server | This version doesn't start on 1.21.11 |
| MaintenanceAddon | Hangar | ✅ Works |  |
| Manhunt | SpigotMC | ✅ Works |  |
| ManhuntPlus | SpigotMC | ✅ Works |  |
| MapEngine | Hangar | ✅ Works |  |
| mclogs | Modrinth | ✅ Works |  |
| MCPets | SpigotMC | ⚪ Doesn't run on the test server | Needs ModelEngine or BetterModel |
| MedievalFactions | GitHub | ✅ Works |  |
| MineableSpawners | SpigotMC | ✅ Works |  |
| Minepacks | SpigotMC | ✅ Works |  |
| MinerTrack | Modrinth | ✅ Works |  |
| MinetopiaSDB | SpigotMC | ✅ Works |  |
| MiniMOTD | Modrinth | ✅ Works |  |
| MoarBows | SpigotMC | ✅ Works |  |
| MobArena | SpigotMC | ✅ Works |  |
| MoneyFromMobs | SpigotMC | ✅ Works |  |
| MonkeyLib538 | Modrinth | ✅ Works |  |
| MoreOres | SpigotMC | ⚪ Doesn't run on the test server | Doesn't support 1.21.11 |
| Morphy | SpigotMC | 🔴 Needs a restart | Uses LibsDisguises, which needs a restart |
| MTVehicles | SpigotMC | ✅ Works |  |
| Multiverse-Core | Modrinth | ✅ Works |  |
| Multiverse-Inventories | Modrinth | 🟡 Works, old code stays |  |
| Multiverse-NetherPortals | Hangar | 🟡 Works, old code stays |  |
| Multiverse-Portals | Hangar | 🟡 Works, old code stays |  |
| Multiverse-SignPortals | Hangar | ✅ Works |  |
| MurderMystery | SpigotMC | ✅ Works |  |
| My_Worlds | SpigotMC | ✅ Works |  |
| MyCommand | SpigotMC | ✅ Works |  |
| MyPet | Modrinth | 🟡 Works, old code stays |  |
| MySpawn | SpigotMC | ✅ Works |  |
| MythicLib | SpigotMC | ⚪ Doesn't run on the test server | This version (1.7) is too old for 1.21.11 |
| MythicMobs | Modrinth | ✅ Works |  |
| NameColor | Hangar | ✅ Works |  |
| NBTAPI | Modrinth | ✅ Works |  |
| Networks | Hangar | ✅ Works |  |
| NexusAuctionHouse | Modrinth | ⚪ Doesn't run on the test server | Needs the NexusCore plugin |
| NexusCore | Modrinth | ✅ Works |  |
| NickAPI | SpigotMC | ✅ Works |  |
| nightcore | Modrinth | 🟡 Works, old code stays |  |
| NMinimap | Hangar | ⚪ Doesn't run on the test server | Needs the AnvilORM plugin |
| NoChatReports | Modrinth | ⚪ Doesn't run on the test server | Stops with an error of its own while starting |
| NoPlugins | SpigotMC | ✅ Works |  |
| NoteBlockAPI | SpigotMC | ✅ Works |  |
| ntdLuckyBlock | SpigotMC | ✅ Works |  |
| OldCombatMechanics | GitHub | 🟡 Works, old code stays |  |
| Oneblock | Modrinth | ✅ Works |  |
| OneMace | Modrinth | ✅ Works |  |
| OnePlayerSleep | Modrinth | ✅ Works |  |
| OpeNLogin | Modrinth | ✅ Works |  |
| OrbitalRailgun | Modrinth | ✅ Works |  |
| OrbitalStrikeCannon | Modrinth | ✅ Works |  |
| Orebfuscator | Modrinth | ✅ Works |  |
| Origins-Reborn | Modrinth | ✅ Works |  |
| Otherside | Hangar | ✅ Works |  |
| packetevents | Modrinth | 🔴 Needs a restart | Can't start while players are online |
| Parkour | SpigotMC | ✅ Works |  |
| Parties | SpigotMC | 🟡 Works, old code stays |  |
| Passky | Hangar | ✅ Works |  |
| PatPatPlugin | Modrinth | ✅ Works |  |
| PerWorldPlugins | Modrinth | 🟡 Works, old code stays |  |
| PhoenixCratesLite | SpigotMC | ✅ Works |  |
| PingDisplay | Hangar | ✅ Works |  |
| PixelMOTD | SpigotMC | ✅ Works |  |
| Pl-Hide-Free | SpigotMC | ✅ Works |  |
| Pl3xMap | Modrinth | 🟡 Works, old code stays |  |
| PlaceholderAPI | Modrinth | 🟡 Works, old code stays |  |
| Plan | GitHub | 🟡 Works, old code stays |  |
| PlasmoVoice | Modrinth | 🟡 Works, logs errors | Couldn't download its language files |
| PlayerAuctions | SpigotMC | ✅ Works |  |
| PlayerCorpses | Modrinth | ✅ Works |  |
| PlayerKits2 | Modrinth | ✅ Works |  |
| PlayerParticles | SpigotMC | ✅ Works |  |
| PlayerPoints | SpigotMC | ✅ Works |  |
| PlayerReport | SpigotMC | ✅ Works |  |
| PlayerTimeLimit | SpigotMC | ✅ Works |  |
| PluginPortal | Hangar | ✅ Works |  |
| PlugManX | Modrinth | ✅ Works |  |
| PortalGun | SpigotMC | ✅ Works |  |
| PowerGems | Modrinth | 🟡 Works, old code stays |  |
| PrefiX | SpigotMC | ✅ Works |  |
| Prison | SpigotMC | 🟡 Works, old code stays |  |
| ProAntiTab | Hangar | ✅ Works |  |
| ProjectKorra | GitHub | ✅ Works |  |
| Protect | Hangar | 🟡 Works, logs errors | Logs an error of its own until an area is set up |
| ProtocolLib | GitHub | ✅ Works |  |
| pv-addon-groups | Modrinth | 🟡 Works, logs errors | Needs Plasmo Voice reloaded with it; it can't register twice |
| pv-addon-sculk | Modrinth | ✅ Works |  |
| pvparena | SpigotMC | ✅ Works |  |
| PvPLevels | SpigotMC | ✅ Works |  |
| PvPManager | SpigotMC | ✅ Works |  |
| QualityArmory | SpigotMC | ✅ Works |  |
| Quests | SpigotMC | ✅ Works |  |
| QuickShop-Hikari | Modrinth | ✅ Works |  |
| RankGrantPlus | SpigotMC | ⚪ Doesn't run on the test server | This version is for Minecraft 26.4.1 and newer |
| Reactify | Modrinth | ✅ Works |  |
| RealisticSurvival | SpigotMC | ✅ Works |  |
| RealMines | SpigotMC | ✅ Works |  |
| RealScoreboard | SpigotMC | ✅ Works |  |
| RedProtect | SpigotMC | ✅ Works |  |
| RegionName | SpigotMC | ✅ Works |  |
| RegisterPlus | SpigotMC | ✅ Works |  |
| RewardPro | SpigotMC | ✅ Works |  |
| RHSignItem | Hangar | ✅ Works |  |
| RoseStacker | SpigotMC | ✅ Works |  |
| RPGItems | SpigotMC | ⚪ Doesn't run on the test server | Needs NyaaCore |
| SayanVanish | Hangar | 🟡 Works, old code stays |  |
| SCore | Modrinth | ✅ Works |  |
| Sentinel | SpigotMC | ⚪ Doesn't run on the test server | Needs Citizens |
| ServerRedirect | Modrinth | ✅ Works |  |
| ServersNPC | SpigotMC | ✅ Works |  |
| SetHome | Modrinth | ✅ Works |  |
| SetSpawn | SpigotMC | ✅ Works |  |
| ShopGUIPlus-SellGUI | SpigotMC | ⚪ Doesn't run on the test server | Needs ShopGUIPlus |
| ShopkeepersAddon | Modrinth | ⚪ Doesn't run on the test server | Needs Shopkeepers |
| ShulkerPacks | SpigotMC | ✅ Works |  |
| SignColors | GitHub | ⚪ Doesn't run on the test server | This version is for Minecraft 26.3 and newer |
| SignShop | SpigotMC | ✅ Works |  |
| SilkSpawners | SpigotMC | ⚪ Doesn't run on the test server | This version doesn't support 1.21.11 |
| SilkSpawners_v2 | SpigotMC | ✅ Works |  |
| Simple_RTP | Modrinth | ✅ Works |  |
| Simple_Upgrades | Hangar | ⚪ Doesn't run on the test server | Needs Nova |
| SimpleClaimSystem | SpigotMC | ✅ Works |  |
| SimpleHome | Hangar | ✅ Works |  |
| SimpleLifesteal | Hangar | ✅ Works |  |
| SimpleLogin | Modrinth | ✅ Works |  |
| SimplePets | Hangar | 🟡 Works, old code stays |  |
| SimpleRevive | Modrinth | ✅ Works |  |
| SimpleRTP | SpigotMC | ✅ Works |  |
| SimpleScore | SpigotMC | ✅ Works |  |
| simpletpa | Modrinth | ✅ Works |  |
| SimpleVoice-Geyser | Modrinth | ✅ Works |  |
| Sit | Modrinth | ✅ Works |  |
| SkBee | Modrinth | 🟡 Works, old code stays |  |
| SkinsRestorer | Modrinth | 🟡 Works, logs errors | Says itself that it doesn't support reloads |
| SkippyPearls | Modrinth | ✅ Works |  |
| SkQuery | GitHub | 🟡 Works, old code stays |  |
| Skript | Modrinth | 🟡 Works, old code stays |  |
| Skulls | SpigotMC | 🟡 Works, old code stays |  |
| sleep-most | SpigotMC | ✅ Works |  |
| SleepFixer | SpigotMC | ✅ Works |  |
| SmartSpawner | Modrinth | ✅ Works |  |
| SmoothTimber | SpigotMC | ✅ Works |  |
| spark | SpigotMC | ⚪ Doesn't run on the test server | Already built into Paper, so the server skips the plugin |
| Spawn | Hangar | ✅ Works |  |
| SpawnerMeta | SpigotMC | ✅ Works |  |
| Spawntp | SpigotMC | ✅ Works |  |
| SpigotBoard | SpigotMC | ⚪ Doesn't run on the test server | Its name has characters Paper doesn't accept |
| squaremap | Modrinth | ✅ Works |  |
| squidserversitems | Modrinth | ✅ Works |  |
| StandOnTheLetter | Modrinth | ✅ Works |  |
| SternalBoard | SpigotMC | ✅ Works |  |
| StormCode-Anarchia-Items | SpigotMC | ✅ Works |  |
| STORMSZAFKA | SpigotMC | ✅ Works |  |
| Streamotes | Modrinth | ✅ Works |  |
| StringDupersReturn | Modrinth | ✅ Works |  |
| SubtitleMod | Modrinth | ⚪ Doesn't run on the test server | Needs CatoAPI |
| SuperEnchants | Hangar | ✅ Works |  |
| Superheroes | Modrinth | 🟡 Works, old code stays |  |
| SuperLobby | SpigotMC | ✅ Works |  |
| SuperVanish | SpigotMC | ✅ Works |  |
| SwingingLanterns | Modrinth | ✅ Works |  |
| TAB | Modrinth | ✅ Works |  |
| TabTPS | Modrinth | ✅ Works |  |
| TakeItOutPlugin | Modrinth | ✅ Works |  |
| TerraformGenerator | SpigotMC | ✅ Works |  |
| TheBridge | SpigotMC | ✅ Works |  |
| Themis | SpigotMC | 🔴 Needs a restart | Can't start while players are online |
| TheNewEconomy | SpigotMC | ✅ Works |  |
| ThrowableFireballs | GitHub | ✅ Works |  |
| Timber | Modrinth | ✅ Works |  |
| Timberella | Hangar | ✅ Works |  |
| TNTRun_reloaded | SpigotMC | ✅ Works |  |
| ToolStats | Hangar | 🟡 Works, logs errors | Its update check can log one error right after a reload |
| TPA | Modrinth | ✅ Works |  |
| tps-hud | Modrinth | ✅ Works |  |
| TradeCycle | Hangar | ✅ Works |  |
| TradeSystem | SpigotMC | ⚪ Doesn't run on the test server | Doesn't support 1.21.11 |
| Train_Carts | SpigotMC | ✅ Works |  |
| TreeAssist | SpigotMC | ✅ Works |  |
| TreeCapitator | Modrinth | ✅ Works |  |
| TreeForce | Hangar | ✅ Works |  |
| TrollBoss | SpigotMC | ✅ Works |  |
| TrollV4 | Hangar | ✅ Works |  |
| Tweaks | Hangar | ✅ Works |  |
| Typewriter | Modrinth | 🔴 Needs a restart | Uses packetevents, which needs a restart |
| UberEnchant | Modrinth | ✅ Works |  |
| UltimateAntiBot | GitHub | ✅ Works |  |
| UltimateAutoRestart | SpigotMC | ✅ Works |  |
| UltimateHomes | SpigotMC | ✅ Works |  |
| UltimateShop | Hangar | ✅ Works |  |
| UltimateTeams | Modrinth | ✅ Works |  |
| UltraCosmetics | SpigotMC | ✅ Works |  |
| UltraSetHome | SpigotMC | ✅ Works |  |
| URLCustomDiscs | Modrinth | 🔴 Needs a restart | Adds to the game's registries, which only works while the server starts |
| UTitleAuth | SpigotMC | ✅ Works |  |
| Vanilla_Hammers | Hangar | ⚪ Doesn't run on the test server | Needs Nova |
| Vanish | Modrinth | ✅ Works |  |
| Vault | Modrinth | 🟡 Works, old code stays |  |
| Veinminer | Modrinth | 🟡 Works, old code stays |  |
| Veinminer_Enchantment | Modrinth | ✅ Works |  |
| VelocityGuard | Hangar | ✅ Works |  |
| VentureChat | SpigotMC | ✅ Works |  |
| VexBot | Modrinth | ✅ Works |  |
| ViaAprilFools | Hangar | 🔴 Needs a restart | Uses ViaBackwards, which needs a restart |
| ViaBackwards | Modrinth | 🔴 Needs a restart | Needs ViaVersion to start with it |
| ViaRewind | Modrinth | 🔴 Needs a restart | Uses ViaBackwards, which needs a restart |
| ViaRewind-Legacy-Support | Hangar | 🔴 Needs a restart | Uses ViaRewind, which needs a restart |
| ViaVersion | Modrinth | 🟡 Works, logs errors | Warns about reloads; restart instead |
| ViaVersionStatus | Modrinth | ✅ Works |  |
| VillagerInABukkit | Modrinth | ✅ Works |  |
| VillagerMarket | SpigotMC | ✅ Works |  |
| Vivecraft-Spigot-Extension | SpigotMC | ✅ Works |  |
| voicechat | Modrinth | 🟡 Works, logs errors | Says itself that it doesn't support reloads; restart instead |
| voicechat-discord | Modrinth | 🔴 Needs a restart | Its native library can only be loaded once per server start |
| voicemessages | Modrinth | ✅ Works |  |
| VoidGen | Modrinth | ✅ Works |  |
| VoidWorldGenerator | Hangar | ✅ Works |  |
| VotingPlugin | SpigotMC | ✅ Works |  |
| Vouchers | SpigotMC | ✅ Works |  |
| VoxelMap | Modrinth | ✅ Works |  |
| VoxyServerSide | Modrinth | ✅ Works |  |
| WarpSystem | SpigotMC | ⚪ Doesn't run on the test server | Doesn't support 1.21.11 |
| Waypoints | Modrinth | ✅ Works |  |
| Waystones | SpigotMC | ✅ Works |  |
| WeaponMaster | Hangar | 🔴 Needs a restart | Its recipes can't be registered twice |
| webcam | Modrinth | 🟡 Works, old code stays |  |
| WildRTP | Modrinth | ✅ Works |  |
| WorldEdit | Modrinth | ✅ Works |  |
| WorldEditSelectionVisualizer | Modrinth | ✅ Works |  |
| WorldEditSUI | GitHub | 🟡 Works, old code stays |  |
| WorldGuard | Modrinth | ✅ Works |  |
| WorldGuardExtraFlagsPlus | Hangar | 🟡 Works, old code stays |  |
| WorldGuardRegionProtect | SpigotMC | ⚪ Doesn't run on the test server | This version is for Minecraft 26.1 and newer |
| Worlds | Hangar | ✅ Works |  |
| xTokenSMP | Modrinth | ✅ Works |  |
| ZeroInventoryProblems | Hangar | ✅ Works |  |
| zMenu | SpigotMC | ✅ Works |  |
| ZNPCsPlus | GitHub | 🔴 Needs a restart | Can't start while players are online |
| ZombieApocalypse | SpigotMC | ✅ Works |  |
<!-- plugins:end -->

## Build
```
gradle build
```
The jar is in `build/libs/`.
