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

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.text.InputType;
import android.view.inputmethod.EditorInfo;

import androidx.test.filters.SmallTest;
import androidx.test.runner.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

@SmallTest
@RunWith(AndroidJUnit4.class)
public class InputAttributesTests {
    private static boolean isLearningAllowed(final int inputType, final int imeOptions) {
        final EditorInfo editorInfo = new EditorInfo();
        editorInfo.inputType = inputType;
        editorInfo.imeOptions = imeOptions;
        return new InputAttributes(editorInfo, false /* isFullscreenMode */,
                "test" /* packageNameForPrivateImeOptions */).mIsLearningAllowed;
    }

    @Test
    public void testIsLearningAllowed() {
        assertTrue(isLearningAllowed(InputType.TYPE_CLASS_TEXT, EditorInfo.IME_ACTION_DONE));
        assertFalse("private field", isLearningAllowed(InputType.TYPE_CLASS_TEXT,
                EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING));
        assertFalse("number", isLearningAllowed(InputType.TYPE_CLASS_NUMBER, 0));
    }
}
