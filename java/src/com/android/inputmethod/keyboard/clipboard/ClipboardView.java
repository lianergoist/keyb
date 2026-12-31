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

package com.android.inputmethod.keyboard.clipboard;

import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Context;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.android.inputmethod.keyboard.KeyboardActionListener;
import com.android.inputmethod.latin.AudioAndHapticFeedbackManager;
import com.android.inputmethod.latin.R;
import com.android.inputmethod.latin.common.Constants;
import com.android.inputmethod.latin.settings.Settings;
import com.android.inputmethod.latin.utils.ResourceUtils;

import java.util.List;

/**
 * Shows the copied text and the pinned texts in place of the keyboard. Tapping a text inserts it
 * and switches back to the letters.
 */
public final class ClipboardView extends LinearLayout {
    // Long texts are inserted in full, but there is no room to show them.
    private static final int MAX_SHOWN_LENGTH = 300;
    // {@link ClipDescription#EXTRA_IS_SENSITIVE}, which apps can set on any version of Android.
    private static final String EXTRA_IS_SENSITIVE = "android.content.extra.IS_SENSITIVE";

    private final ClipboardManager mClipboardManager;
    private final PinnedClips mPinnedClips;
    private final ClipboardManager.OnPrimaryClipChangedListener mClipChangedListener =
            this::showClips;
    private boolean mIsListening;

    private ViewGroup mClipList;
    private View mEmptyText;
    private TextView mAlphabetKey;

    private KeyboardActionListener mKeyboardActionListener = KeyboardActionListener.EMPTY_LISTENER;

    public ClipboardView(final Context context, final AttributeSet attrs) {
        super(context, attrs);
        mClipboardManager = context.getSystemService(ClipboardManager.class);
        mPinnedClips = new PinnedClips(context);
    }

    @Override
    protected void onFinishInflate() {
        super.onFinishInflate();
        mClipList = findViewById(R.id.clipboard_list);
        mEmptyText = findViewById(R.id.clipboard_empty);
        mAlphabetKey = findViewById(R.id.clipboard_alphabet_key);
        mAlphabetKey.setOnClickListener(view -> {
            performFeedback();
            close();
        });
    }

    @Override
    protected void onMeasure(final int widthMeasureSpec, final int heightMeasureSpec) {
        // As large as the keyboard and the suggestion strip.
        final int width = ResourceUtils.getDefaultKeyboardWidth(getContext());
        final int height = ResourceUtils.getKeyboardHeight(
                getResources(), Settings.getInstance().getCurrent())
                + getResources().getDimensionPixelSize(R.dimen.config_suggestions_strip_height);
        super.onMeasure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
    }

    @Override
    protected void onWindowVisibilityChanged(final int visibility) {
        super.onWindowVisibilityChanged(visibility);
        // The text may have been copied while the keyboard was hidden.
        updateListening();
    }

    public void setKeyboardActionListener(final KeyboardActionListener listener) {
        mKeyboardActionListener = listener;
    }

    public void startClipboard(final String switchToAlphaLabel) {
        mAlphabetKey.setText(switchToAlphaLabel);
        setVisibility(VISIBLE);
        updateListening();
    }

    public void stopClipboard() {
        setVisibility(GONE);
        updateListening();
    }

    private void updateListening() {
        final boolean shouldListen = getVisibility() == VISIBLE
                && getWindowVisibility() == VISIBLE;
        if (shouldListen == mIsListening) {
            return;
        }
        mIsListening = shouldListen;
        if (shouldListen) {
            mClipboardManager.addPrimaryClipChangedListener(mClipChangedListener);
            showClips();
        } else {
            mClipboardManager.removePrimaryClipChangedListener(mClipChangedListener);
            mClipList.removeAllViews();
        }
    }

    private void showClips() {
        mClipList.removeAllViews();
        final List<String> pinnedClips = mPinnedClips.getAll();
        final ClipData clipData = mClipboardManager.getPrimaryClip();
        final String copiedText = getText(clipData);
        if (copiedText != null && !pinnedClips.contains(copiedText)) {
            addClip(copiedText, false /* isPinned */, isSensitive(clipData.getDescription()));
        }
        for (final String clip : pinnedClips) {
            addClip(clip, true /* isPinned */, false /* isSensitive */);
        }
        mEmptyText.setVisibility(mClipList.getChildCount() == 0 ? VISIBLE : GONE);
    }

    private static String getText(final ClipData clipData) {
        if (clipData == null || clipData.getItemCount() == 0) {
            return null;
        }
        final CharSequence text = clipData.getItemAt(0).getText();
        return TextUtils.isEmpty(text) || TextUtils.getTrimmedLength(text) == 0
                ? null : text.toString();
    }

    private static boolean isSensitive(final ClipDescription description) {
        return description != null && description.getExtras() != null
                && description.getExtras().getBoolean(EXTRA_IS_SENSITIVE);
    }

    private void addClip(final String clip, final boolean isPinned, final boolean isSensitive) {
        final View view = LayoutInflater.from(getContext()).inflate(
                R.layout.clipboard_item, mClipList, false);
        final TextView textView = view.findViewById(R.id.clipboard_item_text);
        if (isSensitive) {
            textView.setText(R.string.clipboard_hidden);
        } else {
            textView.setText(clip.length() > MAX_SHOWN_LENGTH
                    ? clip.substring(0, MAX_SHOWN_LENGTH) : clip);
        }
        view.setOnClickListener(v -> {
            performFeedback();
            mKeyboardActionListener.onTextInput(clip);
            close();
        });

        final ImageButton pinButton = view.findViewById(R.id.clipboard_item_pin);
        // Secret texts are not stored.
        pinButton.setVisibility(isSensitive ? GONE : VISIBLE);
        pinButton.setImageResource(isPinned ? R.drawable.ic_clip_pinned : R.drawable.ic_clip_pin);
        pinButton.setContentDescription(getResources().getString(
                isPinned ? R.string.clipboard_unpin : R.string.clipboard_pin));
        pinButton.setOnClickListener(v -> {
            performFeedback();
            if (isPinned) {
                mPinnedClips.remove(clip);
            } else {
                mPinnedClips.add(clip);
            }
            showClips();
        });
        mClipList.addView(view);
    }

    private void close() {
        mKeyboardActionListener.onCodeInput(Constants.CODE_ALPHA_FROM_EMOJI,
                Constants.NOT_A_COORDINATE, Constants.NOT_A_COORDINATE, false /* isKeyRepeat */);
    }

    private void performFeedback() {
        AudioAndHapticFeedbackManager.getInstance().performHapticAndAudioFeedback(
                Constants.CODE_UNSPECIFIED, this);
    }
}
