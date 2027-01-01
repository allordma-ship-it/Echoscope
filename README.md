# EchoScope

Offline guide to transthoracic echocardiography (TTE) for Android, in German, English and
Arabic (RTL). Package `com.sonopulse.echoguide`, minSdk 26, targetSdk 36.

## Features

- **View cockpit** for all standard TTE views: real cine loops (Media3 ExoPlayer) with ECG timing,
  ED / ES freeze, colour Doppler loops, step-by-step probe guidance, orientation drawings and
  schema drawings with caliper / Doppler-cursor overlays.
- **Valve assessment** for the aortic, mitral, tricuspid and pulmonary valve: grading criteria,
  an interactive measurement guide (Vmax, VTI, PHT, E/A, TAPSE, PISA, VC) and spectral traces.
- **Pathology gallery** with real loops and stills of common findings.
- **Clinical calculators**: LVEF by biplane Simpson with SV / CO / CI, LV mass / LVMI / RWT
  (Devereux, ASE/EACVI 2015 geometry), AVA (continuity equation), PISA EROA / regurgitant volume
  for MR and TR (ASE 2017), sPAP / RVSP, diastolic function and LA pressure (ASE 2025),
  MVA by PHT (ACC/AHA 2020 severity), and pediatric Z-scores from the PHN Normal Echocardiogram Database (Lopez et al.,
  Circ Cardiovasc Imaging 2017) incl. coronary arteries with the AHA 2017 Kawasaki classification.
- **Learning modes**: "Test your measurement" (place the caliper on the frozen frame, then check
  length and end-point accuracy against the reference), a spot quiz (name the view or the
  pathology from a real loop) and a side-by-side "compare with normal" in the pathology gallery
  (one shared player, the other side keeps its last frame).
- **Global offline search** across views, steps, normal values, valves, pathology and calculators.
- **Reference values** and guideline sources; light / dark theme; works fully offline.

## Code structure

`app/src/main/java/com/sonopulse/echoguide/`:

| Package | Contents |
| --- | --- |
| `MainActivity.kt` | Entry point, navigation scaffold, search / quiz / pathology overlays |
| `core/data` | Protocol models and loading (`DataLayer`), DataStore settings, persistent checklists |
| `core/media` | The shared ExoPlayer (`rememberEchoPlayer`), loop state, media registry and image loader |
| `core/ui` | Theme and colours, logo, number field, zoomable SVG, full-screen dialog |
| `features/cockpit` | View cockpit (`ViewCockpit`, stage, diagram, deck, reference panels), calipers, ECG, console, guided exam, measurement quiz |
| `features/valves` | Valve assessment and spectral traces |
| `features/calculators` | Echo calculators and pediatric Z-scores |
| `features/pathology` | Pathology gallery and compare-with-normal |
| `features/quiz` | Spot quiz |
| `features/search` | Offline search index and dialog |
| `features/settings` | Settings screen and view model |

## Build and test

Requires JDK 17 (the Android SDK is resolved through `local.properties` / `ANDROID_HOME`).

```bash
./gradlew testDebugUnitTest   # unit, Robolectric and screenshot tests
./gradlew lintDebug           # Android lint
./gradlew assembleDebug       # debug APK
./gradlew assembleRelease     # R8-minified, unsigned release APK
```

CI (`.github/workflows/echoscope.yml`) runs the tests, lint and the release build on every push
to `main`, and uploads the APK and the reports as artifacts.

## Media licensing

The bundled loops and images come from several sources with different licences (CC BY-SA,
CC BY-NC, CC BY, permission-based). Every file is listed in [`ASSET_LICENSES.md`](ASSET_LICENSES.md)
and registered at runtime in `app/src/main/assets/media/media_registry.json`; credits are shown in
Settings › "About EchoScope & image credits". Some media do **not** allow commercial use – see
[`FUTURE_COMMERCIAL_MIGRATION.md`](FUTURE_COMMERCIAL_MIGRATION.md) before any commercial release
(`python3 scripts/check_commercial_assets.py` reports restricted files).

## Disclaimer

EchoScope is an educational tool for learning echocardiography. It is not a medical device, does
not provide diagnoses and must not replace clinical judgement, formal training or the current
guidelines.
