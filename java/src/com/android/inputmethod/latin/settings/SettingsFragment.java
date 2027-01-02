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

package com.android.inputmethod.latin.settings;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.SharedPreferences.OnSharedPreferenceChangeListener;
import android.content.res.Resources;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.preference.Preference;
import android.preference.PreferenceGroup;
import android.preference.PreferenceScreen;
import android.provider.OpenableColumns;
import android.provider.Settings.Secure;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.widget.Toast;

import com.android.inputmethod.latin.AudioAndHapticFeedbackManager;
import com.android.inputmethod.latin.EmailAddresses;
import com.android.inputmethod.latin.R;
import com.android.inputmethod.latin.RichInputMethodManager;
import com.android.inputmethod.latin.userdictionary.UserDictionaryList;
import com.android.inputmethod.latin.utils.ApplicationUtils;
import com.android.inputmethod.latin.utils.FeedbackUtils;
import com.android.inputmethod.latin.utils.SubtypeLocaleUtils;
import com.android.inputmethod.latin.words.WordSuggestions;
import com.android.inputmethod.latin.words.WordlistImporter;
import com.android.inputmethodcommon.InputMethodSettingsFragment;

import java.io.IOException;
import java.io.InputStream;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import javax.annotation.Nullable;

/**
 * The settings screen of the keyboard.
 */
