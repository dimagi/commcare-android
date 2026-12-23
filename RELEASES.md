<!--
This file is meant as an easy way for us to collate notes and change logs across releases. 
-->

## CommCare 2.66

### Release Notes

#### What's New

- The delivery dashboard now shows today's visits for each payment unit, with a progress bar only for units that have a daily limit. Opportunities with more than three payment units show the first three, with an option to show the rest.
- The delivery dashboard and Visits tab now list payment units by their most recent visit.
- Connect users with an incomplete profile are now prompted to complete it, at most once a day, from the opportunity list and opportunity home screens.
- Phone verification no longer falls back to PersonalID SMS for a number whose country is blocked for SMS in Firebase. PersonalID signup stops with a message that verification isn't available for that country.
- The PersonalID profile now has Gender, Languages spoken, Date of birth, Education, Experience as a CHW and Technical proficiency. Workers can fill them in from Edit Profile at their own pace, a few at a time; empty fields are highlighted as a reminder. They are saved to the PersonalID account and restored when the account is recovered on a new device.
- Connect learn and delivery apps now open straight from the opportunity screen, without the app's home screen. The opportunity screen's menu offers the app's Report an Issue, Update App, Change Language, Settings and Advanced, and its Sync also syncs the app.
- Syncing from a Connect opportunity screen now shows the sync's progress, including how many forms have been sent, and ends with Sync Complete, Sync Failed (with Details) or an "Everything up to date" banner.
- In practice mode, the home screen's ⋮ menu now has Clear User Data, which resets the practice data and returns to the login screen.
- When a Connect learn or delivery app finishes downloading, it now opens straight from the opportunity screen, without a separate "Verifying Multimedia" screen in between.
- When the PersonalID unlock prompt at startup closes without unlocking, whether the user backed out of it or the system closed it, CommCare now shows Unlock PersonalID and Not now instead of going straight to the login screen. Backing out of that screen closes CommCare, and reopening it skips the prompt until PersonalID is next unlocked, the user logs in, or CommCare restarts.
- Connect amounts now follow the phone's language: the currency goes before or after the number as that language writes it, and thousands are separated (for example "₹1,500" in English and "1 500 ₹" in French). A currency without a symbol, such as KES, now reads "KES 500" in English.
- Connect learn modules now show their estimated time in hours and minutes (for example "Estimated time: 45 minutes") instead of whole hours, on the opportunity's Learn card, the module list and the learn progress screen.
- Connect payment units now show the name set for workers, where the opportunity has one, on the delivery dashboard, the Visits tab, visit details and limit warnings.

#### Important Bug Fixes

- Fixed an issue where the Earned amount on a Connect opportunity's Payment tab could drop to 0 after the opportunity list refreshed.
- In the Notifications list, a message with nothing to open no longer shows another notification's icon or a forward arrow, and counts as read once it has been seen in the list; opening a notification now shows a loading indicator instead of a blank screen.
- Audio recordings are now saved with a file extension that matches their format (.m4a, .ogg or .3gpp) instead of always .mp3 or .m4a.
- Connect payment amounts now show their decimal part (for example 12.46 instead of 12) in the Payment tab, the payment confirmation dialog and the Transferred total.
- Long notifications in the Notifications list now show in full instead of being cut off at the top.
- Fixed a crash when opening About CommCare in Swahili, and Swahili and Tigrinya messages that failed or were missing details.
- Fixed a crash when unlocking PersonalID, which kept the user from logging in, after the phone's screen lock had been removed.

#### Internal Release Notes

- Upgraded Firebase SDKs (BoM 34.19.0) and kotlinx-coroutines (1.9.0).
- Connect no longer crashes when reopening an opportunity screen whose opportunity was removed while the app was in the background; it now says the opportunity is no longer available and returns to Connect.
- PersonalID and Connect requests now send the installed app version in an X-CommCare-App-Version header, so the server can record each user's latest app version.
- CommCare Support Library now targets Android 16 (API 36) and uses appcompat 1.7.0
- On the Connect delivery dashboard, the Visit Progress numbers no longer overlap the gauge's arc with large visit counts or a large font size; they move below the arc when they would touch it.
- Fetching saved forms from a file (a developer option) no longer also submits a quarantine report.
- The developer option to fetch forms from a server or file now shows one error message instead of two, the second of which could be blank, when sync recovery fails.

### QA Notes

- On an opportunity with four or more payment units, record a visit on a payment unit lower in the list and sync; confirm it moves to the top of the dashboard progress breakdown, the dashboard cards and the Visits tab, and that payment units with no visits stay at the bottom in their original order.
- With the dashboard progress breakdown collapsed, confirm the three payment units shown are the most recently visited ones.
- On a phone number that already has a PersonalID account, start a new PersonalID signup with a clearly different name; confirm signup stops right after the name step with a message that the user can't register, that it reveals nothing about the existing account, and that dismissing it closes PersonalID.
- Regression check on sync: from the home screen, Sync with unsent forms sends them and then syncs, and the sync button shows the result; finishing a form still sends it in the background.
- Regression check on case claim: a successful claim still syncs and continues, and a failed one shows the error with Retry.
- Regression check on session expiration: when the session times out, whether on the home screen, in the background, or while in a form, returning to home still lands on the login screen.
- Regression check on form entry: finishing a form sends it and continues; backing out of a new form returns to the menu; saving a form as incomplete and reopening it from Incomplete Forms resumes it; opening a saved form and leaving it returns to Saved Forms; and a form interrupted by session expiration reopens after logging back in.
- Regression check on the home menu and login checks: Saved Forms, Settings, Advanced, About CommCare, Change Language and Update App each open as before; with "Give option to use PIN for login" on in Developer Options, Set My PIN asks for the password, then sets the PIN, and logging in with that PIN works; a demo user still sees the demo-mode warning after login.
- Regression check on sync across rotation: rotate the phone while a home-screen sync is running; the sync still finishes and the home screen shows its result.
- Regression check on menus and case lists: from Start, open a module, its case list, a case's details and a form, and press back at each step; each returns to the previous screen, and backing out of the first menu returns home.
- With an incomplete PersonalID profile, open Connect and confirm the profile prompt appears on the opportunity list; tap Remind me Later and confirm it does not reappear on the list or opportunity home until the next day (moving the device date forward works).
- Tap Complete Profile and confirm that, after unlocking, the profile edit screen opens.
- Across the third and fourth prompts (moving the date forward between them), confirm the third shows the delivery warning and the fourth shows the final message with a Dismiss button.
- Upgrade from the previous build while signed in to PersonalID and confirm the user stays signed in and Connect opens normally.
- Regression check on restoring Connect: with Developer options → Background process limit set to "No background processes", open an opportunity's Dashboard, switch to another app and back; confirm the opportunity screen reopens as before.
- Open a Connect delivery app from its opportunity, swipe CommCare away and reopen it; if the PersonalID prompt closes on its own, confirm the screen offers Unlock PersonalID and Not now, and that unlocking opens the opportunity.
- On that screen, confirm Not now opens the login screen, and that pressing back closes CommCare and reopening it straight away goes to the login screen with no unlock prompt.
- After Not now, log in to an app that PersonalID doesn't manage, press back to leave CommCare and reopen it; confirm the app's home screen opens, still logged in.
- Open an invite link for a new opportunity, dismiss the PersonalID prompt and press back on the offer; confirm CommCare closes without showing any Connect screen.
- From an opportunity, launch its learn or delivery app: confirm the app's first menu opens without the app home screen, and backing out of it returns to the opportunity screen.
- After opening the app once, confirm the opportunity screen's ⋮ menu shows Report an Issue, Update App, Change Language, Settings and Advanced, each opening as it did from the app home screen; on another opportunity's screen, or before the app has been opened, those items don't show.
- Finishing a form returns to the opportunity screen and sends the form; Sync there with unsent forms sends them and then syncs the app.
- After opening the app, the opportunity screen's sync card shows the app's last sync. Finish a form offline: the card turns amber with "Forms pending: 1" and the action-bar sync icon gets a red dot. Back online, tapping the card sends the form, and the card turns green again with the dot gone.
- Sync from an opportunity screen with forms waiting: the dialog counts the forms as they send, then Sync Complete says how many went; with nothing to send, an "Everything up to date." banner shows instead.
- Sync while offline: Sync Failed shows, and Details gives the reason.
- Tap Cancel while forms send, and again during the pull: the dialog says "Cancelling...", then closes with no result dialog.
- App Home's sync dialogs and toasts are unchanged.
- On an opportunity whose budget is fully used, pass the learning assessment with a new user and tap the button to download the delivery app; confirm the error says no more paid visits are available, instead of the generic "Unable to claim" message.
  - On an opportunity whose end date has passed, do the same and confirm the error says the opportunity has ended.
