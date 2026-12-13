# Designing for a face-down Pixel

This is the interaction guide for Reveal and Reveal Hi. It applies Google’s public Android and Material guidance to rear-facing lights. The product decisions here belong to this project.

## What someone should be able to tell at a glance

Google describes [HiLight](https://blog.google/products-and-platforms/devices/pixel/pixel-11-pro-hilight/) as a way to stay informed with the screen down. [Nothing’s Phone (2)](https://checkout-eu.nothing.tech/pages/phone-2) gives different parts of the phone different jobs. The Pixel groups eight channels under a small diffuser. A pattern needs to read across a desk even when individual segments blend together.

Use timing to identify the event, colour to identify the source, and the length of a lit arc for quantity. Start with a double pulse for a message, an orbit that repeats for a ringing call, and a slow breath for a pending reminder. An incoming call takes priority over a progress update. A new message can interrupt a background meter. A manually requested preview can be stopped. The host always has the last word on whether output is safe.

## The daily path

1. **Connect once in Reveal.** Live shows the phone, the state of the lights and a relevant action. A short test can be stopped. A person who sees paused lights should get a reason and a recovery step. Keep the internal safety calculation out of the interface.
2. **Try a pattern in Reveal Hi.** Lights offers an on-screen preview before setup. Let the person choose whether to run automatic lights. A focus timer runs on its own.
3. **Choose what matters.** Alerts offers notification access in context. Star a recent caller, conversation, category or app in one tap. Use **Essential only** to silence ordinary message lights while keeping call and progress choices independent.
4. **Return without starting over.** Preserve explicit colours, app rules and beats on upgrade. Each navigation destination keeps its scroll position. A background task has a stop action and a visible control in the app.

## Which Glyph experiences carry across

The comparison covers the original segment-based interface. Sources include the [Phone (2) user guide, pages 6–7](https://nothing.wiki/download/phone_2_user_guide.pdf#page=6), [Nothing’s feature overview](https://checkout-eu.nothing.tech/pages/phone-2), [Flip to Glyph](https://support.nothing.tech/hc/en-us/articles/16770179697041-What-is-the-Flip-to-Glyph-feature) and [ringtone personalisation](https://support.nothing.tech/hc/en-us/articles/16770194373393-How-do-I-personalise-the-Glyph-Interface-for-ringtones).

| Everyday task | Pixel interaction | Boundary |
| --- | --- | --- |
| Switch the lights on or off | Use HiLight on Live, or add the Reveal Quick Settings tile in Setup. Brightness in Reveal Hi scales its own patterns. | Taking control of the ring and starting a listener are separate choices. |
| Recognise a call or message | Choose independent defaults, then a person, notification category or app. A more specific rule wins. | Identity depends on what the publisher supplies. Android keeps control of ringtones and vibration. |
| Find an important missed alert | Star the source. Up to eight sources share the ring. The arrangement changes as alerts are dismissed. | Repeat a short breath every 15 seconds while pending. This respects the renderer’s light-time limit. Sleep may delay reminders. |
| Quiet the phone by turning it over | Flip to quiet requests silence only with an active light connection, listener access and a face-down signal. A brief pulse acknowledges the request. | Android decides which effects to suppress. Picking up or losing the connection releases the request. |
| Check a trip, delivery or download | Read ordinary numerical progress and Android [progress-centric updates](https://developer.android.com/develop/ui/views/notifications/progress-centric), including segmented journeys. | Ignore indeterminate updates. Never estimate a percentage from private message text. Integrations with individual services require them to publish progress. |
| Check battery and volume | Show charge when plugged in, at full charge and when placed face down on charge. Display media volume after a change. | Automatic lights must be on. Quiet hours and higher-priority patterns apply. |
| Focus or wind down | Start a timer immediately or on a flip, pause it and resume it. Set bedtime by starting weekday and local time. | The timer tracks elapsed time, skips missed pulses and counts down the last eight seconds. It cannot guarantee exact wake-up during deep sleep. |
| Make a pattern | Tap eight beats using Dot, Pair, Ring and Rest. Edit one channel, adjust timing, preview tones, undo, share a beat or assign it to calls and alerts. | Tones are local to the editor. The JSON file contains only the beat. |
| Use the lights as tools | Try the short white ring light, photo countdown or music visualiser. | The camera shutter stays manual. Music uses the available playback mix while the screen is open. |
| Know what the system is doing | Turn off Use HiLight to return the ring to the system. | Pixel’s private assistant phases, camera shutter and reverse-charging integrations have no equivalent input in this app. |

## A visual language for the two apps

- **Shape and hierarchy.** The prominent surface answers whether the lights work. Label every primary action with a verb. Use smaller grouped rows for the next choice. Put experimental playback controls and diagnostics one step deeper. [Google’s Material 3 Expressive research](https://design.google/library/expressive-material-design-google-research) supports emphasis for key actions and familiar layouts for repeated tasks.
- **Navigation.** Keep Lights, Alerts and Tools stable. Open editors with a Back action. Use a rail when space allows. Follow Android’s [navigation guidance](https://developer.android.com/develop/ui/compose/components/navigation-bar) and [adaptive layouts](https://developer.android.com/develop/ui/compose/layouts/adaptive/build-adaptive-navigation).
- **Three independent colours.** Android supplies interface surfaces and paired foreground roles, with a light and dark fallback. Reveal Hi can follow the system accent for light output. Explicit RGB values stay fixed. The phone illustration uses the actual casing finish. See [Material 3 in Compose](https://developer.android.com/develop/ui/compose/designsystems/material3) and [Android colour roles](https://developer.android.com/design/ui/mobile/guides/styles/color).
- **Hardware fidelity.** The Pro XL illustration follows the [Google Store’s front-on product views](https://store.google.com/us/config/pixel_11_pro?hl=en-US) and [finish list](https://store.google.com/product/pixel_11_pro_specs?hl=en-US). The renderer reads only `ro.boot.hardware.color` and reports a recognised finish for Pro and Pro XL. The factory theme resources identify BEG as Dune (confirmed as Canyon), BLK as Obsidian, SLV as Fog and GRY as Pine (inferred to be Olive). Keep this match local. An explicit finish takes precedence. Show the entire phone. Both enlarged rings are diagrams of all eight channels. The small diffuser on the phone shows their combined colour.
- **Accessible controls.** Give each switch one labelled target. Pair colour with text, selection marks and a distinct rhythm. Keep interactive targets at least 48 dp. Keep rounded masks clear of text and switch labels. Wrap controls when text grows, honour the system animation setting for previews and keep every repeating mode stoppable. Follow [Compose accessibility defaults](https://developer.android.com/develop/ui/compose/accessibility/api-defaults).
- **Consent.** Explain what a permission enables at the moment it becomes useful. Keep timers and previews available if access is declined. Never turn on notification reading because someone pressed a timer button. See [Android permission guidance](https://developer.android.com/training/permissions/requesting).

## Release review

Check the first run with no host, no listener, a disconnected host, a working ring and an intentional pause. Try the smallest supported layout at doubled font size, dark mode, a different wallpaper and a wide window. Dismiss a starred notification mid-pulse, take a call during progress, cross midnight during bedtime, and stop a timer while alerts stay on. Confirm each result on the actual device before claiming physical timing or colour accuracy.
