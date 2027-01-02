# Rpix Keyboard on Google Play

App id: `dk.rpix.keyb`. What the Play Console asks for, and the answers.

## Signing and building

Google Play signs the app for users with its own app signing key (Play App Signing). Uploads are signed with the **upload key**, which is made once:

    keytool -genkeypair -v -keystore ~/keyb-upload.jks -alias keyb_upload -keyalg RSA -keysize 4096 -validity 10000

Keep a copy of the file and the password outside this computer. A lost upload key can be reset in the Play Console. Add to `~/.gradle/gradle.properties`, never to this repository:

    KEYB_KEYSTORE=/home/<user>/keyb-upload.jks
    KEYB_KEYSTORE_PASSWORD=...
    KEYB_KEY_ALIAS=keyb_upload
    KEYB_KEY_PASSWORD=...

Then build `build/outputs/bundle/release/keyb-release.aab`, and check that the owner is not "Android Debug":

    ./gradlew bundleRelease
    keytool -printcert -jarfile build/outputs/bundle/release/keyb-release.aab

Raise `versionCode` in `build.gradle` before every upload after the first. Play refuses a number it has seen before.

An app signed with another key (a debug build) has to be uninstalled before the version from Google Play can be installed. This deletes learned words, email addresses, pinned texts and loaded word lists.

## Store listing

- Texts and graphics per language: `fastlane/metadata/android/<locale>/` (title max 30 characters, short description 80, full description 4000).
- Category: **Tools**. Contains ads: no. Price: free.
- Website: <https://keyb.rpix.dk>
- Privacy policy: <https://keyb.rpix.dk/privacy.html> (`ordlister/privacy.html`, copied to the site by `lav_side.py`, and linked in the settings of the app). It has to be online before the app is sent for review.

## App content

- **App access**: all functionality is available without special access.
- **Ads**: no.
- **Content rating**: category "All other app types"; no to all questions.
- **Target audience**: 13 and over (not directed at children).
- **News, government, financial features, health**: no or none.
- **Advertising ID**: not used.
- **Data safety**: no data is collected or shared. Google counts data as collected when it is sent off the device. The app has no internet permission, and what it learns is only stored on the device and is not backed up. There is no account.

## Testing

Personal developer accounts created after 13 November 2023 must run a **closed test** with at least 12 testers, opted in for 14 days in a row, before they can apply for production access. Testers turn the keyboard on with the guide that the app opens with.

## First release

1. Put the site with the privacy policy online.
2. Play Console → Create app, and fill in the store listing and app content from above.
3. Testing → Internal testing → upload the `.aab`, install it from the opt-in link and try it.
4. Closed testing if required, otherwise production.