- With a country on the Firebase SMS region deny list, start PersonalID signup with a number there; confirm a "Process Failed" screen says verification isn't available for this country, no code is sent by PersonalID SMS, and OK closes PersonalID.
  - Signed in, change your phone number from the profile to a number in that country; confirm the same message shows on the verification screen and Resend doesn't send the code by PersonalID SMS.
  - With Firebase phone sign-in disabled, request an OTP for any number and confirm it still falls back to PersonalID SMS.
- While logged in to a CommCare app, open Work History from the sidebar, switch to another app and back; confirm the title still reads "My Work History", earned cards show your name, and at the default font size the English text just above the ribbon fits on one line. Then set the device font to its largest size and confirm that text wraps onto a second line if needed, without being cut off.
- PersonalID translation fixes:
  - In Hausa and Tigrinya, confirm the PersonalID phone screen's consent text is fully translated and all four policy links open.
  - In Hindi, Hausa and Tigrinya, confirm the phone placeholders read "+1" and "0000000000", and the country code is still filled in from the SIM.
  - In Portuguese, confirm the OR divider has lines on both sides on the login, app setup and PersonalID fingerprint/PIN setup screens.
- In PersonalID, open Profile → Edit and confirm the six new fields appear under Personal information (Gender, Languages spoken, Date of birth) and Work experience (Education, Experience as a CHW, Technical proficiency), and that empty fields have an amber border.
  - Fill in only some fields and Save; confirm Save is allowed, the profile shows the chosen values and a dash for the rest, and the amber border stays only on the empty fields when editing again.
  - In Languages spoken, search for a language (e.g. "Hindi"), select it and tap Done; confirm it appears as a chip, the ✕ on a chip removes it, and when reopening the list the selected languages are ticked at the top, followed by the device's language.
  - Pick a date of birth and confirm future dates can't be selected and the same date shows after saving and reopening.
  - With the device language set to another supported language (e.g. French or Hindi), confirm the new labels and options are translated.
  - With values saved, open Edit Profile and switch the device language and back while it is open; confirm the selected values and date of birth follow the language, and a pick made before the switch is kept.
  - Fill in some fields and Save, then recover the account on another device (or after reinstalling the app); confirm the saved values come back and the rest show a dash.
  - Remove a saved language and Save, then recover the account again; confirm Languages spoken is still empty.
  - With mobile data and Wi-Fi off, change a field and Save; confirm an error is shown, the edit screen stays open, and the profile still shows the previous values.
- On a release build, open PersonalID photo capture and confirm the camera and face detection start without the app crashing.
- With each Audio Quality setting in Developer Options, record audio in a form, rotate the phone while recording, then save and submit; confirm the recording plays back in the form and the attachment opens on HQ.
- Log in in practice mode, fill in a form or register a case, then open the home screen's ⋮ menu and tap Clear User Data. Confirm the warning dialog appears (mentioning unsent forms if there are any), and that confirming lands on the login screen without closing the app. Log in in practice mode again and confirm the earlier practice data is gone.
  - Log in as a regular user and confirm the ⋮ menu has no Clear User Data item.
  - Regression check: as a regular user, Advanced → Clear User Data still clears the data and returns to the login screen.
- From an opportunity, download its learn or delivery app; confirm that once the download finishes, the opportunity screen keeps showing progress until the app opens, with no "Verifying Multimedia" screen in between.
- Regression check on media validation: in a CommCare app, Advanced → Validate Media still opens the media check screen and reports the result.
- On an opportunity with an Earned amount, refresh the opportunity list, turn on airplane mode, then open the opportunity; confirm the Payment tab still shows the Earned amount instead of 0.
- On an opportunity where some payment units have a display name set and others don't, confirm the delivery dashboard, Visits tab, visit detail title and daily/total limit messages show the display name where set and the unit name otherwise.
- Upgrade from the previous build with a delivering opportunity: confirm its payment units and visit counts still show before syncing, and that display names appear after syncing.
- In Swahili and in Tigrinya, open About CommCare from the login screen menu; confirm it opens with the version, copyright and acknowledgements, and that Saved Forms has no option to fetch forms.
- Upgrade from 2.65 while joined to an opportunity that is partway through learning; confirm Connect opens, each learn module still shows an estimated time, and completed modules are still marked complete on the learn progress screen.
- After the opportunity list refreshes, confirm a learn module shorter than an hour shows its time in minutes (for example "Estimated time: 30 minutes") and the Learn card on the opportunity screen shows the total in hours and minutes.
- After updating from the previous release while signed in to PersonalID, confirm that Connect notifications (messages and opportunity updates) still arrive and open the right screen.
- On an Android 11 phone with a fingerprint and a PIN, sign in to PersonalID, then remove the screen lock in the phone's settings. Open CommCare and tap Log in: the app should say PersonalID can't be unlocked instead of crashing. Set a PIN and fingerprint again, and confirm PersonalID unlocks.

## CommCare 2.65

### Release Notes

#### What's New

- The CommCare logo no longer appears on any PersonalID sign-up or account recovery screen.
- PersonalID sign-up, account recovery and profile screens now share consistent headings, text styles, spacing and colors.
- Messaging and Work History now show the sidebar, and opening another sidebar section replaces the current one instead of stacking on top of it.
- After an incorrect email or phone OTP code, PersonalID now shows how many attempts remain before a new code must be requested.
- Opportunities whose visits have no daily limit now show today's visit count without a daily progress bar or "daily limit reached" warning.

