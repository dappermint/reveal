# Reveal

Reveal gives Android apps a way to control the eight RGB lights around the flash on a Pixel 11 Pro, Pro XL or Pro Fold. **Reveal Hi** is the everyday companion app and a full example of the public protocol. Both apps use Kotlin and Jetpack Compose. The SDK is a Java Android library that works from Kotlin or Java.

**Experimental development build · 0.1.1**. The renderer targets Android 17 (API 37). You can try Reveal Hi’s interactive preview on Android 8 or newer, even without a connected ring. On a Pixel 11 Pro XL the Shizuku renderer detected all eight LEDs. Visible output and timing still need physical verification.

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
2. Turn on the switch in **Live**. Check that the renderer reports eight LEDs. For a quiet baseline, leave ambient lighting off. Avoid running a second HiLight controller or duplicating notification rules across the two apps.
3. **Open Reveal Hi → Ring**. If you see **Allow access**, tap it and confirm `io.github.dappermint.reveal.hi` in Reveal. Tap **Play pattern**. Manage access in **Reveal → Setup → Connected apps**. A [managed installation](docs/SDK.md#managed-installations) can preapprove Reveal Hi.
4. For automatic lights, enable **Background monitoring** in Reveal Hi. In **Alerts**, grant Android notification access for calls, messages, progress and flip-to-quiet. Monitoring is user-started and has a Stop action. It must be started again after a reboot.

Android restricts direct device light control. Only the host’s helper needs elevated access. The SDK has no privileged permission, account, network or API key requirement. See [the upstream hardware findings](https://github.com/DhananjayBhosale/hilight-studio/blob/d9cf449561782032a49e4d3e9983fa64c0235b16/docs/TECHNICAL.md) for the permission and device details.

## What Reveal Hi does

- **Ring** previews patterns, adjusts brightness and color, shows a charge meter on plug-in and at full charge, and displays media volume changes. Flip to quiet requests silent alerts while the phone is face down and the light route is ready. Android controls whether the request takes effect.
- **Alerts** maps apps, channels and conversations to colors and patterns. A conversation wins over its channel, then the app default applies. Calls repeat while the incoming notification is present. Live progress fills the ring when another app reports a percentage. Essential reminders share up to eight segments and breathe for 1.8 seconds every 15 seconds until dismissed.
- **Compose** provides an eight-beat sequencer. Paint one LED at a time, adjust tempo, add fades, audition tones, and save or import a beat as JSON. Choose **My beat** for calls, notifications or specific rules. Tones play only during composition previews.
- **Tools** includes a focus timer with an optional face-down start, music visualization while visible, reverse and split progress, a short white ring light, countdowns, a weekly bedtime schedule and connection controls.

Reveal Hi follows the strip-based [Glyph Interface](https://support.nothing.tech/hc/en-us/articles/16770135458193-What-is-the-Glyph-Interface) interaction model. It has its own protocol. Apps built for Nothing’s SDK need to integrate Reveal, and Android retains control of system ringtones, notifications and the dialer. Call and conversation identification depends on what the posting app provides. The visualizer depends on Android making the playback mix available.

## Develop with Reveal

```kotlin
val route = Frame.BLACK.with(0, 0xCAFF64).with(7, 0x386911)
val orbit = Effect.rotate(route, 125, false, 3)
val request = client.play(orbit)  // After the READY callback
```

The [SDK guide](docs/SDK.md) covers installation, consent, session lifetime, Java and Kotlin examples, the wire format, and checking your integration on a phone. Run `bash scripts/build-toolkit.sh` to build `build/reveal-0.1.1.zip` with both APKs, an AAR, SDK sources and a standalone Reveal Hi project. See [building and signing](docs/RELEASING.md) for verification commands.

## Privacy and hardware limits

- Reveal Hi has no internet permission. It uses app, channel, conversation and progress fields locally. A saved rule can contain a conversation ID or display title. Notification bodies and audio are never included in the SDK payload or beat export. Audio permission is requested only for the optional music visualizer. Reveal’s manual update check contacts GitHub.
- Each grant belongs to one installation. The host checks Binder identity and the installed signing certificates. Stopping a session, revoking access or losing its client cancels that client’s active effect. The host’s master switch, privacy indicators, quiet hours, device guards and hardware protections still apply.
- An SDK effect lasts at most 60 seconds. Sustained light tapers after 10 seconds, and the renderer reserves half of each ten-minute duty window for rest. Effects may flash. Avoid flashing effects if sensitive to light.
- Short continuous effects can use Android 17 light sequences. The helper renders other effects in software. Deep sleep can delay software frames, cleanup, timers and reminders. Android’s acknowledgement cannot confirm that a physical LED changed. If an LED sticks, turn off Reveal, use the cleanup control in Setup and stop any competing renderer.

## Credits

Forked from [HiLight Studio](https://github.com/DhananjayBhosale/hilight-studio) by Dhananjay Tech and contributors. Licensed under the [MIT License](LICENSE). The upstream technical notes, changelogs and store assets are retained as historical references. Reveal is independent of Google and Nothing.
