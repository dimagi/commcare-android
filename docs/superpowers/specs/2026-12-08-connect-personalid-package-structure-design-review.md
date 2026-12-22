# Feature-Based Package Structure for Connect and PersonalID

Jira: [CCCT-2443](https://dimagi.atlassian.net/browse/CCCT-2443) (epic CCCT-2914)

## Problem

Connect and PersonalID code is spread across Android-component packages (`activities.connect`,
`fragments.personalId`, `views.connect`, `adapters`, `preferences`, `pn`, …), mixed in with CommCare
code. Nobody can tell from the package tree what Connect owns, crash and coverage metrics can't be
filtered by product, and an AI agent pointed at "the Connect code" has no single place to look.

## Approach

Move every Connect and PersonalID class, with its unit tests, under two feature-based roots,
`org.commcare.connect` and `org.commcare.personalid`. Each root has one package per feature plus a
`core` package for code that two or more of its features share. The moves happen one feature package
per PR. Before each phase, Claude analyses master and updates that phase's mapping of old to new
class names; a small script then applies the mapping as pure renames plus the import and reference
edits the renames force, with no logic changes. Where a phase moves background workers, small
hand-written compatibility changes in the same PR keep their scheduled jobs working.

## Target structure

```
org.commcare.connect
  opportunity    job list, job intro, opportunity home, deep-link invite
  learn          learn progress, modules
  delivery       delivery home/dashboard/visits, payment screen
  core           shared by 2+ Connect features
    ui             ConnectActivity, unlock fragment, sync dialogs
      base           job-fragment bases shared by learn, delivery and opportunity
    views          shared custom views
    viewmodel      shared view models
    navigation     nav helper, opportunity navigator/surface contracts
    launch         app launch controller and outcomes
    db             Connect-only database helpers (jobs, tasks)
    repository     repository, request manager, sync preferences
    network        Connect API client/service/endpoints (+ models, parser)
    utils          constants, app/money/date utils, job preferences

org.commcare.personalid
  signup         PersonalIdActivity, phone/OTP/name/photo/biometric/backup-code, signup email screens
  profile        profile activity + screens, demographic, photo, profile email screens
  workhistory    work-history activity, fragments, adapters
  messaging      messaging activity, channels, chat, attachments, attachment worker
  notifications  inbox, notification sync worker + manager, channel-key worker, PN API helper, task stack
  core           shared by 2+ PersonalID features
    ui             code view, workflow enums
      base           base fragments shared by signup and profile
    session        session manager, app state, user preferences
    model          session data, demographic profile
    auth           OTP, biometrics, unlock, credential provider
    db             encrypted database helpers, schema manager, upgrader (also used by Connect)
    network        PersonalID API client/handler, SSO (+ parser)
      base           network base classes (also used by Connect)
    workers        heartbeat and release-toggle workers
    utils          email, release-toggle, compatibility, analytics helpers
```

### Placement rules

- **Dependency direction.** `connect` may depend on `personalid`, never the reverse. That is why the
  database infrastructure and the network base classes, which both products use, live in
  `personalid.core`.
- **`core` is for shared code only.** A class goes in `core` only if two or more features of that
  root use it when it is added. If only one feature still uses it, it moves into that feature.
- **Base classes** stay in the feature that uses them. If two or more features share one, it goes
  in `core.<layer>.base`. Feature packages have no `base` sub-package.
- **Messaging and notifications may import each other.** Notifications deliver messages and open the
  chat, and messaging calls the notification API, so the two form one flow. Classes either one uses
  stay in the package listed below rather than moving to `core`.
- **Parsers live beside the API client that builds them**, in `core.network.parser`: each root's
  central client creates every parser, so a parser in a feature would make `core` import that feature.
- **Feature packages are flat**, apart from existing groupings such as `profile.demographic`.
- **Persisted database models never move.** New ones go next to the existing models.
- **Tests sit in the same package as the class they test.** Localisation tests stay where the l10n
  CI job looks for them.

## Class moves


### connect.opportunity

| Group | Classes | From |
|---|---|---|
| Screens | `ConnectOpportunityHomeFragment`, `ConnectOpportunityListFragment`, `ConnectJobIntroFragment` | `connect`, `fragments.connect` |
| Home state and menu | `ConnectOpportunityHomeState`, `ConnectOpportunityHomeStateController`, `OpportunityHomeAppActionsMenu` | `connect` |
| View models | `ConnectOpportunityHomeViewModel`, `ConnectJobsListViewModel`, `ConnectJobIntroViewModel` | `connect.viewmodel` |
| List adapter and items | `ConnectOpportunityListAdapter`, `ConnectJobListItem`, `ConnectLoginJobListModel` | `adapters`, `models.connect` |
| Deep links | `DeepLinkHelper` | `connect.utils` |

### connect.learn

| Group | Classes | From |
|---|---|---|
| Screens | `ConnectLearningProgressFragment`, `ConnectLearnModulesBottomSheet` | `fragments.connect` |
| View model | `ConnectLearningProgressViewModel` | `connect.viewmodel` |
| Adapter and views | `ConnectLearnModuleAdapter`, `ConnectLearnProgressView`, `ConnectLearnCompleteView` | `adapters`, `views.connect` |

### connect.delivery

| Group | Classes | From |
|---|---|---|
| Screens | `ConnectDeliveryHomeFragment`, `…DashboardFragment`, `…MoreFragment`, `…VisitsFragment`, `…VisitsDetailFragment`, `…PaymentFragment` | `fragments.connect` |
| View model | `ConnectDeliveryHomeViewModel` | `connect.viewmodel` |
| Adapters | `ConnectDeliveryPaymentUnitAdapter`, `ConnectProgressJobSummaryAdapter` | `adapters` |
| Non-persisted models | `ConnectDeliveryDetails`, `ConnectDeliveryVisitStatusCounts`, `ConnectDeliveryPaymentSummaryInfo` | `models.connect`, `android.database.connect.models` |
| Views | `ConnectInfoHalfCard`, `ConnectTaskCard`, `ConnectTaskPresenter`, `ConnectSummaryTile` | `views.connect` |

### connect.core

| Sub-package | Classes | From |
|---|---|---|
| `ui` | `ConnectActivity`, `ConnectUnlockFragment`, `ConnectDialogCoordinator`, `ConnectSyncFeedback`, `ConnectSyncProgressDialog`, `ConnectSyncResultDialog` | `activities.connect`, `fragments.connect`, `connect`, `views.connect` |
| `ui.base` | Job-fragment bases extended by learn, delivery and opportunity screens: `BaseConnectFragment`, `ConnectJobFragment` | `fragments.base`, `fragments.connect` |
| `views` | Cards (`ConnectCtaBar`, `ConnectInfoCard`, `ConnectProgressCard`, `ConnectSuccessFailureCard`, `ConnectSyncStatusCard`, `OpportunitySyncCardState`, `ConnectCertificateBinder`); progress bars (`CircleProgressBar`, `LinearProgressBar`, `SemiCircleProgressBar`, `SemiCircleArcView`) | `views.connect` |
| `viewmodel` | `ConnectAppInstallViewModel`, `ConnectAppSyncStatusViewModel`, `ViewModelExtensions` | `connect.viewmodel` |
| `navigation` | `ConnectNavHelper`, `ConnectOpportunityNavigator`, `ConnectOpportunitySurface`, `ConnectSyncBannerHost` | `connect` |
| `launch` | `ConnectAppLaunchController`, `ConnectAppLauncher`, `ConnectAppLaunchListener`, `AppLaunchFailure`, `LaunchOutcomeRouter` | `connect` |
| `db` | `ConnectJobUtils`, `JobStoreManager`, `ConnectTaskUtils` | `connect.database` |
| `repository` | All of `connect.repository` (`ConnectRepository`, `ConnectRequestManager`, `ConnectSyncPreferences`, `DataState`, `RefreshPolicy`) | `connect.repository` |
| `network` (+ `models`, `parser`) | `ConnectNetworkClient`, `ConnectApiService`, `ConnectApiEndpoints`; all response models; all parsers except release toggles | `connect.network.connect` (+ `.models`, `.parser`) |
| `utils` | `ConnectConstants`, `ConnectAppUtils`, `ConnectMoneyUtils`, `ConnectJobPreferences` | `connect`, `preferences` |

### personalid.signup

| Group | Classes | From |
|---|---|---|
| Activity and view model | `PersonalIdActivity`, `PersonalIdSessionDataViewModel` | `activities.connect` (+ `.viewmodel`) |
| Phone, name, photo, biometrics | `PersonalIdPhoneFragment`, `PersonalIdPhoneVerificationFragment`, `PersonalIdNameFragment`, `PersonalIdPhotoCaptureFragment`, `PersonalIdBiometricConfigFragment` | `fragments.personalId` |
| Backup code | `PersonalIdBackupCodeFragment`, `PersonalIdAccountConfigSetNewBackupCodeFragment` | `fragments.personalId` |
| Email | `PersonalIdEmailFragment`, `PersonalIdConfigurationSendEmailOtpFragment`, `PersonalIdConfigurationEmailVerificationFragment` | `fragments.personalId` |
| Messages and recovery | `PersonalIdMessageFragment`, `PersonalIdRecoveryCompleter` | `fragments.personalId`, `personalId` |

### personalid.profile

| Group | Classes | From |
|---|---|---|
| Profile screens and base | Everything in `personalId.profile`, including `BasePersonalIdProfileFragment`; `BasePersonalIdSetNewBackupCodeFragment` goes to `core.ui.base` instead | `personalId.profile` |
| Demographics (stay as `profile.demographic`) | Everything in `personalId.profile.demographic`; `DemographicProfile` goes to `core.model` instead | `personalId.profile.demographic` |
| Photo | `PersonalIdPhotoUpdater` | `personalId.photo` |
| Email screens | `PersonalIdProfileSendEmailOtpFragment`, `PersonalIdProfileEmailVerificationFragment`, `PersonalIdEmailVerificationForgotBackupCodeFragment` | `fragments.personalId` |

### personalid.workhistory

| Group | Classes | From |
|---|---|---|
| Activity and view model | `PersonalIdWorkHistoryActivity`, `PersonalIdWorkHistoryViewModel` | `activities.connect` (+ `.viewmodel`) |
| Screens and adapters | `WorkHistoryEarnedFragment`, `WorkHistoryPendingFragment`, `WorkHistoryEarnedAdapter`, `WorkHistoryPendingAdapter`, `WorkHistoryViewPagerAdapter` | `fragments.personalId`, `adapters` |
| Feature flag | `PersonalIdFeatureFlagChecker` | `personalId` |

### personalid.messaging

Messaging lives under PersonalID because it uses no Connect features (only a few shared constants and
the PersonalID launch helper, which stay in `connect.core`), any PersonalID user with a channel sees
it, and it calls PersonalID's messaging API.

| Group | Classes | From |
|---|---|---|
| Activity | `ConnectMessagingActivity` | `activities.connect` |
| Screens and adapters | Everything in `fragments.connectMessaging`; `ConnectMessageAdapter`, `ChannelAdapter` | `fragments.connectMessaging`, `adapters` |
| Messaging logic and attachments | `MessageManager`; everything in `connect.messaging` | `connect`, `connect.messaging` |
| Storage helpers | `ConnectMessagingDatabaseHelper`, `ConnectMessagingAttachmentDatabaseHelper`, `ConnectMessagingAttachmentFileStore` | `connect.database` |
| Worker and preferences | `ConnectMessagingAttachmentDownloadWorker`, `ConnectMessagingPreferences` | `connect.workers`, `preferences` |

### personalid.notifications

| Group | Classes | From |
|---|---|---|
| Inbox screen | `PushNotificationActivity`, `PushNotificationViewModel`, `PushNotificationAdapter` | `activities`, `activities.connect.viewmodel`, `adapters` |
| Sync workers | `NotificationsSyncWorkerManager`, `NotificationsSyncWorker`, `MessagingChannelsKeySyncWorker`, `PNApiResponseStatus` | `pn.workermanager`, `pn.workers` |
| Tray helpers | `NotificationTaskStack`, `NotificationHomeResolver`, `NotificationBroadcastHelper` | `pn.helper` |
| API, storage, preferences | `PushNotificationApiHelper`, `PushNotificationHelper`, `NotificationRecordDatabaseHelper`, `NotificationPrefs` | `utils`, `connect.database`, `preferences` |

### personalid.core

| Sub-package | Classes | From |
|---|---|---|
| `ui` | `PersonalIdWorkflow`, `BackupCodeWorkflow`, `EmailWorkFlow`, `BackupCodeReminderDialog`, `NumericCodeView`, `NumericCodeViewExt` | `fragments.personalId`, `personalId`, `views.connect` |
| `ui.base` | `BasePersonalIdFragment` and the phone-verification, backup-code, email-verification, send-email-OTP and set-new-backup-code base fragments; each is used by both signup and profile | `fragments.personalId`, `personalId.profile` |
| `session` | `PersonalIdSessionManager`, `PersonalIdAppLinkPromptHelper`, `PersonalIdAppStateEvaluator`, `PersonalIdUserPreferences` | `connect`, `personalId` |
| `model` | `PersonalIdSessionData` (not persisted), `DemographicProfile` | `android.database.connect.models`, `personalId.profile.demographic` |
| `auth` | OTP (`OtpManager`, `OtpAuthService`, `FirebaseAuthService`, `PersonalIdAuthService`, `OtpVerificationCallback`, `OtpErrorType`, `OtpWaitFormatter`, `SMSBroadcastReceiver`); device auth (`BiometricsHelper`, `PersonalIdUnlocker`, `PersonalIdCredentialProvider`) | `utils`, `connect`, `personalId` |
| `db` | `ConnectDatabaseHelper`, `ConnectDatabaseUtils`, `ConnectAppDatabaseUtil`, `ConnectUserDatabaseUtil`, `ConnectDatabaseSchemaManager`, `ConnectDatabaseUpgrader`, `DatabaseConnectOpenHelper` | `connect.database`, `models.database.connect` |
| `network` | API (`ApiPersonalId`, `PersonalIdApiClient`, `PersonalIdApiEndpoints`, `PersonalIdApiService`, `PersonalIdApiHandler`, `PersonalIdApiErrorBody`); SSO and tokens (`ConnectSsoHelper`, `ConnectSsoSyncHelper`, `SsoToken`, `TokenExceptionHandler`, `TokenUnavailableException`, `LoginInvalidatedException`) | `connect.network.personalId` |
| `network.base` | Everything in `connect.network.base` (`BaseApi`, `BaseApiHandler`, `BaseApiResponseParser`, `PersonalIdOrConnectApiErrorHandler`, `NetworkUtils`, …); `BaseConnectView` | `connect.network.base`, `interfaces.base` |
| `network.parser` | Everything in `connect.network.personalId.parser`; `ConnectReleaseTogglesParser` | `connect.network.personalId.parser`, `connect.network.connect.parser` |
| `workers` | `ConnectHeartbeatWorker`, `ConnectReleaseTogglesWorker`, the new worker migration | `connect.workers` |
| `utils` | Email (`EmailHelper`, `EmailOfferHelper`); release toggles (`ReleaseToggleHelper`); device and reminders (`PersonalIdDeviceCompatibility`, `PersonalIdBackupCodeReminderHelper`); analytics mappers (`OtpAnalyticsMapper`, `AccountSecurityAnalyticsMapper`); `ConnectActivityCompleteListener`, a generic completion callback used mostly by PersonalID code; `ConnectDateUtils`, date formatting used by Connect screens and by work history and notifications | `fragments.personalId`, `connect`, `personalId`, `utils` |

### Not moving

| Classes | Why |
|---|---|
| All persisted Connect models, including `ConnectKeyRecord*`, `PushNotificationRecord*` and `PersonalIdWorkHistory` | Renaming a stored class means registering it in shared CommCare storage code, which costs a lot and gains nothing |
| Shared CommCare screens with Connect/PersonalID branches: `LoginActivity`, `StandardHomeActivity` (and their UI controllers), `DispatchActivity`, `CommCareSetupActivity`, `SelectInstallModeFragment` | Shared code |
| Navigation drawer (`BaseDrawerActivity`, `BaseDrawerController`, …) | Base of every CommCare screen |
| Firebase messaging service and helpers (`FirebaseMessagingUtil`, `FirebaseMessagingDataSyncer`, …) and `PushNotificationLaunchActivity` | CommCare HQ data-sync push uses them without PersonalID |
| `views.notifications` | CommCare's own app notifications |
| Login engine, startup flow, `IntegrityReporterWorker`, and shared utilities that call into Connect/PersonalID | Shared code; only their imports change |

## Delivery

| Step | What | Order |
|---|---|---|
| A1 | Switch dashboards and saved BigQuery queries that group Connect/PersonalID screens by `screen_class` to the simple class name, and make crash queries that filter by package match both old and new packages | First, before R (R already changes the full class names of the existing PersonalID screens); not a code PR |
| R | Rename the existing `org.commcare.personalId` root to lowercase `personalid` | After A1 |
| S | Create the empty target packages, each with a description of what belongs there, and add the conventions to `AGENTS.md`, so new code goes into the new layout from then on | Done, before R |
| T | Move tooling: a mapping file per phase, a script that applies a mapping, and a check command. Kept on the migration owner's machine, not committed | After R |
| C1 | `connect.learn`, `connect.delivery`, `connect.opportunity`, in one PR | After T; either order with P1 |
| P1 | `personalid.workhistory`, `personalid.profile`, `personalid.signup`, in one PR | After T; either order with C1 |
| P4 | `personalid.messaging` | After the leaf phases |
| P5 | `personalid.notifications` | After the leaf phases |
| C4 | `connect.core`; widest import fan-out | Quiet window |
| P6 | `personalid.core`; widest import fan-out | Quiet window |
| N | Rename the messaging classes (see below) | After all moves |
| D | Update docs to the final package and class names | Last, after N |
| A2 | Add a lookup from N's mapping file that merges each renamed messaging screen's old and new simple names; narrow crash queries to the final packages | Last, after N; not a code PR |

- **Each move PR has three commits:** (1) file moves only, which git shows as pure renames; (2) the
  `package`, import and fully-qualified-name edits in code, the manifest, nav graphs and layouts;
  (3) lint fixes on the touched files.
- **Claude analyses each phase before it runs.** It compares master with the phase's mapping, finds
  classes added, renamed, converted or deleted since, proposes where new ones go, and flags anything
  that breaks a placement rule, then updates the mapping before generating the move. Claude also
  fixes what the build and lint report in commit 3.
- **The edits themselves are deterministic.** The script applies the reviewed mapping, so the same
  mapping on the same master always gives the same PR, and no file is edited by hand.
- **Conflicts are handled by regenerating, not rebasing.** If master changes, Claude re-checks the
  mapping and the script is rerun on fresh master. Move PRs can be open in parallel, but they merge
  one at a time.
- **Compat work goes in the move PR**, as hand-written commits after the generated ones, so the
  move commits stay pure renames. P5 and P6 carry it (P5c, P6c), and N does if a release shipped P4
  (Nc; contents under Compatibility). P5c adds the worker migration; the later ones add entries to it.
- **Each phase is announced and gets a short freeze on its package**, aiming for about a day from
  generation to merge. Branches in progress rebase afterwards. Git's rename detection carries their
  edits to the new paths, so the remaining conflicts are import lines.
- **A check command** fails if old class names remain, if a vacated package gets new files, or if a
  path uses the old `personalId/` casing.
- **Generating a move PR fails on unmapped classes**, as a backstop to Claude's analysis: every class in a Connect/PersonalID-only source package needs a destination or an explicit
  "stays" entry. In packages shared with CommCare code (`adapters`, `utils`, `preferences`,
  `activities`), only classes with a Connect or PersonalID name are checked.

### Messaging class rename (N)

The moves keep class names, so after P4 the messaging classes in `personalid.messaging` still carry a
`Connect` prefix. The last code change replaces that prefix with `PersonalId` in the 36 non-persisted
`ConnectMessaging…` and `ConnectMessage…` classes, for example `ConnectMessagingActivity` →
`PersonalIdMessagingActivity` and `ConnectMessageChannelListFragment` →
`PersonalIdMessageChannelListFragment`. One exception: `ConnectMessageFragment` (the chat screen)
becomes `PersonalIdMessageChatFragment`, because `PersonalIdMessageFragment` already exists as a
signup screen.

## Compatibility

Background jobs on a device hold worker class names, which break when a worker moves. Tray
notifications would too, but an update clears them (see Tray notifications).

Only names that shipped in a release can be on devices. The message attachment download worker was
added after the last release (2.65) and has never shipped, so P4 needs no compat work, as long as P4
merges before the next release is cut. Its P4-era name needs an entry in N only if a release ships
between P4 and N.

### Background jobs

**Approach.** WorkManager stores each job's worker class name, and a job whose class can't be found
fails; a periodic one then never runs again. A migration at app start, with an entry per moved worker:
1. cancels every job saved under the worker's old class name;
2. schedules the worker's periodic job again under the new class (heartbeat, release toggles,
   notification sync), using the existing scheduling code and its conditions, such as PersonalID being
   signed in, but with a policy that replaces the old job even if it already failed; the normal
   scheduling paths keep their current policy;