#### Important Bug Fixes

- Backing out of the PersonalID phone number screen while the app is contacting the server no longer crashes the app.
- When too many incorrect email or phone OTP codes are entered, the OTP code is now reported as no longer usable and the user is prompted to request a new one, instead of showing a generic error. The wait before a new OTP code can be requested is now shown accurately.
- Fixed an issue where the day and year fields of the date widget used by date questions with a `gregorian` appearance could not be edited with the keyboard in landscape.
- When a phone OTP code sent through Firebase expires or runs out of attempts, PersonalID now asks the user to request a new code instead of reporting the code as wrong.

#### Internal Release Notes

- Removed the root-menu home screen (the root module grid with a side drawer) and the developer setting that enabled it. Consumer apps now open to the standard home screen.

### QA Notes

- Step through PersonalID sign-up and account recovery and verify the CommCare logo no longer appears, including on the phone number screen.
  - Confirm the name screen's app bar title reads "Name" and not "App Lock".
- On every PersonalID sign-up, recovery and profile screen, including any message sheets that appear, confirm each screen has a heading and no text is oversized or clipped.
- On the PersonalID phone number screen, tap Continue and immediately press back before the request finishes; the app should return to the previous screen without crashing.
- After too many wrong email or phone OTP codes, the field clears, the message explains the OTP code can no longer be used, and Resend is offered straight away.
- Requesting a new OTP code after that should report the remaining wait in minutes or hours, and Resend should stay hidden until it passes.
- A single wrong OTP code still shows the usual incorrect OTP code error, and the option to proceed without email during sign-up is still reachable.
- In the forgot-backup-code recovery flow, running out of attempts keeps the user on the verification screen instead of ending the flow.
- On an app whose menus display as a grid, open a module from the home screen and confirm the grid shows and items open as before.
- On a consumer app, confirm login lands on the standard home screen and pressing back from the root menu returns there.
- Enter wrong email OTP codes during sign-up, profile email edit, and forgot-backup-code recovery, and confirm the error shows the attempts remaining (2, then 1) before the "request a new code" message appears.
- For an invited user receiving the phone OTP by SMS through PersonalID, confirm a wrong code likewise shows the attempts remaining.
- Gregorian Date Widget: set a date in portrait, rotate to landscape, and update it with the keyboard. Tapping the day or the year field should bring up the keyboard's own full-width editor with a DONE key, and the value typed there should apply to the widget once DONE is pressed.
- On an opportunity with no daily visit limit, confirm the delivery dashboard and the job tile on the app home screen show only today's visit count with no progress bar, and no daily-limit warning appears.
  - Confirm the opportunity intro and learning-complete screens omit the "Up to N per day" text for such opportunities.
  - On an opportunity that still has daily limits, confirm the daily progress bar and daily-limit warnings work as before.
- With a phone number that gets its OTP code through Firebase, enter a wrong code three times. Confirm the field clears, the message says the code is no longer valid, and Request Code is offered straight away.
  - Rotate the device in that state and confirm the code field stays disabled.

## CommCare 2.64.1

### Release Notes

#### Important Bug Fixes

- Fixed an issue where recovering a PersonalID account via backup code could result in the account being stored without a pin, causing authentication to fail after recovery.
- Fixed an issue where a worker who passed the learning assessment before completing all learn modules was shown as ready to claim the opportunity, and then hit a failure when trying to claim it. They are now directed back to finish the remaining modules first.
- Backgrounding the app while logging in no longer crashes the app when the login sync finishes.
- The STOP button on the login sync dialog cancels the login again, instead of hanging on "Cancelling...".
- Rotating the device during login no longer cancels the sync and leaves the progress dialog stuck part-way.

### QA Notes

- On an opportunity where the assessment can be reached before all learn modules are done, pass the assessment with modules still outstanding and confirm the app keeps directing you to the remaining learning rather than offering to claim the job.
- With all modules completed and the assessment passed, confirm claiming the opportunity and downloading the delivery app still works as before.
- Confirm a worker who passed the assessment with modules still outstanding now sees their module progress on the learning screen rather than a blank progress area.
- The login tests below need a login that takes the remote-sync path: clear the app's data first so the user has no local sandbox on the device. Make sure "Don't keep activities" is OFF in developer options, since it destroys the activity and hides the bug.
- Log in as a traditional CommCare user (not from a Connect opportunity), background the app while the sync dialog is showing, and stay backgrounded until the restore finishes. The app should not crash. On returning to it, the login should either complete or report a failure you can retry from, and no progress dialog should be left stuck on screen.
- Repeat the same steps but rotate the device mid-sync. The sync should keep running rather than restarting or stalling, the progress dialog should reappear on the rotated screen and keep advancing from where it was, and the login should finish normally. Rotating several times in a row during one sync should behave the same way.
- Rotate the device mid-sync and then press STOP on the restored dialog. It should cancel the login just as it does without a rotation.
- Lock/unlock the screen mid-sync; progress dialogs should reappear correctly with no crash.
- Rotate the device on the login screen when no login is running, and after a login has failed and returned you to the login screen. No progress dialog should appear in either case.
- While the login sync dialog is showing, press STOP. The dialog should close and you should be back on the login screen, and logging in again should work normally.
- Regression check on progress dialogs generally, since the fix touches the shared activity base class: app update installs, form record loading, multimedia inflation and app verification should all still show and dismiss their progress dialogs correctly, including when backgrounded and resumed mid-task.
- After signing in to PersonalID, including via account recovery, confirm the side drawer that opens immediately afterwards shows the signed-in profile and menu rather than the signed-out Sign In view.

## CommCare 2.63.5

### Release Notes

#### What's New

- The refresh and notifications icons in the Connect action bar have been updated to a new look.

#### Important Bug Fixes

- During PersonalID sign-up, the OTP request will automatically fall back to Twilio if Firebase encounters an unrecoverable error—without requiring the user to tap 'Resend Code'.

### QA Notes

- On a device where PersonalID sign-up previously got stuck due to a Firebase OTP error, a pre-invited user will now receive the OTP via Twilio automatically and can complete the sign-up flow.
- Confirm that entering an incorrect verification code still displays the "incorrect code" error and does not silently trigger a new OTP.
- On the QA automation build, the photo step of PersonalID sign-up should open with a placeholder photo already shown and Save Photo enabled, and saving it should create the account without the camera ever opening.
- On a normal build, the photo step should be unchanged: Save Photo stays disabled until a photo is actually taken.
- Verify that on the PersonalID email verification screen, entering a complete 6-digit code does not submit automatically — the Verify button must be tapped to trigger submission.

## CommCare 2.63.4

### Release Notes

#### Important Bug Fixes

- Image capture with the camera overlay now has reduced latency.

### QA Notes

- The Image-capture question with the overlay-small appearance should capture photos promptly with no noticeable shutter lag while maintaining acceptable image quality.

