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
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.annotation.Nullable;

/**
 * Ranks suggestions from the word list frequencies, word pairs, the personal dictionary and what
 * was learned from typing.
 */
final class SuggestionFinder {
    private static final int CANDIDATE_LIMIT = 30;
    private static final int BIGRAM_CANDIDATE_LIMIT = 50;
    private static final int PREDICTION_LIMIT = 200;
    private static final int MAX_COUNTED_USES = 20;
    private static final int USER_COUNT_WEIGHT = 10;
    private static final int BIGRAM_BONUS = 80;
    private static final int BIGRAM_USER_COUNT_WEIGHT = 15;
    private static final int PREDICTED_WORD_FREQUENCY_DIVISOR = 2;

    // A word from the word list, or one learned often enough.
    private static final String IS_SUGGESTIBLE = "(from_list = 1 OR user_count >= "
            + WordDatabase.MIN_USER_COUNT_TO_SUGGEST + ")";
    private static final String IS_SUGGESTIBLE_BIGRAM = "(b.from_list = 1 OR b.user_count >= "
            + WordDatabase.MIN_USER_COUNT_TO_SUGGEST + ")";
    private static final String NOT_REMOVED = "NOT IN (SELECT word_lower FROM removed_words)";

    private final Context mContext;
    private final Locale mLocale;
    private final UserDictionaryWords mUserDictionaryWords;

    SuggestionFinder(final Context context, final Locale locale,
            final UserDictionaryWords userDictionaryWords) {
        mContext = context;
        mLocale = locale;
        mUserDictionaryWords = userDictionaryWords;
    }

    /**
     * @param previousWord the word before the current one in the same sentence, if any
     * @param prefix the part of the current word typed so far, empty to predict the next word
     * @return the best suggestions, the best one first
     */
    List<String> find(@Nullable final String previousWord, final String prefix, final int limit) {
        // May change when a word list is loaded.
        final WordDatabase database = WordDatabase.getForSuggestions(mContext, mLocale);
        final SQLiteDatabase db = database.getReadableDatabase();
        final String prev = WordUtils.isValidWord(previousWord)
                ? WordUtils.normalize(previousWord) : null;
        final HashMap<String, Integer> scores = new HashMap<>();
        if (prefix.isEmpty()) {
            if (prev != null) {
                addPredictions(db, prev, scores);
            }
            return rank(database, scores, limit);
        }

        final String normalizedPrefix = WordUtils.normalize(prefix);
        addCompletions(db, normalizedPrefix, scores);
        if (prev != null) {
            addPairCompletions(db, prev, normalizedPrefix, scores);
        }
        mUserDictionaryWords.addCompletions(normalizedPrefix, scores);
        final List<String> ranked = rank(database, scores, limit);

        // Always offer the typed word itself when it is a known word.
        final String typedWord = findKnownWord(db, normalizedPrefix);
        if (typedWord != null && ranked.stream().noneMatch(
                word -> WordUtils.normalize(word).equals(normalizedPrefix))) {
            ranked.add(Math.min(1, ranked.size()), typedWord);
            if (ranked.size() > limit) {
                ranked.remove(limit);
            }
        }
        return ranked;
    }

    private static List<String> rank(final WordDatabase database,
            final Map<String, Integer> scores, final int limit) {
        final ArrayList<Map.Entry<String, Integer>> entries = new ArrayList<>(scores.entrySet());
        entries.sort((a, b) -> {
            final int order = Integer.compare(b.getValue(), a.getValue());
            return order != 0 ? order : a.getKey().compareTo(b.getKey());
        });
        final ArrayList<String> ranked = new ArrayList<>();
        final HashSet<String> seen = new HashSet<>();
        for (final Map.Entry<String, Integer> entry : entries) {
            if (ranked.size() == limit) {
                break;
            }
            final String word = entry.getKey();
            // The words of the personal dictionary haven't been checked by a query.
            if (seen.add(WordUtils.normalize(word)) && !database.isRemoved(word)) {
                ranked.add(word);
            }
        }
        return ranked;
    }

    private static void addPredictions(final SQLiteDatabase db, final String prev,
            final Map<String, Integer> scores) {
        final String query = "SELECT b.next, b.freq, b.user_count, IFNULL(w.freq, 0)"
                + " FROM bigrams b LEFT JOIN words w ON w.word = b.next"
                + " WHERE b.prev = ? AND " + IS_SUGGESTIBLE_BIGRAM
                + " AND b.next_lower " + NOT_REMOVED + " LIMIT " + PREDICTION_LIMIT;
        try (Cursor cursor = db.rawQuery(query, new String[] { prev })) {
            while (cursor.moveToNext()) {
                final int score = BIGRAM_BONUS + cursor.getInt(1)
                        + Math.min(cursor.getInt(2), MAX_COUNTED_USES) * BIGRAM_USER_COUNT_WEIGHT
                        + cursor.getInt(3) / PREDICTED_WORD_FREQUENCY_DIVISOR;
                scores.merge(cursor.getString(0), score, Math::max);
            }
        }
    }

    private static void addCompletions(final SQLiteDatabase db, final String prefix,
            final Map<String, Integer> scores) {
        final String score = "freq + MIN(user_count, " + MAX_COUNTED_USES + ") * "
                + USER_COUNT_WEIGHT;
        final String query = "SELECT word, " + score + " AS score FROM words"
                + " WHERE word_lower >= ? AND word_lower < ? AND " + IS_SUGGESTIBLE
                + " AND word_lower " + NOT_REMOVED
                + " ORDER BY score DESC LIMIT " + CANDIDATE_LIMIT;
        try (Cursor cursor = db.rawQuery(
                query, new String[] { prefix, getPrefixUpperBound(prefix) })) {
            while (cursor.moveToNext()) {
                scores.merge(cursor.getString(0), cursor.getInt(1), Math::max);
            }
        }
    }

    /** Words that often follow the previous word and match what was typed get a bonus. */
    private static void addPairCompletions(final SQLiteDatabase db, final String prev,
            final String prefix, final Map<String, Integer> scores) {
        final String query = "SELECT b.next, b.user_count, IFNULL(w.freq, 0)"
                + " FROM bigrams b LEFT JOIN words w ON w.word = b.next"
                + " WHERE b.prev = ? AND b.next_lower >= ? AND b.next_lower < ? AND "
                + IS_SUGGESTIBLE_BIGRAM + " AND b.next_lower " + NOT_REMOVED
                + " LIMIT " + BIGRAM_CANDIDATE_LIMIT;
        try (Cursor cursor = db.rawQuery(
                query, new String[] { prev, prefix, getPrefixUpperBound(prefix) })) {
            while (cursor.moveToNext()) {
                final int score = cursor.getInt(2) + BIGRAM_BONUS
                        + Math.min(cursor.getInt(1), MAX_COUNTED_USES) * BIGRAM_USER_COUNT_WEIGHT;
                scores.merge(cursor.getString(0), score, Math::max);
            }
        }
    }

    @Nullable
    private static String findKnownWord(final SQLiteDatabase db, final String normalizedWord) {
        final String query = "SELECT word FROM words WHERE word_lower = ? AND " + IS_SUGGESTIBLE
                + " AND word_lower " + NOT_REMOVED + " ORDER BY freq + user_count DESC LIMIT 1";
        try (Cursor cursor = db.rawQuery(query, new String[] { normalizedWord })) {
            return cursor.moveToFirst() ? cursor.getString(0) : null;
        }
    }

    /** All strings starting with the prefix sort below the returned value. */
    private static String getPrefixUpperBound(final String prefix) {
        return prefix + '\uFFFF';
    }
}
