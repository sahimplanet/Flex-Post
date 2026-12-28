# Flex Versioning Rule

Every pushed change increments the version by `00.96`. Per the latest request, the version label is displayed exclusively on the Settings screen.

- **Initial Version:** `v. 00.00`
- **Current Version:** `v. 06.72` (Change #7: Redesigned full-screen Flex login page with electric cobalt hero, animated Anybody FLEX wave, floating pink speech bubble, acid lime lip white card, focus halos, gradient shimmer CTA, and real email/Google/phone OTP sign-in)
- **Increment Rule:** Add `00.96` every time a new change is pushed.
  - Initial build: `v. 00.00`
  - Change #1: `v. 00.96`
  - Change #2: `v. 01.92`
  - Change #3: `v. 02.88`
  - Change #4: `v. 03.84`
  - Change #5: `v. 04.80`
  - Change #6: `v. 05.76`
  - Change #7: `v. 06.72` *(current)*
  - Change #8: `v. 07.68`

Single source of truth:
- Kotlin constant: `com.example.ui.components.AppVersion.CURRENT`
- String resource: `@string/app_version_label` in `app/src/main/res/values/strings.xml`
