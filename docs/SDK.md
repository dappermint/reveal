# Reveal SDK · protocol 1

The SDK is an Android library for Java and Kotlin. It requires API 26 or later. Physical output also requires an approved connection to Reveal on a supported Android 17 Pixel. The library adds a package visibility query for Reveal, with no application permissions. These examples use SDK 0.1.0 and work with Reveal 0.2.0.

## Add the SDK

In the toolkit ZIP, open `Reveal-Hi` in Android Studio for a standalone working example. To add the SDK to another app, copy `Reveal-Hi/sample/libs/reveal-sdk-0.1.0.aar` into that app’s `libs` directory and add this to the module’s Kotlin Gradle file.

```kotlin
dependencies {
    implementation(files("libs/reveal-sdk-0.1.0.aar"))
}
```

From a source clone, either depend on `project(":sdk")` or run `./gradlew :sdk:publishToMavenLocal`. For the local Maven option add `mavenLocal()` to your consuming project’s repositories and depend on `io.github.dappermint:reveal-sdk:0.1.0`. There is no public Maven release.

## First light in Kotlin

Here is a complete foreground activity using AndroidX Activity. Tap the button to grant access or play. The access screen must be launched for a result from an activity so Android can identify the caller. Request access on a user action. The host never launches consent from a background service.

```kotlin
import android.content.ActivityNotFoundException
import android.os.Bundle
import android.widget.Button
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import io.github.dappermint.reveal.sdk.Effect
import io.github.dappermint.reveal.sdk.Frame
import io.github.dappermint.reveal.sdk.Reveal

class RingActivity : ComponentActivity() {
    private var client: Reveal? = null
    private var status = Reveal.Status.DISCONNECTED
    private lateinit var button: Button
    private val requestAccess = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { client?.refresh() }

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        button = Button(this).apply {
            text = "Connect"
            setOnClickListener {
                when (status) {
                    Reveal.Status.NEEDS_ACCESS -> try {
                        requestAccess.launch(Reveal.accessIntent())
                    } catch (_: ActivityNotFoundException) {
                        text = "Install Reveal"
                    }
                    Reveal.Status.READY -> {
                        val led = Frame.BLACK.with(0, 0xCAFF64)
                        client?.play(Effect.rotate(led, 125, false, 2))
                    }
                    Reveal.Status.ACCEPTED -> client?.stop()
                    else -> client?.refresh()
                }
            }
        }
        setContentView(button)
    }

    override fun onStart() {
        super.onStart()
        client = Reveal.connect(this) { _, event, count ->
            status = when (event) {
                Reveal.Status.COMPLETE, Reveal.Status.INTERRUPTED,
                Reveal.Status.STOPPED -> Reveal.Status.READY
                else -> event
            }
            button.text = when (status) {
                Reveal.Status.READY -> "Play on " + count + " LEDs"
                Reveal.Status.ACCEPTED -> "Stop"
                Reveal.Status.NEEDS_ACCESS -> "Allow light control"
                else -> status.name + " · retry"
            }
        }
    }

    override fun onStop() {
        client?.close()
        client = null
        super.onStop()
    }
}
```

`Reveal.hostIntent(context)` returns the host’s launcher intent, or null if unavailable. Recheck after setup with `refresh()`. An activity that closes on stop reconnects when it starts again. For background work keep the connection in a user-visible service for the duration of the feature. Reveal Hi demonstrates sharing a single session while its activity and service overlap.

## Java example

Keep the returned client as a field in an activity or service. This example displays a two-color gauge when a user presses a button after the host reports `READY`.

```java
import io.github.dappermint.reveal.sdk.*;

// Inside an Activity
private Reveal client;
private boolean ready;

@Override protected void onStart() {
    super.onStart();
    client = Reveal.connect(this, (id, status, channels) -> {
        ready = status == Reveal.Status.READY || status == Reveal.Status.COMPLETE;
    });
}

void displayProgress(double percent) {
    if (!ready) return;
    Frame ring = Frame.BLACK.arc(0, 2, 0xff87bc)
            .progress(2, 6, percent, 0x65f4bf, false);
    long id = client.show(ring, 2500);
}

@Override protected void onStop() {
    client.close();
    super.onStop();
}
```

