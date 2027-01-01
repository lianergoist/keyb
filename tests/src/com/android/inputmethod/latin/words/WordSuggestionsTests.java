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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodSubtype;

import androidx.test.InstrumentationRegistry;
import androidx.test.filters.SmallTest;
import androidx.test.runner.AndroidJUnit4;

import com.android.inputmethod.latin.RichInputMethodManager;
import com.android.inputmethod.latin.RichInputMethodSubtype;
import com.android.inputmethod.latin.common.LocaleUtils;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.zip.GZIPOutputStream;

@SmallTest
@RunWith(AndroidJUnit4.class)
public class WordSuggestionsTests {
    // Codes for private use, so that these tests don't disturb others that use real languages.
    private static final String LANGUAGE = "qaa";
    private static final String OTHER_LANGUAGE = "qab";
    private static final int LIMIT = 5;

    private final WordSuggestions mWordSuggestions = new WordSuggestions();
    private Context mContext;

    @Before
    public void setUp() throws Exception {
        mContext = InstrumentationRegistry.getTargetContext();
        TestWordlists.loadOnce(mContext);
        mWordSuggestions.setLocale(mContext, new Locale(LANGUAGE));
    }

    @After
    public void tearDown() {
        for (final String language : new String[] { LANGUAGE, OTHER_LANGUAGE }) {
            for (final WordDatabase database
                    : WordDatabase.getAllOfLanguage(mContext, new Locale(language))) {
                database.inTransaction(database::removeWordlist);
                database.clearLearnedWords();
                database.restoreRemovedWords();
            }
        }
        WordDatabase.onWordlistsChanged();
        mWordSuggestions.close();
    }

    private void learn(final String previousWord, final String word, final int times) {
        for (int i = 0; i < times; i++) {
            mWordSuggestions.learn(previousWord, word, false /* wasAutoCapitalized */);
        }
        TestWordlists.waitForBackgroundTasks();
    }

    private void assertSuggestions(final String previousWord, final String prefix,
            final String... expected) {
        assertEquals(Arrays.asList(expected),
                mWordSuggestions.getSuggestions(previousWord, prefix, LIMIT));
    }

    @Test
    public void testCompletionsAreRankedByFrequency() throws Exception {
        final WordlistImporter.Result result = TestWordlists.load(mContext, LANGUAGE,
                " word=hus,f=150\n word=husk,f=170\n word=husar,f=20\n word=Husum,f=30\n"
                        + " word=mus,f=200\n");
        assertEquals(5, result.mWordCount);
        assertEquals(LANGUAGE, result.mLocale.getLanguage());
        assertSuggestions(null, "hu", "husk", "hus", "Husum", "husar");
        assertSuggestions(null, "HU", "husk", "hus", "Husum", "husar");
        assertSuggestions(null, "x");
    }

    @Test
    public void testTypedWordIsOfferedWhenKnown() throws Exception {
        TestWordlists.load(mContext, LANGUAGE, " word=Per,f=10\n word=person,f=100\n"
                + " word=perle,f=90\n word=perron,f=80\n word=periode,f=70\n word=perfekt,f=60\n");
        assertSuggestions(null, "per", "person", "Per", "perle", "perron", "periode");
    }

    @Test
    public void testHiddenWordsAreNotSuggested() throws Exception {
        final WordlistImporter.Result result = TestWordlists.load(mContext, LANGUAGE,
                " word=aa,f=10,not_a_word=true\n word=ab,f=10,possibly_offensive=true\n"
                        + "  bigram=ac,f=10\n word=ac,f=0\n word=ad,f=whitelist\n");
        assertEquals(1, result.mWordCount);
        assertSuggestions(null, "a", "ad");
        assertSuggestions("ab", "");
    }

    @Test
    public void testPairsOfTheWordlist() throws Exception {
        TestWordlists.load(mContext, LANGUAGE, " word=god,f=100\n  bigram=morgen,f=10\n"
                + "  bigram=dag,f=12\n word=morgen,f=100\n word=dag,f=100\n word=mor,f=150\n");
        assertSuggestions("god", "", "dag", "morgen");
        assertSuggestions("God", "mo", "morgen", "mor");
        assertSuggestions(null, "mo", "mor", "morgen");
        assertSuggestions(null, "");
    }

