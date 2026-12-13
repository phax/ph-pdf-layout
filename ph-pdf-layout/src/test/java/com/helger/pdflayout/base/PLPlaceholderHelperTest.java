/*
 * Copyright (C) 2014-2026 Philip Helger (www.helger.com)
 * philip[at]helger[dot]com
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *         http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.helger.pdflayout.base;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.Map;

import org.junit.Test;

/**
 * Test class for class {@link PLPlaceholderHelper}.
 *
 * @author Philip Helger
 */
public final class PLPlaceholderHelperTest
{
  private static final Map <String, String> PLACEHOLDERS = Map.of ("${a}", "1", "${b}", "${a}", "${long-name}", "x");

  @Test
  public void testEscape ()
  {
    assertNull (PLPlaceholderHelper.escape (null));
    assertEquals ("", PLPlaceholderHelper.escape (""));
    assertEquals ("$ 5 {a}", PLPlaceholderHelper.escape ("$ 5 {a}"));
    assertEquals ("$${a}", PLPlaceholderHelper.escape ("${a}"));
    assertEquals ("x$${a}$${b}", PLPlaceholderHelper.escape ("x${a}${b}"));
  }

  @Test
  public void testReplace ()
  {
    assertNull (PLPlaceholderHelper.replace (null, PLACEHOLDERS));
    assertEquals ("", PLPlaceholderHelper.replace ("", PLACEHOLDERS));
    assertEquals ("no placeholder", PLPlaceholderHelper.replace ("no placeholder", PLACEHOLDERS));
    assertEquals ("x 1 y x", PLPlaceholderHelper.replace ("x ${a} y ${long-name}", PLACEHOLDERS));
    // A value is not searched again
    assertEquals ("${a}", PLPlaceholderHelper.replace ("${b}", PLACEHOLDERS));
    // Escaped
    assertEquals ("${a}", PLPlaceholderHelper.replace ("$${a}", PLACEHOLDERS));
    assertEquals ("$${a}", PLPlaceholderHelper.replace ("$$${a}", PLACEHOLDERS));
    // Unknown or incomplete
    assertEquals ("${unknown} ${a", PLPlaceholderHelper.replace ("${unknown} ${a", PLACEHOLDERS));
    assertEquals ("$ {a}", PLPlaceholderHelper.replace ("$ {a}", PLACEHOLDERS));
    // Without placeholders only the escapes are resolved
    assertEquals ("${a} ${b}", PLPlaceholderHelper.replace ("$${a} ${b}", null));
    // Keys in another form are replaced like before
    assertEquals ("total 5, 1", PLPlaceholderHelper.replace ("total TOTAL, ${a}", Map.of ("TOTAL", "5", "${a}", "1")));
  }

  @Test (timeout = 5_000)
  public void testLongTextsAreLinear ()
  {
    final int n = 200_000;
    // No closing brace at all
    final String sOpen = "$" + "{";
    String s = sOpen.repeat (n);
    assertEquals (s, PLPlaceholderHelper.replace (s, PLACEHOLDERS));
    // One closing brace at the end
    s = sOpen.repeat (n) + "}";
    assertEquals (s, PLPlaceholderHelper.replace (s, PLACEHOLDERS));
    // Escaped placeholders are still resolved after an unclosed one
    assertEquals (sOpen + "x " + sOpen + "a}", PLPlaceholderHelper.replace (sOpen + "x $" + sOpen + "a}", PLACEHOLDERS));
  }

  @Test
  public void testEscapedTextIsNeverReplaced ()
  {
    for (final String s : new String [] { "${a}",
                                          "$${a}",
                                          "$$${a}",
                                          "a${b}c${long-name}",
                                          "${",
                                          "$",
                                          "}${a}{",
                                          "${${a}}" })
      assertEquals (s, PLPlaceholderHelper.replace (PLPlaceholderHelper.escape (s), PLACEHOLDERS));
  }
}
