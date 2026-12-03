# WhatsApp OTP Channel — Mobile Tech Spec

> **Ticket:** [CCCT-3032](https://dimagi.atlassian.net/browse/CCCT-3032). **ConnectID counterpart:** [CCCT-3031](https://dimagi.atlassian.net/browse/CCCT-3031).
>
> **Background:** the design doc [WhatsApp as a fallback for SMS OTP delivery](https://docs.google.com/document/d/12Ap0OiH1CjhVHuO1FOWI3-ZZRCWxqWM6Ovct3sRuFKM/edit?tab=t.co83xsdnt3l8#heading=h.1rp3zd3mrxln) (2026-10-22). SMS stays the default; WhatsApp is a fallback the user chooses. ConnectID never switches channels on its own.

## UI mocks

**👉 [View the WhatsApp OTP mocks](https://claude.ai/artifact/VF8QFMiZEhU6c8y42m5jG7?sk=01eRppIHgGHuwg9yDyqZAw)** — they own all visuals for this spec.

They cover today's screen, choosing a channel (signup and Manage Profile), the cooldown states, code entry after SMS and WhatsApp sends, the timer-ended switch, and the WhatsApp-failed state. Design sources, in priority order: Figma UI kit, Figma design system, Claude design.

## Scope

- **Flows:** PersonalID signup and Manage Profile phone verification. Both run through `BasePersonalIdPhoneVerificationFragment`.
- **Gate:** new release toggle `whatsapp_otp`. **Toggle off: every screen and call is exactly as today.**
- **New:** a screen where the user picks SMS or WhatsApp before a code is sent; a code-entry screen that names the channel and lets the user switch after the resend timer; a WhatsApp-failed state that points back to SMS.
- **Unchanged:** choosing SMS runs today's flow (Firebase or PersonalID SMS per `sms_method`, fallback rules, SMS autofill). Checking the code is the same for both channels.
- **Out of scope:** WhatsApp autofill (Meta one-tap or copy-code button); offering WhatsApp where SMS is blocked for the user's country (`REGION_BLOCKED` / `UNSUPPORTED_COUNTRY` behave as today); pasting a full code into the code boxes (a separate follow-up).

## Flow (toggle on)

```mermaid
flowchart LR
    subgraph Signup
        P[Phone] --> B[Biometric] --> C1["Choose channel<br/><br/>(new screen)"]
    end
    subgraph Manage Profile
        PR[Profile / Edit / Backup code] --> C2["Verify your phone number<br/><br/>(existing screen, now two buttons)"]
    end
    C1 --> V["Code entry<br/><br/>(today's OTP screen)"]
    C2 --> V
    V -->|code accepted| N[Next step, as today]
```

| Screen | Back goes to |
|---|---|
| Choose channel (signup) | Biometric, as Back from code entry does today |
| Verify your phone number (Manage Profile) | Wherever it was opened from, as today |
| Code entry | The choose-channel screen |

Entry points are unchanged: signup only after the biometric step, Manage Profile from Edit Profile and the backup-code screen. No deep link or notification reaches these screens.

## Choose-channel screen

Signup gets a new screen built from the Manage Profile send screen's layout (`fragment_personalid_send_otp.xml`), so both flows look the same:

- Title "Verify your phone number", the line "We'll send a verification code to:", and a card with the number. Signup shows it in full, since the user just typed it and can spot a typo before a code is sent; Manage Profile keeps today's masking.
- **Send by SMS** — filled, primary. The default.
- **Send by WhatsApp** — outlined, secondary.

Tapping a button navigates to code entry with the chosen channel; code entry sends the code when it opens, as today.

### Cooldown

One resend cooldown per phone verification, shared by both channels and both screens. It starts when a code is requested and lasts 2 minutes, as the resend timer does today.

| State | Button for the channel the code went to | Button for the other channel |
|---|---|---|
| No code sent yet, or the cooldown has ended | Sends a code | Sends a code |
| Cooldown running | **Enter SMS code** / **Enter WhatsApp code** — enabled, opens code entry **without sending** | Disabled, counting down (e.g. **Send by WhatsApp in 1:45**) |
| Code no longer valid (`OTP_LIMIT_EXCEEDED`, `SESSION_EXPIRED`), server wait running | Disabled, counting down (e.g. **Send by SMS in 4:30**) | Disabled, counting down |

- The user can always get back to a code that is still usable.
- Nothing — going back, re-entering from the biometric step, rotating — sends a code faster than the resend timer allows.
- ConnectID's rate limits (`RATE_LIMITED` with `retry_after_seconds`) are the backstop for ConnectID sends, shared by both channels (see API contract).
- Firebase SMS sends don't reach ConnectID and rely on Firebase's own limits, as today.

The cooldown is cleared when the user changes the phone number (signup's Change Number) and when verification succeeds.

## Code-entry screen

Today's screen, with:

- **Status line names the channel:** "We sent a code by SMS to your number ending in 0123." or "We sent a code to your WhatsApp on the number ending in 0123." The "code sent" toast changes the same way.
- **Resend row:** counts down as today (e.g. "Didn't receive your code? Resend in 1:45"). When the timer ends it shows **Resend code** (same channel) and **Send by WhatsApp instead** / **Send by SMS instead**. Either sends a code and restarts the shared cooldown.
- **Which SMS provider:** switching to SMS from WhatsApp sends the way a first SMS does today (`sms_method`). **Resend code** on SMS keeps today's rule (the first SMS resend goes through PersonalID), counting SMS sends only, so a WhatsApp send never triggers it.
- **SMS autofill** runs only while the latest send was SMS. Switching to WhatsApp stops it at once, so a late SMS doesn't fill in the old code.
- Wrong-code handling, attempt limits, Change Number, and verification are unchanged.

## WhatsApp failed

When ConnectID answers a WhatsApp send with `WHATSAPP_UNAVAILABLE` (WhatsApp not configured, or Meta rejected the send, for example over the messaging limit):

- Code entry shows an error dialog (the UI kit's error pop-up): title "Couldn't send by WhatsApp", body "We couldn't send your code by WhatsApp. You can get it by SMS instead."
  - **Send by SMS** (filled): stays on code entry and sends by SMS.
  - **Go back** (outlined): returns to the choose-channel screen. System Back does the same; tapping outside does not close the dialog.
- **The cooldown is cleared**, because no code was sent, so both buttons on the choose-channel screen are enabled.

Users without WhatsApp usually get **no error**: Meta accepts the send and the message is never delivered. They wait out the timer and use **Send by SMS instead**, as the design doc expects. SMS stays the default so few users reach this.

## API contract (ConnectID, CCCT-3031)

| Endpoint | Auth | Today | New |
|---|---|---|---|
| `POST send_session_otp` (signup) | session token | no body | `{"channel": "sms" \| "whatsapp"}` |
| `POST validate_phone` (Manage Profile) | basic | no body | `{"channel": "sms" \| "whatsapp"}` |
| `confirm_session_otp` / `confirm_otp` | as today | `{"otp"}` / `{"token"}` | unchanged |

- A missing `channel` means SMS, so older app versions keep working.
- **New error:** HTTP 503 `{"error_code": "WHATSAPP_UNAVAILABLE"}`. A rejected WhatsApp send must not count against the rate limit, so an immediate SMS send succeeds.
- Existing errors keep their meaning for both channels: `RATE_LIMITED` (+ `retry_after_seconds`), `OTP_LIMIT_EXCEEDED`, `INCORRECT_OTP` (+ `attempts_left`).
- **Proposed, to confirm with CCCT-3031** (neither changes the app):
  - WhatsApp sends count against the same per-user and per-number limits as SMS (`sms/limits.py`), so switching channels doesn't double a user's sends. Whether WhatsApp gets its own per-country limit is ConnectID's call.
  - `UNSUPPORTED_COUNTRY` applies to both channels; `start_device_configuration` already blocks these countries before the choose-channel screen.
- The parameter follows the neighboring endpoints' flat snake_case fields (`otp`, `token`, `phone_number`).
- The toggle `whatsapp_otp` comes from `start_configuration`'s toggles (signup) and `/toggles` (Manage Profile), like `email_otp_verification`.

With the toggle on, the app sends `channel` on every send through these endpoints (`"sms"` or `"whatsapp"`). With the toggle off it sends no body, so the request is byte-for-byte today's.

## Edge cases

- **Back navigation & entry points:** see the Back table above. Re-entering the choose-channel screen during the cooldown never sends.
- **Session & auth:** signup uses the configuration session token, Manage Profile the signed-in user's credentials, as today. The new screen needs no new auth.
- **Lifecycle & retained state:** cooldown state lives in an activity-scoped holder backed by saved state (contents in Implementation notes), so it survives Back, re-entering the screens, rotation and process death. With the toggle off, code entry keeps its own timer state exactly as today.
- **Form factors:** phone and tablet, both orientations, using the existing layouts' scrolling.
- **Failure & connectivity:** no network on send shows today's network error, and the cooldown runs as it does today. `WHATSAPP_UNAVAILABLE` is the one failure that clears it.

## Analytics

To measure whether WhatsApp helps delivery, the existing OTP events gain:

- **`method=whatsapp`**, so WhatsApp sends and verifications are counted separately from `firebase` and `personal_id`.
- **A `trigger` param on requests:** `choose_channel` (a pick on the choose-channel screen), `resend` (same channel), `switch` (the "instead" button) or `whatsapp_failed_sms` (Send by SMS in the WhatsApp-failed dialog).
- **A `whatsapp_failed_go_back` event type** for Go back in that dialog.

The dialog being shown is a failed request with `error_code=WHATSAPP_UNAVAILABLE`.

## Rejected alternatives

The chosen design is **pick before sending, two buttons, SMS filled and WhatsApp outlined**, on its own screen.

| Alternative | Pros | Cons |
|---|---|---|
| **Text link** "Send by WhatsApp instead" on code entry only | Smallest change; SMS-first by construction | WhatsApp is not "there from the start"; a user who prefers WhatsApp must wait out an SMS first, paying for an SMS that may not arrive |
| **SMS / WhatsApp chips** above the code boxes | Compact; one screen | Easy to miss which is selected; a toggle-like control that also sends a code is surprising; no chip component in the UI kit |
| **"Didn't get a code?" bottom sheet** listing channels | Keeps code entry clean; room to explain each channel | Hidden behind an extra tap; WhatsApp not visible up front |
| **Two outlined buttons** of equal weight | Neutral choice | Doesn't signal SMS as the default, which the design doc requires |
| **Choice as a state of the code-entry screen** instead of its own screen | No new destination | Mixes "pick a channel" and "enter code" states on one screen; harder Back behavior and tests |
| **Choose on the phone-number screen** (signup) | No extra screen or tap | The `whatsapp_otp` toggle is unknown until `start_configuration` returns, and country blocking until that response (ConnectID) or the first SMS send (Firebase); the choice would have to carry through the biometric step; Back from code entry would need cooldown states on the number-entry screen |
| **Skip the choose-channel screen during the cooldown** (Back from code entry goes past it) | No disabled button ever | Users lose sight of the other channel and why it is unavailable |
| **ConnectID falls back to SMS after a timeout** | Catches users without WhatsApp automatically | Needs Meta delivery webhooks and a wait time; the design doc defers it |
| **New WhatsApp-only send endpoint** | No change to existing endpoints | Duplicates rate limiting and OTP storage; two endpoints to keep in step |

## Testing

- **Robolectric UI tests** for both flows: choose SMS → SMS status line; choose WhatsApp → WhatsApp status line and `channel` sent; cooldown states on the choose-channel screen (pending button opens code entry without a send, other button disabled with countdown, both enabled after expiry); switch link appears only after the timer; `WHATSAPP_UNAVAILABLE` dialog → Send by SMS works immediately and Go back shows both buttons enabled; code no longer valid disables both buttons; reopening code entry after a Firebase send verifies the code; rotation and process death keep the cooldown; Change Number clears it; toggle off matches today.
- **Unit tests** for the cooldown holder (including a late failure from an earlier request leaving a newer cooldown in place), the request body, error-code mapping and analytics mapping (each `trigger` value and the Go back event).

---

## Implementation notes (may be skipped when reviewing)

***For the implementer. This adds no reviewer-facing behavior beyond the sections above. `Class:line` references are to `master` @ `77e1289e1`.***

### Where things are today

| Concern | Location |
|---|---|
| Shared OTP UI and logic | `fragments/personalId/BasePersonalIdPhoneVerificationFragment.kt` — hooks `:72-97`, first send `setupInitialState → requestOtp` `:279-282`, resend click `:299-304`, server wait `holdResendForServerWait` `:327-336`, status line `:447-453`, `requestOtp` `:479-488`, `updateResendButtonState` `:519-559`, `setupOtpManager` `:566-587`, SmsRetriever `:107-113`, `:389-401` |
| Signup subclass | `fragments/personalId/PersonalIdPhoneVerificationFragment.kt` (session via `PersonalIdSessionDataViewModel`, `TokenAuth`) |
| Manage Profile | `personalId/profile/PersonalIdProfileSendPhoneOtpFragment.kt` (send screen), `PersonalIdProfilePhoneVerificationFragment.kt` (`ProvidedAuth`, Firebase default, fallback always allowed) |
| Send-screen layout | `res/layout/fragment_personalid_send_otp.xml` |
| Code-entry layout | `res/layout/screen_personalid_phone_verify.xml` |
| Nav graphs | `res/navigation/nav_graph_personalid.xml` (`action_personalid_biometric_config_to_personalid_otp_page`), `res/navigation/nav_graph_personalid_profile.xml:97-123` |
| OTP method choice | `utils/OtpManager.java` (`SMS_METHOD_PERSONAL_ID` → `PersonalIdAuthService`, else `FirebaseAuthService`) |
| Send call | `ApiPersonalId.sendPhoneOtp` `:394-405`, `PersonalIdApiService` `:56-64`, `PersonalIdApiHandler.sendPhoneOtp` `:364-370` |
| Error mapping | `PersonalIdApiHandler.handleErrorCodeIfPresent` `:102-220`; `PersonalIdOrConnectApiErrorCodes`; `PersonalIdOrConnectApiErrorHandler` |
| Toggles | `connect/ReleaseToggleHelper.kt` (`EMAIL_OTP_VERIFICATION_SLUG` pattern) |
| Analytics | `AnalyticsParamValue.OTP_METHOD_*` `:248-249`, `OtpAnalyticsMapper.methodFromSmsMethod` |

### Channel model

- New Kotlin `enum class OtpChannel(val apiValue: String) { SMS("sms"), WHATSAPP("whatsapp") }`.
- Pass the channel to code entry as a Safe Args argument (string or enum) on both graphs. Toggle off: the argument defaults to SMS and nothing else changes.
- **WhatsApp:** `setupOtpManager` always builds `PersonalIdAuthService` with `OtpChannel.WHATSAPP`, ignoring `defaultSmsMethod` and `isFallbackAllowed`, and does not start SmsRetriever.
- **SMS:** today's path exactly. `PersonalIdAuthService` sends `channel: "sms"` when the toggle is on; Firebase sends are untouched.

### API changes

- `PersonalIdApiService`: add `@Body` to `sendSessionOtp` and `validatePhone`. Send no body when the channel is null (toggle off) so the request is unchanged.
- `ApiPersonalId.sendPhoneOtp` and `PersonalIdApiHandler.sendPhoneOtp` gain a nullable channel parameter; `PersonalIdAuthService` gets it through its constructor.
- `handleErrorCodeIfPresent`: `"WHATSAPP_UNAVAILABLE"` → new `PersonalIdOrConnectApiErrorCodes.WHATSAPP_UNAVAILABLE`. Error-code mapping runs before HTTP-status fallback, so 503 does not need special handling. Make sure `PersonalIdOrConnectApiErrorHandler` does not treat it as a generic server error dialog; the fragment handles it.

### Cooldown holder

- New activity-scoped `ViewModel` with a `SavedStateHandle` (for example `PersonalIdOtpSendViewModel`), used by both activities. It holds: `otpRequestTime`, `resendCooldownSeconds`, `lastChannel`, `codeNoLongerValid`, the last SMS method (`lastOtpMethod`, today fragment state at `Base…:58,116`), the Firebase `verificationId`, an SMS-send count for the first-resend fallback, and a `requestId` counter.
- **Used only with the toggle on.** Toggle off, the fragment keeps today's saved-instance state (`restoreState` `:284-296`) untouched.
- Record the request time when the code is requested, as `requestOtp` `:484` does today, and increment `requestId`; each send keeps its own `requestId`. On `WHATSAPP_UNAVAILABLE`, clear the cooldown only if the failed send's `requestId` still matches the holder's; a late failure from an earlier request (e.g. before Change Number) is ignored. `requestId` is not reset when the holder is cleared. `showCodeNoLongerValid` `:350-362` sets `codeNoLongerValid` and the server wait.
- **Firebase:** the `verificationId` lives only in its `FirebaseAuthService` instance (`FirebaseAuthService.java:48`; `verifyOtp` fails without it at `:91-94`). `OtpVerificationCallback.onCodeSent` already receives it (`OtpVerificationCallback.java:20`), but the fragment ignores it; store it in the holder and pass it into a new `FirebaseAuthService` when code entry is reopened without a send.
- **Attempt counts:** signup's stay on `PersonalIdSessionData`. Move Manage Profile's `CommCareAttemptCounter` (fragment-scoped today, `PersonalIdProfilePhoneVerificationFragment.kt:28-32`) into the holder when the toggle is on, so re-entering code entry doesn't reset it.
- The first-resend fallback (`:301`, `requestCount == 1`) uses the holder's SMS-send count instead, so a WhatsApp send doesn't trigger it. Switching to SMS calls `setupOtpManager(useOtpFallback = false)`.
- Clear the holder on Change Number (`PersonalIdPhoneVerificationFragment.kt:57`) and in `onOtpVerified`.

### Navigation

- **Signup:** new destination `personalid_otp_channel` between `biometric_config` and `personalid_otp_page`. The biometric fragment checks the toggle and takes either the existing action (off) or a new `action_personalid_biometric_config_to_personalid_otp_channel` with the same `popUpTo`. Add `action_personalid_otp_channel_to_personalid_otp_page` with no `popUpTo`, so Back from code entry returns to the channel screen.
- **Manage Profile:** keep `personalid_profile_send_phone_otp_fragment`; declare the channel argument on `personalid_profile_phone_verification_fragment` (and on `personalid_otp_page` in signup).
- Guard each new navigate with a `currentDestination` check, as `PersonalIdProfileSendPhoneOtpFragment` does, to avoid double taps. The biometric fragment has no such guard today (`PersonalIdBiometricConfigFragment.java:336`); add one.

### Choose-channel fragment

- New Kotlin fragment for signup, `PersonalIdOtpChannelFragment`, inflating `fragment_personalid_send_otp.xml`. Extract the two-button + cooldown logic into a helper both it and `PersonalIdProfileSendPhoneOtpFragment` use, so the cooldown rules exist once.
- Add a second button to `fragment_personalid_send_otp.xml` using `Widget.CommCare.Button.Outlined` (`styles.xml:519`), hidden by default so the email send screen and toggle-off stay unchanged.
- Update button labels every second while the cooldown runs, the same way `updateResendButtonState` does.
- A disabled channel button uses the primary button's disabled look, white text on `@color/button_disabled` (`connect_primary_button_background`), whatever its enabled style. `Widget.CommCare.Button.Outlined` has no disabled colors, so a disabled outlined button would otherwise look enabled.
- Add a WhatsApp vector drawable (the standard glyph, single tint; no existing one in the app) and use it on every WhatsApp button and the "Send by WhatsApp instead" link.
- Signup shows the full number through `PhoneNumberHelper.formatForDisplay` (`PhoneNumberHelper.java:64-74`), as the profile does; Manage Profile keeps `maskPhone`.

### Code-entry changes

- Status line: choose the SMS or WhatsApp string by channel; keep `connect_verify_phone_label` for toggle off.
- Resend row: after the timer, show the existing resend button plus a "Send by … instead" text button. Switching changes the screen's channel, rebuilds the `OtpManager`, sends, and updates the status line.
- SMS autofill: start the consent request and register `smsBroadcastReceiver` (`:389-401`) only while the channel is SMS; switching to WhatsApp unregisters the receiver at once. A pending `startSmsUserConsent` can't be canceled, so `smsConsentLauncher` (`:107-113`) ignores results while the channel is WhatsApp.
- WhatsApp-failed dialog: a `StandardAlertDialog`, as other PersonalID fragments use (e.g. `PersonalIdEmailFragment.kt:107`), not cancelable on outside touch. Send by SMS switches the screen's channel to SMS and sends; Go back and system Back pop to the choose-channel screen. Recreate it after rotation from saved state.

### New strings

Add to `res/values/strings.xml` and every locale folder (translations, not English placeholders):

| Key | English |
|---|---|
| `personalid_otp_send_sms` | Send by SMS |
| `personalid_otp_send_whatsapp` | Send by WhatsApp |
| `personalid_otp_send_sms_wait` | Send by SMS in %1$s |
| `personalid_otp_send_whatsapp_wait` | Send by WhatsApp in %1$s |
| `personalid_otp_enter_sms_code` | Enter SMS code |
| `personalid_otp_enter_whatsapp_code` | Enter WhatsApp code |
| `personalid_otp_sent_sms` | We sent a code by SMS to your number ending in %s. |
| `personalid_otp_sent_whatsapp` | We sent a code to your WhatsApp on the number ending in %s. |
| `personalid_otp_switch_to_sms` | Send by SMS instead |
| `personalid_otp_switch_to_whatsapp` | Send by WhatsApp instead |
| `personalid_otp_whatsapp_unavailable_title` | Couldn't send by WhatsApp |
| `personalid_otp_whatsapp_unavailable` | We couldn't send your code by WhatsApp. You can get it by SMS instead. |
| `personalid_otp_go_back` | Go back |
| `personalid_otp_sent_sms_toast` / `personalid_otp_sent_whatsapp_toast` | Code sent by SMS / Code sent to WhatsApp |

### Analytics

Add `AnalyticsParamValue.OTP_METHOD_WHATSAPP = "whatsapp"` and report it for every OTP event on a WhatsApp send or verification. Without this, WhatsApp sends through `PersonalIdAuthService` would be logged as `personal_id`.

Add a `trigger` param (`CCAnalyticsParam.OTP_TRIGGER`) to `reportOtpEvent` for request events, with values `choose_channel`, `resend`, `switch` and `whatsapp_failed_sms`, set from the button that started the send and omitted with the toggle off. Add an `OtpOp` that maps to event type `whatsapp_failed_go_back`. Pass `WHATSAPP_UNAVAILABLE` as `errorCode` through the existing `reportOtpAnalytics` path.

### Tests to extend

`PersonalIdPhoneVerificationFragmentTest`, `PersonalIdProfilePhoneVerificationFragmentTest`, `PersonalIdProfileSendPhoneOtpFragmentTest`, `ApiPersonalIdPhoneOtpAuthTest` (body present only with a channel), `OtpManagerTest`, `OtpAnalyticsMapperTest`, `ReleaseToggleHelperTest`, and a new test for `PersonalIdOtpChannelFragment` and the cooldown holder. Mock only the server and the clock. Add the new screens to `l10n/PersonalIdScreenshotTests.kt`.

### Suggested tickets

1. Toggle, `OtpChannel`, request body and `WHATSAPP_UNAVAILABLE` mapping, analytics value.
2. Shared cooldown holder (saved state, Firebase `verificationId`, attempt counts, SMS-send count, clearing rules).
3. Signup choose-channel screen and navigation.
4. Manage Profile send screen gets two buttons.
5. Code entry: channel status line, switch link, WhatsApp-failed dialog.

Each screen ticket includes its strings, translations and screenshot tests. Tickets 3–5 depend on 1 and 2; 1 needs CCCT-3031 deployed to test end to end.
