# Flex Versioning Rule

Every pushed change increments the version by `00.96`. Per the latest request, the version label is displayed exclusively on the Settings screen.

- **Initial Version:** `v. 00.00`
- **Current Version:** `v. 18.24` (Change #19: Removed follower/following visibility descriptions, added total likes stat and per-video likes badge + Videos tab on profiles, added username availability suggestions, and prompted login for already-registered email/phone sign-ups)
- **Increment Rule:** Add `00.96` every time a new change is pushed.
  - Initial build: `v. 00.00`
  - Change #1: `v. 00.96`
  - Change #2: `v. 01.92`
  - Change #3: `v. 02.88`
  - Change #4: `v. 03.84`
  - Change #5: `v. 04.80`
  - Change #6: `v. 05.76`
  - Change #7: `v. 06.72`
  - Change #8: `v. 07.68`
  - Change #9: `v. 08.64`
  - Change #10: `v. 09.60`
  - Change #11: `v. 10.56`
  - Change #12: `v. 11.52`
  - Change #13: `v. 12.48`
  - Change #14: `v. 13.44`
  - Change #15: `v. 14.40`
  - Change #16: `v. 15.36`
  - Change #17: `v. 16.32`
  - Change #18: `v. 17.28`
  - Change #19: `v. 18.24` *(current)*
  - Change #20: `v. 19.20`

Single source of truth:
- Kotlin constant: `com.example.ui.components.AppVersion.CURRENT`
- String resource: `@string/app_version_label` in `app/src/main/res/values/strings.xml`
