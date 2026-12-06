# Pig Saddle Speed

This server-side Fabric mod gives saddled mounts (pigs, horses, zombie horses, skeleton horses, donkeys, mules, camels, camel husks, striders, nautiluses, zombie nautiluses, and any other saddled mobs) and harnessed happy ghasts separately configurable movement speed multipliers **only while being ridden by a player**. Unridden mounts move at normal vanilla speed. Each multiplier defaults to `1.5` and can be set from `1.0` to `10.0`.

It also increases Carrot on a Stick durability from `25` to `250` (configurable via `carrot_on_a_stick_durability` in `config/pig_saddle_speed.properties`).

## In-Game Commands (OP / Permission Level 2+)
- `/pigsaddlespeed get` (alias `/mountspeed`) — Show all mount multipliers and Carrot on a Stick durability.
- `/pigsaddlespeed get <mount>` — Show a specific mount's multiplier.
- `/pigsaddlespeed set <mount|all> <multiplier>` — Set one or all mount multipliers (`1.0`–`10.0`) live and save to config.
- `/pigsaddlespeed carrot_durability <get|set <durability>>` — View or change Carrot on a Stick durability (`1`–`10000`).
- `/pigsaddlespeed reload` — Reload `config/pig_saddle_speed.properties` from disk.

Build on Windows with Java 25 using `gradlew.bat build`. The mod JAR is created in `build/libs`.