## CommCare 2.63.3

### Release Notes

#### What's New

- Image capture questions support a new 'overlay-small' appearance that shows a rectangular framing guide in the camera preview, helping users consistently frame the subject (e.g. a MUAC arm + tape).

#### Internal Release Notes

### QA Notes

- **Image reticle overlay:** On a form image-capture question with `appearance="overlay-small"`, verify Take Picture opens the in-app camera with a rectangular framing guide, and the saved photo is the full frame with the guide not drawn on it.

## CommCare 2.63.2

### Release Notes

- Improved accuracy related to automated location capture during form session

#### What's New


#### Internal Release Notes

<!--
Release notes that are not applicable for wider CommCare users but only for specific projects.
These notes are only published internally in [CommCare Change log wiki](https://dimagi.atlassian.net/wiki/spaces/internal/pages/2145058874/CommCare+Mobile+Changelog)
along with the public release notes above
-->

#### Important Bug Fixes

- Fixed a crash that could occur when navigating back from a case list that uses the GPS `here()` function

### QA Notes

- Make sure there are no regressions in automated location capture in a CC form.  


## CommCare 2.63.1

### Release Notes
<!--
These are published publicly on Playstore, Github Releases and CommCare Forums
-->

#### What's New


#### Internal Release Notes

<!--
Release notes that are not applicable for wider CommCare users but only for specific projects.
These notes are only published internally in [CommCare Change log wiki](https://dimagi.atlassian.net/wiki/spaces/internal/pages/2145058874/CommCare+Mobile+Changelog)
along with the public release notes above
-->

#### Important Bug Fixes

- Fix bug causing form widgets to lose focus when a Combobox dropdown on the same screen is re-validated.
- Fixed a crash that could occur when navigating back from a case list that uses the GPS `here()` function

### QA Notes
<!--
These are for internal use and for us to keep track of important notes that
we would like to communicate to QA as part of the release testing
-->

- **Combobox capitalization fix:**
  - **Setup:** Use a form with a lookup-table-backed multiple-choice question configured with `appearance="combobox"`, followed by a Numeric ID or Phone Number question on the same screen.
  - **Focus retention in following questions (the user-visible bug being fixed):**
    - Open the form, select or type a valid choice in the combobox, then move to the Numeric ID / Phone Number question.
    - Tap the field and type a multiple digit value in one go. Verify the field retains focus throughout — no need to re-tap after each digit.
  - **Combobox case correction (existing behaviour, should still work):**
    - Type a valid choice in **lowercase** (e.g. "apple" when the choice list contains "Apple") and tap away. Verify the field is rewritten to the canonical casing "Apple".
    - Type the same choice in **mixed case** (e.g. "ApPlE") and lose focus. Verify it's rewritten to "Apple".
    - Type a value that **doesn't match any choice** and lose focus. Verify the field is left unchanged.

- **GPS `here()` crash regression:** Using an app configuration that has `here()` in a case list (e.g. a case list that shows distance to GPS coordinates), navigate to that case list and wait for it to fully load. Press Back. Verify the app returns to the previous screen without crashing.
- **GPS `here()` case list refresh:** Using the same app configuration, navigate to the case list and allow GPS to acquire a location fix. Move to a different location (or simulate a location change) while the list is displayed. Verify the case list automatically refreshes and distance values update accordingly.


## CommCare 2.64

### Release Notes

<!--
These are published publicly on Playstore, Github Releases and CommCare Forums
-->

#### What's New

- Added a face-capture image widget: image questions with `appearance="face"` now open a dedicated camera that automatically detects and captures the respondent's face, with front/back camera switching and a manual-capture fallback.
- [Manage Profile] PersonalID users can now view and edit their profile details from the new Manage Profile screen.
- [Open Conversation] Connect job tile now shows an "Open Conversation" button for delivering jobs with a pending OCS messaging task.


#### Internal Release Notes
- Deprecated PersonalID support for devices on Android OS less than Android 9.
- [Profile Photo Update] PersonalID users can now update their profile photo directly from the side navigation drawer
- Reduced frequency of required biometric or pin unlocks for PersonalID and Connect  
- [Back Online Indicator] Refreshable Connect pages now show a green "Back Online" indicator at the top of the page when a sync succeeds after a previous offline failure
- [Delivery Progress Offline-First] The Connect Delivery Progress page now displays cached delivery data immediately on open, even with no network, and shows inline sync status (success / failure / offline) instead of a blocking loading dialog
- [SMS Invite Links Open App] Clicking a Connect invite link in an SMS message opens the app and navigates to the opportunity
- Launching an app from a Connect opportunity now opens it directly with a single loading dialog, instead of briefly flashing the login and app-setup screens
- Redesigned the delivery opportunity home into a tabbed layout (Dashboard, Payment, Visits) with a persistent bottom action bar to launch the delivery app.
- [Auto Location Capture] We now save the location acquired with the best accuracy in a form session rather than the last one.
- [Audio Recording Revamp] Refreshed the in-app audio recording UI across the capture, recording, playback, and delete screens
- [Audio Recording Revamp] Recording now starts immediately when you tap the microphone and saves as soon as you stop, removing the previous intermediate tap-to-record and playback-confirm steps
- [Audio Recording Revamp] The recording notification now has a Save button, and a Pause/Resume button for long recordings, so you can control the recording without returning to the form
- Image capture questions support a new `overlay-small` appearance that shows a rectangular framing guide in the camera preview, helping users consistently frame the subject (e.g. a MUAC arm + tape).
- [Auto Location Capture] We now save the location acquired with the best accuracy in a form session rather than the last one.


#### Important Bug Fixes

- Fixed the back arrow on the camera capture screen so it correctly returns to the previous screen
- Fixed an issue where Connect messages opened from a notification could be viewed without completing the unlock prompt
- Fixed PersonalID app linking so a failed fingerprint scan no longer skips you past the login screen; you can retry the unlock and linking completes once it succeeds
- Fixed a crash caused by tapping a payment unit row more than once on the Connect delivery progress screen
- Fixed a crash that could occur when leaving a Connect opportunity's intro screen before its Start Learning request finished


### QA Notes
<!--
These are for internal use and for us to keep track of important notes that
we would like to communicate to QA as part of the release testing
-->

- **Android Startup Strings Migration:** Walk the install / setup flows after a fresh install and confirm all on-screen text still renders correctly (no blank labels, no raw `install.button.start`-style keys showing through):
    - Launch a fresh CommCare install — verify the welcome screen ("Welcome to CommCare!" / "Please choose an installation method below") and install-method picker render.
    - Tap **Enter Code** / manual URL install — verify the prompt and the **Start Install** button label render. Submit an invalid URL and confirm the error message ("You did not scan a valid URL...") shows.
    - Tap **Offline Install** and try a `.ccz` install — verify the prompt ("Install your CommCare application from a .ccz file") and the **Install App** button label render.
    - From the install screen menu, tap **See Apps for My User** to open Install From List. Submit with empty fields — verify "Please enter all required fields." Submit with bad credentials in both Mobile User and Web User modes — verify each mode shows the appropriate error message. Toggle between user types and verify the **Web User** / **Mobile User** labels render.
    - From the App Manager menu, tap **Advanced Settings** — verify the title bar reads "App Manager > Advanced Settings". Tap **Developer Options** within Advanced Settings — verify the row title renders as "Developer Options" (not as a raw key).
    - Switch device language to one of the supported translations (Spanish, French, Portuguese, Hindi, Swahili, Hausa, Tigrinya, Lithuanian, Norwegian) and re-walk the install/setup flow. Confirm the migrated strings appear in the selected language with no missing-resource crashes and no English fallback for strings that should be translated.
- **PersonalID profile photo update from nav drawer:**
  - Sign in to PersonalID and open the side navigation drawer. Verify that the user's image in the drawer header is shown inside a circular white frame with a small camera icon overlay along the bottom edge.
  - Tap the image. Verify that an "Update Profile Photo" confirmation dialog appears with a message asking whether you would like to take a new profile photo, and Continue / Cancel buttons.
  - Verify that the dialog can be dismissed in three ways: tapping Cancel, tapping outside the dialog, and pressing the device back button. In all three cases, the photo should remain unchanged.
  - Tap Continue. Verify that the camera capture screen opens with the title "Take Profile Photo" (it should detect the user's face the same way as during PersonalID signup).
  - Capture a new photo. Verify that the drawer reopens, the new photo replaces the existing image, and the camera icon overlay is still shown along the bottom of the image.
  - Reopen the drawer later (after navigating around the app) and verify that the new photo is still shown.
  - **Failed upload:** turn on airplane mode, tap the image, and tap the Continue button. Verify that:
    - A toast appears with an error message.
    - The camera overlay icon switches to a yellow warning triangle.
  - With airplane mode still on, navigate around the app and reopen the drawer. Verify that the warning triangle is still shown over the image.
  - Turn airplane mode off, fully close the app (swipe it away from recent apps), and reopen it. Sign back in if needed. Verify that the warning triangle is gone and the camera icon is shown again.
  - With a working network connection, retry the photo update and verify a successful upload restores the camera icon and the new photo persists.
  - Verify that the photo update also reflects on HQ for the PersonalID user (i.e. the new photo is visible on the server-side admin view of the user's profile).

- **Add email address to PersonalID signup/recovery flow (WIP):**
  - **Flow overview:**
    - Signup: Phone → Biometrics → Phone OTP → Name → Backup Code → Email (optional) → Email OTP (only if email entered) → Photo
    - Recovery, no verified email available for the user: Phone → Biometrics → Phone OTP → Name → Backup Code → Email (optional) → Email OTP (only if email entered)
    - Recovery, verified email available for the user: Phone → Biometrics → Phone OTP → Name → Backup Code
  - **Email entry screen:**
    - Open the email entry screen (currently reachable only once the upstream PR wires it from the Backup Code step). Verify the CommCare-by-Dimagi banner is shown at the top, the action bar title reads "Email", and the screen shows an envelope icon next to the email input, with "Add your email (optional)" and a short description below the divider.
    - With the input empty or containing whitespace only, verify the Continue button is disabled and Skip for now is enabled.
    - Type a malformed email (e.g. `abc`, `user@`, `@nodomain.com`) and verify Continue stays disabled. With a malformed value in the field, press the keyboard Done key and verify nothing submits — the keyboard simply hides.
    - Type a well-formed email (e.g. `user@example.com`) and verify Continue becomes enabled.
    - Tap Skip for now. Verify a confirmation dialog appears with the title "Skip email?", the message "Are you sure you want to skip?", and Yes / No buttons.
        - Tap No: the dialog dismisses and the email screen stays put with any typed value preserved.
        - Tap Yes: the dialog dismisses and the flow advances to the next step (Photo Capture during signup).
    - Switch the device language to a supported locale (e.g. French, Spanish, Hindi, Swahili) and re-walk the screen. Verify the screen title, banner area, header copy, description, input hint, both button labels, and the skip-confirm dialog all render in the selected language.
  - **Email OTP screen:**
      - Reach the screen by entering a valid email on the previous step and tapping Continue. Verify the CommCare-by-Dimagi banner is shown at the top, the action bar title reads "Verify Email", a lock icon sits to the left of the 6-digit OTP field, and the description below the divider reads "Enter the 6-digit code sent to <email>" with the address the user typed.
      - On open, verify the Verify button is disabled, the OTP field is empty, the resend area shows a "Didn't receive your code? Resend in 120 s" countdown that decrements every second, and the Resend Code button itself is hidden.
      - Wait for (or fast-forward by changing device time) the cooldown to expire. Verify the countdown disappears and the Resend Code button becomes visible. Tap Resend Code — verify a fresh OTP arrives and the 2-minute countdown restarts.
      - Type 5 digits — verify the Verify button stays disabled. Type the 6th digit — verification fires automatically. With a correct code:
          - **Signup**: the flow advances to Photo Capture.
          - **Recovery**: the recovery-success screen is shown.
          - **Existing user**: a non-cancellable confirmation dialog appears with the title "Email Added" and message "Your email has been added successfully."; tapping OK closes the screen and the new email is visible on the user's HQ admin profile.
      - With an incorrect code, verify an error message appears under the OTP field and the OTP cells switch to a red error state. Enter a wrong code 3 times in a row — verify a dialog appears titled "Verification unsuccessful" with the message about 3 incorrect attempts, and two buttons: "Try again" (dismisses dialog, clears the OTP field, lets the user retry) and "Proceed without email" (advances to the next step without saving an email).
      - Press the device Back button on the verification screen — verify the user returns to the Email entry screen with the email address still populated.
      - Switch the device language to a supported locale (e.g. French, Spanish, Hindi, Swahili) and re-walk the screen. Verify the action-bar title, in-screen title, description (with email substitution), Verify button label, resend button + countdown text, error messages, and both failure-dialog buttons all render in the selected language.
  - **Existing logged-in users prompt:**
    - Precondition: signed in to PersonalID as an existing user with **no email** on file, and the `email_otp_verification` server toggle **ON**.
    - Return to the CommCare home screen. Verify a dialog titled "Add your email address" appears, with a message explaining an email helps recover the account if phone access is lost, and **Add email** / **Not now** buttons.
    - Tap **Not now**: the dialog dismisses and you land on the home screen normally.
    - Tap **Add email**: verify the Email entry screen opens (the same screen used during signup, now reached as an existing user).
    - With the toggle **OFF**, or for a user who **already has an email** on file, return to the home screen and verify the prompt does **not** appear.
    - The prompt is shown at most twice, and will not appear again thereafter.
    - Switch the device language to a supported locale and verify the dialog title, message, and both button labels render in the selected language.
  - **Backup Code → Email entry routing (signup + recovery):**
    - **Signup with `email_otp_verification` server toggle ON:** Walk a fresh PersonalID signup. After entering and confirming the backup code, verify the Email entry screen appears next (not Photo Capture).
    - **Signup with `email_otp_verification` server toggle OFF:** Walk a fresh PersonalID signup. After confirming the backup code, verify the flow skips Email and goes directly to Photo Capture.
    - **Recovery with the server already returning a verified email for the user:** Walk PersonalID account recovery (validate backup code on a new device). Verify the flow skips the Email screen entirely and goes directly to the "Account Recovered" success screen.
    - **Recovery with no server email, `email_otp_verification` toggle ON:** Recover an account that has no email on file. After backup code validation, verify the Email entry screen appears (so the user can add an email during recovery).
    - **Recovery with `email_otp_verification` toggle OFF:** Recover any account with the toggle disabled. Verify the flow goes directly from backup code to the "Account Recovered" success screen without the Email screen.
    - **Email persisted on the user record:** After completing a signup that included entering and verifying an email, verify the HQ admin view of the PersonalID user shows the email address that was entered. Repeat the same check after a recovery that included the Email screen.
  - In order to achieve this functionality, DB migrations are done to accommodate the new email address field. QA should start testing with the previous version of the app, having PersonalID login already, and then upgrade to this new version. The app should work without crashing.
  - QA should also test with a fresh installation of this new version, going through PersonalID signup/recovery.

- **[PersonalID] Session-based unlock for in-app Connect navigation:**
  - An app session is a foreground app session, i.e. user exiting/backgrounding the app and resuming into it counts as a new session. 
  - Tapping Connect Jobs, Messaging, or Work History from the nav drawer no longer prompts for biometric/PIN if the user already unlocked within the last 10 minutes in the same app session.
  - Notification redirects to these screens follow same rules as the menu itself. 
  - Opening any of below destinations from a push notification still always prompts:
    - Sensitive operations (login, link/unlink app) still require explicit re-authentication every time.
    - Notifications redirect into the app only required re-auth when user is not already logged into the CommCare App. 

- **Back Online indicator (Connect):**
  - Open a refreshable Connect page (Connect Home, Learning Progress, Delivery Progress) while online and trigger a sync. Verify that the success bar at the top of the page now shows a green background with "Last synced: Just Now" and no right-side indicator.
  - Turn on airplane mode (or otherwise disable network) and trigger a sync on the same page. Verify that the orange "Offline" indicator appears at the top of the page.
  - Turn the network back on and trigger a sync (or wait for the auto-refresh on reconnect). Verify that the bar now shows a green background with "Last synced: Just Now" on the left and "Back Online" plus a WiFi icon on the right, and that it auto-dismisses after a few seconds.
  - Trigger a non-network failure (e.g. a server error) and then a successful sync. Verify that the bar shows the regular green success message **without** the "Back Online" indicator (the Back Online indicator should only appear after an offline failure).
  - Switch the device language to a non-English locale (e.g. French, Spanish, Hindi) and repeat the back-online flow. Verify that the "Back Online" label is shown in the selected language.

- **Back button on camera capture screen:**
  - During PersonalID signup for a new phone number, get to the photo capture step and tap **Take Photo** to open the camera. Tap the back arrow in the top toolbar. Verify that the camera closes and you are returned to the photo capture screen.
  - From a signed-in PersonalID session, open the side navigation drawer and tap the user image, then Continue. Tap the back arrow in the camera screen's top toolbar. Verify that the camera closes and you are returned to the previous screen with no photo change.
  - In both flows, verify the device's system back button continues to work the same way.

- **Delivery Progress offline-first (Connect):**
  - Open the Connect Delivery Progress page while online with a working network and let it sync. Verify the progress, payment list, payment-confirmation tile, and "Last updated" timestamp all populate as before, and that the green "Sync successful" bar flashes briefly at the top.
  - Background the app, turn on airplane mode, and reopen the Delivery Progress page. Verify cached delivery data (progress, deliveries, payments, "Last updated" timestamp) appears immediately without waiting for a network call, and that the orange "Offline" indicator with the previous sync time is shown at the top.
  - Confirm the full-screen blocking loading dialog that used to appear on refresh no longer appears — the inline small progress spinner is the only loading indicator.
- **Connect app launch:**
  - From the Connect opportunities list, launch an installed learn or delivery app: confirm it opens to the app home behind a single progress dialog (no login/app-setup screens flashing through), and that pressing back from the app home returns to the screen it was launched from (here, the opportunities list).
  - Launching from the Delivery Progress or Learning Progress page (not just the opportunities list) also opens the app directly with the single progress dialog (no login/app-setup flash) and lands on the app home; pressing back from the app home returns to that same page.
  - The app session stays alive on back-out: immediately relaunching the same app reopens it to the home without re-running the login/sync (no progress dialog flash).
  - With networking off (or any retryable failure), launching shows a "Couldn't open the app" Retry/Cancel dialog — Retry re-attempts the launch, Cancel dismisses and leaves you on the launching screen. It should not flash the login screen, hang on the dialog, or crash.
  - Logging out from inside the launched app returns to the screen it was launched from (not the login screen).
  - On the app home, "View Job Status" opens the job's progress page; backing out of it returns to the app home, and backing out of the home returns to the screen the app was launched from.
  - Opening a job's progress page directly from the opportunities list (tapping an in-progress job) returns to the opportunities list on back.
  - Launching via a job's **Start** button (opportunity intro screen) and right after an **app download/install** finishes both open directly behind the single progress dialog (no login/app-setup flash); backing out of the app home returns to the opportunities list, not the intro/download screen.
  - Launch several **not-yet-installed** apps back-to-back (open one, back out, open the next, repeat) and confirm none crash.
  - After repeated launch failures, on the **third consecutive failure** (i.e. after retrying twice) the dialog shows a single **OK** "couldn't open the app after several tries — check your connection and try again later" message instead of another Retry prompt.
  - After launching an app from Connect and backing out to the opportunities list, press back once more: verify the entire mobile app closes (returns to the device home screen) rather than re-opening the launched app's home.
  - Launch an app you are already signed into (e.g. relaunch one you just backed out of): verify backing out of its home returns to the opportunities list and the app does not close on that first back.

- **SMS opportunity-invite app link (Connect):** Tap an invite link of the form `https://connect.dimagi.com/users/invite_redirect/<uuid>` (and the `connect-staging.dimagi.com` equivalent) from an SMS app and verify each corner case:
  - CommCare not installed: navigates to a webpage on Connect (that should redirect user to Play Store) 
  - PersonalID not yet set up: app opens normally to the standard CommCare flow, the link is dropped silently, and re-launching the app does not replay it.
  - PersonalID logged in, valid UUID, online: lands on the opportunity summary page for that opportunity after the unlock/biometric prompt.
  - PersonalID logged in, unknown/expired UUID: "Opportunity not found" toast shows and the user lands on the Connect jobs list (no stuck loading dialog).
  - PersonalID logged in, offline / network failure: same "Opportunity not found" toast and jobs-list landing — no retry prompt, no stuck loading dialog.
  - Malformed link (extra path segments, wrong host, or missing UUID): treated as a normal app launch, no toast, no crash.
  - After any of the above, background and reopen the app from recents and verify the link is not reprocessed.


- **Audio Recording Revamp:** Test on a form question that has two Audio Capture questions, one of which with the _long_ appearance attribute. 
  - **Start (direct):** Open the question. Verify the capture screen shows the large microphone button with the "Start recording" label and instructions. Tap the microphone and verify recording starts immediately with no intermediate "tap to record" dialog — the blinking "RECORDING" indicator, the animated red progress ring, and a live timer counting up are shown.
  - **Stop & save (direct):** For a standard (non-pausable) question, tap stop and verify the recording is finalized and saved straight away — the playback panel appears with no separate playback/confirm step in between.
  - **Pause / resume (long-recording questions only):** In the question configured with the `long` appearance, while recording, verify the control shows a pause icon. Tap it and verify the paused state: static gray ring, a "PAUSED" indicator, the timer frozen, a Save button, and the "Recording is paused. Tap on the mic to unpause, or tap Save to proceed" instruction. Tap the mic to resume (timer continues) and tap Save from paused to finalize.
  - **Playback panel:** After saving, verify the panel shows the recording's file name, total duration, a play button, and a seek bar. Play the audio and verify the play/pause toggle works and the current time updates.
  - **Delete (two-step):** Tap Delete and verify the confirmation prompt ("Delete this recording?") with "Yes, Delete" / "No, Go back". Confirm "No, Go back" keeps the recording and "Yes, Delete" clears it.
  - **Persistence:** Record and save, navigate forward and back to the question, and verify the saved recording still loads and plays. Submit the form and verify the audio attachment is present on HQ.
  - **Notification – Save:** While recording, pull down the notification shade and verify the persistent recording notification shows a **Save** action. Tap it and verify the recording is finalized and saved, the dialog returns to the playback panel, and the notification is dismissed. Confirm the audio attachment is present on HQ after submitting.
  - **Notification – Pause/Resume (long recordings only):** Verify the notification shows a **Pause** action alongside Save. Tap **Pause** and verify the recording pauses, the UI reflects the paused state, and the notification button changes to **Resume**. Tap **Resume** and verify recording continues and the button flips back to **Pause**.
  - **Notification – cross-control consistency:** Pause from the notification, then resume using the in-dialog mic (and vice-versa); verify the notification label and dialog state stay in sync in both directions. Background/rotate the host activity, then use the notification Save/Pause/Resume and verify no crash.


  - Verify tapping payment-unit rows on the Connect delivery progress screen — including rapid double-taps and two-finger simultaneous taps — opens the deliveries list without crashing or double-navigating.
- Verify backing out of a brand new Connect opportunity's intro screen right after tapping Start Learning (easiest with poor connectivity) does not crash once the request completes.
- **Image reticle overlay:** On a form image-capture question with `appearance="overlay-small"`, verify Take Picture opens the in-app camera with a rectangular framing guide, and the saved photo is the full frame with the guide not drawn on it.

- **Manage Profile (PersonalID):**
  - **Access:** Signed in to PersonalID, open the side navigation drawer and verify a "Manage Profile" link appears and opens a screen showing name, phone, email, and photo. Verify the link is absent when signed out.
  - **Edit name/photo:** From Manage Profile, open Edit (pencil icon), change the name and/or tap the photo to capture a new one, and save. Verify the changes persist on the Profile screen and in the drawer header.
  - **Edit email (one-time code):** Change the email and save; verify the new address must be confirmed with a one-time code before it updates. If you change both name and email but abandon the code entry, verify the new name is kept while the email stays unchanged.
  - **Forget PersonalID relocation:** Verify "Forget PersonalID" is no longer in the Login or app-setup menus, and that forgetting the account is available from the Manage Profile screen behind a confirmation prompt.

- **Face capture image widget:**
  - **Setup:** Use a form with a face capture question or an image question configured with `appearance="face"`.
  - **Automatic capture (devices with Google Play Services):** Navigate to the question and tap the capture button. 
    - Verify the **rear (back) camera** is used by default, position a face within the oval. Verify the app detects the face and once the image stabilizes the photo is captured automatically and then appears in the form. 
    - Submit the form and verify the image is saved and uploaded to HQ.
  - **Lens switching:** Tap the switch-camera button. Verify the preview toggles between the front and back cameras on each tap.
  - **Back navigation:** From the camera screen, tap the toolbar back arrow and the device back button. In both cases verify the camera closes and returns to the form without capturing or crashing.


## CommCare 2.63

### Release Notes

<!--
These are published publicly on Playstore, Github Releases and CommCare Forums
-->

#### What's New
- Offline status shown on refreshable Connect pages when applicable
- Forms now allow a maximum of 50 attachments. To add another after the limit is reached, users will need to 
remove an existing one first

- [Relearn Tasking] Added relearn task notification UI to Connect opportunity cards
- [Relearn Tasking] Implements a new notification when a relearn task is assigned to a user
- [Work Area Assignment] Implements a new notification when a new work area is assigned to a user
- [6-box Backup Codes] Using 6-box numeric inputs to collect backup codes from the user

#### Important Bug Fixes
- Fixed a crash triggered during combobox item selection when the dropdown list had already been dismissed

#### Internal Release Notes

<!--
Release notes that are not applicable for wider CommCare users but only for specific projects. 
These notes are only published internally in [CommCare Change log wiki](https://dimagi.atlassian.net/wiki/spaces/internal/pages/2145058874/CommCare+Mobile+Changelog)
along with the public release notes above
-->

- Session endpoint navigation from Connect notifications: clicking a notification with a `session_endpoint_id` now navigates the user directly to the specified CommCare session endpoint (after a sync if required), instead of opening the Connect activity.
- Tapping a navigation push notification while a form is open now prompts the user with the standard quit-form dialog (STAY IN FORM / EXIT WITHOUT SAVING / SAVE INCOMPLETE) before navigating away, preventing accidental loss of unsaved form data


### QA Notes

<!--
These are for internal use and for us to keep track of important notes that
we would like to communicate to QA as part of the release testing
-->

- **Task and Work Area Assignment Notifications (Connect):**
    - On clicking, Notification should take user to the relevant CommCare App Home page and auto-login and auto-syncs the user with a blocking dialog. 
    - Click the notification while logged out
    - Click the notification while the app is backgrounded
    - Verify that notifications redirect work as expected from various places in the app - Opp Screen, App Home, Login Screen, Form Entry etc and back navigation works correctly after the notification redirect
    - Verify no regression on existing Connect notification types (payments, messaging, delivery/learn progress).

- Verify that the existing opportunity card UI is unchanged when there are no relearn tasks.
- Verify that the opportunity card updates as expected when there are either pending relearn tasks or completed relearn tasks.
- Verify 6-box input functionality in Backup Code page, including:
  - Showing one or two of the controls depending on recovery/registration mode (respectively)
  - Handling password-style visibility with associated "eye" toggle
  - Verifying matching codes (or error message) in registration mode
  - Text cursor functionality (i.e. backspacing, clicking an earlier box to jump back)

- Test the new offline status indicator at the top of refreshable Connect pages (Connect Home, Learning Progress, Delivery Progress). Verify that the error message appears when entering these pages while offline, and that it disappears once the device comes back online.
- Verify that the combobox widget is working as expected when selecting an item that is used to filter another combobox widget and also determines the visibility of some other unrelated question whose relevance condition depends on the selection.
- Open the Connect notification history screen (the list of push notifications) and verify the screen title reads "Notifications" (or the localized PersonalID notification title) and that no secondary breadcrumb/title strip is shown above or below it. Confirm the back arrow and the cloud-sync menu action both still work, and that opening a notification still routes correctly.

- **Form exit warning on push notification tap:**
  - **Editable form, dialog appears:** Open any Connect app and enter a form. Trigger a navigation push notification (e.g. a Connect message, payment notification, or any `ccc_*` notification that opens a screen). Tap the notification.
    - Verify a "Exit Form?" dialog appears with three choices: "STAY IN FORM", "EXIT WITHOUT SAVING", and "SAVE INCOMPLETE" (the same dialog the back button shows).
    - Tap "STAY IN FORM" → dialog dismisses, the user stays in the form, no navigation occurs.
    - Repeat the scenario, this time tapping "EXIT WITHOUT SAVING" → the form is dismissed without saving and the notification's target screen opens.
    - Repeat again, tapping "SAVE INCOMPLETE" → the form is saved as incomplete (verify it appears in the Saved Forms list on the App Home), and after the save completes the notification's target screen opens.
  - **No form open, no dialog (regression check):** Tap the same kinds of notifications from the home screen, login screen, and other non-form screens. Verify the notification opens its target screen directly, with no dialog — identical to today's behavior.
  - **Read-only form:** Open a previously completed form in review mode and tap a navigation notification. Verify no dialog appears, the read-only view closes, and the notification's target screen opens.
  - **No regression on existing notification types:** Re-run the regression for Connect messaging notifications, payment notifications, learn/delivery progress notifications, opportunity summary notifications, and session-endpoint deep links. All should behave the same as before when no form is open, and should now show the dialog when a form is open.
  - **SYNC payloads unaffected:** Sync-action notifications (which never navigate) should continue to behave as today with no dialog interaction.
  - **Analytics:** when the dialog appears from a notification tap, Firebase logs a `form_exit_attempt` event with `method=push_notification_tap` (alongside the existing `back_button_press` and `nav_button_press` source labels).

## CommCare 2.62


### Release Notes

#### What's New

- Redesigned Connect landing page for a smoother experience
- Hausa language support added in Connect and PersonalID 
- Boundary overlays now available on case list maps 
- Unsubscribe from Connect messaging channels 
- Improved payment acknowledgement flow for Connect users 
- Better handling of PersonalID errors on multiple device logins 
- Enhanced GPS accuracy and reliability for GPS capture inside CommCare form

#### Important Bug Fixes

- Improved app install reliability on Android 15+ 
- Fixed WiFi Direct issue when sharing forms with media 
- Fixed SD card export from forms on Android 15+


### QA Notes

- Run the complete Connect and Personal ID regression plan after updating from CommCare 2.61. It's alright to run a set of regression tests together after updating from 2.61 but we should make sure that each test case is run on an app version that's been updated from 2.61 instead of a fresh install.

- **Connect Upgrade Testing:** Do a version upgrade from 2.57.0 to the latest version with a fully set up Personal ID login with opportunities and on upgrade, we should not need to re-login into Personal ID again and should see all the Connect related data as it was before the upgrade, this will need to be tested on all Connect screens.

- Test manual and automatic GPS capture and verify that the location values are saved correctly inside a CC form.

- Unsent forms correctly appear on the App Home Screen.

- **Form Entry**
  - Test that backing out or completing the form works correctly.
  - Test that form entry with phone rotation is saved and submitted successfully to the server.
  - Test incomplete form save.

- **Login Screen:** A video shared [here](https://dimagi.atlassian.net/browse/CI-467) shows steps to reproduce the bug. Verify that it's fixed, and also test various app switching and login scenarios on Login Screen.

- [Changes To Payment Acknowledgement Flow](https://docs.google.com/document/d/1Cl4CDc3uStMKOk4bAcBAq5APy1wKIYqaqC2RDR_JHKM/edit?tab=t.0): 
  
- **Verify bug fixes**
  - App installs are more reliable on Android 15+ devices. 
  - Fixes a Wifi direct bug when sharing forms with media. 
  - Fixes SD card export for forms on Android 15+ devices.

- **Connect landing screen redesign changes**
  - [CCCT-1648: Redesign Connect landing page on the mobile application](https://dimagi.atlassian.net/browse/CCCT-1648) — Be sure that you are able to see all 3 of the section headers and that they appear correctly in the UI: "In Progress", "New Opportunities", "Completed". Tap on a few opportunities and verify that the expected behavior still happens, especially that you are navigated to the correct app.
  - Already done as part of [QA-8382](https://dimagi.atlassian.net/browse/QA-8382) but QA should do a final check on the release version.

- **Map related changes**
  - Earlier QA was done in [QA-8273](https://dimagi.atlassian.net/browse/QA-8273) but QA should run a final check on the release candidate and also tests for the points below.
  - Test the map zooming when entering the Entity Map page, with and without location enabled on the device. Zooming should occur either way.
  - When location is enabled, the user's location should be factored into the zoom calculation so the user is included.
  - Rerun the performance testing done in [QA-8273](https://dimagi.atlassian.net/browse/QA-8273) and document the limits.

- **Hausa translation:** No need for detailed testing on this but do a smoke test going over different Connect Screens to see if anything looks weird.

- **PersonalID improvement for multiple device login**
  - Login to a PersonalID account that is currently logged in on a different device and has recently been accessed.
  - Verify that on successful login the new device shows the notification indicating that the old device was logged out.
  - Steps for triggering the lost config while in form entry:
    1. While on the Login page, turn on airplane mode.
    2. Login to a Connect app and enter form delivery.
    3. Turn off airplane mode and wait a few seconds for a background network request to attempt and fail (there should be no visible activity to the user, the call happens under the hood).
    4. Leave form entry, try to Sync on the home page, and verify the app bumps out to Login page and shows the error message.
  - Note that PersonalID tokens last 10 hours, and are not invalidated when a new login occurs. So after logging in on a second device, you will need to wait 10 hours before attempting to use the first device again (in order to trigger the error).

- **Push notification related changes** — user receives push notification whenever:
  - Learn assessment score is finalised — [CCCT-2070: (Mobile) Show push notification after we score a Learn assessment](https://dimagi.atlassian.net/browse/CCCT-2070)
  - Payment is rolled back — [CCCT-2099: Show push notification when last payment to worker is rolled back](https://dimagi.atlassian.net/browse/CCCT-2099)

- **Messaging channel subscription:** Test Subscribe and Unsubscribe for Connect messaging channels; unsubscribed channels should not receive any messages.
