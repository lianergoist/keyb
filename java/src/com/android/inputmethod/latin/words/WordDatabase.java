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
import android.database.DatabaseUtils;
import android.database.SQLException;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.util.Log;

import com.android.inputmethod.annotations.UsedForTesting;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The words of one language, or of one country's variant of it. Words and word pairs (bigrams)
 * either come from the word list that the user has loaded (<code>from_list = 1</code>) or were
 * learned from typing (<code>user_count > 0</code>), or both.
 *
 * Each variant with a word list has a database of its own. What was learned is the same in all
 * databases of a language, so that only one of them is needed to look up suggestions.
 */
final class WordDatabase extends SQLiteOpenHelper {
    private static final String TAG = WordDatabase.class.getSimpleName();

    /** Learned words and pairs are only suggested once they have been typed this often. */
    static final int MIN_USER_COUNT_TO_SUGGEST = 2;

    // Not final, so that tests don't touch the words of the user.
    private static String sNamePrefix = "words_";
    private static final String NAME_SUFFIX = ".db";
    private static final int VERSION = 1;
    private static final String INFO_WORD_COUNT = "word_count";

    private static final Map<String, WordDatabase> sInstances = new HashMap<>();

    /** The databases that {@link #getForSuggestions} has chosen. */
    private static final Map<Locale, WordDatabase> sForSuggestions = new HashMap<>();

    final Locale mLocale;

    /**
     * @return the database for the language and the country of the locale. It stays open for as
     * long as the process lives.
     */
    static synchronized WordDatabase getInstance(final Context context, final Locale locale) {
        final String name = sNamePrefix + getVariant(locale) + NAME_SUFFIX;
        WordDatabase database = sInstances.get(name);
        if (database == null) {
            database = new WordDatabase(context.getApplicationContext(), name, locale);
            sInstances.put(name, database);
        }
        return database;
    }

    /** @return the database of the language itself, which always has what was learned. */
    static WordDatabase getBase(final Context context, final Locale locale) {
        return getInstance(context, new Locale(locale.getLanguage()));
    }

    /** @return the base database of the language, followed by those of its variants. */
    static List<WordDatabase> getAllOfLanguage(final Context context, final Locale locale) {
        final ArrayList<WordDatabase> databases = new ArrayList<>();
        final WordDatabase base = getBase(context, locale);
        databases.add(base);
        for (final WordDatabase database : getAll(context)) {
            if (database != base && getLanguage(database.mLocale).equals(getLanguage(locale))) {
                databases.add(database);
            }
        }
        return databases;
    }

    /**
     * @return the database with the word list that fits the locale best: the one of its country,
     * else the one of the language, else the one of any other country
     */
    static synchronized WordDatabase getForSuggestions(final Context context,
            final Locale locale) {
        WordDatabase best = sForSuggestions.get(locale);
        if (best == null) {
            final List<WordDatabase> databases = getAllOfLanguage(context, locale);
            best = databases.get(0);
            final String variant = getVariant(locale);
            for (final WordDatabase database : databases) {
                if (database.getWordlistSize() == 0) {
                    continue;
                }
                if (getVariant(database.mLocale).equals(variant)) {
                    best = database;
                    break;
                }
                if (best.getWordlistSize() == 0) {
                    best = database;
                }
            }
            sForSuggestions.put(locale, best);
        }
        return best;
    }

    /** Has to be called after a word list has been added or removed. */
    static synchronized void onWordlistsChanged() {
        sForSuggestions.clear();
    }

    /** @return the databases of all languages and variants that have been used. */
    static List<WordDatabase> getAll(final Context context) {
        final ArrayList<WordDatabase> databases = new ArrayList<>();
        final String[] names = context.databaseList();
        Arrays.sort(names);
        for (final String name : names) {
            if (name.startsWith(sNamePrefix) && name.endsWith(NAME_SUFFIX)) {
                final String[] variant = name.substring(
                        sNamePrefix.length(), name.length() - NAME_SUFFIX.length()).split("_", 2);
                databases.add(getInstance(context,
                        new Locale(variant[0], variant.length > 1 ? variant[1] : "")));
            }
        }
        return databases;
    }

    /** Switches to separate databases, which are empty. */
    @UsedForTesting
    static synchronized void useEmptyDatabasesForTest(final Context context) {
        sNamePrefix = "test_words_";
        for (final WordDatabase database : getAll(context)) {
            database.close();
            context.deleteDatabase(database.getDatabaseName());
        }
        sInstances.clear();
        sForSuggestions.clear();
    }

    /** @return the language, followed by the country if there is a valid one */
    private static String getVariant(final Locale locale) {
        final String language = getLanguage(locale);
        final String country = locale.getCountry();
        // This becomes a file name, and the country may come from a file that the user has loaded.
        return country.matches("[A-Z]{2}|[0-9]{3}") ? language + "_" + country : language;
    }

    private static String getLanguage(final Locale locale) {
        // Android versions and word lists differ in whether they use the old or the new code of
        // these languages.
        final String language = locale.getLanguage();
        switch (language) {
            case "he": return "iw";
            case "id": return "in";
            case "yi": return "ji";
            case "fil": return "tl";
            default: return language;
        }
    }

    private WordDatabase(final Context context, final String name, final Locale locale) {
        super(context, name, null /* factory */, VERSION);
        mLocale = getVariant(locale).contains("_")
                ? new Locale(locale.getLanguage(), locale.getCountry())
                : new Locale(locale.getLanguage());
        // Lets words be looked up while a word list is being loaded.
        setWriteAheadLoggingEnabled(true);
    }

