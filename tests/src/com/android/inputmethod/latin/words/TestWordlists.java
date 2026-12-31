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

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/**
 * Small word lists in databases of their own, so that tests don't touch the words of the user.
 */
public final class TestWordlists {
    private static final String WORDS = " word=the,f=222\n word=this,f=200\n word=thus,f=120\n"
            + " word=Barack,f=100\n  bigram=Obama,f=15\n word=Obama,f=100\n";

    private static boolean sIsLoaded;

    private TestWordlists() {}

    /** Loads English words, also as Thai because that language is written without spaces. */
    public static synchronized void loadOnce(final Context context) throws IOException {
        if (!sIsLoaded) {
            WordDatabase.useEmptyDatabasesForTest(context);
            load(context, "en", WORDS);
            load(context, "th", WORDS);
            sIsLoaded = true;
        }
    }

    static WordlistImporter.Result load(final Context context, final String locale,
            final String words) throws IOException {
        return load(context, "dictionary=main:" + locale + ",locale=" + locale
                + ",description=Test,date=1,version=1\n" + words);
    }

    static WordlistImporter.Result load(final Context context, final String wordlist)
            throws IOException {
        final byte[] bytes = wordlist.getBytes(StandardCharsets.UTF_8);
        return WordlistImporter.load(context, () -> new ByteArrayInputStream(bytes),
                percent -> {});
    }

    public static void clearLearnedWords(final Context context) {
        WordSuggestions.clearLearnedWords(context);
        WordSuggestions.restoreRemovedWords(context);
        waitForBackgroundTasks();
    }

    public static void waitForBackgroundTasks() {
        try {
            WordSuggestions.waitForBackgroundTasks(5, TimeUnit.SECONDS);
        } catch (final Exception e) {
            throw new AssertionError(e);
        }
    }
}
