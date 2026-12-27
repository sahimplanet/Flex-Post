# Flex Versioning Rule

Every page/screen in Flex renders the current app version footer at the bottom of the screen.

- **Initial Version:** `v. 00.00`
- **Current Version:** `v. 04.80` (Change #5: Full Edit Profile & field pages with 80-word bio limit, robust photo decoding & cloud storage upload, 3-layer offline caching, live likes/posts sync, reliable phone OTP/unbond PIN flow)
- **Increment Rule:** Add `00.96` every time a new change is pushed.
  - Initial build: `v. 00.00`
  - Change #1: `v. 00.96`
  - Change #2: `v. 01.92`
  - Change #3: `v. 02.88`
  - Change #4: `v. 03.84`
  - Change #5: `v. 04.80` *(current)*
  - Change #6: `v. 05.76`

Single source of truth:
- Kotlin constant: `com.example.ui.components.AppVersion.CURRENT`
- String resource: `@string/app_version_label` in `app/src/main/res/values/strings.xml`
