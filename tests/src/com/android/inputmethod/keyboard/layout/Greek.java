/*
 * Copyright (C) 2014 The Android Open Source Project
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

package com.android.inputmethod.keyboard.layout;

import com.android.inputmethod.keyboard.KeyboardId;
import com.android.inputmethod.keyboard.layout.customizer.EuroCustomizer;
import com.android.inputmethod.keyboard.layout.expected.ExpectedKey;
import com.android.inputmethod.keyboard.layout.expected.ExpectedKeyboardBuilder;
import com.android.inputmethod.latin.common.Constants;

import java.util.Locale;

/**
 * The Greek alphabet keyboard.
 */
public final class Greek extends LayoutBase {
    private static final String LAYOUT_NAME = "greek";

    public Greek(final Locale locale) {
        super(new GreekCustomizer(locale), Symbols.class, SymbolsShifted.class);
    }

    @Override
    public String getName() { return LAYOUT_NAME; }

    private static class GreekCustomizer extends EuroCustomizer {
        GreekCustomizer(final Locale locale) { super(locale); }

        @Override
        public ExpectedKey getAlphabetKey() { return GREEK_ALPHABET_KEY; }

        // U+0391: "Α" GREEK CAPITAL LETTER ALPHA
        // U+0392: "Β" GREEK CAPITAL LETTER BETA
        // U+0393: "Γ" GREEK CAPITAL LETTER GAMMA
        private static final ExpectedKey GREEK_ALPHABET_KEY = key(
                "\u0391\u0392\u0393", Constants.CODE_SWITCH_ALPHA_SYMBOL);
    }

    @Override
    ExpectedKey[][] getCommonAlphabetLayout(final boolean isPhone) {
        final ExpectedKeyboardBuilder builder = new ExpectedKeyboardBuilder(ALPHABET_COMMON);
        builder.replaceKeyOfLabel(ROW1_1, ROW1_1_SEMICOLON);
        builder.replaceKeyOfLabel(ROW1_2, ROW1_2_FINAL_SIGMA);
        return builder.build();
    }

    @Override
    ExpectedKey[][] getCommonAlphabetShiftLayout(final boolean isPhone, final int elementId) {
        final ExpectedKeyboardBuilder builder = new ExpectedKeyboardBuilder(ALPHABET_COMMON);
        builder.toUpperCase(getLocale());
        if (elementId == KeyboardId.ELEMENT_ALPHABET_MANUAL_SHIFTED
                || elementId == KeyboardId.ELEMENT_ALPHABET_SHIFT_LOCK_SHIFTED) {
            builder.replaceKeyOfLabel(ROW1_1, ROW1_1_COLON);
            // The capitals have fewer accents than the small letters.
            builder.replaceKeyOfLabel("\u0391", key("\u0391", joinMoreKeys(
                    "\u0386", "\u1FBA", "\u1F08", "\u1F09", "\u1F0C", "\u1F0D", "\u1F0A",
                    "\u1F0B", "\u1F0E", "\u1F0F")));
            builder.replaceKeyOfLabel("\u0397", key("\u0397", joinMoreKeys(
                    "\u0389", "\u1FCA", "\u1F28", "\u1F29", "\u1F2C", "\u1F2D", "\u1F2A",
                    "\u1F2B", "\u1F2E", "\u1F2F")));
            builder.replaceKeyOfLabel("\u03A9", key("\u03A9", joinMoreKeys(
                    "\u038F", "\u1FFA", "\u1F68", "\u1F69", "\u1F6C", "\u1F6D", "\u1F6A",
                    "\u1F6B", "\u1F6E", "\u1F6F")));
        } else {
            builder.replaceKeyOfLabel(ROW1_1, ROW1_1_SEMICOLON);
        }
        builder.replaceKeyOfLabel(ROW1_2, ROW1_2_FINAL_SIGMA);
        return builder.build();
    }

    private static final String ROW1_1 = "ROW1_1";
    private static final ExpectedKey ROW1_1_SEMICOLON = key(";", joinMoreKeys("1", ":", "\u00B7"));
    private static final ExpectedKey ROW1_1_COLON = key(":", joinMoreKeys("1", ";", "\u00B7"));

    private static final String ROW1_2 = "ROW2_2";
    // U+03C2: "ς" GREEK SMALL LETTER FINAL SIGMA
    private static final ExpectedKey ROW1_2_FINAL_SIGMA = key("\u03C2", moreKey("2"));

