# Wallet Spending Widget (Android)

Native Android Home Screen widget (Kotlin + Jetpack Glance) inspired by and ported from the original iOS Scriptable widget created by **GrayNeel** ([u/Fun-Frosting-3057](https://www.reddit.com/r/BudgetBakers/) on r/BudgetBakers).

- **Original Scriptable Gist:** https://gist.github.com/GrayNeel/70c778dd006f1ed551ec7ada06f80ecd
- **Forked Gist:** https://gist.github.com/Churma16/f47171423628a558837791ec761eb2ae

## Features
- Net monthly spending & daily average from Wallet by BudgetBakers REST API
- Stacked horizontal category bar + color-coded category breakdown (Small / Medium / Large responsive sizes)
- Refunds subtracted, transfers/void/income excluded, `others`/`unknown_records`/`system_categories` merged into `Other`
- Compact Indonesian Rupiah (`rb`/`jt`) formatting when currency is `IDR`
- API token stored encrypted via Android Keystore (`EncryptedSharedPreferences`) — requests go straight from phone to `rest.budgetbakers.com`
- Only aggregated category totals are cached locally; no individual records stored
- WorkManager periodic refresh every 30 minutes + manual tap-to-refresh (`↻`)

## Requirements
- Wallet by BudgetBakers Premium plan
- REST API token from https://web.budgetbakers.com/settings/rest-api

## Build
Builds and unit tests run automatically in GitHub Actions (`.github/workflows/build.yml`). Download the APK from the workflow artifacts (`wallet-spending-widget-debug-apk`).

## Credits & Attribution
Original design, REST API aggregation logic, category color palette, and privacy model by **GrayNeel** (`u/Fun-Frosting-3057`). This is an unofficial Android port and is not affiliated with BudgetBakers.
