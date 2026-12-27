# Flex Versioning Rule

Every page/screen in Flex renders the current app version footer at the bottom of the screen.

- **Initial Version:** `v. 00.00`
- **Increment Rule:** Add `00.96` every time a new change is pushed.
  - Initial build: `v. 00.00`
  - Change #1: `v. 00.96`
  - Change #2: `v. 01.92`
  - Change #3: `v. 02.88`
  - Change #4: `v. 03.84`

Single source of truth:
- Kotlin constant: `com.example.ui.components.AppVersion.CURRENT`
- String resource: `@string/app_version_label` in `app/src/main/res/values/strings.xml`