3. for the attachment download worker only, resets attachments left mid-download (requested or
   downloading) so they aren't stuck on a spinner: with automatic downloads on they resume, and with
   them off they show the download button again. Cancelling a job doesn't mark its attachment
   failed, so without this a requested download with automatic downloads off stays on the spinner.

Step 3 runs once, on the first app start after the update, and is recorded with a flag set after it
succeeds. At that point nothing in the new version has queued a download yet, so every requested or
downloading attachment is left over from a cancelled or failed job. Checking WorkManager can't decide
this: a job that already failed is no longer unfinished, and cancelled jobs stay listed until
WorkManager prunes them, so a tag check would either miss a stuck attachment or reset a download the
user tapped later.

WorkManager tags each job with its worker's class name, so periodic jobs need no stored flag: step 2
reschedules a periodic job only while that job still carries the old class-name tag. Once
rescheduled, the job carries the new tag and later app starts do nothing; a reschedule skipped
because its conditions weren't met is retried on the next start.

No old classes are kept. The only edit to shared app code is the one call that starts the migration.

**Accepted loss.** One-time jobs waiting at the moment of the update are dropped; WorkManager can't
rebuild them. Only users with such a job pending at that moment are affected: a sync started by a push
(delivery, learning, opportunities) doesn't run or raise its notification, and its data refreshes
when the user next opens that screen. Attachment downloads are not lost: step 3 resumes them or
returns them to the download button.

