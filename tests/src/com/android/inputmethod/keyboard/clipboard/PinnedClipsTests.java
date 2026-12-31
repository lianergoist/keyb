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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import androidx.test.InstrumentationRegistry;
import androidx.test.filters.SmallTest;
import androidx.test.runner.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.List;

@SmallTest
@RunWith(AndroidJUnit4.class)
public class PinnedClipsTests {
    private static final String FIRST = "PinnedClipsTests \"first\"\n\uD83D\uDE00";
    private static final String SECOND = "PinnedClipsTests [second], ;";

    @Test
    public void testAddAndRemove() {
        final PinnedClips clips = new PinnedClips(InstrumentationRegistry.getTargetContext());
        final List<String> before = clips.getAll();
        clips.add(FIRST);
        clips.add(SECOND);
        clips.add(FIRST);
        final List<String> pinned =
                new PinnedClips(InstrumentationRegistry.getTargetContext()).getAll();
        assertEquals(before.size() + 2, pinned.size());
        assertEquals(FIRST, pinned.get(0));
        assertEquals(SECOND, pinned.get(1));
        clips.remove(FIRST);
        assertFalse(clips.getAll().contains(FIRST));
        clips.remove(SECOND);
        assertEquals(before, clips.getAll());
    }
}
