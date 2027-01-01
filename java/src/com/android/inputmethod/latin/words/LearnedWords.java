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

import android.content.Context;
import android.database.DatabaseUtils;
import android.database.sqlite.SQLiteDatabase;

import java.util.Locale;

import javax.annotation.Nullable;

/**
 * Stores what was learned from typing, in all databases of the language. Runs on the calling
 * thread.
 */
final class LearnedWords {
    private final Context mContext;
    private final Locale mLocale;

    LearnedWords(final Context context, final Locale locale) {
        mContext = context;
        mLocale = locale;
    }

    private void inTransactions(final WordDatabase.Transaction<RuntimeException> transaction) {
        for (final WordDatabase database : WordDatabase.getAllOfLanguage(mContext, mLocale)) {
            database.inTransaction(transaction);
        }
    }

    /**
     * Remembers that a word was typed.
     * @param previousWord the word before it in the same sentence, if any
     * @param wasAutoCapitalized whether it was the keyboard that made the first letter a capital
     */
    void addWord(@Nullable final String previousWord, final String word,
            final boolean wasAutoCapitalized) {
        inTransactions(db -> {
            final String storedWord = getStoredForm(db, word, wasAutoCapitalized);
            final String normalizedWord = WordUtils.normalize(storedWord);
            db.execSQL("INSERT OR IGNORE INTO words (word, word_lower) VALUES (?, ?)",
                    new String[] { storedWord, normalizedWord });
            db.execSQL("UPDATE words SET user_count = user_count + 1 WHERE word = ?",
                    new String[] { storedWord });
            if (previousWord != null) {
                final String prev = WordUtils.normalize(previousWord);
                db.execSQL("INSERT OR IGNORE INTO bigrams (prev, next, next_lower)"
                        + " VALUES (?, ?, ?)", new String[] { prev, storedWord, normalizedWord });
                db.execSQL("UPDATE bigrams SET user_count = user_count + 1"
                        + " WHERE prev = ? AND next = ?", new String[] { prev, storedWord });
            }
        });
    }

    /** Takes back that a word was typed, as it is being deleted or corrected. */
    void unlearnWord(@Nullable final String previousWord, final String word) {
        inTransactions(db -> {
            // It may have been stored in lowercase, see {@link #getStoredForm}.
            final String storedWord = isLearned(db, word) ? word : WordUtils.normalize(word);
            final String[] args = { storedWord };
            db.execSQL("UPDATE words SET user_count = user_count - 1"
                    + " WHERE word = ? AND user_count > 0", args);
            db.execSQL("DELETE FROM words WHERE word = ? AND user_count = 0 AND from_list = 0",
                    args);
            if (previousWord != null) {
                final String[] pairArgs = { WordUtils.normalize(previousWord), storedWord };
                db.execSQL("UPDATE bigrams SET user_count = user_count - 1"
                        + " WHERE prev = ? AND next = ? AND user_count > 0", pairArgs);
                db.execSQL("DELETE FROM bigrams WHERE prev = ? AND next = ? AND user_count = 0"
                        + " AND from_list = 0", pairArgs);
            }
        });
    }

    /** Stops suggesting a word, whether it comes from the word list or was learned. */
    void removeWord(final String word) {
        inTransactions(db -> db.execSQL(
                "INSERT OR IGNORE INTO removed_words (word_lower) VALUES (?)",
                new String[] { WordUtils.normalize(word) }));
    }

    /** Learns "The" at the start of a sentence as "the", but keeps names as they are. */
    private static String getStoredForm(final SQLiteDatabase db, final String word,
            final boolean wasAutoCapitalized) {
        final String lowercase = WordUtils.normalize(word);
        final int secondLetter = word.offsetByCodePoints(0, 1);
        final boolean isCapitalized = !lowercase.equals(word)
                && word.substring(secondLetter).equals(
                        WordUtils.normalize(word.substring(secondLetter)));
        if (!isCapitalized) {
            return word;
        }
        final boolean useLowercase =
                isKnown(db, lowercase) || (wasAutoCapitalized && !isKnown(db, word));
        return useLowercase ? lowercase : word;
    }

    private static boolean isLearned(final SQLiteDatabase db, final String word) {
        return DatabaseUtils.longForQuery(db,
                "SELECT COUNT(*) FROM words WHERE word = ? AND user_count > 0",
                new String[] { word }) > 0;
    }

    private static boolean isKnown(final SQLiteDatabase db, final String word) {
        return DatabaseUtils.longForQuery(db, "SELECT COUNT(*) FROM words WHERE word = ?",
                new String[] { word }) > 0;
    }
}
