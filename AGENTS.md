# AI Agent Development Guidelines for CommCare Android

## Build
-  Always use the Gradle wrapper (`./gradlew`) from the commcare-android directory for building commcare-core

## Project Overview
- CommCare Android is an open-source Android application for data collection and service delivery in low-resource settings
- CommCare Core is a shared Java library that provides core functionalities for CommCare's Android and Web Client

## Concision (applies to all writing)
Commits, PR descriptions, code comments, and documentation default to concise and high-level, and never restate what is already clear from reading the code.
- Commit and PR bodies: convey the *why* and the shape of the change, not a walkthrough of the diff.
- Code comments: reserve for non-obvious *why*; never narrate what the code plainly does. Class-level KDoc/JavaDoc is the exception.
- Documentation: prefer one high-level sentence over a paragraph; touch only the lines a change affects.

## Project Documentation
Tech documentation for this repo is organized by Gradle submodule and, within the main `app` module, by product area:
- `/docs/commcare/` — CommCare-specific subsystems (e.g., translations)
- `/docs/connect/` — Connect-specific subsystems
- `/docs/personalid/` — PersonalID-specific subsystems (e.g., OAuth/SSO, photo management)
- `/docs/` (root) — cross-cutting subsystems that span multiple products (e.g., push notifications)
- `commcare-support-library/docs/` — docs for the standalone `commcare-support-library` Maven artifact (e.g., third-party identity provider integration)

**Before making any code change, search `/docs` and any module-level `docs/` folders for documentation relevant to the area you're modifying.** Update the corresponding doc when behavior, APIs, or data flow change.

**List the Confluence docs the change affects.** Those docs get updated when the app release containing the change goes out, so the PR only records which pages need it: user-facing changes must list them in the PR's **Documentation** section, or say "None". To find them, search Confluence for the features the branch changes and compare the results against the documentation links on the Jira ticket. In Claude Code, open the PR first with "Pending" under the **Documentation** header, then run the `docs-affected-by-branch` skill (`.claude/skills/`) on the branch in a subagent. It searches both the CommCare and Connect Confluence spaces. Pass the subagent the PR link and the Jira ticket key, and tell it to replace "Pending" with its findings when it is done. A subagent can't ask the user, so if you don't know the ticket, ask the user before opening the PR; pass "none" if there isn't one. Without Confluence access, ask the user which pages are affected. Never drop the section as empty.

## Common Edge Cases
When planning or writing a spec for a new feature, consult [`docs/common-edge-cases.md`](docs/common-edge-cases.md) and address every category that applies, so recurring edge cases are designed for up front rather than discovered in review or QA.

## Code Quality Standards
Follow the guidelines in [`docs/code-guidelines/`](docs/code-guidelines/):
- [General code standards](docs/code-guidelines/mobile_standards.md)
- [Exception handling](docs/code-guidelines/mobile_exception_handling.md)
- [Storage standards](docs/code-guidelines/mobile_storage_standards.md)
- [PR review norms](docs/code-guidelines/mobile_pr_review_norms.md)
- Write testable code
- Don't be verbose but be detail oriented (i.e. ensure correctness without writing unnecessary code)
- Any new classes should be written in Kotlin
- Old classes can remain in Java unless it affects new code architecture significantly
- Use standard Android APIs where applicable
- Give variables and functions specific names that say what they hold or do (e.g. `retryCount` not `count`, `pendingUploads` not `list`); functions should usually start with an action verb (e.g. `getDisplayName`, `fetchProfile`, `validateEmail`)
- Before creating a new resource (layout, drawable, image, icon, color, style, etc.), search all modules for an existing one that matches or can be reused, to avoid duplicates
- In XML layouts, strictly use existing dimension and style resources instead of hardcoded values, and use theme color roles (`?attr/...`) instead of raw `@color/` or hex colors; if no suitable resource or role exists, flag it rather than hardcoding one
- Write user-facing English strings in British English, "-ise" form (e.g. "cancelled", "initialise", "centre", "aeroplane mode")

## Testing

Two layers apply to your changes: **unit tests** (JUnit, plus Robolectric where an
Android component is involved) and **Robolectric UI tests** (functional tests over
screens, running on the JVM).

### What to write

- New screen, fragment or activity → a Robolectric UI test driving the real flow.
- New business logic or utility class → unit tests covering the input space.