| Compat | Workers handled | Periodic job scheduled again | One-time jobs dropped |
|---|---|---|---|
| P5c | Adds the migration; notification sync, channel-key sync | Notification sync | Push-started syncs; channel-key sync |
| P6c | Heartbeat, release toggles | Heartbeat; release-toggle fetch | One-time release-toggle fetch |
| Nc (only if a release shipped P4) | Attachment download under its P4-era name | — | None; interrupted downloads are reset |

**Testing.**
- Unit tests: a job saved under the old name is cancelled; the periodic job is scheduled again under
  the new class, even if the old one already failed; a job already under the new class is left
  alone; on the first start, requested and downloading attachments are reset and the flag is set,
  and on later starts they are left alone; reset attachments end up queued with automatic downloads on and waiting
  with them off.
- Developer upgrade test, for each PR with compat work, on a device with adb:
  1. Install a debug build of the previous release and sign in to PersonalID.
  2. List WorkManager's jobs with their worker class and state:
     `adb shell am broadcast -a androidx.work.diagnostics.REQUEST_DIAGNOSTICS -p <app package>`, then
     read logcat. Confirm the periodic jobs the PR handles are scheduled under the old class.
  3. Install the new build and open the app once.
  4. Run the same diagnostics: the old-class jobs are cancelled, and the periodic jobs are scheduled
     under the new class and run. (`dumpsys jobscheduler` can't show this: it lists WorkManager jobs
     by its own service, not by worker class.)
  5. For Nc: start step 1 from the release that shipped P4; before step 3, set messaging downloads to "large files on Wi-Fi only", stay on
     mobile data and receive a large attachment, so its download waits for Wi-Fi. After the update,
     the attachment shows the download button or resumes on Wi-Fi, with no stuck spinner.