public final class SettingsFragment extends InputMethodSettingsFragment
        implements OnSharedPreferenceChangeListener {
    // We don't care about menu grouping.
    private static final int NO_MENU_GROUP = Menu.NONE;
    // The first menu item id and order.
    private static final int MENU_ABOUT = Menu.FIRST;
    // The second menu item id and order.
    private static final int MENU_HELP_AND_FEEDBACK = Menu.FIRST + 1;
    private static final int REQUEST_PICK_WORDLIST = 1;

    private static final int NOT_LOADING = Integer.MIN_VALUE;
    // A word list keeps loading when this screen is closed or rotated, so that the next screen has
    // to know about it. Only used on the main thread.
    private static int sWordlistProgress = NOT_LOADING;
    @Nullable
    private static SettingsFragment sStartedFragment;

    @Nullable
    private ProgressDialog mProgressDialog;

    private WordlistIntroDialog mWordlistIntroDialog;
    private Preference mVoiceInputKeyPreference;
    private PreferenceGroup mVoiceInputKeyParent;
    private Preference mWordlistPreference;
    // The number of words in each loaded word list.
    private Map<Locale, Integer> mWordlists = Collections.emptyMap();
    private PreferenceGroup mSuggestionsParent;
    // The options that only matter when suggestions are shown.
    private final List<Preference> mSuggestionsPreferences = new ArrayList<>();

    @Override
    public void onCreate(final Bundle icicle) {
        super.onCreate(icicle);
        setHasOptionsMenu(true);
        setInputMethodSettingsCategoryTitle(R.string.language_selection_title);
        setSubtypeEnablerTitle(R.string.select_language);
        addPreferencesFromResource(R.xml.prefs);
        final PreferenceScreen preferenceScreen = getPreferenceScreen();
        preferenceScreen.setTitle(
                ApplicationUtils.getActivityTitleResId(getActivity(), SettingsActivity.class));

        // When we are called from the Settings application but we are not already running, some
        // singleton and utility classes may not have been initialized.  We have to call
        // initialization method of these classes here. See {@link LatinIME#onCreate()}.
        final Context context = getActivity();
        RichInputMethodManager.init(context);
        AudioAndHapticFeedbackManager.init(context);

        final Resources res = getResources();
        mVoiceInputKeyPreference = findPreference(Settings.PREF_VOICE_INPUT_KEY);
        mVoiceInputKeyParent = mVoiceInputKeyPreference.getParent();
        if (!AudioAndHapticFeedbackManager.getInstance().hasVibrator()) {
            removePreference(Settings.PREF_VIBRATE_ON);
        }
        if (!Settings.readFromBuildConfigIfToShowKeyPreviewPopupOption(res)) {
            removePreference(Settings.PREF_POPUP_ON);
        }
        setupKeyboardHeight();
        setupPersonalDictionary();
        setupWordlist();
        mWordlistIntroDialog = new WordlistIntroDialog(getActivity(), this::pickWordlistFile);
        setupClearLearnedWords();
        setupSuggestionsPreferences();
        setupPrivacyPolicy();
        getPreferenceManager().getSharedPreferences()
                .registerOnSharedPreferenceChangeListener(this);
        if (icicle == null && getActivity().getIntent().getBooleanExtra(
                SettingsActivity.EXTRA_LOAD_WORDLIST, false)) {
            pickWordlistFile();
        }
    }

    @Override
    public void onStart() {
        super.onStart();
        sStartedFragment = this;
        showWordlistProgress();
        updateVoiceInputKeyPreference();
        // The personal dictionary changes it.
        getActivity().getActionBar().setTitle(getPreferenceScreen().getTitle());
    }

    /**
     * Shows the option only if there is a voice input method to switch to. It may have been turned
     * on or off in the system settings since the last time.
     */
    private void updateVoiceInputKeyPreference() {
        final RichInputMethodManager richImm = RichInputMethodManager.getInstance();
        richImm.refreshSubtypeCaches();
        if (richImm.isShortcutImeReady()) {
            mVoiceInputKeyParent.addPreference(mVoiceInputKeyPreference);
        } else {
            mVoiceInputKeyParent.removePreference(mVoiceInputKeyPreference);
        }
    }

    @Override
    public void onStop() {
        if (sStartedFragment == this) {
            sStartedFragment = null;
        }
        dismissProgressDialog();
        super.onStop();
    }

    @Override
    public void onDestroy() {
        mWordlistIntroDialog.dismiss();
        getPreferenceManager().getSharedPreferences()
                .unregisterOnSharedPreferenceChangeListener(this);
        super.onDestroy();
    }

    @Override
    public void onSharedPreferenceChanged(final SharedPreferences prefs, final String key) {
        final Context context = getActivity();
        if (context != null) {
            if (Settings.PREF_SHOW_SUGGESTIONS.equals(key)
                    || Settings.PREF_KEY_USE_PERSONALIZED_DICTS.equals(key)) {
                updateSuggestionsPreferences();
            }
            if (Settings.PREF_SHOW_SUGGESTIONS.equals(key) && prefs.getBoolean(key, true)) {
                mWordlistIntroDialog.showIfNeeded();
            }
            if (Settings.PREF_KEY_USE_PERSONALIZED_DICTS.equals(key) && !prefs.getBoolean(key, true)) {
                WordSuggestions.clearLearnedWords(context);
            }
            if (Settings.PREF_REMEMBER_EMAIL_ADDRESSES.equals(key) && !prefs.getBoolean(key, true)) {
                new EmailAddresses(context).clear();
            }
        }
    }

    /** Has to be called after the preferences that are not available have been removed. */
    private void setupSuggestionsPreferences() {
        final Preference showSuggestions = findPreference(Settings.PREF_SHOW_SUGGESTIONS);
        mSuggestionsParent = showSuggestions.getParent();
        for (int i = 0; i < mSuggestionsParent.getPreferenceCount(); i++) {
            final Preference preference = mSuggestionsParent.getPreference(i);
            if (preference != showSuggestions) {
                mSuggestionsPreferences.add(preference);
            }
        }
        updateSuggestionsPreferences();
    }

    private void updateSuggestionsPreferences() {
        final boolean showsSuggestions = getPreferenceManager().getSharedPreferences()
                .getBoolean(Settings.PREF_SHOW_SUGGESTIONS, true);
        final boolean learnsWords = getPreferenceManager().getSharedPreferences()
                .getBoolean(Settings.PREF_KEY_USE_PERSONALIZED_DICTS, true);
        for (final Preference preference : mSuggestionsPreferences) {
            // The learned words are deleted when learning is turned off.
            final boolean isUsed = learnsWords
                    || !Settings.PREF_CLEAR_LEARNED_WORDS.equals(preference.getKey());
            if (showsSuggestions && isUsed) {
                mSuggestionsParent.addPreference(preference);
            } else {
                mSuggestionsParent.removePreference(preference);
            }
        }
    }

    private void removePreference(final String key) {
        final Preference preference = findPreference(key);
        preference.getParent().removePreference(preference);
    }

    private void setupKeyboardHeight() {
        final SharedPreferences prefs = getPreferenceManager().getSharedPreferences();
        final SeekBarDialogPreference pref = (SeekBarDialogPreference)findPreference(
                Settings.PREF_KEYBOARD_HEIGHT_SCALE);
        pref.setInterface(new SeekBarDialogPreference.ValueProxy() {
            private static final float PERCENTAGE_FLOAT = 100.0f;

            @Override
            public void writeValue(final int value, final String key) {
                prefs.edit().putFloat(key, value / PERCENTAGE_FLOAT).apply();
            }

            @Override
            public void writeDefaultValue(final String key) {
                prefs.edit().remove(key).apply();
            }

            @Override
            public int readValue(final String key) {
                return Math.round(Settings.readKeyboardHeight(prefs) * PERCENTAGE_FLOAT);
            }

            @Override
            public int readDefaultValue(final String key) {
                return Math.round(Settings.DEFAULT_KEYBOARD_HEIGHT_SCALE * PERCENTAGE_FLOAT);
            }

            @Override
            public String getValueText(final int value) {
                return String.format(Locale.ROOT, "%d%%", value);
            }

            @Override
            public void feedbackValue(final int value) {}
        });
    }

    private void setupPersonalDictionary() {
        if (UserDictionaryList.getLanguages(getActivity()) == null) {
            // The user dictionary service is not present or disabled.
            removePreference(Settings.PREF_EDIT_PERSONAL_DICTIONARY);
        }
    }

    private void setupWordlist() {
        mWordlistPreference = findPreference(Settings.PREF_WORDLIST);
        mWordlistPreference.setOnPreferenceClickListener(preference -> {
            showWordlistsDialog();
            return true;
        });
    }

    private void showWordlistsDialog() {
        final AlertDialog wordlistsDialog = new AlertDialog.Builder(getActivity())
                .setTitle(R.string.wordlists)
                .setView(R.layout.wordlists_dialog)
                .show();
        wordlistsDialog.findViewById(R.id.wordlist_download).setOnClickListener(view -> {
            wordlistsDialog.dismiss();
            WordlistIntroDialog.openUrl(getActivity(), R.string.wordlists_url);
        });
        wordlistsDialog.findViewById(R.id.wordlist_load).setOnClickListener(view -> {
            wordlistsDialog.dismiss();
            pickWordlistFile();
        });
        final View delete = wordlistsDialog.findViewById(R.id.wordlist_delete);
        delete.setVisibility(mWordlists.isEmpty() ? View.GONE : View.VISIBLE);
        delete.setOnClickListener(view -> {
            wordlistsDialog.dismiss();
            showDeleteWordlistsDialog();
        });
        wordlistsDialog.findViewById(R.id.wordlist_cancel)
                .setOnClickListener(view -> wordlistsDialog.dismiss());
    }

    private void showDeleteWordlistsDialog() {
        final List<Locale> locales = new ArrayList<>(mWordlists.keySet());
        final String[] names = new String[locales.size()];
        for (int i = 0; i < names.length; i++) {
            names[i] = getWordlistSummary(locales.get(i));
        }
        final Context context = getActivity().getApplicationContext();
        final Set<Locale> selected = new HashSet<>();
        final AlertDialog deleteDialog = new AlertDialog.Builder(getActivity())
                .setTitle(R.string.wordlist_delete)
                .setMultiChoiceItems(names, null /* checkedItems */, (dialog, which, isChecked) -> {
                    if (isChecked) {
                        selected.add(locales.get(which));
                    } else {
                        selected.remove(locales.get(which));
                    }
                    ((AlertDialog)dialog).getButton(AlertDialog.BUTTON_POSITIVE)
                            .setEnabled(!selected.isEmpty());
                })
                .setPositiveButton(R.string.user_dict_settings_delete, (dialog, which) ->
                        WordSuggestions.deleteWordlists(context, selected, () -> {
                            // The screen may have been rotated in the meantime.
                            if (sStartedFragment != null) {
                                sStartedFragment.updateWordlistSummary();
                            }
                        }))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
        deleteDialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
    }

    private String getWordlistSummary(final Locale locale) {
        return getString(R.string.wordlist_summary, getDisplayName(locale), mWordlists.get(locale));
    }

    private void pickWordlistFile() {
        // Word lists have no file type of their own.
        final Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        startActivityForResult(intent, REQUEST_PICK_WORDLIST);
    }

    private static String getDisplayName(final Locale locale) {
        return SubtypeLocaleUtils.getSubtypeLocaleDisplayNameInSystemLocale(locale.toString());
    }

    /** Shows which languages have a word list. */
    private void updateWordlistSummary() {
        WordSuggestions.getWordlists(getActivity(), wordlists -> {
            if (!isAdded()) {
                return;
            }
            mWordlists = wordlists;
            final StringBuilder summary = new StringBuilder();
            for (final Locale locale : wordlists.keySet()) {
                if (summary.length() > 0) {
                    summary.append('\n');
                }
                summary.append(getWordlistSummary(locale));
            }
            mWordlistPreference.setSummary(
                    summary.length() > 0 ? summary : getString(R.string.wordlist_none));
        });
    }

    @Override
    public void onActivityResult(final int requestCode, final int resultCode, final Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_PICK_WORDLIST && resultCode == Activity.RESULT_OK
                && data != null && data.getData() != null) {
            loadWordlist(getActivity().getApplicationContext(), data.getData());
        }
    }

    private static void loadWordlist(final Context context, final Uri uri) {
        final ContentResolver resolver = context.getContentResolver();
        final WordlistImporter.StreamOpener opener = new WordlistImporter.StreamOpener() {
            @Override
            public InputStream open() throws IOException {
                return resolver.openInputStream(uri);
            }

            @Override
            public long getSize() {
                try (Cursor cursor = resolver.query(uri, new String[] { OpenableColumns.SIZE },
                        null, null, null)) {
                    return cursor != null && cursor.moveToFirst() ? cursor.getLong(0) : 0;
                }
            }
        };
        setWordlistProgress(WordlistImporter.UNKNOWN_PROGRESS);
        WordSuggestions.loadWordlist(context, opener, new WordSuggestions.WordlistCallback() {
            @Override
            public void onProgress(final int percent) {
                setWordlistProgress(percent);
            }

            @Override
            public void onWordlistLoaded(@Nullable final WordlistImporter.Result result,
                    @Nullable final Exception e) {
                setWordlistProgress(NOT_LOADING);
                if (result != null) {
                    showToast(context, context.getString(R.string.wordlist_loaded,
                            getDisplayName(result.mLocale), result.mWordCount));
                } else if (e instanceof WordlistImporter.InvalidWordlistException) {
                    showToast(context, context.getString(R.string.wordlist_invalid));
                } else {
                    showToast(context, context.getString(R.string.wordlist_failed));
                }
            }
        });
    }

    private static void setWordlistProgress(final int percent) {
        sWordlistProgress = percent;
        if (sStartedFragment != null) {
            sStartedFragment.showWordlistProgress();
        }
    }

    private void showWordlistProgress() {
        if (sWordlistProgress == NOT_LOADING) {
            dismissProgressDialog();
            updateWordlistSummary();
            mWordlistIntroDialog.showFirstTime();
            return;
        }
        if (mProgressDialog == null) {
            mProgressDialog = new ProgressDialog(getActivity());
            mProgressDialog.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
            mProgressDialog.setMessage(getString(R.string.wordlist_loading));
            mProgressDialog.setProgressNumberFormat(null);
            mProgressDialog.setCancelable(false);
            mProgressDialog.show();
        }
        final boolean isUnknown = sWordlistProgress == WordlistImporter.UNKNOWN_PROGRESS;
        mProgressDialog.setIndeterminate(isUnknown);
        mProgressDialog.setProgressPercentFormat(
                isUnknown ? null : NumberFormat.getPercentInstance());
        mProgressDialog.setProgress(Math.max(0, sWordlistProgress));
    }

    private void dismissProgressDialog() {
        if (mProgressDialog != null) {
            mProgressDialog.dismiss();
            mProgressDialog = null;
        }
    }

    private void setupClearLearnedWords() {
        findPreference(Settings.PREF_CLEAR_LEARNED_WORDS).setOnPreferenceClickListener(pref -> {
            final Context context = getActivity();
            new AlertDialog.Builder(context)
                    .setMessage(R.string.clear_learned_words_question)
                    .setPositiveButton(R.string.clear_learned_words_confirm, (dialog, which) -> {
                        WordSuggestions.clearLearnedWords(context);
                        WordSuggestions.restoreRemovedWords(context);
                    })
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
            return true;
        });
    }

    private void setupPrivacyPolicy() {
        findPreference("privacy_policy").setOnPreferenceClickListener(preference -> {
            WordlistIntroDialog.openUrl(getActivity(), R.string.privacy_policy_url);
            return true;
        });
    }

    private static void showToast(final Context context, final String text) {
        Toast.makeText(context, text, Toast.LENGTH_LONG).show();
    }

    @Override
    public void onCreateOptionsMenu(final Menu menu, final MenuInflater inflater) {
        if (FeedbackUtils.isHelpAndFeedbackFormSupported()) {
            menu.add(NO_MENU_GROUP, MENU_HELP_AND_FEEDBACK /* itemId */,
                    MENU_HELP_AND_FEEDBACK /* order */, R.string.help_and_feedback);
        }
        final int aboutResId = FeedbackUtils.getAboutKeyboardTitleResId();
        if (aboutResId != 0) {
            menu.add(NO_MENU_GROUP, MENU_ABOUT /* itemId */, MENU_ABOUT /* order */, aboutResId);
        }
    }

    @Override
    public boolean onOptionsItemSelected(final MenuItem item) {
        final Activity activity = getActivity();
        if (!isUserSetupComplete(activity)) {
            // If setup is not complete, it's not safe to launch Help or other activities
            // because they might go to the Play Store.  See b/19866981.
            return true;
        }
        final int itemId = item.getItemId();
        if (itemId == MENU_HELP_AND_FEEDBACK) {
            FeedbackUtils.showHelpAndFeedbackForm(activity);
            return true;
        }
        if (itemId == MENU_ABOUT) {
            final Intent aboutIntent = FeedbackUtils.getAboutKeyboardIntent(activity);
            if (aboutIntent != null) {
                startActivity(aboutIntent);
                return true;
            }
        }
        return super.onOptionsItemSelected(item);
    }

    private static boolean isUserSetupComplete(final Activity activity) {
        return Secure.getInt(activity.getContentResolver(), "user_setup_complete", 0) != 0;
    }
}