    @Override
    public void onCreate(final SQLiteDatabase db) {
        db.execSQL("CREATE TABLE words (word TEXT PRIMARY KEY, word_lower TEXT NOT NULL,"
                + " freq INTEGER NOT NULL DEFAULT 0, user_count INTEGER NOT NULL DEFAULT 0,"
                + " from_list INTEGER NOT NULL DEFAULT 0) WITHOUT ROWID");
        // Has all columns, so that looking up a prefix never has to read the table itself.
        db.execSQL("CREATE INDEX words_lower ON words(word_lower, freq, user_count, from_list)");
        db.execSQL("CREATE TABLE bigrams (prev TEXT NOT NULL, next TEXT NOT NULL,"
                + " next_lower TEXT NOT NULL, freq INTEGER NOT NULL DEFAULT 0,"
                + " user_count INTEGER NOT NULL DEFAULT 0, from_list INTEGER NOT NULL DEFAULT 0,"
                + " PRIMARY KEY(prev, next)) WITHOUT ROWID");
        db.execSQL("CREATE TABLE info (key TEXT PRIMARY KEY, value TEXT)");
        // Words that the user has removed from the suggestions, in their normalized form. They are
        // kept when the word list is replaced, so that they don't come back on their own.
        db.execSQL("CREATE TABLE removed_words (word_lower TEXT PRIMARY KEY)");
    }

    @Override
    public void onUpgrade(final SQLiteDatabase db, final int oldVersion, final int newVersion) {
        // There is only one version so far.
    }

    /** @return the number of words in the loaded word list, 0 if there is none. */
    int getWordlistSize() {
        try (Cursor cursor = getReadableDatabase().rawQuery(
                "SELECT value FROM info WHERE key = ?", new String[] { INFO_WORD_COUNT })) {
            return cursor.moveToFirst() ? cursor.getInt(0) : 0;
        }
    }

    void setWordlistSize(final SQLiteDatabase db, final int wordCount) {
        db.execSQL("INSERT OR REPLACE INTO info (key, value) VALUES (?, ?)",
                new Object[] { INFO_WORD_COUNT, wordCount });
    }

    /** Removes everything that came from the word list, but keeps what was learned from typing. */
    void removeWordlist(final SQLiteDatabase db) {
        db.execSQL("DELETE FROM words WHERE user_count = 0");
        db.execSQL("UPDATE words SET freq = 0, from_list = 0");
        db.execSQL("DELETE FROM bigrams WHERE user_count = 0");
        db.execSQL("UPDATE bigrams SET freq = 0, from_list = 0");
        db.execSQL("DELETE FROM info");
    }

    /** Deletes the word list and frees its space, but keeps what was learned from typing. */
    void deleteWordlist() {
        inTransaction(this::removeWordlist);
        onWordlistsChanged();
        final SQLiteDatabase db = getWritableDatabase();
        try {
            db.execSQL("VACUUM");
            // Until then the file keeps its size.
            DatabaseUtils.longForQuery(db, "PRAGMA wal_checkpoint(TRUNCATE)", null);
        } catch (final SQLException e) {
            // The space is used again by the next word list.
            Log.w(TAG, "Cannot free the space of the word list", e);
        }
    }

    /**
     * Copies everything that was learned from typing. This database must not have a word list yet.
     */
    void copyLearnedWords(final SQLiteDatabase db, final WordDatabase source) {
        copyTable(db, source, "words", "word, word_lower, user_count", "user_count > 0");
        copyTable(db, source, "bigrams", "prev, next, next_lower, user_count", "user_count > 0");
        copyTable(db, source, "removed_words", "word_lower", "1");
    }

    private static void copyTable(final SQLiteDatabase db, final WordDatabase source,
            final String table, final String columns, final String condition) {
        db.execSQL("DELETE FROM " + table);
        final String insert = "INSERT INTO " + table + " (" + columns + ") VALUES ("
                + columns.replaceAll("\\w+", "?") + ")";
        try (Cursor cursor = source.getReadableDatabase().rawQuery(
                "SELECT " + columns + " FROM " + table + " WHERE " + condition, null)) {
            final Object[] values = new Object[cursor.getColumnCount()];
            while (cursor.moveToNext()) {
                for (int i = 0; i < values.length; i++) {
                    values[i] = cursor.getType(i) == Cursor.FIELD_TYPE_INTEGER
                            ? (Object)cursor.getLong(i) : cursor.getString(i);
                }
                db.execSQL(insert, values);
            }
        }
    }

    /** Forgets everything that was learned from typing. */
    void clearLearnedWords() {
        inTransaction(db -> {
            db.execSQL("DELETE FROM words WHERE from_list = 0");
            db.execSQL("UPDATE words SET user_count = 0 WHERE user_count > 0");
            db.execSQL("DELETE FROM bigrams WHERE from_list = 0");
            db.execSQL("UPDATE bigrams SET user_count = 0 WHERE user_count > 0");
        });
    }

    /** Suggests the words that the user has removed from the suggestions again. */
    void restoreRemovedWords() {
        getWritableDatabase().execSQL("DELETE FROM removed_words");
    }

    boolean isRemoved(final String word) {
        return DatabaseUtils.longForQuery(getReadableDatabase(),
                "SELECT COUNT(*) FROM removed_words WHERE word_lower = ?",
                new String[] { WordUtils.normalize(word) }) > 0;
    }

    interface Transaction<E extends Exception> {
        void run(SQLiteDatabase db) throws E;
    }

    <E extends Exception> void inTransaction(final Transaction<E> transaction) throws E {
        final SQLiteDatabase db = getWritableDatabase();
        db.beginTransactionNonExclusive();
        try {
            transaction.run(db);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }
}
