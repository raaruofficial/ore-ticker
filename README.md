# ORE Ticker

A tiny, free, read-only ticker for the ORE mining game on Solana.

- **`app/`** — the Android app (native Kotlin, Jetpack Compose +
  Material 3). Shows the live round and countdown, the motherlode
  history, and — via a connect-only wallet lookup — your own deploy
  record from the ORE census. The app never signs a transaction or a
  message; the wallet connect is an authorize-only read key.
- **`feed/`** — the feed service (Python 3, stdlib only). It
  republishes the estate ORE poller's settled rounds and reads the
  live Board/Round accounts on-chain. Strictly read-only against the
  poller tree; see `feed/README.md` for endpoints and the read-only
  discipline.
- **`docs/`** — the static feed snapshot served by GitHub Pages
  (T1 hosting, 2026-12-03): the feed's `--emit` output arranged in
  the app's `/v1/...` path shape. Covers the live round and
  motherlodes; the wallet endpoint needs the live feed service.

Builds run in GitHub Actions (`.github/workflows/android.yml`) —
unit tests, then a debug APK artifact on every push to `main`.
Release builds are tag-triggered and signed from repo secrets only;
no signing material is ever committed.