    @Test
    public void testCompressedWordlist() throws Exception {
        final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(bytes)) {
            gzip.write(("dictionary=main:qaa,locale=qaa\n word=\u00e6ble,f=9\n")
                    .getBytes(StandardCharsets.UTF_8));
        }
        assertEquals(1, WordlistImporter.load(mContext,
                () -> new ByteArrayInputStream(bytes.toByteArray()), percent -> {}).mWordCount);
        assertSuggestions(null, "\u00c6", "\u00e6ble");
    }

    @Test
    public void testProgress() throws Exception {
        final StringBuilder wordlist = new StringBuilder("dictionary=main:qaa,locale=qaa\n");
        for (int i = 0; i < 5000; i++) {
            wordlist.append(" word=").append((char)('a' + i % 26)).append((char)('a' + i / 26 % 26))
                    .append((char)('a' + i / 676)).append(",f=100\n");
        }
        final byte[] bytes = wordlist.toString().getBytes(StandardCharsets.UTF_8);
        final List<Integer> progress = new ArrayList<>();
        WordlistImporter.load(mContext, new WordlistImporter.StreamOpener() {
            @Override
            public InputStream open() {
                return new ByteArrayInputStream(bytes);
            }

            @Override
            public long getSize() {
                return bytes.length;
            }
        }, progress::add);
        final List<Integer> sorted = new ArrayList<>(progress);
        Collections.sort(sorted);
        assertEquals(sorted, progress);
        assertEquals(0, (int)progress.get(0));
        assertTrue(progress.size() > 5);
        assertEquals(100, (int)progress.get(progress.size() - 1));

        progress.clear();
        WordlistImporter.load(mContext, () -> new ByteArrayInputStream(bytes), progress::add);
        assertEquals(Collections.singletonList(WordlistImporter.UNKNOWN_PROGRESS), progress);
    }

    @Test
    public void testInvalidWordlistKeepsTheCurrentOne() throws Exception {
        TestWordlists.load(mContext, LANGUAGE, " word=hus,f=150\n");
        for (final String invalid : new String[] { "", "hello", "word=a,f=1",
                "dictionary=main:qaa,locale=qaa\n", "dictionary=x,locale=../a\n word=a,f=1" }) {
            assertThrows(WordlistImporter.InvalidWordlistException.class,
                    () -> TestWordlists.load(mContext, invalid));
        }
        assertSuggestions(null, "h", "hus");
    }

    @Test
    public void testFailureWhileLoadingKeepsTheCurrentWordlist() throws Exception {
        TestWordlists.load(mContext, LANGUAGE, " word=hus,f=150\n");
        final int[] opened = new int[1];
        assertThrows(IOException.class, () -> WordlistImporter.load(mContext, () -> {
            final byte[] bytes = "dictionary=main:qaa,locale=qaa\n word=mus,f=1\n".getBytes();
            final InputStream stream = new ByteArrayInputStream(bytes);
            return opened[0]++ == 0 ? stream : new FilterInputStream(stream) {
                @Override
                public int read(final byte[] b, final int off, final int len) throws IOException {
                    final int count = super.read(b, off, len);
                    if (count < 0) {
                        throw new IOException("test");
                    }
                    return count;
                }
            };
        }, percent -> {}));
        assertSuggestions(null, "h", "hus");
        assertSuggestions(null, "m");
    }

    @Test
    public void testNewWordlistReplacesOldButKeepsLearnedWords() throws Exception {
        TestWordlists.load(mContext, LANGUAGE, " word=hus,f=150\n word=havn,f=150\n");
        learn(null, "hybel", 2);
        TestWordlists.load(mContext, LANGUAGE, " word=hest,f=150\n");
        assertSuggestions(null, "h", "hest", "hybel");
    }

    @Test
    public void testWordsAreSuggestedWhenTypedTwice() {
        learn("min", "hybel", 1);
        assertSuggestions(null, "hy");
        assertSuggestions("min", "");
        learn("min", "hybel", 1);
        assertSuggestions(null, "hy", "hybel");
        assertSuggestions("min", "", "hybel");
    }

    @Test
    public void testOnlyWordsAreLearned() {
        for (final String word : new String[] { "1234", "a1b2", "--", "x_y",
                String.join("", Collections.nCopies(49, "a")) }) {
            learn(null, word, 2);
            assertSuggestions(null, word.substring(0, 1));
        }
        learn(null, "\u0939\u093f\u0928\u094d\u0926\u0940", 2);
        assertSuggestions(null, "\u0939\u093f", "\u0939\u093f\u0928\u094d\u0926\u0940");
    }

    @Test
    public void testCapitalizedWords() {
        // At the start of a sentence it was the keyboard that made the letter a capital.
        for (int i = 0; i < 2; i++) {
            mWordSuggestions.learn(null, "Hybel", true /* wasAutoCapitalized */);
        }
        learn(null, "Hygum", 3);
        learn(null, "HYT", 2);
        assertSuggestions(null, "hy", "Hygum", "HYT", "hybel");
    }

    @Test
    public void testUnlearn() throws Exception {
        TestWordlists.load(mContext, LANGUAGE, " word=hus,f=150\n");
        learn("min", "hybel", 2);
        learn("min", "hus", 2);
        mWordSuggestions.unlearn("min", "Hybel");
        mWordSuggestions.unlearn("min", "hus");
        mWordSuggestions.unlearn(null, "unknown");
        TestWordlists.waitForBackgroundTasks();
        assertSuggestions(null, "h", "hus");
        assertSuggestions("min", "");
    }

    @Test
    public void testRemovedWordsAreNotSuggested() throws Exception {
        TestWordlists.load(mContext, LANGUAGE,
                " word=god,f=9\n  bigram=hest,f=9\n word=hest,f=9\n word=hus,f=8\n");
        mWordSuggestions.removeSuggestion("Hest", () -> {});
        TestWordlists.waitForBackgroundTasks();
        assertSuggestions(null, "h", "hus");
        assertSuggestions(null, "hest");
        assertSuggestions("god", "");
        learn(null, "hest", 2);
        assertSuggestions(null, "h", "hus");
        WordSuggestions.clearLearnedWords(mContext);
        TestWordlists.waitForBackgroundTasks();
        assertSuggestions(null, "h", "hus");
        WordSuggestions.restoreRemovedWords(mContext);
        TestWordlists.waitForBackgroundTasks();
        assertSuggestions(null, "h", "hest", "hus");
    }

    @Test
    public void testClearLearnedWords() throws Exception {
        TestWordlists.load(mContext, LANGUAGE, " word=hus,f=100\n word=hest,f=105\n");
        learn("min", "hus", 2);
        learn("min", "hybel", 2);
        assertSuggestions(null, "h", "hus", "hest", "hybel");
        WordSuggestions.clearLearnedWords(mContext);
        TestWordlists.waitForBackgroundTasks();
        assertSuggestions(null, "h", "hest", "hus");
        assertSuggestions("min", "");
    }

    @Test
    public void testVariantsHaveTheirOwnWordlists() throws Exception {
        assertEquals(new Locale(LANGUAGE, "GB"), TestWordlists.load(
                mContext, LANGUAGE + "_GB", " word=colour,f=100\n").mLocale);
        // Any variant is better than none.
        assertSuggestions(null, "co", "colour");
        TestWordlists.load(mContext, LANGUAGE + "-US", " word=color,f=100\n");
        TestWordlists.load(mContext, LANGUAGE, " word=cowl,f=100\n");
        assertSuggestions(null, "co", "cowl");
        mWordSuggestions.setLocale(mContext, new Locale(LANGUAGE, "GB"));
        assertSuggestions(null, "co", "colour");
        mWordSuggestions.setLocale(mContext, new Locale(LANGUAGE, "US"));
        assertSuggestions(null, "co", "color");
        mWordSuggestions.setLocale(mContext, new Locale(LANGUAGE, "IN"));
        assertSuggestions(null, "co", "cowl");
    }

    @Test
    public void testVariantsShareLearnedWords() throws Exception {
        TestWordlists.load(mContext, LANGUAGE, " word=hat,f=100\n word=hen,f=90\n");
        learn("min", "hybel", 2);
        mWordSuggestions.removeSuggestion("hen", () -> {});
        TestWordlists.waitForBackgroundTasks();
        mWordSuggestions.setLocale(mContext, new Locale(LANGUAGE, "GB"));
        // Is used at once, and has what was learned before it was loaded.
        TestWordlists.load(mContext, LANGUAGE + "_GB", " word=hut,f=100\n word=hen,f=90\n");
        assertSuggestions(null, "h", "hut", "hybel");
        assertSuggestions("min", "", "hybel");

        learn(null, "hytte", 3);
        mWordSuggestions.unlearn("min", "hybel");
        TestWordlists.waitForBackgroundTasks();
        assertSuggestions(null, "h", "hut", "hytte");
        mWordSuggestions.setLocale(mContext, new Locale(LANGUAGE));
        assertSuggestions(null, "h", "hat", "hytte");

        // Loading it again doesn't count the learned words twice.
        TestWordlists.load(mContext, LANGUAGE + "_GB", " word=hyt,f=25\n");
        mWordSuggestions.setLocale(mContext, new Locale(LANGUAGE, "GB"));
        assertSuggestions(null, "h", "hytte", "hyt");
        WordSuggestions.clearLearnedWords(mContext);
        TestWordlists.waitForBackgroundTasks();
        assertSuggestions(null, "h", "hyt");
    }

    @Test
    public void testDeletedWordlist() throws Exception {
        final Locale variant = new Locale(LANGUAGE, "GB");
        final StringBuilder words = new StringBuilder(" word=hut,f=200\n");
        for (int i = 0; i < 17576; i++) {
            words.append(" word=x").append((char)('a' + i % 26)).append((char)('a' + i / 26 % 26))
                    .append((char)('a' + i / 676)).append(",f=100\n");
        }
        TestWordlists.load(mContext, LANGUAGE, " word=hat,f=100\n");
        TestWordlists.load(mContext, LANGUAGE + "_GB", words.toString());
        mWordSuggestions.setLocale(mContext, variant);
        learn(null, "hybel", 2);
        assertSuggestions(null, "h", "hut", "hybel");

        final File file = mContext.getDatabasePath(
                WordDatabase.getInstance(mContext, variant).getDatabaseName());
        final CountDownLatch deleted = new CountDownLatch(1);
        WordSuggestions.deleteWordlists(
                mContext, Collections.singleton(variant), deleted::countDown);
        assertTrue(deleted.await(10, TimeUnit.SECONDS));
        assertTrue("size " + file.length(), file.length() < 100000);
        assertSuggestions(null, "h", "hat", "hybel");

        WordSuggestions.deleteWordlists(
                mContext, Collections.singleton(new Locale(LANGUAGE)), () -> {});
        TestWordlists.waitForBackgroundTasks();
        assertSuggestions(null, "h", "hybel");
    }

    @Test
    public void testAllKeyboardsFindTheirWordlist() {
        RichInputMethodManager.init(mContext);
        final InputMethodInfo imi =
                RichInputMethodManager.getInstance().getInputMethodInfoOfThisIme();
        for (int i = 0; i < imi.getSubtypeCount(); i++) {
            final InputMethodSubtype subtype = imi.getSubtypeAt(i);
            assertSame(subtype.getLocale(),
                    WordDatabase.getInstance(mContext,
                            LocaleUtils.constructLocaleFromString(subtype.getLocale())),
                    WordDatabase.getInstance(mContext,
                            new RichInputMethodSubtype(subtype).getLocale()));
        }
        assertSame(WordDatabase.getInstance(mContext, new Locale("tl")),
                WordDatabase.getInstance(mContext, new Locale("fil")));
    }

    @Test
    public void testInvalidCountryIsIgnored() throws Exception {
        assertEquals(new Locale(LANGUAGE), TestWordlists.load(
                mContext, LANGUAGE + "_../../x", " word=hus,f=100\n").mLocale);
        assertSuggestions(null, "h", "hus");
    }

    @Test
    public void testLanguagesAreSeparate() throws Exception {
        TestWordlists.load(mContext, OTHER_LANGUAGE, " word=house,f=100\n");
        learn(null, "hybel", 2);
        mWordSuggestions.setLocale(mContext, new Locale(OTHER_LANGUAGE, "GB"));
        assertSuggestions(null, "h", "house");
        final List<String> words = mWordSuggestions.getSuggestions(null, "hy", LIMIT);
        assertEquals(Collections.emptyList(), words);
    }
}
