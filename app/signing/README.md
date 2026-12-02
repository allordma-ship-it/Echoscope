# Test signing key

`echoscope-test.keystore` signs the **debug** APK (`app-debug.apk`) in CI and on every developer
machine, so each new test build installs over the previous one on a phone.

- Store / key password: `android`, alias: `echoscope-test` (public on purpose – test builds only).
- Do **not** use this key for a Play Store release. A release needs its own private upload key,
  kept out of the repository (e.g. in GitHub Actions secrets).
