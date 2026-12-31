/*
 * Copyright (C) 2014 The Android Open Source Project
 *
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
 *
 * Modified for Rpix Keyboard.
 */

package com.android.inputmethod.latin.suggestions;

import static junit.framework.TestCase.assertEquals;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import androidx.test.filters.SmallTest;
import androidx.test.runner.AndroidJUnit4;

import com.android.inputmethod.latin.SuggestedWords;

import org.junit.Test;
import org.junit.runner.RunWith;

@SmallTest
@RunWith(AndroidJUnit4.class)
public class SuggestionStripLayoutHelperTests {
    private static void confirmShowTypedWord(final String message, final int inputType) {
        assertFalse(message, SuggestionStripLayoutHelper.shouldOmitTypedWord(inputType));
    }

    @Test
    public void testShouldShowTypedWord() {
        confirmShowTypedWord("no input style",
                SuggestedWords.INPUT_STYLE_NONE);
        confirmShowTypedWord("application specifed",
                SuggestedWords.INPUT_STYLE_APPLICATION_SPECIFIED);
        confirmShowTypedWord("recorrection",
                SuggestedWords.INPUT_STYLE_RECORRECTION);
    }

    @Test
    public void testShouldOmitTypedWordWhileTyping() {
        assertTrue("typing", SuggestionStripLayoutHelper.shouldOmitTypedWord(
                SuggestedWords.INPUT_STYLE_TYPING));
    }

    // Note that this unit test assumes that the number of suggested words in the suggestion strip
    // is 3.
    private static final int POSITION_OMIT = -1;
    private static final int POSITION_LEFT = 0;
    private static final int POSITION_CENTER = 1;
    private static final int POSITION_RIGHT = 2;

    private static void confirmPosition(final int expectedPosition, final int indexInSuggestedWords,
            final boolean omitTypedWord) {
        assertEquals("word " + indexInSuggestedWords + ", omitTypedWord=" + omitTypedWord,
                expectedPosition, SuggestionStripLayoutHelper.getPositionInSuggestionStrip(
                        indexInSuggestedWords, omitTypedWord, POSITION_CENTER));
    }

    @Test
    public void testGetPositionInSuggestionStrip() {
        confirmPosition(POSITION_CENTER, SuggestedWords.INDEX_OF_TYPED_WORD, false);
        confirmPosition(POSITION_LEFT, 1, false);
        confirmPosition(POSITION_RIGHT, 2, false);

        confirmPosition(POSITION_OMIT, SuggestedWords.INDEX_OF_TYPED_WORD, true);
        confirmPosition(POSITION_CENTER, 1, true);
        confirmPosition(POSITION_LEFT, 2, true);
        confirmPosition(POSITION_RIGHT, 3, true);
    }
}
