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
 */

package com.android.inputmethod.latin;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.content.res.Resources;
import android.util.Log;

import com.android.inputmethod.latin.utils.DictionaryInfoUtils;

import java.io.File;
import java.io.IOException;
import java.util.Locale;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

/**
 * Factory for dictionary instances.
 */
public final class DictionaryFactory {
    private static final String TAG = DictionaryFactory.class.getSimpleName();

    private DictionaryFactory() {
        // This utility class is not publicly instantiable.
    }

    /**
     * Initializes the main dictionary from the dictionaries built into the app.
     *
     * @param context application context for reading resources
     * @param locale the locale for which to create the dictionary
     * @return a collection holding the dictionary, or an empty one if there is none to use
     */
    public static DictionaryCollection createMainDictionary(final Context context,
            @Nonnull final Locale locale) {
        final ReadOnlyBinaryDictionary dictionary =
                createReadOnlyBinaryDictionary(context, locale);
        if (dictionary != null && !dictionary.isValidDictionary()) {
            dictionary.close();
            return new DictionaryCollection(Dictionary.TYPE_MAIN, locale);
        }
        return new DictionaryCollection(Dictionary.TYPE_MAIN, locale, dictionary);
    }

    @Nullable
    private static ReadOnlyBinaryDictionary createReadOnlyBinaryDictionary(final Context context,
            final Locale locale) {
        final Resources res = context.getResources();
        final int resId = DictionaryInfoUtils.getMainDictionaryResourceId(res, locale);
        try (final AssetFileDescriptor afd = res.openRawResourceFd(resId)) {
            if (afd == null) {
                Log.e(TAG, "Found the resource but it is compressed. resId=" + resId);
                return null;
            }
            final String sourceDir = context.getApplicationInfo().sourceDir;
            if (!new File(sourceDir).isFile()) {
                Log.e(TAG, "sourceDir is not a file: " + sourceDir);
                return null;
            }
            return new ReadOnlyBinaryDictionary(sourceDir, afd.getStartOffset(), afd.getLength(),
                    false /* useFullEditDistance */, locale, Dictionary.TYPE_MAIN);
        } catch (final Resources.NotFoundException | IOException e) {
            Log.e(TAG, "Could not open the dictionary resource. resId=" + resId, e);
            return null;
        }
    }
}
