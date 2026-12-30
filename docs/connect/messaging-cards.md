# Connect Messaging: HTML cards (`card-html`)

A message with `format: "card-html"` is a small web package: its attachments, with `index.html` as
the entry point. The chat shows it inline in a sandboxed WebView that responds to taps. Senders'
contract: connect-id `docs/messaging/`. Attachments in general: [messaging-media.md](messaging-media.md).

Code: `personalid/messaging/PersonalIdMessageCard*.kt`, `PersonalIdMessageAttachmentOpenPolicy.kt`,
the card branches of `PersonalIdMessageAdapter` and `PersonalIdMessageAttachmentsBinder`, the logout
call in `ConnectUserDatabaseUtil.forgetUser` and the startup call in `CommCareApplication.onCreate`.

## Threat model

A card is code written by the sender, often a bot, running on the user's phone. It must not reach
the network, the app, other messages, other apps or the user's keyboard, and it must not be able
to crash the app. PersonalID can read and alter the cleartext metadata (format, names, types);
that is accepted, since only the text and file contents are end-to-end encrypted.

Accepted risks: a card can recover WebRTC and send packets out (S8), which can leak only its own
content, which points were tapped, and when and from where it was opened; a renderer crash stops
every card on screen (S11); on WebViews without profiles an old login's Cache Storage stays on
disk (S13).

## Invariants

Each must hold after any change. Tests that guard one carry its id in their name.