    private static final ExpectedKey[][] ALPHABET_COMMON = new ExpectedKeyboardBuilder()
            .setKeysOfRow(1,
                    key(ROW1_1, moreKey("1")),
                    key(ROW1_2, moreKey("2")),
                    // U+03B5: "ε" GREEK SMALL LETTER EPSILON
                    // U+03AD: "έ" GREEK SMALL LETTER EPSILON WITH TONOS
                    key("\u03B5", joinMoreKeys(
                            "\u03AD", "3", "\u1F72", "\u1F10", "\u1F11", "\u1F14", "\u1F15",
                            "\u1F12", "\u1F13")),
                    // U+03C1: "ρ" GREEK SMALL LETTER RHO
                    key("\u03C1", joinMoreKeys("4", "\u1FE5")),
                    // U+03C4: "τ" GREEK SMALL LETTER TAU
                    key("\u03C4", moreKey("5")),
                    // U+03C5: "υ" GREEK SMALL LETTER UPSILON
                    // U+03CD: "ύ" GREEK SMALL LETTER UPSILON WITH TONOS
                    // U+03CB: "ϋ" GREEK SMALL LETTER UPSILON WITH DIALYTIKA
                    // U+03B0: "ΰ" GREEK SMALL LETTER UPSILON WITH DIALYTIKA AND TONOS
                    key("\u03C5", joinMoreKeys(
                            "\u03CD", "6", "\u03CB", "\u03B0", "\u1F7A", "\u1FE6", "\u1F50",
                            "\u1F51", "\u1F54", "\u1F55", "\u1F52", "\u1F53", "\u1F56", "\u1F57",
                            "\u1FE2", "\u1FE7")),
                    // U+03B8: "θ" GREEK SMALL LETTER THETA
                    key("\u03B8", moreKey("7")),
                    // U+03B9: "ι" GREEK SMALL LETTER IOTA
                    // U+03AF: "ί" GREEK SMALL LETTER IOTA WITH TONOS
                    // U+03CA: "ϊ" GREEK SMALL LETTER IOTA WITH DIALYTIKA
                    // U+0390: "ΐ" GREEK SMALL LETTER IOTA WITH DIALYTIKA AND TONOS
                    key("\u03B9", joinMoreKeys(
                            "\u03AF", "8", "\u03CA", "\u0390", "\u1F76", "\u1FD6", "\u1F30",
                            "\u1F31", "\u1F34", "\u1F35", "\u1F32", "\u1F33", "\u1F36", "\u1F37",
                            "\u1FD2", "\u1FD7")),
                    // U+03BF: "ο" GREEK SMALL LETTER OMICRON
                    // U+03CC: "ό" GREEK SMALL LETTER OMICRON WITH TONOS
                    key("\u03BF", joinMoreKeys(
                            "\u03CC", "9", "\u1F78", "\u1F40", "\u1F41", "\u1F44", "\u1F45",
                            "\u1F42", "\u1F43")),
                    // U+03C0: "π" GREEK SMALL LETTER PI
                    key("\u03C0", moreKey("0")))
            .setKeysOfRow(2,
                    // U+03B1: "α" GREEK SMALL LETTER ALPHA
                    // U+03AC: "ά" GREEK SMALL LETTER ALPHA WITH TONOS
                    key("\u03B1", joinMoreKeys(
                            "\u03AC", "\u1F70", "\u1FB6", "\u1F00", "\u1F01", "\u1F04", "\u1F05",
                            "\u1F02", "\u1F03", "\u1F06", "\u1F07", "\u1FB3", "\u1FB4", "\u1FB2",
                            "\u1FB7", "\u1F80", "\u1F81", "\u1F84", "\u1F85", "\u1F82", "\u1F83",
                            "\u1F86", "\u1F87")),
                    // U+03C3: "σ" GREEK SMALL LETTER SIGMA
                    // U+03B4: "δ" GREEK SMALL LETTER DELTA
                    // U+03C6: "φ" GREEK SMALL LETTER PHI
                    // U+03B3: "γ" GREEK SMALL LETTER GAMMA
                    "\u03C3", "\u03B4", "\u03C6", "\u03B3",
                    // U+03B7: "η" GREEK SMALL LETTER ETA
                    // U+03AE: "ή" GREEK SMALL LETTER ETA WITH TONOS
                    key("\u03B7", joinMoreKeys(
                            "\u03AE", "\u1F74", "\u1FC6", "\u1F20", "\u1F21", "\u1F24", "\u1F25",
                            "\u1F22", "\u1F23", "\u1F26", "\u1F27", "\u1FC3", "\u1FC4", "\u1FC2",
                            "\u1FC7", "\u1F90", "\u1F91", "\u1F94", "\u1F95", "\u1F92", "\u1F93",
                            "\u1F96", "\u1F97")),
                    // U+03BE: "ξ" GREEK SMALL LETTER XI
                    // U+03BA: "κ" GREEK SMALL LETTER KAPPA
                    // U+03BB: "λ" GREEK SMALL LETTER LAMDA
                    "\u03BE", "\u03BA", "\u03BB")
            .setKeysOfRow(3,
                    // U+03B6: "ζ" GREEK SMALL LETTER ZETA
                    // U+03C7: "χ" GREEK SMALL LETTER CHI
                    // U+03C8: "ψ" GREEK SMALL LETTER PSI
                    "\u03B6", "\u03C7", "\u03C8",
                    // U+03C9: "ω" GREEK SMALL LETTER OMEGA
                    // U+03CE: "ώ" GREEK SMALL LETTER OMEGA WITH TONOS
                    key("\u03C9", joinMoreKeys(
                            "\u03CE", "\u1F7C", "\u1FF6", "\u1F60", "\u1F61", "\u1F64", "\u1F65",
                            "\u1F62", "\u1F63", "\u1F66", "\u1F67", "\u1FF3", "\u1FF4", "\u1FF2",
                            "\u1FF7", "\u1FA0", "\u1FA1", "\u1FA4", "\u1FA5", "\u1FA2", "\u1FA3",
                            "\u1FA6", "\u1FA7")),
                    // U+03B2: "β" GREEK SMALL LETTER BETA
                    // U+03BD: "ν" GREEK SMALL LETTER NU
                    // U+03BC: "μ" GREEK SMALL LETTER MU
                    "\u03B2", "\u03BD", "\u03BC")
            .build();
}
