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

package com.android.inputmethod.latin.settings;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.preference.PreferenceManager;
import android.widget.Toast;

import com.android.inputmethod.latin.R;
import com.android.inputmethod.latin.utils.DialogUtils;
import com.android.inputmethod.latin.words.WordSuggestions;

import javax.annotation.Nullable;

/**
 * Explains that the keyboard comes without word lists, and how to download and load one. Only
 * shown when suggestions are turned on and no word list has been loaded.
 */
public final class WordlistIntroDialog {
    private static final String PREF_INTRO_ANSWERED = "wordlist_intro_answered";

    private final Activity mActivity;
    private final Runnable mOnLoad;
    @Nullable
    private AlertDialog mDialog;

    /** @param onLoad lets the user choose the file to load */
    public WordlistIntroDialog(final Activity activity, final Runnable onLoad) {
        mActivity = activity;
        mOnLoad = onLoad;
    }

    /** Shows the dialog if it is needed and the user has not closed it before. */
    public void showFirstTime() {
        if (!getPrefs().getBoolean(PREF_INTRO_ANSWERED, false)) {
            showIfNeeded();
        }
    }

    /** Shows the dialog if it is needed. */
    public void showIfNeeded() {
        WordSuggestions.getWordlists(mActivity, wordlists -> {
            final boolean showsSuggestions =
                    getPrefs().getBoolean(Settings.PREF_SHOW_SUGGESTIONS, true);
            if (wordlists.isEmpty() && showsSuggestions && mDialog == null
                    && !mActivity.isFinishing() && !mActivity.isDestroyed()) {
                show();
            }
        });
    }

    private void show() {
        final AlertDialog dialog = new AlertDialog.Builder(
                DialogUtils.getPlatformDialogThemeContext(mActivity))
                .setTitle(R.string.wordlist_intro_title)
                .setView(R.layout.wordlist_intro_dialog)
                .setOnCancelListener(di -> close())
                .show();
        mDialog = dialog;
        // Stays open, so that the next step is there when the user comes back from the browser.
        dialog.findViewById(R.id.wordlist_download).setOnClickListener(
                view -> openUrl(mActivity, R.string.wordlists_url));
        dialog.findViewById(R.id.wordlist_load).setOnClickListener(view -> {
            close();
            mOnLoad.run();
        });
        dialog.findViewById(R.id.wordlist_later).setOnClickListener(view -> close());
    }

    private void close() {
        getPrefs().edit().putBoolean(PREF_INTRO_ANSWERED, true).apply();
        dismiss();
    }

    /** Has to be called when the activity is destroyed. The dialog comes back after a rotation. */
    public void dismiss() {
        if (mDialog != null) {
            mDialog.dismiss();
            mDialog = null;
        }
    }

    private SharedPreferences getPrefs() {
        return PreferenceManager.getDefaultSharedPreferences(mActivity);
    }

    static void openUrl(final Context context, final int urlResId) {
        final String url = context.getString(urlResId);
        try {
            context.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (final ActivityNotFoundException e) {
            // There is no browser.
            Toast.makeText(context, url, Toast.LENGTH_LONG).show();
        }
    }
}
