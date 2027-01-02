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

import android.text.InputType;
import android.view.inputmethod.EditorInfo;

import androidx.test.filters.LargeTest;

import com.android.inputmethod.latin.SuggestedWords.SuggestedWordInfo;
import com.android.inputmethod.latin.common.Constants;
import com.android.inputmethod.latin.settings.Settings;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Tests that typed email addresses are remembered and suggested, in email fields only. */
@LargeTest
public class EmailAddressesTests extends InputTestsBase {
    private static final int EMAIL_FIELD =
            InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS;

    private int mInputType = EMAIL_FIELD;
    private int mImeOptions = 0;
    private EmailAddresses mAddresses;

    @Override
    protected EditorInfo enrichEditorInfo(final EditorInfo ei) {
        ei.inputType = mInputType;
        ei.imeOptions |= mImeOptions;
        return ei;
    }

    @Override
    protected void setUp() throws Exception {
        EmailAddresses.useEmptyFileForTest(getContext());
        super.setUp();
        mAddresses = new EmailAddresses(mLatinIME);
    }

    @Override
    protected void tearDown() throws Exception {
        setBooleanPreference(Settings.PREF_REMEMBER_EMAIL_ADDRESSES, true, true);
        super.tearDown();
        EmailAddresses.useEmptyFileForTest(getContext());
    }

    private void restart(final int inputType, final int imeOptions) throws Exception {
        super.tearDown();
        mInputType = inputType;
        mImeOptions = imeOptions;
        super.setUp();
        mAddresses = new EmailAddresses(mLatinIME);
    }

    private void leaveField() {
        mLatinIME.onFinishInputView(true);
        runMessages();
    }

    private void assertRemembered(final String... addresses) {
        assertEquals(Arrays.asList(addresses), mAddresses.find("", 10));
    }

    private List<String> getShownSuggestions() {
        sleep(DELAY_TO_WAIT_FOR_PREDICTIONS_MILLIS);
        runMessages();
        final SuggestedWords words = mLatinIME.mInputLogic.mSuggestedWords;
        final String[] shown = new String[words.size()];
        for (int i = 0; i < shown.length; i++) {
            shown[i] = words.getWord(i);
        }
        return Arrays.asList(shown);
    }

    private void pick(final String address) {
        mLatinIME.pickSuggestionManually(
                new SuggestedWordInfo(address, SuggestedWordInfo.KIND_EMAIL_ADDRESS));
    }

    public void testRemembersWhenLeavingField() {
        type("Kim.Hansen+x@mail.example.dk");
        assertRemembered();
        leaveField();
        assertRemembered("Kim.Hansen+x@mail.example.dk");
    }

    public void testRemembersAtSeparators() {
        type("a@example.com, b@example.com ");
        assertRemembered("b@example.com", "a@example.com");
    }

    public void testIgnoresWhatIsNoAddress() {
        type("kim kim@ kim@example @example.com kim@example.c ");
        leaveField();
        assertRemembered();
    }

    public void testIgnoresTextFromApp() throws Exception {
        mEditText.setText("prefilled@example.com");
        mEditText.setSelection(mEditText.length());
        mLatinIME.mInputLogic.mConnection.resetCachesUponCursorMoveAndReturnSuccess(
                mEditText.length(), mEditText.length(), false);
        leaveField();
        assertRemembered();
    }

    public void testSuggestsAndPicks() {
        mAddresses.add("anna@example.com");
        mAddresses.add("kim@example.com");
        mAddresses.add("kirsten@example.com");
        type("KI");
        assertEquals(Arrays.asList("kirsten@example.com", "kim@example.com"),
                getShownSuggestions());
        pick("kim@example.com");
        assertEquals("kim@example.com", mEditText.getText().toString());
        assertEquals(Collections.emptyList(), getShownSuggestions());
        assertRemembered("kim@example.com", "kirsten@example.com", "anna@example.com");
        type(Constants.CODE_DELETE);
        assertEquals("kim@example.co", mEditText.getText().toString());
        assertEquals(Collections.singletonList("kim@example.com"), getShownSuggestions());
    }

    public void testSuggestsAfterDot() {
        mAddresses.add("kim.hansen@example.com");
        type("kim.");
        assertEquals(Collections.singletonList("kim.hansen@example.com"), getShownSuggestions());
    }

    public void testPickKeepsEarlierAddresses() {
        mAddresses.add("kim@example.com");
        type("a@example.com,k");
        pick("kim@example.com");
        assertEquals("a@example.com,kim@example.com", mEditText.getText().toString());
    }

    public void testTurnedOff() throws Exception {
        mAddresses.add("kim@example.com");
        setBooleanPreference(Settings.PREF_REMEMBER_EMAIL_ADDRESSES, false, true);
        restart(EMAIL_FIELD, 0);
        type("k");
        assertEquals(Collections.emptyList(), getShownSuggestions());
        type("a@example.com ");
        leaveField();
        assertRemembered("kim@example.com");
    }

    public void testPrivateFieldIsNotLearnedFrom() throws Exception {
        restart(EMAIL_FIELD, EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        type("kim@example.com ");
        leaveField();
        assertRemembered();
    }

    public void testOtherFields() throws Exception {
        mAddresses.add("kim@example.com");
        for (final int variation : new int[] { InputType.TYPE_TEXT_VARIATION_NORMAL,
                InputType.TYPE_TEXT_VARIATION_PASSWORD }) {
            restart(InputType.TYPE_CLASS_TEXT | variation, 0);
            type("other@example.com ");
            type("ki");
            assertFalse(getShownSuggestions().contains("kim@example.com"));
            leaveField();
            assertRemembered("kim@example.com");
        }
    }
}
