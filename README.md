# SupplyBoard

**A player buy-order market for Paper servers.** Players post what they need ("I'll pay 8 each for 64 diamonds"), others deliver it from a simple menu and get paid instantly. The buyer's money is held safely from the moment the order is placed.

Free and open source (GPL-3.0) · Paper 1.21.11 and 26.1+ · Java 21+ · Made by RobSoft Solutions

> SupplyBoard is in **beta** (0.x). It is fully usable; we're still polishing based on feedback. Found a problem? See [Support](#support).

---

## Features
- **Market menu** (`/orders`): all open orders, 45 per page, sorted by newest or highest price.
- **Post orders from a menu**: pick an item (or the one in your hand), set amount and price with +/- buttons, confirm. Or by command: `/orders create diamond 64 8`.
- **Instant payment**: deliver one stack or everything you have; the money is paid the moment the delivery is saved.
- **Money held in escrow**: the full price is taken when the order is posted, so suppliers always get paid. Unused money is refunded when an order is cancelled or expires.
- **Collection box**: delivered items wait safely in `/orders my` until the buyer collects them.
- **While-you-were-away summary**: buyers see deliveries and expired orders on their next login.
- **Admin tools**: view any player's orders, cancel any order with a refund (also from the console), reload.
- **Safe by design**: only plain items are traded (no renamed, enchanted or damaged items), a full transaction log, and money is never paid out before the change is saved.
- **Every text is editable** in `messages.yml` (MiniMessage colours).

**Download:** [Hangar](https://hangar.papermc.io/robsoft-org/SupplyBoard) · [SpigotMC](https://www.spigotmc.org/resources/supplyboard.141535/)

## Requirements
| | |
|---|---|
| Server | Paper 1.21.11, or 26.1 and newer (tested on 1.21.11, 26.1.2 and 26.3) |
| Java | 21 or newer (whatever your server version needs: 21 for 1.21.11, 25 for 26.x) |
| Required | **Vault** or **VaultUnlocked**, plus **an economy plugin** (e.g. EssentialsX, EzEconomy) |

## Install
1. Put `SupplyBoard-<version>.jar` in your `plugins` folder, next to Vault/VaultUnlocked and your economy plugin.
2. Restart the server (don't use `/reload`).
3. The console should say `Using economy: <your economy plugin>`.
4. Optional: edit `plugins/SupplyBoard/config.yml` (expiry, limits, which items can be ordered) and run `/orders admin reload`.

## Commands
`/orders` also works as `/supplyboard`, `/order` and `/sb`.

| Command | What it does | Permission |
|---|---|---|
| `/orders` | Open the market | `supplyboard.use` |
| `/orders my` | Your orders and collection box | `supplyboard.use` |
| `/orders create` | Post an order step by step in a menu | `supplyboard.create` |
| `/orders create <item\|hand> <amount> <price-each>` | Post an order in one command | `supplyboard.create` |
| `/orders admin reload` | Reload config and messages | `supplyboard.admin` |
| `/orders admin cancel <id>` | Cancel any order and refund the buyer (works from the console) | `supplyboard.admin` |
| `/orders admin view <player>` | Open a player's orders (cancel with refund) | `supplyboard.admin` |

## Permissions
| Permission | Default | Meaning |
|---|---|---|
| `supplyboard.use` | everyone | Open the market and own orders |
| `supplyboard.create` | everyone | Post orders |
| `supplyboard.fill` | everyone | Deliver items to orders |
| `supplyboard.admin` | op | Admin commands |
| `supplyboard.limit.<n>` | — | Max active orders for this player (e.g. `supplyboard.limit.10` for a VIP rank). Highest one wins; without it, `default-max-active` from the config applies |

## Configuration (`config.yml`)
| Setting | Default | Meaning |
|---|---|---|
| `orders.expiry-days` | 7 | Days until an order expires; the unused money is refunded |
| `orders.default-max-active` | 5 | Active orders per player (see `supplyboard.limit.<n>`) |
| `orders.allow-fill-own-orders` | false | Can players deliver to their own orders? |
| `limits.min-amount` / `max-amount` | 1 / 2304 | Allowed amount per order |
| `limits.min-price-per-item` / `max-price-per-item` | 0.01 / 1000000 | Allowed price per item |
| `allowed-items` | 76 common items | Which items can be ordered (Minecraft item names, e.g. `diamond`) |
| `debug` | false | Test-only commands. Keep it off on a live server |

Prices are rounded to whole cents.

## Updating
1. Replace the jar and restart.
2. Your `messages.yml` is never overwritten, so your custom texts survive. New texts added in an update are used automatically. If you want the new default wording everywhere, rename your `messages.yml` and restart to get a fresh one.

## FAQ
**"No economy found" in the console.** Install Vault (or VaultUnlocked) *and* an economy plugin such as EssentialsX, then restart.

**Can players trade enchanted or renamed items?** No. Only plain items are accepted, so nobody can sell a renamed stone as a diamond. Enchanted items are planned for a future version.

**Where is the money while an order is open?** It's taken from the buyer when the order is posted and held by SupplyBoard. It goes to suppliers as they deliver, and anything left is refunded when the order is cancelled or expires.

**What happens if the server crashes in the middle of a delivery?** Changes are saved before any money is paid out, so a crash can never create money. Every action is written to a transaction log in the database.

**A player's inventory was full when collecting.** Nothing is lost: what doesn't fit stays in the collection box.

**Which items can be ordered?** The ones in `allowed-items` in the config. Add or remove Minecraft item names, then `/orders admin reload`.

**Does it work with BungeeCord/Velocity networks?** Each server has its own market. A shared market across servers isn't part of the free version.

**Does it support Bedrock players (Geyser)?** The menus are normal chest menus, which Geyser generally shows. We haven't tested it yet. Tell us how it goes.

**Which data does SupplyBoard store?** Orders, the collection box and a transaction log, with player IDs and names, in `plugins/SupplyBoard/orders.db` on your server. Nothing is sent anywhere.

## Building from source
Requires JDK 25 (the jar itself targets Java 21). Run `./gradlew build` (Windows: `gradlew build`). The plugin jar is in `supplyboard/build/libs/`. `build` also runs the unit tests in `core`.

## Support
- **Bugs and ideas:** [GitHub Issues](https://github.com/robsoft-solutions/supplyboard/issues)
- **Questions:** [RobSoft Discord](https://discord.gg/sedAqVcEEJ), #supplyboard-support
We usually answer within 2 days.

## License
Copyright © 2026 RobSoft Solutions. Licensed under GPL-3.0. You may use SupplyBoard on any server, including commercial ones, and modify it. If you distribute a modified version, it must stay open source under the same licence.

*SupplyBoard is not an official Minecraft product and is not approved by or associated with Mojang or Microsoft.*
