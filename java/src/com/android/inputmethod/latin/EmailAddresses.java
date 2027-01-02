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

package com.android.inputmethod.latin;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import com.android.inputmethod.annotations.UsedForTesting;

import org.json.JSONArray;
import org.json.JSONException;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * The email addresses that the user has typed in email fields, with the last used first. They come
 * from typing only, never from the contacts, and never leave the device.
 */
public final class EmailAddresses {
    private static final String TAG = EmailAddresses.class.getSimpleName();
    private static final String KEY_ADDRESSES = "addresses";
    private static final int MAX_ADDRESSES = 100;
    /** The longest address that can receive mail. */
    public static final int MAX_LENGTH = 254;
    /** What stands between addresses, or around them as in "Name &lt;name@example.com&gt;". */
    private static final String SEPARATORS = ",;:<>()[]\"";
    private static final Pattern ADDRESS = Pattern.compile(
            "[\\p{L}\\p{N}._%+'&=~-]{1,64}@(?:[\\p{L}\\p{N}-]+\\.)+\\p{L}{2,24}");

    // Not final, so that tests don't touch the addresses of the user.
    private static String sFileName = "email_addresses";

    private final SharedPreferences mPrefs;

    public EmailAddresses(final Context context) {
        mPrefs = context.getSharedPreferences(sFileName, Context.MODE_PRIVATE);
    }

    public static boolean isSeparator(final int codePoint) {
        return Character.isWhitespace(codePoint) || Character.isSpaceChar(codePoint)
                || SEPARATORS.indexOf(codePoint) >= 0;
    }

    /** @return the address, or the part of one, that the text ends with. May be empty. */
    public static String getLastPart(final CharSequence text) {
        int start = text.length();
        while (start > 0 && !isSeparator(text.charAt(start - 1))) {
            start--;
        }
        return text.subSequence(start, text.length()).toString();
    }

    static boolean isAddress(final String text) {
        return text.length() <= MAX_LENGTH && ADDRESS.matcher(text).matches();
    }

    /** Adds an address, or moves it to the front. Does nothing if it is not a whole address. */
    public void add(final String address) {
        if (!isAddress(address)) {
            return;
        }
        final List<String> addresses = getAll();
        addresses.removeIf(address::equalsIgnoreCase);
        addresses.add(0, address);
        save(addresses.subList(0, Math.min(addresses.size(), MAX_ADDRESSES)));
    }

    void remove(final String address) {
        final List<String> addresses = getAll();
        addresses.removeIf(address::equalsIgnoreCase);
        save(addresses);
    }

    /** Forgets all addresses. */
    public void clear() {
        mPrefs.edit().clear().apply();
    }

    /** @return the last used addresses that start with the prefix, except the prefix itself */
    public List<String> find(final String prefix, final int limit) {
        final String lowercasePrefix = prefix.toLowerCase(Locale.ROOT);
        final ArrayList<String> found = new ArrayList<>();
        for (final String address : getAll()) {
            if (found.size() == limit) {
                break;
            }
            if (!address.equals(prefix)
                    && address.toLowerCase(Locale.ROOT).startsWith(lowercasePrefix)) {
                found.add(address);
            }
        }
        return found;
    }

    private List<String> getAll() {
        final ArrayList<String> addresses = new ArrayList<>();
        try {
            final JSONArray array = new JSONArray(mPrefs.getString(KEY_ADDRESSES, "[]"));
            for (int i = 0; i < array.length(); i++) {
                addresses.add(array.getString(i));
            }
        } catch (final JSONException e) {
            Log.w(TAG, "Can't read the email addresses", e);
        }
        return addresses;
    }

    private void save(final List<String> addresses) {
        mPrefs.edit().putString(KEY_ADDRESSES, new JSONArray(addresses).toString()).apply();
    }

    /** Switches to a separate file, which is empty. */
    @UsedForTesting
    static void useEmptyFileForTest(final Context context) {
        sFileName = "test_email_addresses";
        new EmailAddresses(context).clear();
    }
}