### Tray notifications

No alias is needed for the moved activities. An app update clears the app's tray notifications, so no
notification posted before the update can name a moved activity: reinstalling the installed build over
itself removed its notification on a Vivo V2427. Nothing else on the device stores an activity name.

## Decisions and alternatives

| Decision | Alternatives | Why |
|---|---|---|
| Claude analyses each phase and updates its mapping; a script applies it; one PR per package, except each root's leaf packages, which move together | Claude editing every file itself; a script alone; IDE refactoring, then splitting commits by hand; one big-bang PR; one PR per leaf package | Claude handles drift from master and placement decisions, which a script can only stop on. Keeping the edits scripted makes a regenerated PR identical for the same mapping and catches every reference in XML, which file-by-file edits can miss while still compiling. A scripted PR can be regenerated on fresh master instead of rebased. The leaf packages need no compat work, so grouping them saves four PRs and four freezes. A big-bang PR would mean reviewing 230+ files at once and blocking everyone. |
| Two roots, with `connect` depending on `personalid` | One shared root; allowing both directions | PersonalID is the base layer. Shared infrastructure sits under it, so the dependency cycle isn't built into the new layout. |
| Messaging under PersonalID | `connect.messaging` | Messaging uses no Connect features and is available without Connect. Placing it under `connect` would create six PersonalID → Connect imports on day one. |
| Lowercase `personalid` | Keep the camelCase `personalId` | Matches Java/Kotlin naming. Today the root holds 30 classes; after the migration it would hold about 200. |
| Persisted models stay where they are | Move them with their features | Moving them would need edits to shared storage code, for no benefit. |
| Cancel and reschedule moved workers' jobs at app start | A renaming worker factory that runs stored jobs under the moved class | Simpler, and leaves WorkManager's configuration and start-up untouched. Costs the one-time jobs pending at the update, a limited loss. |
| Class names are unchanged during moves; messaging classes are renamed in a final PR | Rename while moving; rename messaging inside P4 | Keeps every move PR a pure rename. Doing the rename last costs a second migration entry and a second analytics break for messaging. |