| Id | Invariant | Why | Enforced in |
|---|---|---|---|
| S1 | Each card has its own origin, `https://<message id>.invalid`: one label under `.invalid`, the id matching `[0-9A-Fa-f-]{1,63}` | Storage, cookies and caches are per origin. A shared parent label (the earlier `<id>.card.invalid`) let a `Domain=card.invalid` cookie reach every card | `PersonalIdMessageCardLoader.forMessage` |
| S2 | The loader answers every request. It serves a file only for a `GET` to the card's origin whose decoded path is exactly an attachment name with an allowed extension; the MIME type comes from the extension. Everything else gets an empty 404. It never returns `null` and never builds a file path from the URL | `null` sends the request to the network; the sender's declared type is untrusted | `PersonalIdMessageCardLoader.resolve`, `respond` |
| S3 | Every response, 404s included, carries the CSP in `PersonalIdMessageCardLoader.CONTENT_SECURITY_POLICY`, `nosniff` and `no-store` | WebSockets, beacons, form posts and workers bypass `shouldInterceptRequest`; the CSP is what blocks them. A `<meta>` policy can only tighten it | `PersonalIdMessageCardLoader.RESPONSE_HEADERS` |
| S4 | Network loads blocked; no `file://` or `content://` access | Backstop for S2 and S3 | `PersonalIdMessageCardSandbox.configure` |
| S5 | No navigation, new windows or downloads: `shouldOverrideUrlLoading` is always `true`, multiple windows off, `onCreateWindow` refuses, downloads ignored | A WebView with no client opens links in the browser; a navigated card leaves its origin | `CardClient`, `CardChromeClient`, `configure` |
| S6 | No native UI from the page: JS dialogs cancelled; permissions, geolocation and file choosers denied; full-screen views hidden; console messages dropped | Dialogs can imitate the app; console messages may hold the card's content | `CardChromeClient` |
| S7 | The only channel from page to app is the `cardHost` listener. Messages count only from the main frame and the card's origin, only as a whole number, only as a height. No `addJavascriptInterface` | Anything more is an attack surface into the app | `PersonalIdMessageCardSandbox.reportedHeight`, `load` |
| S8 | WebRTC constructors are deleted before page scripts run | A speed bump only; an empty frame gets them back (D28 accepts this) | `DOCUMENT_START_SCRIPT` |
| S9 | No text input: no input connection, not focusable, long press consumed (so no selection or paste), no haptics, drops consumed, excluded from autofill | A card that takes text could phish, and S8 means it could send what it collects | `PersonalIdMessageCardWebView` |
| S10 | Cards show only where the renderer runs out of process and `DOCUMENT_START_SCRIPT` and `WEB_MESSAGE_LISTENER` exist (in practice Android 8+). A WebView that fails to create counts as unsupported. Otherwise a notice, with the text still shown | On Android 6 and 7 the renderer runs inside the app's process, so a renderer exploit would run as CommCare | `PersonalIdMessageCardSupport.isDeviceSupported`, `PersonalIdMessageCardView.start` |
| S11 | A renderer crash or hang never takes the app down: `onRenderProcessGone` returns `true`. After a crash (`didCrash()`), or after Android 10+ ends a hung renderer, the card is marked stopped and not loaded again in this process. When the system kills the renderer instead, most likely for memory while the app is in the background, no card is at fault: each card drops its WebView and loads again once it is active. Every other WebView in the app (graphs, print) also survives renderer death, through `RendererSafeWebViewClient` | Without this, a crashing card crashes the app every time the chat opens. All WebViews share one renderer, so every card on screen stops, and Android kills the app if any live WebView, such as a graph in a screen behind the chat, does not handle it | `CardClient`, `UnresponsiveRendererClient`, `PersonalIdMessageCardSupport.markStopped`, `PersonalIdMessageCardView`; `RendererSafeWebViewClient` |
| S12 | Card storage is per login and apart from the app's other WebViews: `localStorage` off; cards use profile `connect-message-cards-<uuid>`, set first in the WebView's constructor; logout switches to a new name before anything else | IndexedDB, Cache Storage and cookies stay on the card's origin, unencrypted, and must not reach the next user | `PersonalIdMessageCardProfiles.prepareForCard`, `retire`; `PersonalIdMessageCardWebView` |
| S13 | An old profile is deleted only when this process has not loaded it: at logout if possible, otherwise a `cleanup_pending` sentinel triggers deletion at the next app start (and before the first card of a run). Never `getProfile` before deleting. Startup touches WebView only when the sentinel is set. Logout does nothing unless a card was shown since the last one; without profile support it then clears IndexedDB, web storage and cookies app-wide (decision 14) | See "Platform facts" | `PersonalIdMessageCardProfiles.retire`, `deleteStaleProfiles`; `PersonalIdMessageCardSandbox.deleteStaleProfilesIfPending` |
| S14 | Heights from the page cannot hurt the app: under 48dp is raised to 48, over 4000 is lowered to 4000 (negative ones are ignored), unchanged values are skipped, at most one layout per frame | A hostile card can post heights in a loop | `PersonalIdMessageCardView`, `PersonalIdMessageCardSizer` |
| S15 | One WebView per shown card, never reused for another message; destroyed on recycle, when the binder clears, and when the chat's view is destroyed | A reused WebView would carry one message's page into another | `PersonalIdMessageAdapter.onViewRecycled`, `PersonalIdMessageAttachmentsBinder.clear`, `PersonalIdMessageChatFragment.onDestroyView` |
| S16 | A card is paused (`onPause`) when its row leaves the window or the chat pauses. `pauseTimers` is never called | `pauseTimers` acts on every WebView in the app, including form graphs | `PersonalIdMessageAdapter`, `PersonalIdMessageAttachmentsBinder.setCardsActive` |
| S17 | A card's files are never shown as a list, and a file that can run script never opens in another app, whatever the format: by type, `text/html`, `message/rfc822`, `multipart/related`, any XML type (`/xml` or `+xml`) and any type naming JavaScript, ECMAScript or JScript; by extension, HTML, SVG, XML, XSL(T), JavaScript and saved web pages | Outside the sandbox those files run with full network access | `PersonalIdMessageAttachmentsBinder.bindCard`, `PersonalIdMessageAttachmentOpenPolicy` |

