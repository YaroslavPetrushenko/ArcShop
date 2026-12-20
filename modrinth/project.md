# ArcShop: поля проекта на Modrinth

- Project type: Plugin
- Name / slug: ArcShop / arcshop
- Summary: Configurable GUI shop with dynamic market prices, NPC buyers and modded item support.
- Categories: Economy, Utility
- Environment: Server
- Loaders: Paper, Spigot, Bukkit
- Game version: 1.21.1
- Version: 1.4.1 (Release), файл `ArcShop-1.4.1.jar`, changelog из `changelog-1.4.1.md`
- Icon: `icon.png`, Description: `description.md`

## Зависимости (проверены по коду и plugin.yml)

| Плагин | Тип на Modrinth | Откуда видно |
|---|---|---|
| Vault | **Optional** | в plugin.yml `softdepend`; экономика берётся через Vault Economy (рефлексия в `VaultEconomy.java`) |
| EssentialsX | **Optional** | `softdepend: Essentials`; это поставщик денег в Vault. Подойдёт любой плагин экономики с Vault |

Без Vault и экономики плагин запустится, но покупка и продажа выдадут «Экономика недоступна». Жёстких (required) зависимостей нет. Других плагинов и библиотек внутри jar нет, сборка против paper-api 1.21.1.

На Arclight (моды Forge/NeoForge) предметы из модов добавляются командой `/sa additem` с предметом в руке.
