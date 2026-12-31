/*
 * Copyright (C) 2013 The Android Open Source Project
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

package com.android.inputmethod.keyboard.internal;

public final class TypingTimeRecorder {
    private final int mFastTypingTimeThreshold; // msec
    private long mLastLetterTypingTime;

    public TypingTimeRecorder(final int fastTypingTimeThreshold) {
        mFastTypingTimeThreshold = fastTypingTimeThreshold;
    }

    public boolean isInFastTyping(final long eventTime) {
        return eventTime - mLastLetterTypingTime < mFastTypingTimeThreshold;
    }

    public void onCodeInput(final int code, final long eventTime) {
        // A non-letter key that is typed within the threshold time since the last letter key typing
        // should be treated as a part of fast typing.
        if (Character.isLetter(code) || isInFastTyping(eventTime)) {
            mLastLetterTypingTime = eventTime;
        }
    }
}
