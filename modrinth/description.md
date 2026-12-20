# ArcShop

A configurable GUI shop for Paper / Spigot / Arclight **1.21+** with **dynamic market prices**, NPC buyers, sell zones and full support for **modded items** (Create and others). Everything is set up in-game with commands, with no file editing needed.

## Features

- **Category GUI shop**: players open `/shop` or right-click an NPC, pick a category and click an item.
- **Buy and sell**: LMB buy 1, Shift+LMB buy a full stack, RMB sell 1, Shift+RMB sell everything from the inventory. Each item has its own buy and sell price per piece (`-1` disables an action).
- **Dynamic market**: prices react to supply and demand with shortage, normal and surplus states. Untouched goods slowly become more expensive, mass selling lowers the price, and configurable limits keep the economy stable.
- **`/prices` view mode**: look up prices, market status, stock bar and a 24-hour price graph without buying anything. Shortage and surplus buttons show which goods are currently over- or under-priced.
- **Search**: `/shop search <query>` and `/prices search <query>` search all categories by item name, item ID (including modded IDs) or category name. Results are paginated and support the same buy/sell clicks as normal shop pages.
- **NPC buyers**: invulnerable villagers or wandering traders that stay in place and open the shop on right-click. Their profession, biome look, name and position can be changed with commands.
- **Portable Buyer and sell zones**: a special item for selling from anywhere inside configured sell zones — handy for aircraft, moving bases and Sable builds. It can sell a window of items, sell contents of a chest, or sell all accepted items directly from the player's inventory.
- **Modded items**: hold any item (NBT included) and run `/sa additem`. Works with modded items on Arclight as well as vanilla items with custom data.
- **Bilingual by default**: interface, item lore, messages and help are localized. English is the default language; Russian is included and can be enabled with `language: ru`.
- **Safe and configurable**: sell zones, container access checks, Portable Buyer owner binding, shop backups when an item cannot be loaded, and an admin diagnostics command.

## How players use it

1. Run `/shop` (aliases `/arcshop`, `/ashop`) or right-click a buyer NPC.
2. Choose a category.
3. Hover an item:
   - **Left click** — buy 1 piece.
   - **Shift + left click** — buy a stack.
   - **Right click** — sell 1 piece.
   - **Shift + right click** — sell all matching items from the inventory.
4. Run `/prices` (aliases `/price`, `/shopprices`) to browse prices and market charts without buying.

## Search

- `/shop search <query>` — open search results in normal shop mode.
- `/prices search <query>` — open search results in view-only price mode.
- Searches across all categories at once. Matches item display name, material name, namespaced ID (for example `minecraft:diamond` or a modded ID) and category name/id.
- Supports pagination and the same buy/sell controls as category pages.
- In view mode the result item lore shows its category, price status, stock bar and price chart.

## Dynamic market

- Base prices in `shop.yml` are **average prices**. The market moves the actual price up or down around that average.
- Players buying an item lower its virtual stock, creating **shortage** and raising the price.
- Players selling an item raise its stock, creating **surplus** and lowering the price.
- Untouched items slowly **drift** upward; surplus decays back toward normal over time.
- Prices are clamped by `market.min-multiplier` and `market.max-multiplier`, so the economy cannot collapse or explode.
- Prices are quoted per piece: buying or selling many items at once moves the price with each piece.
- `/prices` shows the current status (severe shortage, shortage, normal, surplus, severe surplus), stock bar and a price history sparkline.
- Market state is stored in `market.yml` and survives restarts.

## Portable Buyer, sell zones and sell windows

- Players obtain the **Portable Buyer** item via `/sa givesell [player]` (admins) or from the shop if added as a product.
- Right-click the air with it to open the **sell window**:
  - Put items into the top 45 slots and press **Sell**.
  - Or press **Sell from inventory** (hopper button): sells all items from the player's inventory that the shop accepts, leaves the window untouched and never sells the Portable Buyer itself.
  - Items left in the sell window are returned to the player when the window closes.
- Right-click a chest with the Portable Buyer to open a **chest sell preview**: it shows what the shop accepts, and confirming sells the accepted contents while the rest stays in the chest.
- Sell zones: `/sa zone add <radius>` creates a horizontal sell zone centered on the admin. `/sell` and the Portable Buyer work only inside zones while `sell.zones-only: true`.
- The Portable Buyer cannot be placed as a block, dropped, or stored in containers — it returns to its owner's inventory. It is bound to the first player who uses it.
- `sell.price-multiplier` (default `1.0`) can make zone/remote selling slightly cheaper than selling at an NPC.

