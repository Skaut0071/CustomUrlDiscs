# CustomUrlDiscs

A **fully client-side** NeoForge mod that lets you replace the music of any vanilla music disc with audio from a URL (YouTube and other sites supported by yt-dlp) or a local audio file. **No mod is needed on the server**, so it works on any vanilla multiplayer server and in singleplayer.

<p align="center"><img src="src/main/resources/icon.png" width="160" alt="CustomUrlDiscs icon"></p>

## Features

- Press **M** to open the disc menu.
- Pick a disc you own, paste a URL or choose a local file (`.mp3`, `.wav`, `.ogg`, `.flac`, `.m4a`), and click **Download & Apply**.
- Optional custom title, start and end time, and loudness normalization.
- Preview a disc in the background (needs a Jukebox or Note Block in your inventory).
- Everything is saved in an auto-generated resource pack (`resourcepacks/CustomUrlDiscs`), which the mod enables automatically.
- **Export ZIP** saves the pack to share with friends.
- Discs unlock per world/server once you have held the vanilla disc (Creative mode has all of them).

## Requirements

- Minecraft **26.3**
- NeoForge **26.3.0.119** or newer
- Java 25 (bundled with the game)

The mod downloads these helper tools on first use: **yt-dlp**, **ffmpeg** and **deno**. They are stored in the mod's own folder in your game directory. You can update yt-dlp from the menu if YouTube errors appear.

## Installation

1. Install NeoForge for Minecraft 26.3.
2. Put `customurldiscs-<version>.jar` into your `mods` folder.
3. Start the game and press **M**.

## Building from source

```
./gradlew build
```

The jar appears in `build/libs/`. To test in a development client, run `./gradlew runClient`.

## Notes

- Only download or use audio you have the right to use.
- Not affiliated with Mojang, Microsoft, NeoForged or yt-dlp.

## License

[MIT](LICENSE) © 2026 Skaut0071. Build scripts derived from the NeoForged MDK are covered by [NEOFORGED_MDK_LICENSE.txt](NEOFORGED_MDK_LICENSE.txt).
