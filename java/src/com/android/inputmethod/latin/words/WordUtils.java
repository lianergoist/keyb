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

import java.util.Locale;

final class WordUtils {
    private static final int MAX_WORD_LENGTH = 48;

    private WordUtils() {
        // This utility class is not publicly instantiable.
    }

    /** Words are looked up case-insensitively. */
    static String normalize(final String word) {
        return word.toLowerCase(Locale.ROOT);
    }

    static boolean isValidWord(final String word) {
        return word != null && !word.trim().isEmpty() && word.length() <= MAX_WORD_LENGTH;
    }

    /**
     * Only words made of letters are learned, never numbers or codes.
     */
    static boolean isLearnableWord(final String word) {
        return isValidWord(word) && word.codePoints().anyMatch(Character::isLetter)
                && word.codePoints().allMatch(WordUtils::isWordCharacter);
    }

    private static boolean isWordCharacter(final int codePoint) {
        if (Character.isLetter(codePoint) || codePoint == '\'' || codePoint == '\u2019') {
            return true;
        }
        // Vowel signs and the like, which many scripts write words with.
        final int type = Character.getType(codePoint);
        return type == Character.NON_SPACING_MARK || type == Character.COMBINING_SPACING_MARK
                || codePoint == '\u200C' /* ZWNJ */ || codePoint == '\u200D' /* ZWJ */;
    }
}
