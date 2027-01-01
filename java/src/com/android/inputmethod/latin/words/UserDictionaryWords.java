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

package com.android.inputmethod.latin.words;

import android.content.ContentResolver;
import android.content.Context;
import android.database.ContentObserver;
import android.database.Cursor;
import android.provider.UserDictionary.Words;
import android.text.TextUtils;
import android.util.Log;

import com.android.inputmethod.latin.userdictionary.UserDictionarySettingsUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executor;

/**
 * The words that the user has added to the personal dictionary of the system.
 */
final class UserDictionaryWords {
    private static final String TAG = UserDictionaryWords.class.getSimpleName();
    private static final String[] PROJECTION = { Words.WORD, Words.SHORTCUT, Words.FREQUENCY };
    /** Puts the word that a typed shortcut stands for before all other suggestions. */
    private static final int SHORTCUT_SCORE = 10000;

    private static final class Entry {
        final String mWord;
        final String mNormalizedWord;
        final String mNormalizedShortcut;
        final int mFrequency;

        Entry(final String word, final String shortcut, final int frequency) {
            mWord = word;
            mNormalizedWord = WordUtils.normalize(word);
            mNormalizedShortcut =
                    TextUtils.isEmpty(shortcut) ? null : WordUtils.normalize(shortcut);
            mFrequency = frequency;
        }
    }

    private final ContentResolver mResolver;
    private final Locale mLocale;
    private final ContentObserver mObserver;
    private volatile List<Entry> mEntries = Collections.emptyList();

    UserDictionaryWords(final Context context, final Locale locale, final Executor executor) {
        mResolver = context.getContentResolver();
        mLocale = locale;
        mObserver = new ContentObserver(null /* handler */) {
            @Override
            public void onChange(final boolean selfChange) {
                executor.execute(UserDictionaryWords.this::load);
            }
        };
        mResolver.registerContentObserver(
                Words.CONTENT_URI, true /* notifyForDescendants */, mObserver);
        executor.execute(this::load);
    }

    void close() {
        mResolver.unregisterContentObserver(mObserver);
    }

    private void load() {
        final ArrayList<Entry> entries = new ArrayList<>();
        // All words of the language, whatever the country, and words for all languages.
        final String language = mLocale.getLanguage();
        final String selection = UserDictionarySettingsUtils.getSelection("") + " OR "
                + UserDictionarySettingsUtils.getSelection(language);
        final String[] selectionArgs = UserDictionarySettingsUtils.getSelectionArgs(language);
        try (Cursor cursor = mResolver.query(
                Words.CONTENT_URI, PROJECTION, selection, selectionArgs, null)) {
            while (cursor != null && cursor.moveToNext()) {
                final String word = cursor.getString(0);
                if (WordUtils.isValidWord(word)) {
                    entries.add(new Entry(word, cursor.getString(1), cursor.getInt(2)));
                }
            }
        } catch (final RuntimeException e) {
            // The system only lets the selected keyboard read the words, and may have no
            // personal dictionary at all.
            Log.w(TAG, "Cannot read the personal dictionary", e);
        }
        mEntries = entries;
    }

    void addCompletions(final String normalizedPrefix, final Map<String, Integer> scores) {
        for (final Entry entry : mEntries) {
            if (normalizedPrefix.equals(entry.mNormalizedShortcut)) {
                scores.merge(entry.mWord, SHORTCUT_SCORE, Math::max);
            } else if (entry.mNormalizedWord.startsWith(normalizedPrefix)) {
                scores.merge(entry.mWord, entry.mFrequency, Math::max);
            }
        }
    }
}
