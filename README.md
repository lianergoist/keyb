# Rpix Keyboard

A simple Android keyboard with few settings, for Android 8 and later.

Rpix Keyboard is a modified version of LatinIME, the keyboard of the
[Android Open Source Project](https://android.googlesource.com/platform/packages/inputmethods/LatinIME).
It is not published, endorsed or supported by Google.

## Features

- Rounded keys in a light and a dark theme. The colors follow the system since Android 12.
- A number row, which can be turned off, and an adjustable keyboard height
- An emoji key next to the space bar
- A clipboard above the keyboard, where texts can be pinned. Pinned texts stay on the device.
- Tablet layouts with Tab, Caps Lock and arrow keys
- The languages of LatinIME, each with its own layout
- Word suggestions from a word list that you download and load yourself, and from the words you
  type. They are stored on the device only.
- Remembers the email addresses you type in email fields and suggests them there. This can be turned
  off, and contacts are never read.
- Nothing is backed up to the cloud or transferred to a new device
- No internet permission

Compared to LatinIME, gesture typing, custom input styles, typo correction, the bundled dictionaries
and the native (C++) code have been removed.

## Word lists

The app comes without word lists. Its settings link to
[keyb.rpix.dk](https://keyb.rpix.dk/), where they can be downloaded. Download the file for your
language and open it in the settings. The lists have their own
licenses.

## Building

Open the project in Android Studio, or run:

    ./gradlew assembleDebug

## License

[Apache License 2.0](LICENSE). See [NOTICE](NOTICE) for the notices of the original project. Files
of LatinIME that have been changed say so in their header. The Git history shows all changes.
