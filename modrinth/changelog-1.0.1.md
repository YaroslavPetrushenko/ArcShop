## 1.0.1

**Security and economy fixes. Updating is recommended.**

- Fixed: the Portable Buyer could sell the contents of a container the player had no access to. It now respects land claim and chest lock plugins that block the interaction.
- Fixed: with dynamic prices, buying items and selling them right back could make a profit. Sell quotes are now calculated after each item is added to stock, so sell prices are very slightly lower than before.
- Fixed: `NaN` and `Infinity` are no longer accepted as prices.
- Fixed: all ArcShop windows are now closed when the plugin is disabled.
- Fixed: `/sa reload` now also reloads sell zones.
- Fixed: an invalid villager profession or biome name no longer causes a command error.
- Added: `shop.yml` is backed up when some items cannot be loaded (for example after removing a mod).
- Added: a warning when an item's sell price is higher than its buy price.
