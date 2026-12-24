<img src="src/main/resources/assets/itscoldoutside/icon.png" width="128" align="right" alt="">

# It's Cold Outside

The whole Overworld is in winter. There's snow on the ground and the trees, rain falls as snow, and thunderstorms are blizzards you need to find shelter from.

Fabric mod for Minecraft Java 26.4. Needs Fabric API and has to be on both the server and the client.

## What it does

- The ground is snowy everywhere unless it's under a roof, near a light source, or in a hot biome. Leaves turn white and plants look frozen. This works with any resource pack and with modded plants.
- Snow piles up while it snows, up to three layers. It buries grass and slowly settles back down once the weather clears. Walking a path wears it down.
- Still ponds and lakes freeze from the edges. Streams, rivers, oceans, wells and water next to crops stay open.
- Blizzards give you a warning before they hit. Once they do, it's hard to see, the wind pushes on you, and you get cold out in the open. Stand under a roof or by a campfire to warm back up. The cold takes you down to three hearts but won't kill you.
- Wind blows out exposed torches, campfires and candles. A wall or tree on the windward side keeps them lit. Burnt-out torches stay where they are until you relight them with flint and steel, a fire charge or another torch.
- Crops out in the open grow slower when it snows and stop during blizzards.

The snowy look is just visual, so removing the mod puts everything back. The only real changes it makes to the world are snow layers and ice.

## Commands

- `/winter visuals` lets you change frost and motion settings
- `/winter status` shows the weather and your warmth (ops)
- `/winter warning` starts a blizzard warning (ops)

Use the normal weather commands for everything else. `/weather rain` makes it snow and `/weather thunder` starts a blizzard.

## Config

Config is at `config/itscoldoutside.properties`. The [defaults file](src/main/resources/itscoldoutside-defaults.properties) has every option.

| Option | What it changes |
| --- | --- |
| `intervalMin`, `intervalMax` | Seconds between storms |
| `warning`, `durationMin`, `durationMax` | Warning length and blizzard length, in seconds |
| `cool`, `cold`, `storm`, `recovery`, `fire` | How fast you lose or gain warmth |
| `grace`, `hitInterval`, `damage`, `floor` | When the cold starts hurting, how often, how much, and the lowest health it takes you to (in half hearts) |
| `exhaustion`, `pauseHealing` | How much hunger you use while you're warm (0.75 is a quarter less), and whether healing stops while you're freezing |
| `snowy`, `taiga`, `temperate`, `dry` | How deep snow gets in each kind of biome, in layers |
| `blizzard` | Extra layers a blizzard can add (3 max total) |
| `samples`, `edits` | How much snow work happens each tick. Lower these on a busy server |
| `crops`, `wear`, `flames` | Turn off slower crops, snow wearing down on paths, or blizzards putting out fires |
| `frost`, `reducedMotion` | Client only: how strong the frost on your screen is, and calmer snowflakes |

To have a biome get snowflakes but no deep snow or blizzards (like hot biomes), add it to the `itscoldoutside:dusting` biome tag. Setting the `max_snow_accumulation_height` game rule to 0 stops snow from piling up.

Natural ground looks snowy, including modded blocks in the usual terrain tags. To add another block, put it in the `itscoldoutside:snowy_ground` block tag inside a mod.

## Add-ons

Other mods can change how cold it is without this mod needing them. Implement [`ColdAddon`](src/main/java/dev/legendaryspy/itscoldoutside/api/ColdAddon.java) and add it under the `itscoldoutside` entrypoint:

```json
"entrypoints": {
  "itscoldoutside": ["com.example.heaters.Heaters"]
}
```

`warmth` makes an area warm, so snow doesn't settle there and players heat up. `target` makes the cold harder or easier on a player. `floor` sets how low the cold can take a player's health. The javadoc covers the details.

## License

MIT
