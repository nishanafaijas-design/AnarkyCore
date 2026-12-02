# AnarkyCore — Paper 26.3

A starter custom server plugin for **Anarky SMP** (`anarkysmp.play.hosting`).

## Included
- `/shop` — clickable GUI shop
- `/sell` — sell the item in your main hand (prices configurable)
- `/ah` — auction-house GUI
- `/ah sell <price>` — list the item in your main hand
- `/balance` (`/bal`, `/money`), `/balance <player>`
- `/pay <player> <amount>`
- `/spawn`, `/setspawn`
- `/anarkyadmin` — basic admin menu
- Minimal black/grey sidebar scoreboard with subtle red accents, player, balance, kills, deaths, online count and server IP
- Join title/message and $500 first-join balance
- YAML persistence for balances and auction listings

## Requirements
- Paper **26.3**
- Java **25**

## Build
1. Install JDK 25 and Gradle (or open this folder in IntelliJ IDEA).
2. Run `gradle build` in this folder.
3. The plugin JAR will be at `build/libs/AnarkyCore-1.0.0.jar`.
4. Upload the JAR to your server's `plugins` folder and restart Paper.

## Notes
- The plugin uses its own built-in economy; Vault is not required.
- Shop prices and sell prices can be edited in `plugins/AnarkyCore/config.yml`.
- This is a first playable foundation, not a fully hardened production economy. Back up `plugins/AnarkyCore/data.yml` before updates. Test on a copy of your server before going live.
