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

import android.app.Fragment;
import android.content.res.Resources;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import com.android.inputmethod.latin.R;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.stream.Collectors;

/**
 * Shows the notice and the license of the original project, which have to come with the app.
 */
public final class LicensesFragment extends Fragment {
    @Override
    public View onCreateView(final LayoutInflater inflater, final ViewGroup container,
            final Bundle savedInstanceState) {
        final View view = inflater.inflate(R.layout.licenses, container, false);
        final TextView noticeView = view.findViewById(R.id.licenses_notice);
        noticeView.setText(readNotice(getResources()));
        return view;
    }

    private static String readNotice(final Resources res) {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                res.openRawResource(R.raw.notice), StandardCharsets.UTF_8))) {
            return unwrap(reader.lines().collect(Collectors.joining("\n")));
        } catch (final IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Joins the lines of each paragraph, as they are too long for the screen of a phone. */
    private static String unwrap(final String text) {
        return text.trim()
                .replaceAll("[ \\t]*\\n[ \\t]*", "\n")
                .replaceAll("(?<!\n)\n(?!\n)", " ")
                .replaceAll("\n{2,}", "\n\n");
    }
}
