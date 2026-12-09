# WhatsApp OTP Channel — Mobile Tech Spec

> **Ticket:** [CCCT-3032](https://dimagi.atlassian.net/browse/CCCT-3032). **ConnectID counterpart:** [CCCT-3031](https://dimagi.atlassian.net/browse/CCCT-3031).
>
> **Background:** the design doc [WhatsApp as a fallback for SMS OTP delivery](https://docs.google.com/document/d/12Ap0OiH1CjhVHuO1FOWI3-ZZRCWxqWM6Ovct3sRuFKM/edit?tab=t.co83xsdnt3l8#heading=h.1rp3zd3mrxln) (2026-10-22). The design doc makes SMS the default and WhatsApp a fallback; after review, this spec makes WhatsApp the suggested choice instead, with SMS beside it. The user always chooses; ConnectID never switches channels on its own.

## UI mocks

**👉 [View the WhatsApp OTP mocks in Figma](https://www.figma.com/design/LALPlzFqE6p4uA17DQDNgv)** — they own all visuals for this spec. Comment there. The same mocks are also an [artifact](https://claude.ai/artifact/VF8QFMiZEhU6c8y42m5jG7?sk=01eRppIHgGHuwg9yDyqZAw).

They cover today's screens, choosing a channel (signup phone page and Manage Profile send screen), code entry after SMS and WhatsApp sends, returning to code entry during the cooldown, the toggle-off fallback, the timer-ended switch, and the WhatsApp-failed state. Design sources, in priority order: Figma UI kit, Figma design system, Claude design.

## Scope

- **Flows:** PersonalID signup and Manage Profile phone verification. Both run through `BasePersonalIdPhoneVerificationFragment`.
- **Gate:** new release toggle `whatsapp_otp`. **Toggle off: every screen and call is exactly as today**, except the signup phone page before the toggle is known (see Choosing a channel).
- **New:** the user picks WhatsApp or SMS on screens that exist today — **Continue with WhatsApp / Continue with SMS** on the signup phone page, **Send by WhatsApp / Send by SMS** on the Manage Profile send screen; a code-entry screen that names the channel and lets the user switch after the resend timer; a WhatsApp-failed state that points back to SMS. No new screen.
- **Unchanged:** choosing SMS runs today's flow (Firebase or PersonalID SMS per `sms_method`, fallback rules, SMS autofill). Checking the code is the same for both channels.
- **Out of scope:** WhatsApp autofill (Meta one-tap or copy-code button); offering WhatsApp where SMS is blocked for the user's country (`REGION_BLOCKED` / `UNSUPPORTED_COUNTRY` behave as today); pasting a full code into the code boxes (a separate follow-up).

## Flow (toggle on)

```mermaid
flowchart LR
    subgraph Signup
        P["Phone<br/><br/>(Continue with WhatsApp / SMS)"] --> B[Biometric]
    end
    subgraph Manage Profile
        PR[Profile / Edit / Backup code] --> C2["Verify your phone number<br/><br/>(existing screen, now two buttons)"]
    end
    B --> V["Code entry<br/><br/>(today's OTP screen)"]
    C2 --> V
    V -->|code accepted| N[Next step, as today]
```

| Screen | Back goes to |
|---|---|
| Code entry (signup) | Biometric, as today |
| Biometric | Phone, as today |
| Verify your phone number (Manage Profile) | Wherever it was opened from, as today |
| Code entry (Manage Profile) | Verify your phone number, as today |

Entry points are unchanged: signup code entry only after the biometric step, Manage Profile from Edit Profile and the backup-code screen. No deep link or notification reaches these screens.

## Choosing a channel

**Signup phone page.** Today's single **Continue** becomes two buttons, both gated by today's consent checkbox and number validation:

- **Continue with WhatsApp** — filled, primary, on top, with the WhatsApp icon. The suggested choice.
- **Continue with SMS** — outlined, secondary, below it, with an SMS icon.

Either one runs today's Continue (`start_configuration`), and the choice is carried through the biometric step to code entry, which sends the code when it opens, as today.

The `whatsapp_otp` toggle only comes back from `start_configuration`, so on a first visit to the phone page it is unknown and both buttons show. If an earlier `start_configuration` in the same signup said the toggle is off (the user went back), the page shows today's single **Continue**.

**WhatsApp picked but the toggle is off:** the code goes by SMS (the request is today's, with no body). Code entry shows the SMS status line plus an info message: "WhatsApp isn't available right now, so we sent your code by SMS."

**Manage Profile send screen.** Its single **Send code** becomes **Send by WhatsApp** (filled, on top) and **Send by SMS** (outlined, below). The toggle is known here, so toggle off keeps today's single button. The number stays masked, as today.

Neither screen's buttons are ever disabled for a cooldown; the cooldown lives on code entry.

### Cooldown

One resend cooldown per phone verification, shared by both channels. It starts when a code is requested and lasts 2 minutes, as the resend timer does today.

**Continue on the signup phone page always starts fresh:** it creates a new ConnectID session (`start_configuration`), so it clears the cooldown and code entry sends at once, as today. ConnectID's rate limits are the backstop.

Code entry can also open **without** a fresh start: in signup after the user goes back to biometric and passes it again, and in Manage Profile when the user goes back to the send screen and taps a button again. Then:

| When code entry opens | Sends? | Shows |
|---|---|---|
| No cooldown | Yes | Today's screen with the channel's status line |
| Cooldown running, same channel: sent by SMS | No | The pending code's status line, the resend countdown, and "A code was already sent by SMS. Enter it below, or request a new one when the timer ends." The code boxes accept the pending code. |
| Cooldown running, same channel: sent by WhatsApp | No | The pending code's status line, the resend countdown, and "A code was already sent by WhatsApp. Enter it below, or request a new one when the timer ends." The code boxes accept the pending code. |
| Cooldown running, other channel (Manage Profile only): sent by SMS, WhatsApp tapped | No | The pending code's status line, the resend countdown, and "A code was already sent by SMS. You can send by WhatsApp when the timer ends." The code boxes accept the pending code. |
| Cooldown running, other channel (Manage Profile only): sent by WhatsApp, SMS tapped | No | The pending code's status line, the resend countdown, and "A code was already sent by WhatsApp. You can send by SMS when the timer ends." The code boxes accept the pending code. |
| Code no longer valid (`OTP_LIMIT_EXCEEDED`, `SESSION_EXPIRED`), server wait running | No | Today's code-no-longer-valid state |

- The user can always get back to a code that is still usable.
- Nothing except Continue on the phone page — going back, passing biometric again, re-tapping a send button, rotating — sends a code faster than the resend timer allows.
- ConnectID's rate limits (`RATE_LIMITED` with `retry_after_seconds`) are the backstop for ConnectID sends, shared by both channels (see API contract).
- Firebase SMS sends don't reach ConnectID and rely on Firebase's own limits, as today.

The cooldown is cleared by Continue on the phone page, by Change Number, and when verification succeeds.

## Code-entry screen

Today's screen, with:

- **Status line names the channel:** "We sent a code by SMS to your number ending in 0123." or "We sent a code to your WhatsApp on the number ending in 0123." The "code sent" toast changes the same way.
- **Info message** (the design system's In App Banner, neutral) for the toggle-off fallback and for opening during the cooldown (see above). It stays until the next send.
- **Resend row:** counts down as today (e.g. "Didn't receive your code? Resend in 1:45"). When the timer ends it shows **Resend code** (same channel) and **Send by WhatsApp instead** / **Send by SMS instead**. Either sends a code and restarts the shared cooldown. The switch only shows while the toggle is on.
- **Which SMS provider:** switching to SMS from WhatsApp sends the way a first SMS does today (`sms_method`). **Resend code** on SMS keeps today's rule (the first SMS resend goes through PersonalID), counting SMS sends only, so a WhatsApp send never triggers it.
- **SMS autofill** runs only while the latest send was SMS. Switching to WhatsApp stops it at once, so a late SMS doesn't fill in the old code.
- Wrong-code handling, attempt limits, Change Number, and verification are unchanged.

## WhatsApp failed

When ConnectID answers a WhatsApp send with `WHATSAPP_UNAVAILABLE` (WhatsApp not configured, or Meta rejected the send, for example over the messaging limit) or `WHATSAPP_SEND_FAILED` (the toggle was turned off after the app read it):

- Code entry shows an error dialog (the UI kit's error pop-up): title "Couldn't send by WhatsApp", body "We couldn't send your code by WhatsApp. You can get it by SMS instead."
  - **Send by SMS** (filled): stays on code entry and sends by SMS.
  - **Go back** (outlined): returns to where the channel was chosen — the phone page in signup, the send screen in Manage Profile. System Back does the same; tapping outside does not close the dialog.
- **The cooldown is cleared**, because no code was sent.

Users without WhatsApp usually get **no error**: Meta accepts the send and the message is never delivered. They wait out the timer and use **Send by SMS instead**, as the design doc expects. With WhatsApp as the suggested choice, more users reach this than if SMS were first; the analytics below measure how many.

## API contract (ConnectID, CCCT-3031)

| Endpoint | Auth | Today | New |
|---|---|---|---|
| `POST send_session_otp` (signup) | session token | no body | `{"channel": "sms" \| "whatsapp"}` |
| `POST validate_phone` (Manage Profile) | basic | no body | `{"channel": "sms" \| "whatsapp"}` |
| `confirm_session_otp` / `confirm_otp` | as today | `{"otp"}` / `{"token"}` | unchanged |

- A missing `channel` means SMS, so older app versions keep working.
- **New errors:**
  - HTTP 503 `{"error_code": "WHATSAPP_UNAVAILABLE"}`: WhatsApp itself failed (not configured, or Meta rejected the send).
  - HTTP 422 `{"error_code": "WHATSAPP_SEND_FAILED"}`: `channel` is `"whatsapp"` but the `whatsapp_otp` toggle is off. The app normally sends no body with the toggle off, so this only happens if the toggle changes after the app read it.
  - Neither sends a code, and neither counts against the rate limit, so an immediate SMS send succeeds. The app handles both the same way (see WhatsApp failed).
- Existing errors keep their meaning for both channels: `RATE_LIMITED` (+ `retry_after_seconds`), `OTP_LIMIT_EXCEEDED`, `INCORRECT_OTP` (+ `attempts_left`).
- WhatsApp sends count against the same per-user and per-number limits as SMS (`sms/limits.py`), so switching channels doesn't double a user's sends. Whether WhatsApp gets its own per-country limit is ConnectID's call. This doesn't change the app.
- **Proposed, to confirm with CCCT-3031** (doesn't change the app):
  - `UNSUPPORTED_COUNTRY` applies to both channels; `start_device_configuration` already blocks these countries on the phone page's Continue.
- The parameter follows the neighboring endpoints' flat snake_case fields (`otp`, `token`, `phone_number`).
- The toggle `whatsapp_otp` comes from `start_configuration`'s toggles (signup) and `/toggles` (Manage Profile), like `email_otp_verification`. The signup phone page only knows it from an earlier `start_configuration` in the same signup; no new call fetches it.

With the toggle on, the app sends `channel` on every send through these endpoints (`"sms"` or `"whatsapp"`). With the toggle off it sends no body, so the request is byte-for-byte today's.

## Edge cases

- **Back navigation & entry points:** see the Back table above. Opening code entry during the cooldown never sends; Continue on the phone page always starts fresh.
- **Session & auth:** signup uses the configuration session token, Manage Profile the signed-in user's credentials, as today. Nothing new needs auth.
- **Toggle unknown on the phone page:** some users see **Continue with WhatsApp** while the toggle is off. Since it's the suggested button, most of them will tap it; they get the SMS fallback and its info message.
- **Lifecycle & retained state:** the chosen channel lives in the signup session data; cooldown state lives in an activity-scoped holder backed by saved state (contents in Implementation notes), so both survive Back, re-entering code entry, rotation and process death. With the toggle off, code entry keeps its own timer state exactly as today.
- **Form factors:** phone and tablet, both orientations, using the existing layouts' scrolling.
- **Failure & connectivity:** no network on send shows today's network error, and the cooldown runs as it does today. `WHATSAPP_UNAVAILABLE` and `WHATSAPP_SEND_FAILED` are the only failures that clear it.
- **Toggle turned off mid-flow:** a WhatsApp send after the toggle went off server-side gets `WHATSAPP_SEND_FAILED` and the WhatsApp-failed dialog, so the user can still get the code by SMS.

## Analytics

To measure whether WhatsApp helps delivery, the existing OTP events gain:

- **`method=whatsapp`**, so WhatsApp sends and verifications are counted separately from `firebase` and `personal_id`.
- **A `trigger` param on requests:** `initial` (the first send after a pick), `resend` (same channel), `switch` (the "instead" button), `whatsapp_failed_sms` (Send by SMS in the WhatsApp-failed dialog) or `whatsapp_off_sms` (WhatsApp picked, toggle off, sent by SMS).
- **A `whatsapp_failed_go_back` event type** for Go back in that dialog.

The dialog being shown is a failed request with `error_code=WHATSAPP_UNAVAILABLE` or `WHATSAPP_SEND_FAILED`.

## Rejected alternatives

The chosen design is **pick before sending, two buttons on existing screens, WhatsApp filled on top and SMS outlined below**.

| Alternative | Pros | Cons |
|---|---|---|
| **New choose-channel screen** after biometric (signup) | Toggle and country known before the choice; one place for cooldown states | An extra page in an already long signup |
| **SMS by default, "Send by WhatsApp instead" on code entry only** | Smallest change; no decision in signup; no toggle gap on the phone page | WhatsApp is not "there from the start"; every user who ends up on WhatsApp has already been sent an SMS, so both are paid for |
| **Fetch toggles signed-out (`/toggles/`) on the phone page** | Hides WhatsApp whenever the toggle is off | An extra call before every signup for a gap that the SMS fallback already covers |
| **Cooldown states on the choice buttons** (disabled with countdown) | User sees why a channel is unavailable | Continue on the phone page starts a new session anyway, so the old code is unusable; all cooldown messaging on code entry is simpler |
| **SMS / WhatsApp chips** above the code boxes | Compact; one screen | Easy to miss which is selected; a toggle-like control that also sends a code is surprising; no chip component in the UI kit |
| **"Didn't get a code?" bottom sheet** listing channels | Keeps code entry clean; room to explain each channel | Hidden behind an extra tap; WhatsApp not visible up front |
| **Two outlined buttons** of equal weight | Neutral choice | Doesn't steer users to WhatsApp, which review asked for |
| **SMS filled on top, WhatsApp outlined** (the design doc's default) | Fewer users without WhatsApp wait out the timer; `sms_method` stays first for cost | Review asked for WhatsApp first, to move users onto it |
| **ConnectID falls back to SMS after a timeout** | Catches users without WhatsApp automatically | Needs Meta delivery webhooks and a wait time; the design doc defers it |
| **New WhatsApp-only send endpoint** | No change to existing endpoints | Duplicates rate limiting and OTP storage; two endpoints to keep in step |

## Testing

- **Robolectric UI tests** for both flows: Continue/Send with SMS → SMS status line; with WhatsApp → WhatsApp status line and `channel` sent; phone page shows one Continue when an earlier `start_configuration` said the toggle is off, two otherwise; WhatsApp picked with the toggle off → SMS sent with no body and the info message shown; Continue on the phone page sends at once even during a cooldown; reopening code entry during the cooldown sends nothing and shows the info message (same channel, and other channel in Manage Profile), and the pending code verifies; switch link appears only after the timer; `WHATSAPP_UNAVAILABLE` and `WHATSAPP_SEND_FAILED` each show the dialog → Send by SMS works immediately and Go back returns to the phone page or send screen; code no longer valid on reopen shows today's state; reopening code entry after a Firebase send verifies the code; rotation and process death keep the channel and cooldown; Change Number clears it; toggle off matches today.
- **Unit tests** for the cooldown holder (including a late failure from an earlier request leaving a newer cooldown in place), the request body, error-code mapping and analytics mapping (each `trigger` value and the Go back event).

---

## Implementation notes (may be skipped when reviewing)

***For the implementer. This adds no reviewer-facing behavior beyond the sections above. `Class:line` references are to `master` @ `77e1289e1`.***

### Where things are today

| Concern | Location |
|---|---|
| Shared OTP UI and logic | `fragments/personalId/BasePersonalIdPhoneVerificationFragment.kt` — hooks `:72-97`, first send `setupInitialState → requestOtp` `:279-282`, resend click `:299-304`, server wait `holdResendForServerWait` `:327-336`, status line `:447-453`, `requestOtp` `:479-488`, `updateResendButtonState` `:519-559`, `setupOtpManager` `:566-587`, SmsRetriever `:107-113`, `:389-401` |
| Signup phone page | `fragments/personalId/PersonalIdPhoneFragment.java` — Continue `onContinueClicked` `:321`, `startConfigurationRequest` `:335`, new session data before the call `:499-500`, `onConfigurationSuccess` `:685`; layout `res/layout/screen_personalid_phoneno.xml` (`personalid_phone_continue_button`) |
| Signup code entry | `fragments/personalId/PersonalIdPhoneVerificationFragment.kt` (session via `PersonalIdSessionDataViewModel`, `TokenAuth`) |
| Signup session data | `android/database/connect/models/PersonalIdSessionData.kt` (`featureReleaseToggles` `:58`) |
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
- **Signup:** add `requestedOtpChannel` to `PersonalIdSessionData`, set by the phone page's button after `start_configuration` replaces the session data (`:499-500`), so it rides through biometric (and the message screen that can sit before it) without new nav arguments. Code entry derives the channel it sends on: WhatsApp only if requested and the toggle is on; otherwise SMS, with the toggle-off info message when WhatsApp was requested.
- **Manage Profile:** pass the channel to code entry as a Safe Args argument. Toggle off: the argument defaults to SMS and nothing else changes.
- **WhatsApp:** `setupOtpManager` always builds `PersonalIdAuthService` with `OtpChannel.WHATSAPP`, ignoring `defaultSmsMethod` and `isFallbackAllowed`, and does not start SmsRetriever.
- **SMS:** today's path exactly. `PersonalIdAuthService` sends `channel: "sms"` when the toggle is on; Firebase sends are untouched.

### API changes

- `PersonalIdApiService`: add `@Body` to `sendSessionOtp` and `validatePhone`. Send no body when the channel is null (toggle off) so the request is unchanged.
- `ApiPersonalId.sendPhoneOtp` and `PersonalIdApiHandler.sendPhoneOtp` gain a nullable channel parameter; `PersonalIdAuthService` gets it through its constructor.
- `handleErrorCodeIfPresent`: `"WHATSAPP_UNAVAILABLE"` and `"WHATSAPP_SEND_FAILED"` → new `PersonalIdOrConnectApiErrorCodes` values, both handled by the WhatsApp-failed dialog. Error-code mapping runs before HTTP-status fallback, so 503 and 422 do not need special handling. Make sure `PersonalIdOrConnectApiErrorHandler` does not treat it as a generic server error dialog; the fragment handles it.

### Cooldown holder

- New activity-scoped `ViewModel` with a `SavedStateHandle` (for example `PersonalIdOtpSendViewModel`), used by both activities. It holds: `otpRequestTime`, `resendCooldownSeconds`, `lastChannel`, `codeNoLongerValid`, the last SMS method (`lastOtpMethod`, today fragment state at `Base…:58,116`), the Firebase `verificationId`, an SMS-send count for the first-resend fallback, and a `requestId` counter. It has no button states; code entry reads it on open to choose between sending and the cooldown info message.
- **Used only with the toggle on.** Toggle off, the fragment keeps today's saved-instance state (`restoreState` `:284-296`) untouched.
- Record the request time when the code is requested, as `requestOtp` `:484` does today, and increment `requestId`; each send keeps its own `requestId`. On `WHATSAPP_UNAVAILABLE` or `WHATSAPP_SEND_FAILED`, clear the cooldown only if the failed send's `requestId` still matches the holder's; a late failure from an earlier request (e.g. before Change Number) is ignored. `requestId` is not reset when the holder is cleared. `showCodeNoLongerValid` `:350-362` sets `codeNoLongerValid` and the server wait.
- **Firebase:** the `verificationId` lives only in its `FirebaseAuthService` instance (`FirebaseAuthService.java:48`; `verifyOtp` fails without it at `:91-94`). `OtpVerificationCallback.onCodeSent` already receives it (`OtpVerificationCallback.java:20`), but the fragment ignores it; store it in the holder and pass it into a new `FirebaseAuthService` when code entry is reopened without a send.
- **Attempt counts:** signup's stay on `PersonalIdSessionData`. Move Manage Profile's `CommCareAttemptCounter` (fragment-scoped today, `PersonalIdProfilePhoneVerificationFragment.kt:28-32`) into the holder when the toggle is on, so re-entering code entry doesn't reset it.
- The first-resend fallback (`:301`, `requestCount == 1`) uses the holder's SMS-send count instead, so a WhatsApp send doesn't trigger it. Switching to SMS calls `setupOtpManager(useOtpFallback = false)`.
- Clear the holder on the phone page's Continue (`onContinueClicked` `:321`), Change Number (`PersonalIdPhoneVerificationFragment.kt:57`) and in `onOtpVerified`.

### Navigation

- **Signup:** no new destination or action. WhatsApp-failed Go back pops to `personalid_phone_fragment`.
- **Manage Profile:** keep `personalid_profile_send_phone_otp_fragment`; declare the channel argument on `personalid_profile_phone_verification_fragment`. Go back pops to the send screen.
- Guard each navigate from a new button with a `currentDestination` check, as `PersonalIdProfileSendPhoneOtpFragment` does, to avoid double taps.

### Signup phone page

- Add **Continue with SMS** to `screen_personalid_phoneno.xml` below the existing button, using `NegativeButtonStyle` (`styles.xml:259`, the outlined pill code entry already uses in `screen_personalid_phone_verify.xml`), hidden by default, so it matches the existing all-caps pill. `Widget.CommCare.Button.Outlined` is sentence case with square corners and would not match. With it shown, the existing filled button becomes **Continue with WhatsApp**; with it hidden, the existing button stays today's **Continue** (SMS).
- Show both buttons when the toggle is unknown (`featureReleaseToggles == null` on the current session data) or on; show today's single **Continue** when an earlier `start_configuration` returned toggles without `whatsapp_otp` active. `ReleaseToggleHelper` treats null as off today, so add a check that tells "unknown" from "off".
- Both buttons share today's enable rules (`updateContinueButtonState` `:286`) and both are disabled while a request is in flight.
- Add a WhatsApp vector drawable (the standard glyph, single tint; no existing one in the app) and use it on every WhatsApp button and the "Send by WhatsApp instead" link.
- Add an SMS vector drawable (Material's `sms` outline; none in the app today) and use it on **Continue with SMS**, the Manage Profile **Send by SMS** button and the "Send by SMS instead" link.

### Manage Profile send screen

- Add **Send by SMS** to `fragment_personalid_send_otp.xml` below the existing button with `NegativeButtonStyle`, matching the existing all-caps **Send code** pill, hidden by default so the email send screen and toggle-off stay unchanged. With the toggle on, the existing filled button reads **Send by WhatsApp**.
- Each button navigates to code entry with its channel. No cooldown logic here.

### Code-entry changes

- Status line: choose the SMS or WhatsApp string by channel; keep `connect_verify_phone_label` for toggle off.
- Info message: one view in `screen_personalid_phone_verify.xml` styled after the design system's In App Banner (neutral), hidden by default; reuse an existing banner view if one matches. Shown for the toggle-off fallback and for opening during the cooldown (the resend row keeps the countdown); hidden on the next send.
- On open with the toggle on: if the holder has a running cooldown or code-no-longer-valid state, restore it instead of calling `requestOtp`; otherwise send as today.
- Resend row: after the timer, keep today's "Didn't receive your code? Resend" line and Resend Code button, and add a "Send by … instead" text button centered under the button row. Switching changes the screen's channel, rebuilds the `OtpManager`, sends, and updates the status line.
- SMS autofill: start the consent request and register `smsBroadcastReceiver` (`:389-401`) only while the channel is SMS; switching to WhatsApp unregisters the receiver at once. A pending `startSmsUserConsent` can't be canceled, so `smsConsentLauncher` (`:107-113`) ignores results while the channel is WhatsApp.
- WhatsApp-failed dialog: a `StandardAlertDialog`, as other PersonalID fragments use (e.g. `PersonalIdEmailFragment.kt:107`), not cancelable on outside touch. Send by SMS switches the screen's channel to SMS and sends; Go back and system Back pop to the phone page (signup) or send screen (Manage Profile). Recreate it after rotation from saved state.

### New strings

Add to `res/values/strings.xml` and every locale folder (translations, not English placeholders):

| Key | English |
|---|---|
| `personalid_continue_with_sms` | Continue with SMS |
| `personalid_continue_with_whatsapp` | Continue with WhatsApp |
| `personalid_otp_send_sms` | Send by SMS |
| `personalid_otp_send_whatsapp` | Send by WhatsApp |
| `personalid_otp_sent_sms` | We sent a code by SMS to your number ending in %s. |
| `personalid_otp_sent_whatsapp` | We sent a code to your WhatsApp on the number ending in %s. |
| `personalid_otp_already_sent_sms` / `personalid_otp_already_sent_whatsapp` | A code was already sent by SMS / WhatsApp. Enter it below, or request a new one when the timer ends. |
| `personalid_otp_already_sent_sms_switch_wait` | A code was already sent by SMS. You can send by WhatsApp when the timer ends. |
| `personalid_otp_already_sent_whatsapp_switch_wait` | A code was already sent by WhatsApp. You can send by SMS when the timer ends. |
| `personalid_otp_whatsapp_off_sent_sms` | WhatsApp isn't available right now, so we sent your code by SMS. |
| `personalid_otp_switch_to_sms` | Send by SMS instead |
| `personalid_otp_switch_to_whatsapp` | Send by WhatsApp instead |
| `personalid_otp_whatsapp_unavailable_title` | Couldn't send by WhatsApp |
| `personalid_otp_whatsapp_unavailable` | We couldn't send your code by WhatsApp. You can get it by SMS instead. |
| `personalid_otp_go_back` | Go back |
| `personalid_otp_sent_sms_toast` / `personalid_otp_sent_whatsapp_toast` | Code sent by SMS / Code sent to WhatsApp |

### Analytics

Add `AnalyticsParamValue.OTP_METHOD_WHATSAPP = "whatsapp"` and report it for every OTP event on a WhatsApp send or verification. Without this, WhatsApp sends through `PersonalIdAuthService` would be logged as `personal_id`.

Add a `trigger` param (`CCAnalyticsParam.OTP_TRIGGER`) to `reportOtpEvent` for request events, with values `initial`, `resend`, `switch`, `whatsapp_failed_sms` and `whatsapp_off_sms`, set from what started the send. Omit it when the user never saw a WhatsApp option (toggle known off). Add an `OtpOp` that maps to event type `whatsapp_failed_go_back`. Pass `WHATSAPP_UNAVAILABLE` or `WHATSAPP_SEND_FAILED` as `errorCode` through the existing `reportOtpAnalytics` path.

### Tests to extend

`PersonalIdPhoneFragmentTest`, `PersonalIdPhoneFragmentStartConfigurationTest`, `PersonalIdPhoneVerificationFragmentTest`, `PersonalIdProfilePhoneVerificationFragmentTest`, `PersonalIdProfileSendPhoneOtpFragmentTest`, `ApiPersonalIdPhoneOtpAuthTest` (body present only with a channel), `OtpManagerTest`, `OtpAnalyticsMapperTest`, `ReleaseToggleHelperTest`, and a new test for the cooldown holder. Mock only the server and the clock. Add the changed screens to `l10n/PersonalIdScreenshotTests.kt`.

### Suggested tickets

1. Toggle, `OtpChannel`, request body, `WHATSAPP_UNAVAILABLE` and `WHATSAPP_SEND_FAILED` mapping, analytics value.
2. Shared cooldown holder (saved state, Firebase `verificationId`, attempt counts, SMS-send count, clearing rules).
3. Signup phone page buttons, channel in session data, toggle-off fallback.
4. Manage Profile send screen gets two buttons.
5. Code entry: channel status line, info message on reopen, switch link, WhatsApp-failed dialog.

Each screen ticket includes its strings, translations and screenshot tests. Tickets 3–5 depend on 1 and 2; 1 needs CCCT-3031 deployed to test end to end.