## Trade-offs and risks

- **Analytics.** For fragments in nav graphs, `screen_class` is the full class name, so it changes at
  the release that moves the fragment. `screen_name` can't replace it: it is the translated nav
  label, so it varies by language, and three pairs of screens share a label.
  - Dashboards should group by the simple class name (the part after the last dot), which is unique
    per screen and unchanged by the moves.
  - N renames 36 messaging classes, so those screens' simple names change once; N's mapping file
    gives the old and new names for a lookup.

  Each move release should list which screens changed.
- **Some PersonalID → Connect imports remain** after the moves: `ConnectConstants`, `ConnectJobUtils`,
  `ConnectNavHelper`, `ConnectRepository`/`DataState` and `ConnectJobRecord.STATUS`, used mostly by
  notifications, messaging and work history to route into Connect screens; `NotificationTaskStack` →
  `ConnectActivity` and `ConnectOpportunityHomeState`; `PersonalIdSessionManager` →
  `ConnectSyncPreferences`. Removing them needs code changes, so it is a follow-up.
- **Some `core` → feature imports remain:**
  - `personalid.core` → messaging: the notification and channel-key parsers store data through
    `ConnectMessagingDatabaseHelper`, and `ConnectUserDatabaseUtil` clears messaging downloads and
    preferences when the user is forgotten;
  - `personalid.core` → notifications: `PersonalIdSessionManager` uses `NotificationsSyncWorkerManager`
    and `NotificationPrefs`;
  - `personalid.core` → signup: `EmailOfferHelper` opens `PersonalIdActivity`;
  - `connect.core` → opportunity: `ConnectActivity` uses `ConnectOpportunityHomeFragment` and
    `OpportunityHomeAppActionsMenu`, and `ConnectUnlockFragment` uses `ConnectOpportunityHomeState`.

  Removing them needs code changes (callbacks, or parsers returning data for the feature to store),
  so it is a follow-up. These lists are meant to be complete, since a dependency check or the
  follow-up work may be built from them.
- **Every phase freezes its package briefly.** The `core` phases touch the most callers, so they go
  last and run in quiet windows.

## Out of scope

- Any user-facing or behaviour change, and any Java → Kotlin conversion.
- Changes to base classes or code shared with CommCare, beyond import updates.
- Splitting classes, such as taking the Connect push handlers out of `FirebaseMessagingUtil`.

## What changes for the team

- **Where new classes go:** new Connect and PersonalID classes go in the new packages as soon as the
  empty packages land (step S). `AGENTS.md` steers AI agents the same way.
- **Analytics:** dashboards that use `screen_class` for Connect or PersonalID screens switch to the
  simple class name in step A1, before the root rename R and every move, so they keep working
  throughout;
  A2 merges the renamed messaging screens after N.
- **QA:** if Nc is needed, the release containing N gets an upgrade check that an attachment download left
  pending before the update recovers, with no stuck spinner. Background jobs are checked by the
  developer with adb (see Background jobs).
