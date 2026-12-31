/*
 * Copyright (C) 2008 The Android Open Source Project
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

package com.android.inputmethod.latin;

import com.android.inputmethod.latin.SuggestedWords.SuggestedWordInfo;
import com.android.inputmethod.latin.common.Constants;
import com.android.inputmethod.latin.common.StringUtils;
import com.android.inputmethod.latin.words.WordSuggestions;

import java.util.ArrayList;
import java.util.Locale;

/**
 * Provides the suggestions to show for what is being typed, in the form it is being typed.
 */
public final class Suggest {
    private final WordSuggestions mWordSuggestions;

    public Suggest(final WordSuggestions wordSuggestions) {
        mWordSuggestions = wordSuggestions;
    }

    public interface OnGetSuggestedWordsCallback {
        public void onGetSuggestedWords(final SuggestedWords suggestedWords);
    }

    // Retrieves suggestions (typing, recorrection, predictions...)
    // and calls the callback function with the suggestions.
    public void getSuggestedWords(final WordComposer wordComposer, final NgramContext ngramContext,
            final int inputStyleIfNotPrediction, final OnGetSuggestedWordsCallback callback) {
        final String typedWord = wordComposer.getTypedWord();
        final boolean isPrediction = !wordComposer.isComposingWord();
        final int trailingSingleQuotesCount = StringUtils.getTrailingSingleQuotesCount(typedWord);
        final String prefix = typedWord.substring(
                0, typedWord.length() - trailingSingleQuotesCount);
        final boolean isAllUpperCase = wordComposer.isAllUpperCase() && !wordComposer.isResumed();
        final boolean isOnlyFirstCharCapitalized = wordComposer.isOrWillBeOnlyFirstCharCapitalized();
        final Locale locale = mWordSuggestions.getLocale();

        final ArrayList<SuggestedWordInfo> suggestions = new ArrayList<>();
        // There is nothing to complete if only quotes have been typed.
        if (isPrediction || !prefix.isEmpty()) {
            final int kind = isPrediction ? SuggestedWordInfo.KIND_PREDICTION
                    : SuggestedWordInfo.KIND_COMPLETION;
            for (final String word : mWordSuggestions.getSuggestions(
                    ngramContext.getPreviousWord(), prefix, SuggestedWords.MAX_SUGGESTIONS)) {
                suggestions.add(new SuggestedWordInfo(getTransformedWord(word, locale,
                        isAllUpperCase, isOnlyFirstCharCapitalized, trailingSingleQuotesCount),
                        kind));
            }
        }

        final boolean isTypedWordValid = SuggestedWordInfo.removeDups(typedWord, suggestions) >= 0;
        final SuggestedWordInfo typedWordInfo =
                new SuggestedWordInfo(typedWord, SuggestedWordInfo.KIND_TYPED);
        if (!typedWord.isEmpty()) {
            suggestions.add(SuggestedWords.INDEX_OF_TYPED_WORD, typedWordInfo);
        }

        final int inputStyle;
        if (!isPrediction) {
            inputStyle = inputStyleIfNotPrediction;
        } else if (ngramContext.isBeginningOfSentenceContext()) {
            inputStyle = SuggestedWords.INPUT_STYLE_BEGINNING_OF_SENTENCE_PREDICTION;
        } else {
            inputStyle = SuggestedWords.INPUT_STYLE_PREDICTION;
        }
        callback.onGetSuggestedWords(new SuggestedWords(
                suggestions, typedWordInfo, isTypedWordValid, inputStyle));
    }

    /* package for test */ static String getTransformedWord(final String word, final Locale locale,
            final boolean isAllUpperCase, final boolean isOnlyFirstCharCapitalized,
            final int trailingSingleQuotesCount) {
        final StringBuilder sb = new StringBuilder(word.length());
        if (isAllUpperCase) {
            sb.append(word.toUpperCase(locale));
        } else if (isOnlyFirstCharCapitalized) {
            sb.append(StringUtils.capitalizeFirstCodePoint(word, locale));
        } else {
            sb.append(word);
        }
        // Appending quotes is here to help people quote words. However, it's not helpful
        // when they type words with quotes toward the end like "it's" or "didn't", where
        // it's more likely the user missed the last character (or didn't type it yet).
        final int quotesToAppend = trailingSingleQuotesCount
                - (-1 == word.indexOf(Constants.CODE_SINGLE_QUOTE) ? 0 : 1);
        for (int i = quotesToAppend - 1; i >= 0; --i) {
            sb.appendCodePoint(Constants.CODE_SINGLE_QUOTE);
        }
        return sb.toString();
    }
}
