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

import android.app.ActionBar;
import android.app.Activity;
import android.database.Cursor;
import android.os.Bundle;
import android.preference.Preference;
import android.preference.PreferenceFragment;
import android.preference.PreferenceGroup;
import android.provider.UserDictionary;
import android.text.TextUtils;
import android.view.inputmethod.InputMethodSubtype;

import com.android.inputmethod.latin.R;
import com.android.inputmethod.latin.RichInputMethodManager;
import com.android.inputmethod.latin.common.LocaleUtils;
import com.android.inputmethod.latin.utils.SubtypeLocaleUtils;

import java.util.TreeSet;

import javax.annotation.Nullable;

// Caveat: This class is basically taken from
// packages/apps/Settings/src/com/android/settings/inputmethod/UserDictionaryList.java
// in order to deal with some devices that have issues with the user dictionary handling

public class UserDictionaryList extends PreferenceFragment {

    @Override
    public void onCreate(final Bundle icicle) {
        super.onCreate(icicle);
        setPreferenceScreen(getPreferenceManager().createPreferenceScreen(getActivity()));
    }

    /**
     * @return the languages that have words, and those that are enabled in this keyboard. An empty
     * string stands for all languages. Null if the device has no user dictionary.
     */
    @Nullable
    public static TreeSet<String> getLanguages(final Activity activity) {
        final TreeSet<String> languages = new TreeSet<>();
        try (Cursor cursor = activity.getContentResolver().query(UserDictionary.Words.CONTENT_URI,
                new String[] { UserDictionary.Words.LOCALE }, null, null, null)) {
            if (cursor == null) {
                // The user dictionary service is not present or disabled.
                return null;
            }
            while (cursor.moveToNext()) {
                languages.add(getLanguage(cursor.getString(0)));
            }
        }
        for (final InputMethodSubtype subtype : RichInputMethodManager.getInstance()
                .getMyEnabledInputMethodSubtypeList(true /* allowsImplicitlySelectedSubtypes */)) {
            final String language = getLanguage(subtype.getLocale());
            if (!SubtypeLocaleUtils.NO_LANGUAGE.equals(language)) {
                languages.add(language);
            }
        }
        languages.add("");
        return languages;
    }

    private static String getLanguage(@Nullable final String locale) {
        return TextUtils.isEmpty(locale) ? "" : LocaleUtils.constructLocaleFromString(
                locale.replace('-', '_')).getLanguage();
    }

    /** Creates the entries that open the words of each language. */
    private void createUserDictSettings(final PreferenceGroup userDictGroup) {
        userDictGroup.removeAll();
        final TreeSet<String> languages = getLanguages(getActivity());
        if (languages == null) {
            return;
        }
        for (final String language : languages) {
            final Preference preference = new Preference(getActivity());
            preference.setTitle(
                    UserDictionarySettingsUtils.getLocaleDisplayName(getActivity(), language));
            preference.getExtras().putString("locale", language);
            preference.setFragment(UserDictionarySettings.class.getName());
            userDictGroup.addPreference(preference);
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        createUserDictSettings(getPreferenceScreen());
        // The page of a language changes them.
        final ActionBar actionBar = getActivity().getActionBar();
        actionBar.setTitle(R.string.edit_personal_dictionary);
        actionBar.setSubtitle(null);
    }
}

