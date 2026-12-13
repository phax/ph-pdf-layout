/*
 * Copyright (C) 2026 Philip Helger (www.helger.com)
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
package com.helger.pdflayout.script;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.nio.charset.StandardCharsets;

import org.junit.Test;

/**
 * Test class for {@link PLScriptDataURL}.
 *
 * @author Philip Helger
 */
public final class PLScriptDataURLTest
{
  private static void _assertDecoded (final String sExpected, final String sDataURL)
  {
    assertArrayEquals (sExpected.getBytes (StandardCharsets.UTF_8), PLScriptDataURL.getDecodedContent (sDataURL));
  }

  @Test
  public void testIsDataURL ()
  {
    assertTrue (PLScriptDataURL.isDataURL ("data:,abc"));
    assertTrue (PLScriptDataURL.isDataURL ("  DATA:image/png;base64,AAAA"));
    assertFalse (PLScriptDataURL.isDataURL (null));
    assertFalse (PLScriptDataURL.isDataURL ("dat"));
    assertFalse (PLScriptDataURL.isDataURL ("classpath:images/test1.jpg"));
  }

  @Test
  public void testDecode ()
  {
    _assertDecoded ("Hello", "data:text/plain;base64,SGVsbG8=");
    _assertDecoded ("Hello", "data:;base64,SGVs\n  bG8=");
    _assertDecoded ("Hello", "data:image/png;BASE64,SGVsbG8=");
    _assertDecoded ("a b,c", "data:,a%20b,c");
    _assertDecoded ("", "data:,");
    // ";base64" as parameter value is no Base64 marker
    _assertDecoded ("SGVsbG8=", "data:text/plain;x=base64,SGVsbG8=");
  }

  @Test
  public void testErrors ()
  {
    for (final String s : new String [] { "data:image/png;base64", "data:;base64,!!!!", "data:,%zz", "file:x" })
      try
      {
        PLScriptDataURL.getDecodedContent (s);
        fail (s);
      }
      catch (final PLScriptException ex)
      {
        // expected
      }
    assertEquals ("data:image/png;base64,AAAAAAAAAAAAAAAAAA...",
                  PLScriptDataURL.getShortened ("data:image/png;base64,AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"));
  }
}
