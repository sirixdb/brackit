/*
 * [New BSD License]
 * Copyright (c) 2011-2012, Brackit Project Team <info@brackit.org>
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions are met:
 *     * Redistributions of source code must retain the above copyright
 *       notice, this list of conditions and the following disclaimer.
 *     * Redistributions in binary form must reproduce the above copyright
 *       notice, this list of conditions and the following disclaimer in the
 *       documentation and/or other materials provided with the distribution.
 *     * Neither the name of the Brackit Project Team nor the
 *       names of its contributors may be used to endorse or promote products
 *       derived from this software without specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND
 * ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
 * WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
 * DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE FOR
 * ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES
 * (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES;
 * LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND
 * ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
 * (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
 * SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
 */
package io.brackit.query.atomic;

/**
 * The lexical spaces of the numeric types of XML Schema 1.0, which has neither {@code +INF} (new in 1.1) nor any of
 * the numerals that only Java knows: {@code 1d}, {@code 0x1p3}, {@code Infinity} or digits outside of ASCII.
 */
final class NumericLexicalSpace {
  private NumericLexicalSpace() {
  }

  /**
   * Whether the numeral may be given to {@code Double.parseDouble} as it is, seen from its ends: there is no
   * whitespace, and a last character that is a digit rules out every numeral of Java but the hexadecimal ones. Most
   * numbers end here. For all others, {@link #isDouble} looks at each character.
   */
  static boolean isPlain(String str) {
    final int length = str.length();
    if (length == 0) {
      return false;
    }
    final char last = str.charAt(length - 1);
    return last >= '0' && last <= '9' && str.charAt(0) > ' ' && (length < 5 || (str.charAt(1) | 0x20) != 'x' && (str
                                                                                                                    .charAt(2)
        | 0x20) != 'x');
  }

  /** Whether the string has only characters of a decimal numeral with an exponent. */
  static boolean isDouble(String str) {
    for (int i = 0, length = str.length(); i < length; i++) {
      final char c = str.charAt(i);
      if (!isDecimal(c) && c != 'e' && c != 'E') {
        return false;
      }
    }
    return true;
  }

  /** Whether the string has only characters of a decimal numeral. */
  static boolean isDecimal(String str) {
    for (int i = 0, length = str.length(); i < length; i++) {
      if (!isDecimal(str.charAt(i))) {
        return false;
      }
    }
    return true;
  }

  private static boolean isDecimal(char c) {
    return c <= '9' && (c >= '0' || c == '.' || c == '-' || c == '+');
  }
}
