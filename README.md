# ArcShop

A configurable GUI shop for Paper / Spigot / Arclight 1.21+ (Java 21): categories, buying and selling, dynamic prices, search, NPC buyers, sell zones and modded item support.

## Features

- Categories and items with separate buy and sell prices.
- Dynamic prices driven by demand, supply and stock, persisted across restarts.
- Price viewer `/prices` with shortage/surplus statuses and a chart.
- Search by item name, item ID and category: `/shop search <query>`.
- NPC buyers, a portable buyer and sell zones.
- Support for modded items (including NBT) on Arclight and regular servers.
- Russian and English localizations (`language: en|ru`).

## Requirements

- Paper, Spigot or Arclight 1.21+, Java 21.
- Vault and an economy plugin (for example, EssentialsX) for buying and selling. Without an economy, the shop and `/prices` still start, but transactions are unavailable.

## Building

Requires JDK 21 and Maven 3.9+:

```bash
mvn clean package
```

The output file is `target/ArcShop-1.4.1.jar`.

## Installation

1. Place `ArcShop-1.4.1.jar` in the server's `plugins/` folder.
2. Install Vault and an economy plugin if you want trading.
3. Start the server and open the shop with `/shop`.

## Documentation

- [Administrator guide](ADMIN_PROMPT.md) — configuring categories, items, NPCs, the market and sell zones.
- [Full description and command reference](modrinth/description.md).

## License

MIT — see [LICENSE](LICENSE).
