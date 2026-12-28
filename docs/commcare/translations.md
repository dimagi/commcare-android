# Translations in CommCare


Strings in CommCare are managed using 2 distinct strings file - 

1. [android_translatable_strings.txt](https://github.com/dimagi/commcare-android/blob/master/app/assets/locales/android_translatable_strings.txt)

This file is a legacy way to store the translatable strings for CommCare and should be avoided for any new strings. 

2. [Android strings.xml Resource](https://github.com/dimagi/commcare-android/blob/master/app/res/values/strings.xml)

This is where you should add any user-visible strings today using following guidelines - 

- Do not add code only constants to this file which are not user visible
- Any strings which are used inside a CommCare HQ App sandbox (on screens that are behind user login) should be tagged with `cc:translatable="true"`. This tag is used inside the [mobile deploy](https://github.com/dimagi/mobile-deploy/blob/master/update_translations.py#L146) scripts to update the [in-app translations for CommCare HQ](https://dimagi.atlassian.net/wiki/spaces/commcarepublic/pages/3161751555/Setting+Up+Translations+for+CommCare+Mobile+App?atlOrigin=eyJpIjoiNzNhY2NlY2JhZGZmNDlkMGE5MGYyMTMyNjZkMzhhNTIiLCJwIjoiYyJ9)
- All other strings that are used outside the CommCare App sandbox should not define any `cc:translatable` value as it defaults to `false`
- Please name the strings as per the code area they are used in and group strings together as per the screen they are used in (Eg. `personalid_` and `connect_` prefixes)
- Any PersonalId and Connect strings should be machine translated in all supported languages in the app. 
- Translations must keep the same placeholders (`%s`, `%1$s`) as the English. `TranslationPlaceholderTest` checks this for every language

## Localization screenshots

The Robolectric tests in `org.commcare.l10n` record PersonalID and Connect screens per locale and are skipped unless locales are given:

```bash
./gradlew testCommcareDebugUnitTest --tests 'org.commcare.l10n.*' -Pl10n.locale=en,fr
```

Each locale is an Android resource qualifier, as in the `values-<qualifier>` folder names: `fr` for a language, or `pt-rBR` for a region (not the BCP-47 form `pt-BR`).

Screens render at `w360dp-h800dp-xhdpi`. To render other screen sizes, list their resource qualifiers with `-Pl10n.sizes`:

```bash
./gradlew testCommcareDebugUnitTest --tests 'org.commcare.l10n.*' -Pl10n.locale=en,fr -Pl10n.sizes=w360dp-h800dp-xhdpi,w320dp-h534dp-hdpi
```

Images land in `app/build/outputs/l10n-screenshots/<locale>/`, or `<locale>/<size>/` when more than one size is listed (override the root with `-Pl10n.outDir=<dir>`).

To record them in CI, run one of these workflows from the Actions tab. Each uploads the images with an `index.html` that lays out each screen side by side:

- **Localization screenshots**: every translated locale at the default size.
- **Screen size screenshots**: one locale at a list of sizes, small phones first, drawn to scale to check for cramped layouts.
- **Release screenshots**: every translated locale at the default size, attached to the GitHub release as `<tag>_screenshots.zip`. Runs by itself when a `commcare_*` release is published; run it by hand to add or replace the zip on a published release.
