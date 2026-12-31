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

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;

import java.util.ArrayList;
import java.util.List;

/**
 * The texts that the user keeps in the clipboard panel, with the newest first.
 *
 * They have a file of their own, because the file of the settings is backed up to the cloud.
 */
final class PinnedClips {
    private static final String TAG = PinnedClips.class.getSimpleName();
    private static final String FILE_NAME = "pinned_clips";
    private static final String KEY_CLIPS = "clips";

    private final SharedPreferences mPrefs;

    PinnedClips(final Context context) {
        mPrefs = context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE);
    }

    List<String> getAll() {
        final ArrayList<String> clips = new ArrayList<>();
        try {
            final JSONArray array = new JSONArray(mPrefs.getString(KEY_CLIPS, "[]"));
            for (int i = 0; i < array.length(); i++) {
                clips.add(array.getString(i));
            }
        } catch (final JSONException e) {
            Log.w(TAG, "Can't read the pinned clips", e);
        }
        return clips;
    }

    void add(final String clip) {
        final List<String> clips = getAll();
        clips.remove(clip);
        clips.add(0, clip);
        save(clips);
    }

    void remove(final String clip) {
        final List<String> clips = getAll();
        clips.remove(clip);
        save(clips);
    }

    private void save(final List<String> clips) {
        mPrefs.edit().putString(KEY_CLIPS, new JSONArray(clips).toString()).apply();
    }
}
