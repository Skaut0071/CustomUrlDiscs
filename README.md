# CustomUrlDiscs

A **fully client-side** NeoForge mod that lets you replace the music of any vanilla music disc with audio from a URL (YouTube and other sites supported by yt-dlp) or a local audio file. **No mod is needed on the server**, so it works on any vanilla multiplayer server and in singleplayer.

<p align="center"><img src="src/main/resources/icon.png" width="160" alt="CustomUrlDiscs icon"></p>

> [!WARNING]
> **This mod downloads an external program.** When you first use a URL, it downloads **yt-dlp** from <https://github.com/yt-dlp/yt-dlp/releases> into your game folder. The mod asks for your confirmation in-game first; if you decline, nothing is downloaded and only local audio files work.
> **You are responsible for the audio you download** and for following copyright law and website terms. Read the full [DISCLAIMER](DISCLAIMER.md).

## Features

- Press **M** to open the disc menu.
- Pick a disc you own, paste a URL or choose a local file (`.mp3`, `.wav`, `.ogg`, `.flac`, `.m4a`), and click **Download & Apply**.
- Optional custom title, start and end time, and loudness normalization.
- Preview a disc in the background (needs a Jukebox or Note Block in your inventory).
- Local audio files work without any download. Everything is saved in an auto-generated resource pack (`resourcepacks/CustomUrlDiscs`), which the mod enables automatically.
- **Export ZIP** saves the pack to share with friends.
- Discs unlock per world/server once you have held the vanilla disc (Creative mode has all of them).

## Requirements

- Minecraft **26.3**
- **NeoForge** 26.3.0.119 or newer, **or** Fabric Loader 0.20.1+ with [Fabric API](https://modrinth.com/mod/fabric-api) (0.170.0+26.3)
- Java 25 (bundled with the game)

On first use of a URL the mod downloads **yt-dlp** (after you accept an in-game notice) into `customurldiscs/bin` in your game folder. If yt-dlp is already installed on your system, it is used instead. **ffmpeg** (and optionally **deno**) are *not* downloaded: install them yourself for audio conversion. You can update yt-dlp from the menu if YouTube errors appear.

## Installation

1. Install NeoForge **or** Fabric (plus Fabric API) for Minecraft 26.3.
2. Put the matching jar into your `mods` folder: `customurldiscs-<version>.jar` (NeoForge) or `customurldiscs-fabric-<version>.jar` (Fabric).
3. Start the game and press **M**.

## Building from source

```
./gradlew build
```

The NeoForge jar appears in `build/libs/`. To test in a development client, run `./gradlew runClient`.

Fabric version (needs Java 25 to run Gradle):

```
cd fabric
./gradlew build
```

The jar appears in `fabric/build/libs/`. Both builds share the same source code in `src/main/java`; only the small entrypoints differ.

## Notes

- Only download or use audio you have the right to use.
- Not affiliated with Mojang, Microsoft, NeoForged or yt-dlp.

## License

[MIT](LICENSE) © 2026 Skaut0071. Build scripts derived from the NeoForged MDK are covered by [NEOFORGED_MDK_LICENSE.txt](NEOFORGED_MDK_LICENSE.txt).
