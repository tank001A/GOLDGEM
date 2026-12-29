# Gold Gem (Fabric, Minecraft 26.3, server-side)

Not yet compiled or tested. The first build may report errors.

## Build with GitHub
1. Upload everything in this folder to a repository, including the hidden `.github` folder.
2. Open the Actions tab and wait for "build".
3. Download the `goldgem-jar` artifact and unzip it.
4. Put the jar and Fabric API in the server's `mods` folder (Fabric Loader, Java 25).

## Commands
- `/goldgem give <player>` (operator)
- `/goldgem reset <player>` (operator, clears cooldowns, handy for testing)

## Controls (Gem in offhand)
| Power | How |
|---|---|
| Mark of the Beast | Chat `Name*`, then right-click the compass |
| Rayler | Empty hand, sneak, right-click while looking at a block or entity within about 48 blocks |
| Gilded Blitz | Hold a golden apple, left-click a target (up to 48 blocks) |
| Jacob's Ladder | Hold a golden carrot, look at a player (50 blocks), sneak |
| Random Misfortune | Automatic, every 30 to 90 seconds with players within 20 blocks |

## Added in 1.1.0
- Saviour Syndrome: 5 death saves, refilled after a true death. `/kill` and the void are not blocked.
- Blessing of Light: Strength II, Speed I, no fall damage, flight while no elytra is carried.
- Gilded Blitz: 36 damage (6, 6, 24) and 34% armor durability.

## Choices made
- Third kill in a row removes all Gem hearts and resets the streak.
- Certain State is 0.1%.
- Rayler radius is 40 (widening from the hands), 3 s charge, 15 s beam.
- Jacob's Ladder lasts 6 s with a 5 minute cooldown.
- Gem damage ignores armor, so the heart numbers are exact.

## 1.3.0: Shard of Light
Put the Gold Gem, a dragon egg and an enchanted mace (nothing else) into a crafting table.
The ritual starts by itself. The Shard keeps every Gem ability, has no Mark of the Beast cooldown
and has no Rayler. Testing shortcut: `/goldgem shard <player>`.
