/*
 * Copyright (C) 2014 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * Modified for Rpix Keyboard.
 */

package com.android.inputmethod.keyboard;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.preference.PreferenceManager;
import android.util.Log;

import com.android.inputmethod.latin.R;

public final class KeyboardTheme {
    private static final String TAG = KeyboardTheme.class.getSimpleName();

    public static final String KEYBOARD_THEME_KEY = "pref_keyboard_theme_20140509";

    // These should be aligned with the values of the Keyboard.themeId attribute in attrs.xml.
    public static final int THEME_ID_LXX_LIGHT = 3;
    public static final int THEME_ID_LXX_DARK = 4;
    // Not a theme of its own: follows the dark mode of the system.
    static final int THEME_ID_SYSTEM = -1;

    // These should be aligned with keyboard_theme_ids in keyboard-themes.xml.
    private static final KeyboardTheme[] KEYBOARD_THEMES = {
        new KeyboardTheme(THEME_ID_LXX_LIGHT, R.style.KeyboardTheme_LXX_Light),
        new KeyboardTheme(THEME_ID_LXX_DARK, R.style.KeyboardTheme_LXX_Dark),
    };

    public final int mThemeId;
    public final int mStyleId;

    // Note: The themeId should be aligned with "themeId" attribute of Keyboard style
    // in values/themes-<style>.xml.
    private KeyboardTheme(final int themeId, final int styleId) {
        mThemeId = themeId;
        mStyleId = styleId;
    }

    @Override
    public boolean equals(final Object o) {
        if (o == this) return true;
        return (o instanceof KeyboardTheme) && ((KeyboardTheme)o).mThemeId == mThemeId;
    }

    @Override
    public int hashCode() {
        return mThemeId;
    }

    /* package private for testing */
    static KeyboardTheme searchKeyboardThemeById(final int themeId) {
        for (final KeyboardTheme theme : KEYBOARD_THEMES) {
            if (theme.mThemeId == themeId) {
                return theme;
            }
        }
        return null;
    }

    public static KeyboardTheme getKeyboardTheme(final Context context) {
        final int nightMode = context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK;
        return getKeyboardTheme(PreferenceManager.getDefaultSharedPreferences(context),
                nightMode == Configuration.UI_MODE_NIGHT_YES);
    }

    static KeyboardTheme getKeyboardTheme(final SharedPreferences prefs,
            final boolean isSystemInDarkMode) {
        final String themeIdString = prefs.getString(KEYBOARD_THEME_KEY, null);
        if (themeIdString != null) {
            try {
                final int themeId = Integer.parseInt(themeIdString);
                final KeyboardTheme theme = searchKeyboardThemeById(themeId);
                if (theme != null) {
                    return theme;
                }
                if (themeId != THEME_ID_SYSTEM) {
                    Log.w(TAG, "Unknown keyboard theme in preference: " + themeIdString);
                    prefs.edit().remove(KEYBOARD_THEME_KEY).apply();
                }
            } catch (final NumberFormatException e) {
                Log.w(TAG, "Illegal keyboard theme in preference: " + themeIdString, e);
                prefs.edit().remove(KEYBOARD_THEME_KEY).apply();
            }
        }
        return searchKeyboardThemeById(isSystemInDarkMode ? THEME_ID_LXX_DARK : THEME_ID_LXX_LIGHT);
    }
}
