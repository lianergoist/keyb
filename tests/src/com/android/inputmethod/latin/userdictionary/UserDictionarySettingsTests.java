/*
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
 */

package com.android.inputmethod.latin.userdictionary;

import static org.junit.Assert.assertEquals;
import static org.junit.Assume.assumeNotNull;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.provider.UserDictionary.Words;

import androidx.test.InstrumentationRegistry;
import androidx.test.filters.SmallTest;
import androidx.test.runner.AndroidJUnit4;

import com.android.inputmethod.latin.common.LocaleUtils;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Arrays;
import java.util.TreeSet;

/** Needs a device where this keyboard is enabled, as others can't use the personal dictionary. */
@SmallTest
@RunWith(AndroidJUnit4.class)
public class UserDictionarySettingsTests {
    // Codes for private use, so that the words of the user aren't touched.
    private static final String LANGUAGE = "qaa";
    private static final String OTHER_LANGUAGE = "qab";

    private Context mContext;
    private ContentResolver mResolver;

    @Before
    public void setUp() {
        mContext = InstrumentationRegistry.getTargetContext();
        mResolver = mContext.getContentResolver();
        deleteAll(LANGUAGE);
        deleteAll(OTHER_LANGUAGE);
        add("qone", null, LANGUAGE);
        assumeNotNull(getWords(LANGUAGE).isEmpty() ? null : LANGUAGE);
        add("qtwo", "", LANGUAGE + "_DK");
        add("qthree", "q3", LANGUAGE);
        add("qfour", null, OTHER_LANGUAGE);
    }

    @After
    public void tearDown() {
        deleteAll(LANGUAGE);
        deleteAll(OTHER_LANGUAGE);
    }

    private void add(final String word, final String shortcut, final String locale) {
        Words.addWord(mContext, word, 250, shortcut,
                LocaleUtils.constructLocaleFromString(locale));
    }

    private void deleteAll(final String language) {
        mResolver.delete(Words.CONTENT_URI, UserDictionarySettingsUtils.getSelection(language),
                UserDictionarySettingsUtils.getSelectionArgs(language));
    }

    private TreeSet<String> getWords(final String language) {
        final TreeSet<String> words = new TreeSet<>();
        try (Cursor cursor = mResolver.query(Words.CONTENT_URI, new String[] { Words.WORD },
                UserDictionarySettingsUtils.getSelection(language),
                UserDictionarySettingsUtils.getSelectionArgs(language), null)) {
            while (cursor != null && cursor.moveToNext()) {
                words.add(cursor.getString(0));
            }
        }
        return words;
    }

    private void assertWords(final String language, final String... expected) {
        assertEquals(new TreeSet<>(Arrays.asList(expected)), getWords(language));
    }

    @Test
    public void testCountriesAreOneLanguage() {
        assertWords(LANGUAGE, "qone", "qtwo", "qthree");
        assertWords(OTHER_LANGUAGE, "qfour");
    }

    @Test
    public void testDeletingAWordKeepsTheOthers() {
        UserDictionarySettings.deleteWord("qone", null, mResolver);
        assertWords(LANGUAGE, "qtwo", "qthree");
        UserDictionarySettings.deleteWord("qthree", "q3", mResolver);
        assertWords(LANGUAGE, "qtwo");
        UserDictionarySettings.deleteWord("qtwo", "", mResolver);
        assertWords(LANGUAGE);
    }

    @Test
    public void testDeletingALanguageKeepsTheOthers() {
        deleteAll(LANGUAGE);
        assertWords(LANGUAGE);
        assertWords(OTHER_LANGUAGE, "qfour");
    }
}
