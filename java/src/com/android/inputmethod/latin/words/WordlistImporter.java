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
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteStatement;

import com.android.inputmethod.latin.common.LocaleUtils;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.zip.GZIPInputStream;

import javax.annotation.Nullable;

/**
 * Loads AOSP word lists in the text ".combined" format, optionally gzipped. The header of the word
 * list tells which language it is for.
 */
public final class WordlistImporter {
    public static final int UNKNOWN_PROGRESS = -1;

    private static final int MAX_FREQUENCY = 255;
    /** Only the most frequent words are kept, so that huge lists stay small and fast. */
    private static final int MAX_IMPORTED_WORDS = 300000;

    public interface StreamOpener {
        InputStream open() throws IOException;

        /** @return the number of bytes in the stream, or 0 if it isn't known */
        default long getSize() {
            return 0;
        }
    }

    public interface ProgressListener {
        /** @param percent 0 to 100, or {@link #UNKNOWN_PROGRESS} */
        void onProgress(int percent);
    }

    public static final class InvalidWordlistException extends IOException {
        InvalidWordlistException() {
            super("Not a word list");
        }
    }

    public static final class Result {
        public final Locale mLocale;
        public final int mWordCount;

        Result(final Locale locale, final int wordCount) {
            mLocale = locale;
            mWordCount = wordCount;
        }
    }

    private WordlistImporter() {
        // This utility class is not publicly instantiable.
    }

    /**
     * Replaces the word list of a language or variant, keeping the learned words. The stream is
     * read twice: once to find the frequency cut-off, once to import. Runs on the calling thread.
     */
    static Result load(final Context context, final StreamOpener opener,
            final ProgressListener listener) throws IOException {
        final Progress progress = new Progress(opener.getSize(), listener);
        final int minFrequency = findMinFrequency(opener, progress);
        progress.startImport();
        try (BufferedReader reader = openWordlist(opener, progress)) {
            final Locale locale = readHeader(reader);
            final WordDatabase database = WordDatabase.getInstance(context, locale);
            final WordDatabase base = WordDatabase.getBase(context, locale);
            final int[] wordCount = new int[1];
            database.<IOException>inTransaction(db -> {
                database.removeWordlist(db);
                if (database != base) {
                    database.copyLearnedWords(db, base);
                }
                final Inserter inserter = new Inserter(db, minFrequency);
                String line;
                while ((line = reader.readLine()) != null) {
                    if (inserter.insertLine(line.trim())) {
                        wordCount[0]++;
                    }
                }
                if (wordCount[0] == 0) {
                    throw new InvalidWordlistException();
                }
                database.setWordlistSize(db, wordCount[0]);
            });
            WordDatabase.onWordlistsChanged();
            return new Result(database.mLocale, wordCount[0]);
        }
    }

    private static int findMinFrequency(final StreamOpener opener, final Progress progress)
            throws IOException {
        final int[] countsByFrequency = new int[MAX_FREQUENCY + 1];
        try (BufferedReader reader = openWordlist(opener, progress)) {
            readHeader(reader);
            String line;
            while ((line = reader.readLine()) != null) {
                final Map<String, String> fields = parseWordLine(line.trim());
                if (fields != null) {
                    countsByFrequency[parseFrequency(fields)]++;
                }
            }
        }
        int kept = 0;
        for (int frequency = MAX_FREQUENCY; frequency > 0; frequency--) {
            kept += countsByFrequency[frequency];
            if (kept > MAX_IMPORTED_WORDS) {
                return frequency + 1;
            }
        }
        return 1;
    }

    private static BufferedReader openWordlist(final StreamOpener opener,
            final Progress progress) throws IOException {
        final InputStream opened = opener.open();
        if (opened == null) {
            throw new IOException("Cannot open the file");
        }
        InputStream stream = new BufferedInputStream(progress.track(opened));
        try {
            stream.mark(2);
            final int magic = stream.read() | (stream.read() << 8);
            stream.reset();
            if (magic == GZIPInputStream.GZIP_MAGIC) {
                stream = new GZIPInputStream(stream);
            }
            return new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
        } catch (final IOException e) {
            stream.close();
            throw e;
        }
    }

    private static Locale readHeader(final BufferedReader reader) throws IOException {
        String line = reader.readLine();
        while (line != null && line.trim().isEmpty()) {
            line = reader.readLine();
        }
        final Map<String, String> header = line == null ? null : parseFields(line.trim());
        final String locale = header == null || !header.containsKey("dictionary")
                ? null : header.get("locale");
        if (locale == null || !locale.matches("[A-Za-z]{2,3}([_-].*)?")) {
            throw new InvalidWordlistException();
        }
        return LocaleUtils.constructLocaleFromString(locale.replace('-', '_'));
    }

    /** Tells how much of the file has been read. */
    private static final class Progress {
        /** Finding the frequency cut-off is much faster than writing to the database. */
        private static final int IMPORT_START_PERCENT = 15;
        private static final int MAX_PERCENT = 100;

