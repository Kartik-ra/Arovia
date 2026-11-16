# Arovia

A personal health companion for Android. It keeps your medicines on schedule, helps you see what's in your food, pulls your watch data into one place and has an assistant you can ask plain-language questions. Everything is stored on the phone. There's no account and no server.

I built it because most health apps are either too cluttered for my parents or too bare for me. The goal was one app that's quick to read at a glance, with large touch targets and a text-size setting, but still has real depth underneath.

<!-- Add screenshots to docs/screenshots and uncomment
<p align="center">
  <img src="docs/screenshots/home.png" width="220">
  <img src="docs/screenshots/food.png" width="220">
  <img src="docs/screenshots/medicines.png" width="220">
</p>
-->

## What it does

**Home** – greeting, a week strip, a calorie gauge with protein/carbs/fat, stat tiles (heart rate, steps, sleep, active energy, SpO₂, water), today's doses, insights and a one-tap emergency dial.

**Medicines** – scan a prescription (on-device OCR, plus an AI pass if you add a key), check what it found, then get reminders with Taken / Snooze / Skip right from the notification. Nothing is saved until you've reviewed it, and the app never suggests changing a dose.

**Food** – photograph a meal, search a food, or scan a packaged label. Labels get an *Arovia Food Score* that is computed by plain code (you can see how), not by a model. Diary with daily and macro targets.

**My Health** – Health Connect data (heart, sleep, activity, oxygen, body, more) with Day / Week / Month / Custom ranges. Add manual readings too. Sample data is available so you can try it without a watch, and it's always labelled as sample.

**Arovia AI** – chat with voice in and out. A local check catches urgent symptoms and shows an emergency message without calling any model.

**Also:** breathing exercise, PDF health reports you can share after confirming, connected-devices screen, privacy controls, three text sizes, an "easy mode" and light haptics.

## Design

Light only: white surfaces with soft pastel accents. I dropped the dark theme because it never looked as good as the light one. Colour is never the only signal, so every status also has an icon or a word, and every control has a screen-reader label.

## Build it

You need Android Studio Ladybug (2024.2) or newer.

1. Clone the repo and open the folder in Android Studio.
2. Let Gradle sync (first time takes a few minutes).
3. **Build → Build APK(s)**. The file lands in `app/build/outputs/apk/debug/app-debug.apk`.
4. Copy it to your phone, or press Run with USB debugging on.

Min Android is 8.0 (API 26). Health Connect is built in on Android 14+. On older versions install it from the Play Store.

## AI keys

No key ships with the app. Go to **Settings → Arovia AI**, choose a provider, paste your key and press **Test connection**. Keys are stored on the device and only sent to the provider you picked.

| Provider | Free tier | Reads photos |
|---|---|---|
| Google Gemini | yes (varies by account) | yes |
| Groq | yes | yes |
| OpenRouter | `:free` models | some |
| Mistral | yes | yes |
| Cerebras | yes | no |
| Anything OpenAI-compatible | depends | depends |

Leave the model on **auto** and the app asks the provider what your key can use, tries free ones first and falls through if one is busy. Without any key, prescription and label reading still work through on-device ML Kit, and everything else except chat and meal photos is unaffected.

## Layout

```
app/src/main/java/com/arovia/app/
  ai/         provider clients (Gemini + OpenAI-compatible), image helpers
  data/       Room database, preferences
  health/     Health Connect reader (read-only), sample data
  logic/      scheduling, prescriptions, labels, food score, insights, reports
  reminders/  alarms and notification actions
  ui/         theme, components, charts, screens
```

## Notes and limits

- Handwriting OCR is imperfect, which is why every scan has a review step.
- Calories from meal photos are rough estimates and labelled that way.
- Some phone makers (Xiaomi, Oppo, Vivo, Samsung's sleeping apps) kill background alarms. If reminders don't fire, exempt Arovia from battery optimisation.
- If the app closes unexpectedly it shows the error on the next launch with a Copy button. Pasting that into an issue helps a lot.

## Roadmap

- [ ] Wear OS companion
- [ ] Export / import backup
- [ ] Home-screen widgets
- [ ] More languages

## Disclaimer

Arovia gives general wellness information. It doesn't diagnose, prescribe or replace a doctor. For anything urgent, call your local emergency number.

## License

MIT. See [LICENSE](LICENSE).
