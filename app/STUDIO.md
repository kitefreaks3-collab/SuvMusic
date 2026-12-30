# SuvMusic Studio for Android

SuvMusic Studio Mini 2.6.9.6 uses `com.suvojeet.suvmusic.studio.mini` for debug builds. It can coexist with the original and earlier Studio builds, including Studio Glass. Debug signing keys can differ between CI runs. Keep the working installation. The separate app starts with its own settings, logins, history, downloads metadata and playlists. Grant music access to use shared device audio.

Open the full player while a song is loaded. Choose **AI Mix**, **Blend**, **Sing**, **Moments** (labelled **Notes** on compact screens) or **Sound** directly on the player. All five shortcuts use the same translucent buttons as **Related** and **Sleep**. Their colours follow the player as the artwork changes. The **Music Studio** menu entry is still available. Playback controls remain on screen.

## Related

In the full player, open **Related**. Tap **Play all** to start at the top, or tap a song or its **⋮ → Play from here** action to start there. Earlier tracks remain available through Previous. The list and scroll position stay in place as songs change. On phones the mini-player sits below the list. Pause or skip there, or tap the title or artwork to open the full player. To see new recommendations for the current song, open **Related** again. Back or the down arrow leaves the list with playback minimized.

- **Shuffle play** mixes all the displayed tracks once. **⋮ → Shuffle from here** plays the chosen song first, then mixes all the others. Your queue shows the resulting order.
- A new Related playlist turns off radio, queue autoplay, player shuffle and repeat-one. Repeat-all is respected. You can enable autoplay or reshuffle with the player controls afterwards.
- **⋮ → Start Radio** starts a station from that row. Long-press a track to select several for an existing playlist or queue.

## Mix

- **AI Mix** opens a **For you** preview without replacing the queue or starting playback. On-device ranking learns from likes, play counts, completion, skips, recency, the current track and artist and genre preferences. It filters disliked songs, blocked artists, frequent skips and duplicate recordings, then spaces out repeated artists where possible. Tap **Refresh mix** for another selection. Explanations under songs show why they were picked.
- For a fresh install, use **Tune & filter → Favourite artists**. Type names separated by commas or paste a **Share for Blend** list from your earlier app to seed up to ten artists. The field stores only the names on this device. Clear it to forget them. Incognito excludes listening history, saved artists and preferred languages from scoring.
- With a connection, **For you** can look up related songs by the current public track ID, with its artist name as a fallback. It can also search a mood you enter. Automatic catalogue discovery is disabled in incognito. **Search** makes an explicit online query. A failed query can be retried once, and an empty match can use a broader query. With no connection, **For you** uses available downloads and local music.
- **My music** combines the current queue, visible device audio, downloads and up to 500 recent history entries. Incognito mode excludes the history query. Give Android music access to include device tracks.
- Use **Build mix** to rank by artist, title, album, mood keywords or genre. Try “padhai ke liye lo-fi” or a specific artist. The local matcher uses metadata, so an untagged track can be missed. **Search** uses the existing online catalogue. Choose **Offline** to restrict results to device files and existing downloads. **Daily offline** rotates these with a daily seed, a play-count bonus and a bonus for favourites. It creates no background downloads.
- **Tune & filter** adjusts size, language/script and sort order. Genre boosts and comma-separated exclusions persist for mixes and new radio/autoplay suggestions. Tap **Reset filters** to clear them. The engine infers genres from metadata.
- The microphone uses Android’s installed speech recogniser, which may use the network. Say “pause”, “next”, “previous” or “play”, or describe a mix and review the prompt.
- **AI DJ** is optional. Set your own key and a working model for OpenAI, Gemini or Anthropic in AI settings. AI DJ sends the prompt to that provider and receives search terms and a short introduction. Provider fees may apply. Library contents, audio and account tokens are excluded. When searching online, selected keywords go to the catalogue. **Play with intro** uses Android speech and respects the Bluetooth-only switch in Sound. The regular Build mix action does not call an AI provider.
- **Share for Blend** sends a list of titles, artists and eligible YouTube IDs. Paste a friend’s list into **Blend**, then choose **Build Blend**. Both listeners contribute to scoring and the results alternate between lists where possible. Dislikes and exclusions apply to both. If AI DJ terms miss one listener, the original mood is retried. The percentage is twice the count of common unique artist names divided by the combined unique counts of both lists. Device-only files must match locally. For simultaneous playback use the group icon and the existing Listen Together server.
- Review, remove tracks, queue or save to the local Library. **Keep offline** hands eligible, authorised tracks to the existing Downloads service after confirmation. **Share links** creates a list of links. **DJ export** writes a relative M3U8 playlist for local files. Place the playlist beside the actual audio files on the target device.