        private final long mSize;
        private final ProgressListener mListener;
        private long mBytesRead;
        private int mStartPercent = 0;
        private int mEndPercent = IMPORT_START_PERCENT;
        private int mLastPercent = Integer.MIN_VALUE;

        Progress(final long size, final ProgressListener listener) {
            mSize = size;
            mListener = listener;
            update();
        }

        void startImport() {
            mBytesRead = 0;
            mStartPercent = IMPORT_START_PERCENT;
            mEndPercent = MAX_PERCENT;
            update();
        }

        InputStream track(final InputStream stream) {
            // BufferedInputStream only uses this method to read.
            return new FilterInputStream(stream) {
                @Override
                public int read(final byte[] buffer, final int offset, final int length)
                        throws IOException {
                    final int count = super.read(buffer, offset, length);
                    if (count > 0) {
                        mBytesRead += count;
                        update();
                    }
                    return count;
                }
            };
        }

        private void update() {
            final int percent = mSize <= 0 ? UNKNOWN_PROGRESS : mStartPercent
                    + (int)((mEndPercent - mStartPercent) * Math.min(mBytesRead, mSize) / mSize);
            if (percent != mLastPercent) {
                mLastPercent = percent;
                mListener.onProgress(percent);
            }
        }
    }

    /** Writes the lines to the database. Bigram lines belong to the word line above them. */
    private static final class Inserter {
        private final int mMinFrequency;
        private final SQLiteStatement mInsertWord;
        private final SQLiteStatement mUpdateWord;
        private final SQLiteStatement mInsertBigram;
        private final SQLiteStatement mUpdateBigram;
        @Nullable
        private String mCurrentWord;

        Inserter(final SQLiteDatabase db, final int minFrequency) {
            mMinFrequency = minFrequency;
            // The frequency comes first in all statements, then the key columns.
            mInsertWord = db.compileStatement("INSERT OR IGNORE INTO words"
                    + " (freq, word, word_lower, from_list) VALUES (?, ?, ?, 1)");
            mUpdateWord = db.compileStatement("UPDATE words"
                    + " SET freq = MAX(freq, ?), from_list = 1 WHERE word = ?");
            mInsertBigram = db.compileStatement("INSERT OR IGNORE INTO bigrams"
                    + " (freq, prev, next, next_lower, from_list) VALUES (?, ?, ?, ?, 1)");
            mUpdateBigram = db.compileStatement("UPDATE bigrams"
                    + " SET freq = MAX(freq, ?), from_list = 1 WHERE prev = ? AND next = ?");
        }

        /** @return true if a word was inserted */
        boolean insertLine(final String line) {
            if (line.startsWith("word=")) {
                mCurrentWord = null;
                final Map<String, String> fields = parseWordLine(line);
                final int frequency = fields == null ? 0 : parseFrequency(fields);
                if (frequency < mMinFrequency) {
                    return false;
                }
                final String word = fields.get("word");
                mCurrentWord = word;
                if (execute(mInsertWord, frequency, word, WordUtils.normalize(word)) == 0) {
                    execute(mUpdateWord, frequency, word);
                }
                return true;
            }
            if (line.startsWith("bigram=") && mCurrentWord != null) {
                final Map<String, String> fields = parseFields(line);
                final String next = fields.get("bigram");
                if (WordUtils.isValidWord(next)) {
                    final int frequency = parseFrequency(fields);
                    final String prev = WordUtils.normalize(mCurrentWord);
                    if (execute(mInsertBigram, frequency, prev, next,
                            WordUtils.normalize(next)) == 0) {
                        execute(mUpdateBigram, frequency, prev, next);
                    }
                }
            }
            return false;
        }

        private static int execute(final SQLiteStatement statement, final int frequency,
                final String... keys) {
            statement.bindLong(1, frequency);
            for (int i = 0; i < keys.length; i++) {
                statement.bindString(i + 2, keys[i]);
            }
            return statement.executeUpdateDelete();
        }
    }

    /** @return the fields of the line, or null if it isn't a word that should be suggested */
    @Nullable
    private static Map<String, String> parseWordLine(final String line) {
        if (!line.startsWith("word=")) {
            return null;
        }
        final Map<String, String> fields = parseFields(line);
        final boolean isHidden = "true".equals(fields.get("not_a_word"))
                || "true".equals(fields.get("possibly_offensive"))
                || parseFrequency(fields) == 0;
        return isHidden || !WordUtils.isValidWord(fields.get("word")) ? null : fields;
    }

    private static Map<String, String> parseFields(final String line) {
        final HashMap<String, String> fields = new HashMap<>();
        for (final String field : line.split(",")) {
            final int separator = field.indexOf('=');
            if (separator > 0) {
                fields.put(field.substring(0, separator), field.substring(separator + 1));
            }
        }
        return fields;
    }

    private static int parseFrequency(final Map<String, String> fields) {
        final String value = fields.get("f");
        if ("whitelist".equals(value)) {
            return MAX_FREQUENCY;
        }
        try {
            return value == null ? 0
                    : Math.max(0, Math.min(MAX_FREQUENCY, Integer.parseInt(value)));
        } catch (final NumberFormatException e) {
            return 0;
        }
    }
}
