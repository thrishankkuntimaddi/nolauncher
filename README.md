# NoLauncher

Website: https://thrishankkuntimaddi.github.io/nolauncher/ · [Privacy](https://thrishankkuntimaddi.github.io/nolauncher/privacy.html) · [Terms](https://thrishankkuntimaddi.github.io/nolauncher/terms.html)

A calm Android home screen. **No icons. No badges. No notification dots. Just names.**
It doesn't give you more ways to open things — it gives you fewer, and holds you to your limits.

## What it does

- **Home** — up to 7 essential apps as plain text. Black, no wallpaper.
- **Widgets** — swipe right twice on home: time, weather for a city you choose, steps and calories against a goal, today's calendar, days left until your dates, today's screen time, and batteries (phone + connected Bluetooth devices). Swipe right again, firmly, and they fill the screen, where you can also add, rename, remove and rearrange. Turn each on or off in Settings → Widgets.
- **Report** — how your last 7 or 30 days went: tasks, daily activities, steps and screen time. At the bottom of the widgets, or in Settings.
- **Side panels** — a short swipe left or right on home: your home names glide to the edge and turn into small monochrome icons, and a panel of important apps (names only, centred) fills the rest of the screen. Pure black, no tint. Width adapts to the screen.
- **Most used apps** — the swipe right panel and the dock fill themselves once a day with the apps you open most. Apps keep their spot, and apps with a time limit stay out. Pick apps yourself and that list is yours; switch it back on any time by editing the list. Works best with App usage allowed; without it, only opens from NoLauncher count.
- **To do** — swipe left once more: the panel's apps become a second column of icons and your daily activities and tasks take the rest: activities on top, tasks below, and only the tasks scroll. At midnight activities go back to not done, ready for the new day. Tap one to mark it done or undo. Swipe left again, firmly, for the list alone, where you write, edit, remove, rearrange and set reminders.
- **Search bar + dock** — "Search apps" with a round button beside it. Tap the button: search shrinks to a circle and a dock of small monochrome icons opens (Focus, Settings, quick apps — scroll sideways). Tap the circle or › to get the search bar back.
- **Search does more** — call someone from your contacts, type a sum (`12*8`, `15% * 240`) for the answer, or add what you typed to your tasks.
- **No duplicates** — an app lives in one place: home, the side panel or the dock. Adding it to another moves it.
- **All apps** — swipe up for an A–Z list that curves away like a drum. Swipe sideways to walk through groups (Messaging, Phone, AI, Social, Watch & Listen, Finance, Shopping & Food, Travel, Work, Tools, Utilities, Games, Other) — it loops.
- **Time limits** — daily minutes per app (e.g. X 10 min, Reddit 5 min, YouTube 10 min). A quiet pill warns at 5 min and counts down the last minute; at zero the app closes and you're sent home.
  - Stricter limits apply now; looser ones (or removing one) only start **tomorrow**.
  - Studying? **One** 15-minute extension per app per day, after a 10-second pause.
- **Who's waiting** — swipe down and home drops to make room for which apps have notifications: name, count, time. Never the content. Swipe down again, firmly, for the whole screen.
- **Backup** — Settings → Save a backup writes your layout, tasks, routine, limits and report to one file you keep. Restore it from Settings or the welcome screen. If a time limit differs, the stricter one stays.
- **Setup & Settings** — a step-by-step setup on first launch; everything is editable later from ⚙ in the dock.

## Gestures

| Gesture | Action |
|---|---|
| Swipe right on home | Panel of apps · again: widgets · again, firmly: widgets alone |
| Swipe left on home | Panel of apps · again: to-do list · again, firmly: to-do list alone |
| Double-tap empty home | Lock the phone (needs Time limits on; Android 9+) |
| Swipe up | All apps (swipe sideways there for groups) |
| Swipe down | Who's waiting · again, firmly: whole screen |
| Long-press an app | Keep on home, time limit, rename, hide, info, uninstall |
| Tap ⁘ beside search | Open the dock (circle or › closes it) |
| Long-press the dock | Edit dock (drag ≡ to rearrange) |
| Long-press a panel / group title | Edit it |
| Long-press empty home | Settings |

## Install

1. Download [NoLauncher.apk](../../releases/latest/download/NoLauncher.apk) and install it. Any phone with Android 5.0 or newer.
   - **Play Protect "App blocked"?** Some regions block APKs that request Accessibility/notification access when installed from a browser. Install from a computer instead: enable USB debugging, then `adb install -r NoLauncher.apk`.
2. Open **NoLauncher → Get started**, choose it as your default **Home app**, pick your essentials.
3. The setup walks you through permissions (later: ⚙ → Permissions).

> **Android 13+:** for apps installed from an APK, the Accessibility and Notification access switches may be greyed out ("Restricted setting"). Open *Settings → Apps → NoLauncher → ⋮ → Allow restricted settings*, then try again.

**Privacy:** the time-limit service only looks at *which app* is in front (its package name), and locks the phone when you double-tap home. It never reads screen content. App usage (optional) is read on the phone to find your most used apps and screen time. Nothing leaves your phone, except the city you pick for the optional weather widget (sent to [Open-Meteo](https://open-meteo.com)).

## Build

Requires JDK 17 and the Android SDK (compileSdk 36). Min Android 5.0.

```sh
./gradlew assembleDebug
./gradlew assembleRelease   # signed if a keystore.properties exists (see app/build.gradle.kts)
```

## Google Play

See [PLAY_STORE.md](PLAY_STORE.md). Build the bundle with `./gradlew :app:bundleRelease`.