**Deliberate defaults, not invariants** (change freely, update the sender docs): width
`min(bubble, 480dp)`; inline cap 60% of the window with a fade, "Open" and a full-screen viewer;
128dp before the first report; heights cached per message and width; a card kept on rebind at the
same width; text zoom follows the system font scale; transparent background; zoom off;
`useWideViewPort` off; media needs a user gesture.

## Platform facts

These shape the code and are easy to undo by accident.

- `ProfileStore.deleteProfile` throws for a profile loaded in this process, and `getProfile` or
  `getOrCreateProfile` loads it. A loaded profile stays loaded until the process ends.
- `WebViewCompat.setProfile` must be the first call on a WebView.
- `WebView.onPause` stops drawing, not JavaScript timers; only the app-wide `pauseTimers` does.
- All WebViews in the app share one renderer process; terminating it ends all of them, and Android
  kills the app if any of them has no client that returns `true` from `onRenderProcessGone`.
- Robolectric cannot create a Chromium WebView or answer `WebViewFeature` checks, so unit tests
  inject device support and cover only paths that create no card WebView.

## Adding a WebView to the app

Cards share the app's one WebView renderer, and on some devices its storage. A new WebView must:

- use `RendererSafeWebViewClient`, or return `true` from `onRenderProcessGone` itself; otherwise a
  card that crashes the renderer kills the app while the new WebView is alive (S11). The client
  destroys the WebView, so anything that keeps it, as `EntityDetailView` caches graphs, must drop it
  in `onRendererGone` and build a new one;
- not rely on cookies, IndexedDB or web storage surviving a PersonalID logout on devices whose
  WebView has no profiles: once a card has been shown, logout clears them for every WebView in the
  app (S13, decision 14);
- never call `pauseTimers`, which would pause cards too (S16).

## Decisions

| # | Decision | Why | Rejected |
|---|---|---|---|
| 1 | A card is the message's own attachments as a web package; no new payload fields, no PersonalID change (D27) | Reuses the attachment transport, encryption and limits | |
| 2 | The sandbox in S1 to S8, accepting the WebRTC gap (D28) | No CSP directive or WebView setting turns WebRTC off; with S9 the leak is bounded | |
| 3 | Taps, never text (D29) | Bounds what a card can collect | |
| 4 | Cards only with an out-of-process renderer (D30) | A renderer exploit must not run as CommCare | Showing cards on every device |
| 5 | Width pinned to the bubble, height measured from the page, capped inline with a full-screen view (D31) | Senders cannot know the screen | Fixed aspect ratios |
| 6 | Script-capable files never open in another app (D32) | Ships with the first attachments release, so nothing needs gating by sender | |
| 7 | Origin `<id>.invalid` (2026-11-18) | Shared parent domain leaked cookies between cards, confirmed in Chromium; a cookie on bare `invalid` is refused | `<id>.card.invalid` |
| 8 | A card profile per login, deleted in a later process, gated on a preferences flag (2026-11-18) | S13's platform facts; a device showed Cache Storage surviving logout with the single-profile version | One profile cleared at logout; loading WebView at every startup |
| 9 | Pause cards on detach and chat pause (2026-11-18) | Off-screen cards should not draw | `pauseTimers` |
| 10 | Height reports coalesced per frame (2026-11-18) | S14 | |
| 11 | A renderer crash or hang stops every card on screen (2026-11-18); a system kill reloads them (2026-12-03) | The culprit cannot be identified in a shared renderer: a hang blocks every card's input, so the unresponsive callback can name any of them. A system kill (`didCrash()` false, not ended by us) is no card's fault, and happens in normal use on low-memory phones | Per-card tap to reload, for now; blaming the WebView named in the unresponsive callback; counting crashes per card |
| 12 | Without profiles, Cache Storage residue is accepted (2026-11-19) | It stays app-private and other cards cannot read it (S1) | Deleting `window.caches` in the start script: an iframe bypasses it |
| 13 | No telemetry on WebView feature support (2026-11-19). Superseded by 14 | Not needed yet | |
| 14 | For the first release, keep the fallback for WebViews without profiles, clearing default-profile storage at logout only after a card was shown, and report once per device (PersonalID users) whether WebView supports profiles, with its version and the Android version. After release, decide from the numbers whether cards should require profiles, which would remove the fallback (2026-12-01) | Nothing else in the app keeps WebView storage today, and how many devices lack profiles is unknown | Requiring profiles now; clearing only card origins with `deleteOrigin` |

