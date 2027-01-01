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
import android.database.SQLException;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.android.inputmethod.annotations.UsedForTesting;

import java.io.IOException;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Offline word suggestions, based on a word list that the user has loaded for the language and on
 * words learned from typing. Everything is stored in local databases and never leaves the device.
 */
public final class WordSuggestions {
    private static final String TAG = WordSuggestions.class.getSimpleName();

    // Everything is written on this thread, in the order it happened.
    private static final ExecutorService sExecutor =
            Executors.newSingleThreadExecutor(runnable -> new Thread(runnable, "WordSuggestions"));

    /** What is needed to suggest words in the current language. */
    private static final class Language {
        final Locale mLocale;
        final UserDictionaryWords mUserDictionaryWords;
        final SuggestionFinder mFinder;
        final LearnedWords mLearnedWords;

        Language(final Context context, final Locale locale) {
            final Context appContext = context.getApplicationContext();
            mLocale = locale;
            mUserDictionaryWords = new UserDictionaryWords(context, locale, sExecutor);
            mFinder = new SuggestionFinder(appContext, locale, mUserDictionaryWords);
            mLearnedWords = new LearnedWords(appContext, locale);
        }
    }

    @Nullable
    private volatile Language mLanguage;

    public void setLocale(final Context context, @Nonnull final Locale locale) {
        final Language oldLanguage = mLanguage;
        if (oldLanguage != null && oldLanguage.mLocale.equals(locale)) {
            return;
        }
        mLanguage = new Language(context, locale);
        if (oldLanguage != null) {
            oldLanguage.mUserDictionaryWords.close();
        }
    }

    public void close() {
        final Language language = mLanguage;
        mLanguage = null;
        if (language != null) {
            language.mUserDictionaryWords.close();
        }
    }

    @Nonnull
    public Locale getLocale() {
        final Language language = mLanguage;
        return language == null ? Locale.ROOT : language.mLocale;
    }

    /**
     * Looks up suggestions on the calling thread, which should not be the main thread.
     * @see SuggestionFinder#find(String, String, int)
     */
    @Nonnull
    public List<String> getSuggestions(@Nullable final String previousWord, final String prefix,
            final int limit) {
        final Language language = mLanguage;
        if (language == null) {
            return Collections.emptyList();
        }
        try {
            return language.mFinder.find(previousWord, prefix, limit);
        } catch (final SQLException e) {
            Log.e(TAG, "Cannot look up suggestions", e);
            return Collections.emptyList();
        }
    }

    /** @see LearnedWords#addWord(String, String, boolean) */
    public void learn(@Nullable final String previousWord, final String word,
            final boolean wasAutoCapitalized) {
        final Language language = mLanguage;
        if (language != null && WordUtils.isLearnableWord(word)) {
            final String prev = WordUtils.isLearnableWord(previousWord) ? previousWord : null;
            write(() -> language.mLearnedWords.addWord(prev, word, wasAutoCapitalized));
        }
    }

    /** @see LearnedWords#unlearnWord(String, String) */
    public void unlearn(@Nullable final String previousWord, final String word) {
        final Language language = mLanguage;
        if (language != null && WordUtils.isLearnableWord(word)) {
            write(() -> language.mLearnedWords.unlearnWord(previousWord, word));
        }
    }

    /**
     * Stops suggesting a word.
     * @param onRemoved called on the main thread when it won't be suggested any more
     */
    public void removeSuggestion(final String word, final Runnable onRemoved) {
        final Language language = mLanguage;
        if (language != null) {
            write(() -> language.mLearnedWords.removeWord(word));
            sExecutor.execute(() -> new Handler(Looper.getMainLooper()).post(onRemoved));
        }
    }

    /** Forgets everything that was learned from typing, in all languages. */
    public static void clearLearnedWords(final Context context) {
        final Context appContext = context.getApplicationContext();
        write(() -> WordDatabase.getAll(appContext).forEach(WordDatabase::clearLearnedWords));
    }

    /** Suggests the words that were removed from the suggestions again, in all languages. */
    public static void restoreRemovedWords(final Context context) {
        final Context appContext = context.getApplicationContext();
        write(() -> WordDatabase.getAll(appContext).forEach(WordDatabase::restoreRemovedWords));
    }

    /** Writing is best effort, a failed write must never disturb typing. */
    private static void write(final Runnable action) {
        sExecutor.execute(() -> {
            try {
                action.run();
            } catch (final SQLException e) {
                Log.e(TAG, "Cannot store words", e);
            }
        });
    }

    /** Called on the main thread. */
    public interface WordlistCallback extends WordlistImporter.ProgressListener {
        /** Called with either a result or an exception. */
        void onWordlistLoaded(@Nullable WordlistImporter.Result result, @Nullable Exception e);
    }

    /** Loads a word list in the background, replacing the current one for its locale. */
    public static void loadWordlist(final Context context,
            final WordlistImporter.StreamOpener opener, final WordlistCallback callback) {
        final Context appContext = context.getApplicationContext();
        final Handler mainHandler = new Handler(Looper.getMainLooper());
        sExecutor.execute(() -> {
            try {
                final WordlistImporter.Result result = WordlistImporter.load(appContext, opener,
                        percent -> mainHandler.post(() -> callback.onProgress(percent)));
                mainHandler.post(() -> callback.onWordlistLoaded(result, null));
            } catch (final IOException | RuntimeException e) {
                Log.e(TAG, "Cannot load the word list", e);
                mainHandler.post(() -> callback.onWordlistLoaded(null, e));
            }
        });
    }

    /**
     * Deletes word lists in the background, but keeps what was learned from typing.
     * @param onDeleted called on the main thread
     */
    public static void deleteWordlists(final Context context, final Collection<Locale> locales,
            final Runnable onDeleted) {
        final Context appContext = context.getApplicationContext();
        for (final Locale locale : locales) {
            write(() -> WordDatabase.getInstance(appContext, locale).deleteWordlist());
        }
        sExecutor.execute(() -> new Handler(Looper.getMainLooper()).post(onDeleted));
    }

    /**
     * Finds out which word lists have been loaded.
     * @param callback called on the main thread with the number of words for each locale
     */
    public static void getWordlists(final Context context,
            final Consumer<Map<Locale, Integer>> callback) {
        final Context appContext = context.getApplicationContext();
        final Handler mainHandler = new Handler(Looper.getMainLooper());
        sExecutor.execute(() -> {
            final LinkedHashMap<Locale, Integer> wordlists = new LinkedHashMap<>();
            for (final WordDatabase database : WordDatabase.getAll(appContext)) {
                final int size = database.getWordlistSize();
                if (size > 0) {
                    wordlists.put(database.mLocale, size);
                }
            }
            mainHandler.post(() -> callback.accept(wordlists));
        });
    }

    /** Waits until everything that was requested so far has been done. */
    @UsedForTesting
    public static void waitForBackgroundTasks(final long timeout, final TimeUnit unit)
            throws Exception {
        sExecutor.submit(() -> {}).get(timeout, unit);
    }
}
