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

import static com.android.inputmethod.keyboard.KeyboardTheme.KEYBOARD_THEME_KEY;
import static com.android.inputmethod.keyboard.KeyboardTheme.THEME_ID_LXX_DARK;
import static com.android.inputmethod.keyboard.KeyboardTheme.THEME_ID_LXX_LIGHT;
import static com.android.inputmethod.keyboard.KeyboardTheme.THEME_ID_SYSTEM;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;

import android.content.Context;
import android.content.SharedPreferences;
import android.preference.PreferenceManager;

import androidx.test.InstrumentationRegistry;
import androidx.test.filters.SmallTest;
import androidx.test.runner.AndroidJUnit4;

import com.android.inputmethod.latin.R;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

@SmallTest
@RunWith(AndroidJUnit4.class)
public class KeyboardThemeTests {
    private SharedPreferences mPrefs;
    private String mOriginalPreference;

    private Context getContext() {
        return InstrumentationRegistry.getTargetContext();
    }

    @Before
    public void setUp() throws Exception {
        mPrefs = PreferenceManager.getDefaultSharedPreferences(getContext());
        mOriginalPreference = mPrefs.getString(KEYBOARD_THEME_KEY, null);
    }

    @After
    public void tearDown() throws Exception {
        // Don't leave the installed keyboard with a theme that its user didn't select.
        setPreference(mOriginalPreference);
    }

    private void setPreference(final String value) {
        // Putting null is the same as removing the preference.
        mPrefs.edit().putString(KEYBOARD_THEME_KEY, value).commit();
    }

    private void assertTheme(final int expectedThemeId, final boolean isSystemInDarkMode) {
        assertEquals(expectedThemeId,
                KeyboardTheme.getKeyboardTheme(mPrefs, isSystemInDarkMode).mThemeId);
    }

    private void assertSelectedTheme(final int themeId) {
        setPreference(Integer.toString(themeId));
        assertTheme(themeId, false /* isSystemInDarkMode */);
        assertTheme(themeId, true /* isSystemInDarkMode */);
        assertEquals(Integer.toString(themeId), mPrefs.getString(KEYBOARD_THEME_KEY, null));
    }

    @Test
    public void testSystemTheme() {
        setPreference(Integer.toString(THEME_ID_SYSTEM));
        assertTheme(THEME_ID_LXX_LIGHT, false /* isSystemInDarkMode */);
        assertTheme(THEME_ID_LXX_DARK, true /* isSystemInDarkMode */);
        assertEquals(Integer.toString(THEME_ID_SYSTEM), mPrefs.getString(KEYBOARD_THEME_KEY, null));
    }

    @Test
    public void testSelectedTheme() {
        assertSelectedTheme(THEME_ID_LXX_LIGHT);
        assertSelectedTheme(THEME_ID_LXX_DARK);
    }

    private void assertFallsBackToDefaultTheme(final String preference) {
        setPreference(preference);
        assertTheme(THEME_ID_LXX_LIGHT, false /* isSystemInDarkMode */);
        assertTheme(THEME_ID_LXX_DARK, true /* isSystemInDarkMode */);
        // An unusable preference must be removed.
        assertFalse(mPrefs.contains(KEYBOARD_THEME_KEY));
    }

    @Test
    public void testDefaultTheme() {
        assertFallsBackToDefaultTheme(null);
    }

    @Test
    public void testUnknownTheme() {
        assertFallsBackToDefaultTheme("-2");
    }

    @Test
    public void testIllegalTheme() {
        assertFallsBackToDefaultTheme("ThisCausesNumberFormatException");
    }

    @Test
    public void testAllSelectableThemesExist() {
        for (final String value : getContext().getResources().getStringArray(
                R.array.keyboard_theme_ids)) {
            final int id = Integer.parseInt(value);
            if (id != THEME_ID_SYSTEM) {
                assertNotNull("theme id=" + id, KeyboardTheme.searchKeyboardThemeById(id));
            }
        }
    }
}
