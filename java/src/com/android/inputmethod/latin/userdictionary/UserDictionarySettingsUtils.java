/*
 * Copyright (C) 2013 The Android Open Source Project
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

package com.android.inputmethod.latin.userdictionary;

import com.android.inputmethod.latin.R;
import com.android.inputmethod.latin.common.LocaleUtils;

import android.app.Activity;
import android.content.Context;
import android.content.res.TypedArray;
import android.provider.UserDictionary.Words;
import android.text.TextUtils;
import android.view.MenuItem;

import java.util.Arrays;
import java.util.Locale;

/**
 * Utilities of the user dictionary settings
 * TODO: We really want to move these utilities to a static library.
 */
public class UserDictionarySettingsUtils {
    private static final String SELECTION_LANGUAGE =
            "(" + Words.LOCALE + "=? OR " + Words.LOCALE + " GLOB ?)";
    private static final String SELECTION_ALL_LANGUAGES =
            "(" + Words.LOCALE + " IS NULL OR " + Words.LOCALE + "='')";

    /**
     * The words of a language are shown and suggested for all of its countries.
     * @param language a language, or an empty string for the words that are for all languages
     */
    public static String getSelection(final String language) {
        return language.isEmpty() ? SELECTION_ALL_LANGUAGES : SELECTION_LANGUAGE;
    }

    /** @return the arguments for {@link #getSelection}, preceded by others */
    public static String[] getSelectionArgs(final String language, final String... others) {
        if (language.isEmpty()) {
            return others;
        }
        final String[] args = Arrays.copyOf(others, others.length + 2);
        args[others.length] = language;
        args[others.length + 1] = language + "[_-]*";
        return args;
    }

    /** Gives the icon of a menu item the color of the text, so that it is visible in all themes. */
    static void tintIcon(final Activity activity, final MenuItem item) {
        final TypedArray a = activity.getActionBar().getThemedContext().obtainStyledAttributes(
                new int[] { android.R.attr.textColorPrimary });
        item.setIconTintList(a.getColorStateList(0));
        a.recycle();
    }

    public static String getLocaleDisplayName(Context context, String localeStr) {
        if (TextUtils.isEmpty(localeStr)) {
            // CAVEAT: localeStr should not be null because a null locale stands for the system
            // locale in UserDictionary.Words.addWord.
            return context.getResources().getString(R.string.user_dict_settings_all_languages);
        }
        final Locale locale = LocaleUtils.constructLocaleFromString(localeStr);
        final Locale systemLocale = context.getResources().getConfiguration().locale;
        return locale.getDisplayName(systemLocale);
    }
}