## Drawing and playback

A frame is eight colors in Android light ordinal order, 0 through 7. Each channel takes `0xRRGGBB`. Public frame constructors ignore alpha. A zero RGB value is dark. Android and firmware decide the physical orientation, minimum visible brightness and frame timing. Calls return immutable values, and array accessors make defensive copies.

| Operation | Semantics |
| --- | --- |
| `Frame.of(c0, …, c7)`, `Frame.fill(rgb)`, `Frame.BLACK` | Start from raw channels, one color or darkness. |
| `with(i, rgb)`, `arc(start, count, rgb)` | Change one LED or a consecutive run of 1–8 LEDs. Arcs wrap through 0. |
| `Frame.progress(percent, rgb, reverse)` | Fill the ring from 0 through 100 percent. A fractional LED gets proportional brightness. |
| `frame.progress(start, count, percent, rgb, reverse)` | Fill an arc and clear its unused remainder, preserving all other channels. |
| `rotate(steps)`, `dim(scale)` | Rotate by signed LED steps, or scale RGB by 0–1. Effects also support `dim`. |
| `Effect.hold(frame, ms)` | Hold a single frame. Equivalent to submitting `client.show(frame, ms)`. |
| `Effect.blink(frame, on, off, cycles)` | Alternate a frame and black. |
| `Effect.breathe(frame, period, gap, cycles)` | Fade in and out over a period, then pause for the optional gap. |
| `Effect.rotate(frame, step, reverse, cycles)` | Advance one position per step. A cycle spans all eight positions. |
| `Effect.countdown(rgb, step, reverse)` | Fade out one segment at a time over eight steps. |
| `effect.sample(elapsedMs)` | Preview the same timeline locally, returning black outside its duration. |

Times are milliseconds. Each hold or fade is at least 34 ms. A breathe period must fit two such fades. A zero gap is allowed. An effect has 1–128 steps and lasts at most 60,000 ms including all cycles. The builder rejects malformed input before sending it. Use elapsed time for previews.

```kotlin
val mark = Frame.BLACK.arc(7, 2, 0x65F4BF)
val effect = Effect.Builder()
    .fade(Frame.BLACK, mark, 300)
    .hold(mark, 200)
    .fade(mark, mark.rotate(4), 400)
    .fade(mark.rotate(4), Frame.BLACK, 300)
    .repeat(2) // Two cycles in total
    .build()
val firstPeak = effect.sample(300)
val requestId = client.play(effect.dim(0.65))
```

## Session behavior

Use the main thread for SDK calls. All callbacks arrive asynchronously on that thread. `play`, `show` and `stop` return positive request IDs. Connection and revocation events use zero. Channel count zero means unknown. Correlate by ID because replacing a playing request interrupts the old ID before accepting the new one. A rejected replacement does not stop the active effect.

| Callback | Meaning and next action |
| --- | --- |
| `READY` | The host can accept work. |
| `ACCEPTED` | Playback was scheduled. The lights can still be masked by system activity. |
| `COMPLETE`, `INTERRUPTED` | The host timer expired or a request was displaced, stopped or revoked. Neither confirms physical output. |
| `STOPPED` | Your stop was processed. Another session’s effect is unaffected. |
| `NEEDS_ACCESS` | Ask the user to grant access, then refresh. |
| `DISABLED`, `OFFLINE`, `UNSUPPORTED` | Check the master switch, helper availability or channel count. |
| `SUPPRESSED` | A user guard or duty rest applies. Wait for the condition to change. |
| `BUSY` | Another session or host alert owns the ring, or this UID has four sessions. |
| `RATE_LIMITED` | Coalesce updates. Accepted plays must be at least 100 ms apart. The service also bounds its pending queue. |
| `INVALID`, `INCOMPATIBLE` | Correct the payload or use matching protocol versions. |
| `UNAVAILABLE`, `DISCONNECTED` | Check installation and call `refresh()` when ready to retry. |

