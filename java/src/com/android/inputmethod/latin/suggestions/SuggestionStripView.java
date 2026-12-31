/*
 * Copyright (C) 2011 The Android Open Source Project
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

import android.app.KeyguardManager;
import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.drawable.Drawable;
import androidx.core.view.ViewCompat;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.View.OnClickListener;
import android.view.View.OnLongClickListener;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityEvent;
import android.widget.ImageButton;
import android.widget.RelativeLayout;
import android.widget.TextView;

import com.android.inputmethod.keyboard.Keyboard;
import com.android.inputmethod.latin.AudioAndHapticFeedbackManager;
import com.android.inputmethod.latin.R;
import com.android.inputmethod.latin.SuggestedWords;
import com.android.inputmethod.latin.SuggestedWords.SuggestedWordInfo;
import com.android.inputmethod.latin.common.Constants;
import com.android.inputmethod.latin.settings.Settings;
import com.android.inputmethod.latin.settings.SettingsValues;

import java.util.ArrayList;

import javax.annotation.Nullable;

public final class SuggestionStripView extends RelativeLayout implements OnClickListener,
        OnLongClickListener {
    public interface Listener {
        public void pickSuggestionManually(SuggestedWordInfo word);
        public void onLongPressSuggestion(SuggestedWordInfo word);
        public void onSettingsKeyClicked();
        public void onCodeInput(int primaryCode, int x, int y, boolean isKeyRepeat);
        public boolean onCustomRequest(int requestCode);
    }

    private final ViewGroup mSuggestionsStrip;
    private final ImageButton mVoiceKey;
    private final ImageButton mLanguageKey;
    private final ImageButton mSettingsKey;

    private final ArrayList<TextView> mWordViews = new ArrayList<>();

    Listener mListener;
    private SuggestedWords mSuggestedWords = SuggestedWords.getEmptyInstance();

    private final SuggestionStripLayoutHelper mLayoutHelper;

    /**
     * Construct a {@link SuggestionStripView} for showing suggestions to be picked by the user.
     * @param context
     * @param attrs
     */
    public SuggestionStripView(final Context context, final AttributeSet attrs) {
        this(context, attrs, R.attr.suggestionStripViewStyle);
    }

    public SuggestionStripView(final Context context, final AttributeSet attrs,
            final int defStyle) {
        super(context, attrs, defStyle);

        final LayoutInflater inflater = LayoutInflater.from(context);
        inflater.inflate(R.layout.suggestions_strip, this);

        mSuggestionsStrip = (ViewGroup)findViewById(R.id.suggestions_strip);
        mVoiceKey = (ImageButton)findViewById(R.id.suggestions_strip_voice_key);
        mLanguageKey = (ImageButton)findViewById(R.id.suggestions_strip_language_key);
        mSettingsKey = (ImageButton)findViewById(R.id.suggestions_strip_settings_key);

        for (int pos = 0; pos < SuggestedWords.MAX_SUGGESTIONS; pos++) {
            final TextView word = new TextView(context, null, R.attr.suggestionWordStyle);
            word.setContentDescription(getResources().getString(R.string.spoken_empty_suggestion));
            word.setOnClickListener(this);
            word.setOnLongClickListener(this);
            mWordViews.add(word);
        }

        mLayoutHelper = new SuggestionStripLayoutHelper(
                context, attrs, defStyle, mWordViews);

        final TypedArray keyboardAttr = context.obtainStyledAttributes(attrs,
                R.styleable.Keyboard, defStyle, R.style.SuggestionStripView);
        final Drawable iconVoice = keyboardAttr.getDrawable(R.styleable.Keyboard_iconShortcutKey);
        final Drawable iconLanguage =
                keyboardAttr.getDrawable(R.styleable.Keyboard_iconLanguageSwitchKey);
        final Drawable iconSettings =
                keyboardAttr.getDrawable(R.styleable.Keyboard_iconSettingsKey);
        keyboardAttr.recycle();
        mVoiceKey.setImageDrawable(iconVoice);
        mVoiceKey.setOnClickListener(this);
        mLanguageKey.setImageDrawable(iconLanguage);
        mLanguageKey.setOnClickListener(this);
        mLanguageKey.setOnLongClickListener(this);
        mSettingsKey.setImageDrawable(iconSettings);
        mSettingsKey.setOnClickListener(this);
    }

    /**
     * A connection back to the input method.
     * @param listener
     */
    public void setListener(final Listener listener) {
        mListener = listener;
    }

    public void updateKeys(final boolean showsLanguageKey) {
        final SettingsValues currentSettingsValues = Settings.getInstance().getCurrent();
        mVoiceKey.setVisibility(currentSettingsValues.mShowsVoiceInputKey ? VISIBLE : GONE);
        mLanguageKey.setVisibility(showsLanguageKey ? VISIBLE : GONE);
        // The settings can't be opened from the lock screen.
        mSettingsKey.setVisibility(getContext().getSystemService(KeyguardManager.class)
                .isDeviceLocked() ? GONE : VISIBLE);
    }

    public void setSuggestions(final SuggestedWords suggestedWords, final boolean isRtlLanguage) {
        clear();
        final int layoutDirection = isRtlLanguage ? ViewCompat.LAYOUT_DIRECTION_RTL
                : ViewCompat.LAYOUT_DIRECTION_LTR;
        ViewCompat.setLayoutDirection(this, layoutDirection);
        ViewCompat.setLayoutDirection(mSuggestionsStrip, layoutDirection);
        mSuggestedWords = suggestedWords;
        mLayoutHelper.layout(getContext(), mSuggestedWords, mSuggestionsStrip);
    }

    public void clear() {
        mSuggestionsStrip.removeAllViews();
    }

    @Override
    public boolean onLongClick(final View view) {
        if (view == mLanguageKey) {
            AudioAndHapticFeedbackManager.getInstance().performHapticAndAudioFeedback(
                    Constants.NOT_A_CODE, this);
            return mListener.onCustomRequest(Constants.CUSTOM_CODE_SHOW_INPUT_METHOD_PICKER);
        }
        final SuggestedWordInfo wordInfo = getSuggestionShownIn(view);
        if (wordInfo == null || !(wordInfo.isKindOf(SuggestedWordInfo.KIND_COMPLETION)
                || wordInfo.isKindOf(SuggestedWordInfo.KIND_PREDICTION))) {
            return false;
        }
        AudioAndHapticFeedbackManager.getInstance().performHapticAndAudioFeedback(
                Constants.NOT_A_CODE, this);
        mListener.onLongPressSuggestion(wordInfo);
        return true;
    }

    @Override
    public boolean dispatchPopulateAccessibilityEvent(final AccessibilityEvent event) {
        // Don't populate accessibility event with suggested words and voice key.
        return true;
    }

    @Override
    public boolean onTouchEvent(final MotionEvent me) {
        // Touches beside the suggestions must not reach the app behind the keyboard.
        return true;
    }

    @Override
    public void onClick(final View view) {
        AudioAndHapticFeedbackManager.getInstance().performHapticAndAudioFeedback(
                Constants.CODE_UNSPECIFIED, this);
        if (view == mVoiceKey) {
            mListener.onCodeInput(Constants.CODE_SHORTCUT,
                    Constants.SUGGESTION_STRIP_COORDINATE, Constants.SUGGESTION_STRIP_COORDINATE,
                    false /* isKeyRepeat */);
            return;
        }

        if (view == mLanguageKey) {
            mListener.onCodeInput(Constants.CODE_LANGUAGE_SWITCH,
                    Constants.SUGGESTION_STRIP_COORDINATE, Constants.SUGGESTION_STRIP_COORDINATE,
                    false /* isKeyRepeat */);
            return;
        }

        if (view == mSettingsKey) {
            mListener.onSettingsKeyClicked();
            return;
        }

        final SuggestedWordInfo wordInfo = getSuggestionShownIn(view);
        if (wordInfo != null) {
            mListener.pickSuggestionManually(wordInfo);
        }
    }

    @Nullable
    private SuggestedWordInfo getSuggestionShownIn(final View wordView) {
        // {@link Integer} tag is set at
        // {@link SuggestionStripLayoutHelper#setupWordViews(SuggestedWords,int)} and
        // {@link SuggestionStripLayoutHelper#layoutPunctuations(PunctuationSuggestions,ViewGroup)}
        final Object tag = wordView.getTag();
        if (!(tag instanceof Integer) || (Integer)tag >= mSuggestedWords.size()) {
            return null;
        }
        return mSuggestedWords.getInfo((Integer)tag);
    }
}
