# NoLauncher

Website: https://thrishankkuntimaddi.github.io/nolauncher/ · [Privacy](https://thrishankkuntimaddi.github.io/nolauncher/privacy.html) · [Terms](https://thrishankkuntimaddi.github.io/nolauncher/terms.html)

A calm Android home screen. **No icons. No badges. No notification dots. Just names.**
It doesn't give you more ways to open things — it gives you fewer, and holds you to your limits.

## What it does

- **Home** — up to 7 essential apps as plain text. Black, no wallpaper.
- **Widgets** — swipe right on home: time, weather for a city you choose, batteries (phone + connected Bluetooth devices), daily activities you tick off, steps and calories against a goal, days left until your dates, and today's calendar. Swipe right again, firmly, and they fill the screen. Turn each on or off in Settings → Widgets.
- **Side panel** — a short swipe left on home: your home names glide to the edge and turn into small monochrome icons, and a panel of important apps (names only, centred) fills the rest of the screen. Pure black, no tint. Width adapts to the screen.
- **To do** — swipe left once more from the side panel: its apps become a second column of icons, and a plain checklist takes the rest. Swipe left again, firmly, and the icons slide away to leave only the list. Tap + (or Enter) for the next task, tick it off, clear what's done.
- **Search bar + dock** — "Search apps" with a round button beside it. Tap the button: search shrinks to a circle and a dock of small monochrome icons opens (Focus, Settings, quick apps — scroll sideways). Tap the circle or › to get the search bar back.
- **Search does more** — type a sum (`12*8`, `15% * 240`) for the answer, or anything that isn't an app to add it to your tasks or search the web.
- **No duplicates** — an app lives in one place: home, the side panel or the dock. Adding it to another moves it.
- **All apps** — swipe up for an A–Z list that curves away like a drum. Swipe sideways to walk through groups (Messaging, Phone, AI, Social, Watch & Listen, Finance, Shopping & Food, Travel, Work, Tools, Utilities, Games, Other) — it loops.
- **Time limits** — daily minutes per app (e.g. X 10 min, Reddit 5 min, YouTube 10 min). A quiet pill warns at 5 min and counts down the last minute; at zero the app closes and you're sent home.
  - Stricter limits apply now; looser ones (or removing one) only start **tomorrow**.
  - Studying? **One** 15-minute extension per app per day, after a 10-second pause.
- **Who's waiting** — swipe down for which apps have notifications: name, count, time. Never the content.
- **Setup & Settings** — a step-by-step setup on first launch; everything is editable later from ⚙ in the dock.

## Gestures

| Gesture | Action |
|---|---|
| Swipe right on home | Widgets |
| Swipe left on home | Panel of important apps |
| Swipe left twice on home | To-do list (swipe right to go back) |
| Swipe up | All apps (swipe sideways there for groups) |
| Swipe down | Who's waiting (notification names) |
| Long-press an app | Keep on home, time limit, rename, hide, info, uninstall |
| Tap ⁘ beside search | Open the dock (circle or › closes it) |
| Long-press the dock | Edit dock (drag ≡ to rearrange) |
| Long-press a panel / group title | Edit it |
| Long-press empty home | Settings |

## Install

1. Download `NoLauncher-v*.apk` from [Releases](../../releases/latest) and install it.
   - **Play Protect "App blocked"?** Some regions block APKs that request Accessibility/notification access when installed from a browser. Install from a computer instead: enable USB debugging, then `adb install -r NoLauncher-v*.apk`.
2. Open **NoLauncher → Get started**, choose it as your default **Home app**, pick your essentials.
3. The setup walks you through permissions (later: ⚙ → Permissions).

> **Android 13+:** for apps installed from an APK, the Accessibility and Notification access switches may be greyed out ("Restricted setting"). Open *Settings → Apps → NoLauncher → ⋮ → Allow restricted settings*, then try again.

**Privacy:** the time-limit service only looks at *which app* is in front (its package name). It never reads screen content. Nothing leaves your phone, except the city you pick for the optional weather widget (sent to [Open-Meteo](https://open-meteo.com)).

## Build

Requires JDK 17 and the Android SDK (compileSdk 36). Min Android 5.0.

```sh
./gradlew assembleDebug
./gradlew assembleRelease   # signed if a keystore.properties exists (see app/build.gradle.kts)
```

## Google Play

See [PLAY_STORE.md](PLAY_STORE.md). Build the bundle with `./gradlew :app:bundleRelease`.
