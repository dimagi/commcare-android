# Connect Messaging From CommCare — Mobile Tech Spec

> **Ticket:** [CCCT-2604](https://dimagi.atlassian.net/browse/CCCT-2604). **Product ticket:** [CCC-303](https://dimagi.atlassian.net/browse/CCC-303).
>
> **Background:** [Design Doc: Messaging Pop Up](https://docs.google.com/document/d/12qnp1EqQ28ap-wpKAFc_ZGCTYQoBb3SFLBNy95z4Fhw/edit?tab=t.0#heading=h.ipgou4bu0qoj) (Brendon Peter). After user testing, the action-bar button (Revision 2) was chosen, as a single panel with no tabs.

## Requirements

- **Entry:** a messaging icon on the action bar opens a full-height side panel from the end edge, over the current screen.
- **Where:** form entry first. The icon is a reusable component so other CommCare screens can add it with one line. It shows for every app while the user is signed in to PersonalID.
- **Panel:** the channel list; tapping a channel opens its chat inside the panel. No separate SupportBot.
- **Workflow:** opening the panel doesn't save, exit or discard the form; closing it returns to the same question.
- **Unread:** a dot on the icon (no count), updated live while the user is in the form.
- **Unlock:** opening the panel needs the PersonalID unlock under the existing 10-minute rule. The prompt may appear over the form.
- **Offline:** the icon stays enabled and shows chat history; sending follows today's messaging behavior.
- **Design:** no Figma; follow the design system and Material side-sheet guidance.
- **Out of scope:** changes to messaging itself; onboarding tip.

## Approach

Reuse `ConnectMessagingActivity` and present it as a panel, rather than hosting the messaging fragments inside each CommCare screen.

- A translucent activity on top leaves `FormEntryActivity` running underneath (paused, not stopped), so the form keeps its state without any save or discard.
- Every messaging change (channel list, chat, media, cards, offline behavior) reaches the panel with no extra work.

```mermaid
flowchart LR
    F[Form entry] -->|tap icon| U{Unlocked within 10 min?}
    U -->|no| B[Biometric prompt over the form]
    B -->|success| P
    B -->|cancel| F
    U -->|yes| P[Messaging panel<br/>channel list]
    P --> C[Chat]
    C -->|Back| P
    P -->|X / Back / tap outside| F
```

## Messaging panel

New `ConnectMessagingPanelActivity` extends `ConnectMessagingActivity`, with its own manifest entry and theme. The existing full-screen entry (side menu, push notifications) is unchanged.

**Theme** `ConnectMessagingPanelTheme` (parent `CommonTheme.NoActionBar`):
- `android:windowIsTranslucent` true, `android:windowBackground` transparent, so the form stays visible.
- `android:backgroundDimEnabled` true for the scrim.

**Window**, set in `onCreate`:
- `window.setGravity(Gravity.END)` and `window.setLayout(panelWidth, MATCH_PARENT)`.
- `setFinishOnTouchOutside(true)`, so tapping the scrim closes the panel.
- **Proposed width:** 85% of the screen on phones, capped at 400dp, so the form stays visible at the start edge.

**Behavior:**
- `shouldShowDrawer()` returns false; the panel has no nav drawer.
- The channel list shows an **X** (close, appcompat's `abc_ic_clear_material`) instead of the back arrow; a chat and the messaging settings keep the back arrow, which returns to the list. The panel sets the up icon from the current destination in `onPostCreate`, after `CommonBaseActivity` makes the toolbar the action bar, and again on every destination change.
- Back on the channel list, X, and tapping outside all `finish()` the panel.
- **Slide in and out:** new anims `messaging_panel_slide_in` / `messaging_panel_slide_out` (250ms, from and to 100% on the X axis), with mirrored copies in `anim-ldrtl` (from and to −100%). `unlockAndGoToMessagingPanel` applies the slide-in with `overridePendingTransition` after starting the panel; the panel applies the slide-out in `finish()`. On API 34+ use `overrideActivityTransition`, which replaces the deprecated call.
- The manifest entry sets no `screenOrientation`: Android 8.0 crashes on translucent activities with a fixed orientation.

## Messaging icon (reusable component)

New `ConnectMessagingMenuProvider : MenuProvider`. A screen adds it with:

```kotlin
addMenuProvider(ConnectMessagingMenuProvider(this), this)
```

- **Shown when** the user is signed in to PersonalID (`PersonalIdSessionManager.getInstance().isloggedIn()`).
- **Menu item:** new `menu_connect_messaging.xml`, `showAsAction="always"`, high `orderInCategory` so the icon sits at the end of the bar on every screen. Handles only its own item ID.
- **Unread dot:** shown when a new shared `ConnectMessagingDatabaseHelper.getUnreadMessageCount(context)` is above 0. It moves the side menu's logic out of `BaseDrawerController.refreshDrawerContent()` (unviewed messages, counted only when a channel exists), and the drawer switches to it, so the badge and the dot can't disagree. Two drawables: chat icon and chat icon with dot.
- **Live update:** registers with `NotificationBroadcastHelper.registerForNotifications` (sent after `NotificationsSyncWorker` stores new messages, the same trigger the side menu uses) and calls `invalidateMenu()`. Also refreshes on resume, so the dot clears after messages are read in the panel.
- **Tap:** new `ConnectNavHelper.unlockAndGoToMessagingPanel`, built like `unlockAndGoToMessaging` but starting `ConnectMessagingPanelActivity`, so the unlock runs over the current screen. Cancelling leaves the user on the form.

Sketch:

```kotlin
class ConnectMessagingMenuProvider(
    private val activity: CommCareActivity<*>,
) : MenuProvider, DefaultLifecycleObserver {

    init {
        activity.lifecycle.addObserver(this)
        NotificationBroadcastHelper.registerForNotifications(activity, activity) { activity.invalidateMenu() }
    }

    override fun onResume(owner: LifecycleOwner) = activity.invalidateMenu()

    override fun onCreateMenu(menu: Menu, inflater: MenuInflater) {
        if (PersonalIdSessionManager.getInstance().isloggedIn()) {
            inflater.inflate(R.menu.menu_connect_messaging, menu)
        }
    }

    override fun onPrepareMenu(menu: Menu) {
        val hasUnread = ConnectMessagingDatabaseHelper.getUnreadMessageCount(activity) > 0
        menu.findItem(R.id.action_connect_messaging)?.setIcon(
            if (hasUnread) R.drawable.ic_chat_unread_dot else R.drawable.ic_chat,
        )
    }

    override fun onMenuItemSelected(item: MenuItem): Boolean {
        if (item.itemId != R.id.action_connect_messaging) return false
        ConnectNavHelper.unlockAndGoToMessagingPanel(activity)
        return true
    }
}
```

**Adding to other screens:** check the screen's action bar first. On screens that already show two or more `always` icons, move one to `ifRoom` or leave the messaging icon off.

## Form entry

`FormEntryActivity` adds the provider. Its own items (Save, hierarchy, language, settings) stay in the overflow, so the bar shows `[title] … 💬 ⋮`.

## Analytics

- Menu click through the existing `reportOptionsMenuItemClick` mapping, with a new param value for the messaging icon.
- The panel reports one screen view of its own when it opens (`FirebaseAnalyticsUtil.reportScreenView` with class `ConnectMessagingPanelActivity`). The messaging screens inside it log the same fragment views as full-screen messaging, so this event is what counts panel usage.

## Edge cases

- **Back navigation & entry points:** the icon is the only entry to the panel. Push notifications and the side menu keep opening full-screen messaging.
- **Session & auth:** PersonalID signed out: icon hidden. Unlock expired: prompt on tap. Unlock runs over the current screen before the panel opens: the biometric sheet, or the system's full-screen PIN/pattern view when that's the user's lock (see Form saving for when that stops the form). PersonalID session lost while the panel is open: today's `ConnectMessagingActivity` handling applies.
- **Lifecycle & retained state:** rotation keeps the panel open and resizes it. On process death, Android restores the panel on top of the form; the form restores from its own saved state as today.
- **Form saving:** the panel is translucent, so the form is only paused while it's open. `onPause` keeps the current screen's answers in memory and writes nothing to disk. The form is stopped, and auto-saved as incomplete when the app's "auto-save form on pause" setting is on, only when something covers it fully: the full-screen PIN/pattern unlock on Android 10 and below, Home, or another app. That's today's behaviour for leaving a form; the user stays on the same question.
- **Form factors:** phone and tablet, both orientations; the width cap keeps the panel readable on tablets.
- **Failure & connectivity:** offline, the panel shows synced channels and messages from the local DB; sending follows today's behavior.

## Testing

- **Robolectric UI:** tap the icon in `FormEntryActivity` → panel opens; close via X, Back and outside tap → same form question, answers intact; icon hidden when PersonalID is signed out; dot shown and cleared from unviewed messages; the `ACTION_NEW_NOTIFICATIONS` broadcast updates the dot.
- **Unit:** `ConnectMessagingMenuProvider` visibility and item handling. `getUnreadMessageCount`: 0 with no channels, counts only unviewed messages otherwise; the side menu's messaging badge shows the same count as before the move.
- **Manual:** slide animation and RTL, width on phone and tablet, rotation, process death with the panel open.

## Suggested tickets

1. `ConnectMessagingPanelActivity`: theme, window, close behavior.
2. `ConnectMessagingMenuProvider` with unread dot and unlock, added to `FormEntryActivity`.
3. Analytics.
4. Follow-ups: add the icon to other CommCare screens, one ticket per screen group.
