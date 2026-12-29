# SuvMusic Studio for Android

The Studio debug build uses `com.suvojeet.suvmusic.studio`. It can coexist with the original and the earlier `.ayushdev` build. App-private settings, logins, history, downloads metadata and playlists start separately. Shared device audio may be visible in both apps if permission is granted. Keep the working installation. Debug signing keys can differ between CI runs, so use the final artifact for testing.

Open the full player while a song is loaded. Tap the current song’s three-dot menu and **Music Studio**. All four sections keep the player controls on screen.

## Mix

- **My music** combines the current queue, visible device audio, downloads and up to 500 recent history entries. Incognito mode excludes the history query. Give Android music access to include device tracks.
- Use **Build mix** to rank by artist, title, album, mood keywords or genre. Try “padhai ke liye lo-fi” or a specific artist. The local matcher uses metadata, so an untagged track can be missed. **Search** uses the existing online catalogue. Choose **Offline** to restrict results to device files and existing downloads. **Daily offline** rotates these with a daily seed, a play-count bonus and a bonus for favourites. It creates no background downloads.
- **Tune & filter** adjusts size, language/script and sort order. Genre boosts and comma-separated exclusions persist for mixes and new radio/autoplay suggestions. Tap **Reset filters** to clear them. The engine infers genres from metadata.
- The microphone uses Android’s installed speech recogniser, which may use the network. Say “pause”, “next”, “previous” or “play”, or describe a mix and review the prompt.
- **AI DJ** is optional. Set your own key and a working model for OpenAI, Gemini or Anthropic in AI settings. AI DJ sends the prompt to that provider and receives search terms and a short introduction. Provider fees may apply. Library contents, audio and account tokens are excluded. When searching online, selected keywords go to the catalogue. **Play with intro** uses Android speech and respects the Bluetooth-only switch in Sound. The regular Build mix action does not call an AI provider.
- **Share for Blend** sends a list of titles, artists and eligible YouTube IDs. Paste a friend's list into **Blend**, then build the mix. The percentage is twice the count of common unique artist names divided by the combined unique counts of both lists. Device-only files must match locally. For simultaneous playback use the group icon and the existing Listen Together server.
- Review, remove tracks, queue or save to the local Library. **Keep offline** hands eligible, authorised tracks to the existing Downloads service after confirmation. **Share links** creates a list of links. **DJ export** writes a relative M3U8 playlist for local files. Place the playlist beside the actual audio files on the target device.

## Sing

Use the vocal reduction slider with a stereo mix. It reduces centre-panned midrange sounds, so it can affect instruments too. Mono passes through. The effect resets on song change and on leaving Sing. Duet mode alternates lines between A and B without identifying actual singers. Synced lines support tap-to-seek and follow. **Roman** uses Android ICU on Android 10 or later. For **Translate**, choose original and target languages and start translation. The first use downloads Google ML Kit models over Wi-Fi. Translation runs on the device. Lyrics must already be available. Imported bilingual lyrics work without an additional translation model.

## Moments

Tap **Set A**, then **Set B** at least one second later. This practice loop follows the player’s position updates, so timing is approximate. It runs only in Moments outside a shared room. Type a note to capture the current time, then save it. **Mark now** resets the time before saving. Tap the timestamp to seek. Notes stay local until you share them. Attach a PDF per song, look up the track on other services or open MyJio for caller tune setup.

## Sound

Edge 50 Neo defaults to adaptive mobile audio and high quality on Wi-Fi unless the user has set a different quality. Adjust speed, pitch, crossfade, appearance, spatial processing, haptics, announcements and output devices here. Tap along with one track at least four times, keep its tempo, skip and tap another track to match playback speed. Matching is manual and limited to 0.7–1.4×. It does not align the beats automatically.

The Android file picker lets you open audio and copy a selected file to a local folder or connected cloud provider. For WAV part export, choose your own standard PCM stereo WAV (16-bit, 8–96 kHz, up to 256 MiB), pick a part and choose a new destination. Stay on the page until it finishes. Allow free space for a temporary file and the output. The spectral masks estimate bass, sharp attacks, centre and backing, with possible bleed. The output can differ from studio multitracks.

## Limits and checks

External catalogues, telecom changes, a hosted upload service, Alexa multi-room control, commercial DJ library integrations, licensed Dolby Atmos mixes and bit-perfect Hi-Res output require their own support. The current effects pipeline processes PCM16. No service subscription is granted. Sharing a search link does not guarantee another catalogue has a matching release.

Build and test from the repository root with the existing Android SDK and NDK toolchain.

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

Studio tests cover signal processing, WAV validation and reconstruction, metadata scoring and exchange, DJ playlist sanitisation, script filters and an API 36 Robolectric phone UI scenario. Hardware checks still require an Android phone. Verify playback through a speaker and Bluetooth, device permissions, cloud document access, downloaded language models, room synchronisation, updates and background playback before adopting the build as a daily player.