## NPC buyers

- `/sa npc create <villager|trader> [name...]` spawns an NPC at your position.
- Right-click opens the shop. NPCs are invulnerable, silent, have no AI and do not move.
- Villagers can have a profession and biome look; wandering traders only use their own model.
- `/sa npc move`, `rename`, `remove`, `profession` and `biome` work on the NPC you are looking at (up to 30 blocks) or the nearest NPC within 5 blocks.

## Modded items

- Hold any item (including items with NBT/custom data) and run `/sa additem <category> <buy> [sell]`.
- `/sa additemid <category> <item> <buy> [sell]` adds an item by registry ID when the server knows that material.
- On Arclight, use the item-in-hand command for Forge/NeoForge items and items with custom data.
- If an item disappears after removing a mod, ArcShop skips it with a warning and creates a timestamped `shop.yml.bak-*` backup, so the rest of the shop still loads.

## Requirements

- **Paper, Spigot or Arclight 1.21+**, Java 21.
- [Vault](https://www.spigotmc.org/resources/vault.34315/) and an economy plugin such as EssentialsX. These are soft dependencies: the shop and `/prices` work without them, but buying and selling require an economy.
- No required plugin dependencies. The jar bundles no external libraries.

## Commands

### Player commands

| Command | Aliases | Permission | Description |
|---|---|---|---|
| `/shop` | `/arcshop`, `/ashop` | `arcshop.use` | Open the shop menu. |
| `/shop search <query>` | | `arcshop.use` | Search items by name, ID or category. |
| `/prices` | `/price`, `/shopprices` | `arcshop.prices` | Open the shop in view-only price mode. |
| `/prices search <query>` | | `arcshop.prices` | Search items in view-only price mode. |
| `/sell` | `/sellgui` | `arcshop.sell` | Open the sell window from anywhere in a sell zone. Disabled by default (`commands.sell: false`); requires `sell.enabled: true`. |

### Admin command `/shopadmin` (`/sa`, `/shopedit`)

Permission: `arcshop.admin` (default: op).

#### General

| Command | Description |
|---|---|
| `/sa help` | Show command help. |
| `/sa reload` | Reload `config.yml`, language files, `shop.yml` and sell zones. |
| `/sa list` | List all categories with item counts and slots. |
| `/sa list <category>` | List items in a category with their numbers and prices. |
| `/sa open` | Open the shop menu (works even if `/shop` is disabled for players). |
| `/sa prices` | Open the view-only price menu. |

#### Categories

| Command | Description |
|---|---|
| `/sa createcategory <id> <name...>` | Create a category. Uses the item in your hand as the icon if present. IDs: `a-z`, `0-9`, `_`, `-`. |
| `/sa deletecategory <id>` | Delete a category and all its items. |
| `/sa renamecategory <id> <name...>` | Rename a category. |
| `/sa seticon <id>` | Set the category icon to the item in your hand. |
| `/sa seticonid <id> <item>` | Set the category icon by item ID, e.g. `minecraft:apple` or `create:brass_ingot`. |
| `/sa setslot <id> <slot 1-54>` | Place a category in a menu slot. |
| `/sa setslot <id> <row> <column>` | Place a category by row and column (rows: 1-6, columns: 1-9). |
| `/sa setslot <id> auto` | Let ArcShop place the category automatically from the center outward. |

#### Items and prices

| Command | Description |
|---|---|
| `/sa additem <id> <buy> [sell]` | Add the item in your hand (any item, NBT and modded items included). |
| `/sa additemid <id> <item> <buy> [sell]` | Add an item by material/registry ID, e.g. `minecraft:diamond` or `create:andesite_alloy`. |
| `/sa removeitem <id> <number>` | Remove an item by its number in `/sa list <id>`. |
| `/sa setprice <id> <number> <buy> [sell]` | Change an item's buy and sell prices per piece (`-1` disables an action). |
| `/sa setdynamic <id> <number> <true|false>` | Enable or disable dynamic pricing for an item (`false` = fixed price). |
| `/sa settarget <id> <number|auto>` | Set the item's stock target (larger target = price moves more slowly), or let ArcShop calculate it automatically. |
| `/sa resetmarket [id]` | Reset market state to average prices for all items or for one category. |

#### NPC buyers

| Command | Description |
|---|---|
| `/sa npc create <villager|trader> [name...]` | Create an NPC at your position (default kind: `villager`). |
| `/sa npc move` | Move the NPC you are looking at (or the nearest one) to your position. |
| `/sa npc remove` | Remove the nearest NPC (within 5 blocks). |
| `/sa npc rename <name...>` | Rename the nearest NPC. |
| `/sa npc profession <profession>` | Set the profession of a villager NPC. |
| `/sa npc biome <biome>` | Set the biome look of a villager NPC. |

Available professions: `none`, `nitwit`, `farmer`, `librarian`, `cleric`, `armorer`, `butcher`, `cartographer`, `fisherman`, `fletcher`, `leatherworker`, `mason`, `shepherd`, `toolsmith`, `weaponsmith`.  
Available biomes: `plains`, `desert`, `jungle`, `savanna`, `snow`, `swamp`, `taiga`.

#### Sell zones, Portable Buyer and diagnostics

| Command | Description |
|---|---|
| `/sa zone add [radius]` | Create a sell zone centered on you (radius 5-5000, default 150; horizontal radius). |
| `/sa zone list` | List all sell zones with numbers, worlds and coordinates. |
| `/sa zone remove <number>` | Remove a sell zone by its number from `/sa zone list`. |
| `/sa givesell [player]` | Give the Portable Buyer item to an online player (or to yourself). |
| `/sa inspect` | Show diagnostics for the block you are looking at: block type, state class, whether it is an `InventoryHolder`, slot count and filled slots. Useful to check whether a container is suitable for chest selling. |

## Permissions

| Permission | Default | Description |
|---|---|---|
| `arcshop.use` | everyone | Open the shop and use `/shop search`. |
| `arcshop.prices` | everyone | Open `/prices` and `/prices search`. |
| `arcshop.sell` | everyone | Use the `/sell` command. |
| `arcshop.sellbox` | everyone | Use the Portable Buyer item. |
| `arcshop.admin` | op | Use all `/shopadmin` (`/sa`) commands. |

## Configuration

Settings are in `plugins/ArcShop/config.yml`:

- `language`: `en` (default) or `ru`. Text overrides can be placed in `plugins/ArcShop/lang/<id>.yml`; bundled texts live in `lang/en.yml` and `lang/ru.yml`.
- `gui`: main menu rows, filler panes, item slot placement and the bulk-sell button.
- `commands`: enable/disable `/shop`, `/prices` and `/sell`.
- `sell`: Portable Buyer material, enabled state, zone-only mode, price multiplier and item appearance.
- `market`: dynamic price limits, curve mode (`exponential` or `linear`), elasticity, neutral band, stock targets, surplus decay, drift and history length.
- Categories, items, NPCs and zones are managed in-game with `/sa` commands. After editing files manually, run `/sa reload`.

## Quick start

1. Hold an item and run `/sa createcategory food &aFood` to create a category.
2. Run `/sa setslot food 2 5` (or `/sa setslot food auto`) to place it in the menu.
3. Hold a product and run `/sa additem food 6 2` — buy price 6, sell price 2.
4. Repeat for other items, then run `/shop` to check the result.
5. Optional: `/sa npc create villager &aBuyer` to place an NPC buyer, and `/sa zone add 150` to create a sell zone.

## Russian summary

ArcShop — настраиваемый GUI-магазин для Paper / Spigot / Arclight 1.21+ с категориями, покупкой и продажей за деньги Vault/EssentialsX, NPC-скупщиками, зонами продажи и поддержкой модовых предметов.

Основные возможности: категории с предметами, покупка/продажа по кликам (ЛКМ, Shift+ЛКМ, ПКМ, Shift+ПКМ), динамические цены по спросу и предложению, режим просмотра цен `/prices` с графиком и статусами дефицита/избытка, поиск `/shop search` и `/prices search`, NPC-скупщики, «Переносной скупщик» с продажей из инвентаря и сундука в зонах продажи, а также встроенные английский и русский языки (`language: en|ru`).

Администрирование: `/shopadmin` (`/sa`) — категории (`createcategory`, `deletecategory`, `renamecategory`, `seticon`, `seticonid`, `setslot`), предметы и цены (`additem`, `additemid`, `removeitem`, `setprice`, `setdynamic`, `settarget`, `resetmarket`, `list`), NPC (`npc create|move|remove|rename|profession|biome`), зоны (`zone add|list|remove`), выдача скупщика (`givesell`), диагностика (`inspect`), открытие магазина (`open`, `prices`) и перезагрузка (`reload`). Права: `arcshop.use`, `arcshop.prices`, `arcshop.sell`, `arcshop.sellbox`, `arcshop.admin`.

Подробные таблицы команд и прав смотрите в английском разделе выше.