## Testing

Test names start with the invariants they guard (`S3 …` in unit tests, `s3_…` on devices).

**Unit tests** run on every PR: `PersonalIdMessageCard*Test`, `PersonalIdMessageAttachmentsBinderTest`,
`PersonalIdMessageAttachmentOpenPolicyTest` and `PersonalIdMessageAdapterTest`. Robolectric cannot run
Chromium, so `CardSandboxRule` stands in for WebView's profile store (a fake that refuses to delete a
loaded profile, as WebView does), for the androidx.webkit calls that start the page, and for the
device check; settings, clients, loader, views, binder and adapter run for real. Every invariant has
one except S8, which needs a browser engine. `S3 the policy is exactly the reviewed one` pins the
CSP, so changing the policy means changing that test.

**Device suite** (`app/instrumentation-tests/.../androidTests/cards`) runs the real sandbox in a real
WebView, with no login: `CardEscapeDeviceTest` (S2 to S6, S8, S12), `CardStorageDeviceTest` (S1, S12)
and `CardRenderingDeviceTest` (S7, S11, S12, S14, and a real card). The WebView is never drawn, so
taps and later height changes stay manual. A localhost trap records any connection that gets out. It
is not tagged `@BrowserstackTests`, so PR CI does not run it. On a phone with Android 8 or later:

```bash
./gradlew :app:installCommcareDebug :app:installCommcareDebugAndroidTest
adb shell am instrument -w -e package org.commcare.androidTests.cards org.commcare.dalvik.debug.test/org.commcare.CommCareJUnitRunner
```

`connectedCommcareDebugAndroidTest` works too, but uninstalls the app afterwards, which loses its
login. `CardStorageDeviceTest` logs the phone's cards out, as PersonalID logout would. The two paths
run differently: `am instrument` runs the whole package in one process, while the Gradle task goes
through the Android Test Orchestrator, which starts a fresh process for every test, so
`CardEscapeDeviceTest` runs its probe (up to 90 s) once per test rather than once per class. Add
`-Porchestrator=false` to the Gradle task to run it in one process.

**Checking one card** before it is sent, or one suspected of trying to get out: `CardPackageCheck`
runs a package through the same sandbox and reports every file it asked for, what the CSP blocked,
navigations, dialogs, permission requests, console output, heights and whether the renderer
survived. It fails only if the sandbox did not hold.

```bash
adb push my-card /sdcard/Android/data/org.commcare.dalvik.debug/files/card-check/my-card
adb shell am instrument -w -e class org.commcare.androidTests.cards.CardPackageCheck -e cardPackage my-card org.commcare.dalvik.debug.test/org.commcare.CommCareJUnitRunner
adb logcat -d -s CardCheck
```

`-e seconds 30` watches for longer (default 15); `-e cardPackage asset:escape` checks a bundled
probe. The report is also saved beside the package as `my-card-report.txt`.

**Probes and manual fixtures** live in `app/instrumentation-tests/assets/card-sandbox/`, each also a
message folder for connect-id's `manage.py local_message_server`; its README says what each shows.
Still manual: typing and paste (`input`), the inline cap (`tall`), growing and shrinking (`grows`), a
hung page (`spin`), and the startup deletion of old profiles (S13): show a card, log out, force-stop
and reopen the app, and the old profile's folder (`Profile N`) is gone from
`adb shell run-as org.commcare.dalvik.debug ls app_webview`.