Only one client plays at a time. Do not stream one Binder request per animation frame. Send the entire effect once. For live gauges, coalesce readings and give each update a finite lifetime. The ADB transport polls, so a very short request can expire in transit. `stop()` cancels only this connection’s output. `close()` also unbinds, drops future callbacks and is safe to call twice. Binder death triggers host cleanup.

## Managed installations

Starting with Reveal and Reveal Hi 0.1.1, an administrator can approve the companion through Android. Install both APKs with the same signer. For example, on a device managed through ADB, run these commands after installing Shizuku, Reveal and Reveal Hi.

```sh
adb shell pm grant --user 0 io.github.dappermint.reveal moe.shizuku.manager.permission.API_V23
adb shell pm grant --user 0 io.github.dappermint.reveal.hi io.github.dappermint.reveal.permission.CONTROL_LIGHTS
```

Start Shizuku separately. Its manager may also prompt for approval, especially on Android 17. Only Reveal needs access to Shizuku.

Reveal checks the light permission on every request. It also requires the single package `io.github.dappermint.reveal.hi` on the calling UID and an exact match to Reveal’s current signing certificates. Other SDK clients use the normal access screen. The host still controls playback through **Live**.

To remove managed access, remove the grant from the device policy and revoke `CONTROL_LIGHTS` in Android or with `adb shell pm revoke --user 0 io.github.dappermint.reveal.hi io.github.dappermint.reveal.permission.CONTROL_LIGHTS`. An earlier manual approval stays separate. Remove it in **Reveal → Setup → Connected apps** to withdraw both grants.

## Protocol v1

The explicit host package is `io.github.dappermint.reveal`. Its exported components are `.AccessActivity` and `.RevealService`. The two [AIDL interfaces](https://github.com/dappermint/reveal/tree/main/sdk/src/main/aidl/io/github/dappermint/reveal/sdk) are one-way. The listener Binder paired with the calling UID identifies a session. Keep it stable across requests.

- `request(version, command, id, sequence, listener)` uses version 1. Commands are OPEN (1, also refresh), PLAY (2), STOP (3) and CLOSE (4). Only PLAY needs an array. CLOSE has no acknowledgement.
- `onEvent(id, status, channels)` returns codes from `Reveal.Status`. The service resolves the actual Binder UID and requires a single matching package, first installation time and signing certificate set. Grant changes invalidate the session. No client supplies a package name, privileged handle or renderer document.
- `Effect.encode()` returns signed 32-bit integers. The first word is the total cycle count. Every subsequent group has exactly 17 words, consisting of duration, eight initial RGBs and eight target RGBs. Equal frames hold. Different frames interpolate each component linearly. Wire RGB values must be in `0..0xFFFFFF`. `Effect.decode()` applies the same bounds as the builder.
- The helper samples relative to the host’s original elapsed start time. Eligible continuous effects of 0.5–10 seconds use a single Android [multi-light effect](https://developer.android.com/reference/android/hardware/lights/MultiLightEffect.Builder) with a terminal black point. Delays use whole 33 ms hardware periods. Black gaps, dimmed quiet hours, unsupported hardware, duty and taper boundaries or a rejected native request use software output. The host still monitors suppression, ownership and expiry.

## On-device checks

1. With no host installed, open Reveal Hi and check the preview and composer. Install Reveal without a managed grant and verify the first request needs consent. Cancel once, then allow and check for eight channels.
2. Choose Orbit and check the ordinal direction. Verify split progress at 0, 50 and 100 percent. Press Stop mid-effect, disable Live and revoke access during separate plays. Each should release the app’s output.
3. Try both Shizuku and ADB separately. Test a screen-off timer and a notification with the phone face down. Note any delay after deep sleep. Compare visible light with Setup diagnostics after startup, playback and cancellation.
4. Star two sources in Alerts, dismiss each notification and check segment redistribution. Turn off monitoring and confirm flip-to-quiet is released. Test music permission denial, beat export and import on a second installation.
5. Check that quiet hours and duty rest suppress automatic patterns. Record the Pixel model, build and renderer when reporting results. Exclude personal notification text and identifiers.
