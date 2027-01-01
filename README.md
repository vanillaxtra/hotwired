![Hotwired](https://raw.githubusercontent.com/vanillaxtra/hotwired/refs/heads/main/assets/banner.png)

![Version](https://img.shields.io/badge/version-1.0.0-E60C00.svg)
![Platform](https://img.shields.io/badge/Paper-1.21.11%2B-5A5A5A.svg)
![Java](https://img.shields.io/badge/Java-21%2B-orange.svg)
![License](https://img.shields.io/badge/license-MIT-blue.svg)

**Install, update, reload and remove plugins without restarting your server.** Type `/hotwire` and do it all from a menu in the game. Players don't need a mod.

![The main menu](https://raw.githubusercontent.com/vanillaxtra/hotwired/refs/heads/main/assets/home.png)

---

# Get plugins without leaving the game

Browse the most popular plugins on Modrinth, pick a category, or search by name. Ones you already have get a green tick.

![Popular plugins with their download counts](https://raw.githubusercontent.com/vanillaxtra/hotwired/refs/heads/main/assets/browse.png)

* **See what you get first:** every page shows the version, the author and anything else it has to install
* **Pick any version:** choose an older one before installing, or switch later
* **Search as you type:** `/hw find` shows results with every key
* **Checked downloads:** each file has to match Modrinth's checksum before it is used

![The page of a plugin, with its install button](https://raw.githubusercontent.com/vanillaxtra/hotwired/refs/heads/main/assets/install.png)

---

# Update without the risk

* **Bad updates are undone:** if the new version doesn't start, or stops a plugin that needs it, the old one is put back by itself
* **Go back in one click:** the version you had before is always one button away
* **Watches for errors:** if a plugin logs an error in the first minute after an update, admins get a message with an undo button
* **Nothing is lost:** old jars are kept in `plugins/Hotwired/backups/`

![A plugin's page, with the button to go back to the last version](https://raw.githubusercontent.com/vanillaxtra/hotwired/refs/heads/main/assets/manage.png)

Have a jar of your own? Drop it in `plugins/update/` and run `/hw apply`.

---

# Know before you reload

We tested **497 plugins**, and the menu shows you the result for each one:

![Installed plugins, coloured by how they did in the tests](https://raw.githubusercontent.com/vanillaxtra/hotwired/refs/heads/main/assets/plugins.png)

* **Green:** reloads live
* **Yellow:** reloads live, but can log an error
* **Red:** needs a restart
* **White:** not tested yet. Point at **Why?** on its page to see what was found in the jar

Tests used one version of each plugin, so a newer one can behave differently.

---

# Also included

| | |
|---|---|
| **History** | See what changed and when, in the menu or in `plugins/Hotwired/history.log` |
| **Dependencies** | Plugins that need each other restart together, in the right order |
| **Cleanup** | Removes the commands, permissions, recipes, boss bars and threads a plugin leaves behind |
| **Memory check** | Tells you if old code is still in memory after a change |
| **Paper plugins** | Loads `paper-plugin.yml` plugins too, which Paper normally refuses while running |
| **Old clients** | Players before 1.21.6 get a chest menu instead |

---

# Get started

1. Put the jar in `plugins/` and restart once.
2. Type `/hotwire`.

---

## Commands

All start with `/hotwired`, `/hotwire` or `/hw`.

| Command | Description |
|---------|-------------|
| *(nothing)* | Open the menu, or list the plugins in the console |
| `find <text>` | Search Modrinth, with suggestions as you type |
| `install <modrinth-slug> [version]` | Download a plugin and what it needs, and load them |
| `check` | Look for newer versions on Modrinth |
| `update <plugin>` | Download that update and apply it |
| `undo <plugin>` | Go back to the version you had before the last change. Again returns to the newer one |
| `reload <plugin>` | Reload it, with everything that depends on it |
| `apply [plugin]` | Swap in jars waiting in `plugins/update/` |
| `unload <plugin>` | Stop it until the next restart |
| `disable <plugin>` | Stop it and keep it off |
| `load <name>` | Start a jar that isn't running |
| `info <plugin>` | See if it can be swapped, and what reloads with it |
| `list`, `chest` | List the plugins, or open the chest menu |
| `reload` | Reload Hotwired's own config |

---

## Permissions

| Permission | Default | Description |
|------------|---------|-------------|
| `hotwired.admin` | OP | Use the menu and every command. Loading a jar runs its code, so only give this to people you trust |

---

## Good to know

* **Not every plugin can do this.** Ones that add enchantments or make their own worlds need a restart. Hotwired won't swap the ones it knows are unsafe. Edit `restart-only` in `config.yml` to add your own.
* **Keep backups.** Try big changes on a test server first.
* **It can pause the server for a moment.** Each change reloads datapacks, so large ones take longer. Turn this off with `reload-data: false`.
* **Unsaved data is lost** if a plugin doesn't save when it stops, just like with a restart that goes wrong.
* **Hooks need a reload.** A running plugin doesn't notice one you add later. Reload it and it will.
* **Privacy:** hashes of your plugin files are sent to modrinth.com to find updates. Turn this off with `modrinth.enabled: false`. To only stop installs, use `modrinth.allow-install: false`.
* **Needs Paper.** It runs Spigot and Bukkit plugins, but doesn't work on a Spigot server.

---

## Tested plugins

Each one was loaded, used, reloaded, unloaded and loaded again on a running Paper 1.21.11 server with a player online. "Works" means no errors and no old code left behind, not that every feature was tried.

<details>
<summary><b>Show all 497 plugins</b></summary>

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

</details>

---

## Build
```
gradle build
```
The jar is in `build/libs/`.