## Sing

Common line-break tags and their HTML-escaped variants are split before display. Synced lyric timestamps stay attached to the words.

Use the vocal reduction slider with a stereo mix. It reduces centre-panned midrange sounds, so it can affect instruments too. Mono passes through. The effect resets on song change and on leaving Sing. Duet mode alternates lines between A and B without identifying actual singers. Synced lines support tap-to-seek and follow. **Roman** uses Android ICU on Android 10 or later. For **Translate**, choose original and target languages and start translation. The first use downloads Google ML Kit models over Wi-Fi. Translation runs on the device. Lyrics must already be available. Imported bilingual lyrics work without an additional translation model.

## Moments

Tap **Set A**, then **Set B** at least one second later. This practice loop follows the player’s position updates, so timing is approximate. It runs only in Moments outside a shared room. Type a note to capture the current time, then save it. **Mark now** resets the time before saving. Tap the timestamp to seek. Notes stay local until you share them. Attach a PDF per song, look up the track on other services or open MyJio for caller tune setup.

## Sound

Use the shortcuts at the top to jump to the crossfade, tempo and file tools.

### Use phone effects

Open **Music Studio → Sound** or **Playback settings → Sound processing**. Use phone effects defaults to on for the Motorola Edge 50 Neo unless you already chose Audio AR or saved another preference.

1. Turn on **Use phone effects** and tap **Open Dolby Atmos**. If the shortcut is unavailable, use **Open sound settings** and look for **Sound & vibration → Dolby Atmos**.
2. In Motorola’s controls, select **Music** or **Smart audio**. Start with a comfortable listening volume. To check a different output, connect your headphones and check that output’s profile.
3. To return to the app’s EQ and spatial controls, switch **Use phone effects** off. Any saved app presets return. Manage Dolby itself through the phone.

In this mode SuvMusic uses Android’s music playback path and advertises the current audio session to compatible effects controllers. It skips the app’s native EQ, spatializer, bass boost, virtualizer, crossfeed and volume effects, and keeps offload off. Sing reduction, speed, pitch and fades remain available. Android and the phone vendor control which outputs and applications receive effects. The switch cannot verify or activate Dolby, decode Atmos mixes or convert stereo to a native Atmos recording. No proprietary audio SDK is included.

Edge 50 Neo defaults to adaptive mobile audio and high quality on Wi-Fi unless the user has set a different quality. Adjust speed, pitch, crossfade, appearance, spatial processing, haptics, announcements and output devices here. Tap along with one track at least four times, keep its tempo, skip and tap another track to match playback speed. Matching is manual and limited to 0.7–1.4×. It does not align the beats automatically.

The Android file picker lets you open audio and copy a selected file to a local folder or connected cloud provider. For WAV part export, choose your own standard PCM stereo WAV (16-bit, 8–96 kHz, up to 256 MiB), pick a part and choose a new destination. Stay on the page until it finishes. Allow free space for a temporary file and the output. The spectral masks estimate bass, sharp attacks, centre and backing, with possible bleed. The output can differ from studio multitracks.

## Limits and checks

External catalogues, telecom changes, a hosted upload service, Alexa multi-room control, commercial DJ library integrations, licensed Dolby Atmos mixes and bit-perfect Hi-Res output require their own support. The current effects pipeline processes PCM16. No service subscription is granted. Sharing a search link does not guarantee another catalogue has a matching release.

Build and test from the repository root with the existing Android SDK and NDK toolchain.

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

Studio tests include generated music libraries, listener preferences, incognito, Blend balance, provider response fixtures, failed search retries, lyric formatting, player shortcuts, signal processing, WAV validation and reconstruction, metadata scoring and exchange, DJ playlist sanitisation, script filters and API 36 Robolectric phone UI scenarios. Audio tests cover saved choices, PCM16 bypass, pitch routing, effect session changes and shortcut fallback. Hardware checks still require an Android phone. Verify playback through a speaker and Bluetooth, device permissions, cloud document access, downloaded language models, room synchronisation, updates and background playback before adopting the build as a daily player.