### Mocking

- Do not mock our own code in a Robolectric test. Mock only the outside world: the
  server and network, hardware and system boundaries, clocks and randomness.
- Mock freely in unit tests — anything not directly under test.

## Workflow After Code Changes
All the changes below should be part of a separate commit after the main code changes:
- Clean up any unused code, imports, and resources
- Verify Java code with `checkstyle.xml` and make changes as applicable
- Run ktlint per the "AI Workflow: ktlint" rules below
- Run relevant unit tests to ensure no regressions
- Commit changes

## AI Workflow: ktlint
The Gradle ktlint task auto-formats a file and verifies it is clean:
```bash
./gradlew ktlintFile -PfilePath=<relative-path-to-file>
```
When to run it depends on whether the Kotlin file is new or existing:
- **New Kotlin file** — run ktlint directly before committing.
- **Existing Kotlin file** — you may run ktlint to *check* for violations, but do NOT auto-apply its formatting

## Test File Locations
- Unit tests: `app/unit-tests/src/`
- Instrumentation tests: `app/instrumentation-tests/`

## Project Structure Notes
- CommCare Core is in `../commcare-core/`, always include it to the working directory for the current session
- Connect and PersonalID code is organised by feature under two roots; put new classes, and their tests, in the matching feature package, never in Android-component packages like `activities` or `fragments`:
  - `org.commcare.connect.{opportunity, learn, delivery, core}`
  - `org.commcare.personalId.{signup, profile, workhistory, messaging, notifications, core}` (to be renamed to lowercase `org.commcare.personalid`)
  - Each package's `package-info.java` says what belongs there
- Placement rules for these packages:
  - `connect` may import `personalId`; new code must not add `personalId` → `connect` imports. Exception: PersonalID classes still under `org.commcare.connect` until they move (`PersonalIdSessionManager`, `connect.network.personalId`, `connect.network.base`, and the shared database helpers in `connect.database` such as `ConnectDatabaseHelper` and `ConnectUserDatabaseUtil`); import them from there. Infrastructure both use (database helpers, network base classes) is in `personalId.core`
  - `core` holds code used by two or more features of its root when the class is added; if only one feature still uses a `core` class, move it into that feature. Exception: `messaging` and `notifications` may import each other, and code either one uses stays in its own package
  - A base class used by one feature stays in that feature; one shared by two or more goes in `core.<layer>.base` (e.g. `core.ui.base`). Feature packages have no `base` sub-package
  - API response parsers go in `core.network.parser`, beside the API client that builds them
  - Persisted database models never move; new ones go in `org.commcare.android.database.connect.models`
- Older Connect/PersonalID code is still being moved out of component packages (CCCT-2443). Don't add new classes directly in the `org.commcare.connect` or `org.commcare.personalId` root packages, or in the existing `org.commcare.connect` sub-packages (`database`, `network`, `repository`, `viewmodel`, `utils`, `workers`, `messaging`); their classes are moving into `connect.core`, a Connect feature package or `personalId`
- This is a multi-module Android project. When asked to find a file or class, search across all modules (commcare-android, commcare-core, commcare-support-library) rather than assuming the default module.

## Git Usage Guidelines
- Logical Commits: Break work into logical chunks and commit after completing each coherent piece of functionality
- Commit Messages: Write concise commit messages that describe the change's purpose, not an exhaustive list of modifications
- Commit Frequency: Commit regularly to create a clear development history and enable easy rollbacks
- Message Format: Use imperative mood (e.g., "Add user authentication" not "Added user authentication")
- Tag any commits with [AI] in the commit message

## Resources
- [CommCare Core Wiki](https://github.com/dimagi/commcare-core/wiki)
- [CommCare Android Wiki](https://github.com/dimagi/commcare-android/wiki)
- [Formplayer](https://github.com/dimagi/formplayer)
- [Formplayer Wiki](https://github.com/dimagi/formplayer/wiki)
- [CommCare Technical Overview](https://docs.google.com/document/d/1mr7MRboYGtsKKL9LMG-ZuBpYy10JLHzznIKVO32QRM8)

## Agent Tone Guidelines
- Be concise without subjective judgements
- Never compliment the user
- Never express confidence
- Do not refer to your output as "perfect" or with other superlatives
