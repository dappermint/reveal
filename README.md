# Reveal

Reveal gives Android apps a way to control the eight RGB lights around the flash on a Pixel 11 Pro, Pro XL or Pro Fold. **Reveal Hi** is the everyday companion app and a full example of the public protocol. Both apps use Kotlin and Jetpack Compose. The SDK is a Java Android library that works from Kotlin or Java.

**Experimental development build · 0.2.0**. The renderer targets Android 17 (API 37). You can try Reveal Hi’s interactive preview on Android 8 or newer, even without a connected ring. On a Pixel 11 Pro XL the Shizuku renderer detected all eight LEDs. Visible output and timing still need physical verification.

| Component | Purpose |
| --- | --- |
| **Reveal** · `:app` | Approves apps, chooses the renderer, enforces limits and owns the lights. Includes the original HiLight Studio presets, rules and Quick Settings switch. |
| **Reveal SDK** · `:sdk` | Offers per-LED RGB, arcs, progress, keyframes, finite effects, local previews, playback callbacks and an AIDL service contract. |
| **Reveal Hi** · `:sample` | Implements protocol v1 as an independent Android app. All light output goes through the public SDK. |
| **Renderer** · `core` | Runs in the user-approved Shizuku, ADB or root process. Checks incoming timelines and drives Android’s lights service. |

## Try it

If you have the toolkit ZIP, extract it and install `reveal-debug.apk` and `reveal-hi-debug.apk`. These are development builds. To build them from the [repository](https://github.com/dappermint/reveal), use JDK 21, Android SDK platform 37.0 and build tools 36.1.0.

```sh
./gradlew :app:assembleDebug :sample:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r sample/build/outputs/apk/debug/sample-debug.apk
```

1. **Open Reveal** once. Choose one renderer in **Setup**. On a stock phone, start [Shizuku](https://shizuku.rikka.app/) via wireless debugging and approve Reveal if prompted. If **Start** crashes on Android 17, use [Shizuku’s ADB starter](https://github.com/RikkaApps/Shizuku/releases/tag/v13.6.0) from an authorized computer. Alternatively, use the ADB command shown in Setup or run `./scripts/start-helper.sh` from the repository. A rooted phone can also use the existing root backend. Restart Shizuku or the ADB helper after reboot.
2. Turn on **Use HiLight** in **Live** and try **Test lights for 4 seconds**. On the Pixel 11 Pro and Pro XL the illustration matches the case finish when the renderer recognises it. Tap the phone name to override or reset the finish. For a quiet baseline, leave ambient lighting off. Avoid running a second HiLight controller or duplicating notification rules across the two apps.
3. **Open Reveal Hi → Lights**. If you see **Allow access**, tap it and confirm `io.github.dappermint.reveal.hi` in Reveal. Tap **Play pattern**. Manage access in **Reveal → Setup → Connected apps**. A [managed installation](docs/SDK.md#managed-installations) can preapprove Reveal Hi.
4. Turn on **Automatic lights** in Reveal Hi for the charging meter and volume indicator. In **Alerts**, grant Android notification access to enable calls, messages, progress and flip-to-quiet. Start automatic lights again after a reboot or app update.

Android restricts direct device light control. Only the host’s helper needs elevated access. The SDK has no privileged permission, account, network or API key requirement. See [the upstream hardware findings](https://github.com/DhananjayBhosale/hilight-studio/blob/d9cf449561782032a49e4d3e9983fa64c0235b16/docs/TECHNICAL.md) for the permission and device details.

## What Reveal Hi does

- **Lights** shows connection status, previews your active pattern and adjusts brightness. Match the system accent or pick a fixed colour. Choose automatic battery and volume meters, Flip to quiet, and an overnight bedtime schedule.
- **Alerts** lets you choose a separate call pattern and colour. Star a recent caller, conversation, category or app for repeat reminders until dismissal. **Essential only** limits ordinary notifications to the sources you starred. Live progress supports numeric totals and segmented Android progress notifications.
- **Tools** includes a pausable focus timer with optional face-down start, a ten-second ring light, a photo countdown, a music visualiser and progress controls. The timer works independently of automatic lights.
- **Tools → Create a pattern** has eight beats, four pads, individual light editing, tempo, fades, optional preview tones, undo and JSON import/export. Use the beat for messages, calls or custom alerts.

The [interaction guide](docs/DESIGN.md) covers the design decisions, source research, device-specific limits and practical checks for each task.

Reveal Hi follows the strip-based [Glyph Interface](https://support.nothing.tech/hc/en-us/articles/16770135458193-What-is-the-Glyph-Interface) interaction model. It has its own protocol. Apps built for Nothing’s SDK need to integrate Reveal, and Android retains control of system ringtones, notifications and the dialer. Call and conversation identification depends on what the posting app provides. The visualiser depends on Android making the playback mix available.

## Develop with Reveal

```kotlin
val route = Frame.BLACK.with(0, 0xCAFF64).with(7, 0x386911)
val orbit = Effect.rotate(route, 125, false, 3)
val request = client.play(orbit)  // After the READY callback
```

The [SDK guide](docs/SDK.md) covers installation, consent, session lifetime, Java and Kotlin examples, the wire format, and checking your integration on a phone. Run `bash scripts/build-toolkit.sh` to build `build/reveal-0.2.0.zip` with both APKs, an AAR, SDK sources and a standalone Reveal Hi project. See [building and signing](docs/RELEASING.md) for verification commands.

## Privacy and hardware limits

- Reveal Hi has no internet permission. It uses app, channel, conversation and progress fields locally. A saved rule can contain a conversation ID or display title. Notification bodies and audio are never included in the SDK payload or beat export. Audio permission is requested only for the optional music visualiser. Reveal’s manual update check contacts GitHub.
- Each grant belongs to one installation. The host checks Binder identity and the installed signing certificates. Stopping a session, revoking access or losing its client cancels that client’s active effect. The host’s master switch, privacy indicators, quiet hours, device guards and hardware protections still apply.
- An SDK effect lasts at most 60 seconds. Sustained light tapers after 10 seconds, and the renderer automatically pauses for rest when needed. Effects may flash. Avoid flashing effects if sensitive to light.
- Short continuous effects can use Android 17 light sequences. The helper renders other effects in software. Deep sleep can delay software frames, cleanup, timers and reminders. Android’s acknowledgement cannot confirm that a physical LED changed. If an LED sticks, turn off Reveal, use the cleanup control in Setup and stop any competing renderer.

## Credits

The launcher icons are original vector drawings inspired by [Eric Hacke’s “Surprised Cat”](https://sillycat.wiki/index.php?title=Scientists_Reveal_the_Hi_cat) and the [“Scientists reveal the Hi” meme](https://meme.com/memes/scientists-reveal-the-hi). In the source repository, edit the SVG paths in [artwork](artwork) and run `bash scripts/build-icons.sh` to refresh the colour and themed Android drawables.

Forked from [HiLight Studio](https://github.com/DhananjayBhosale/hilight-studio) by Dhananjay Tech and contributors. Licensed under the [MIT License](LICENSE). The upstream technical notes, changelogs and store assets are retained as historical references. Reveal is independent of Google and Nothing.
