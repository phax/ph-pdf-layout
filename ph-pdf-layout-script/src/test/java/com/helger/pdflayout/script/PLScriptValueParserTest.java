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
import static org.junit.Assert.assertNull;
import static org.junit.Assert.fail;

import org.junit.Test;

import com.helger.pdflayout.PLConvert;
import com.helger.pdflayout.base.PLColor;
import com.helger.pdflayout.spec.BorderStyleSpec;
import com.helger.pdflayout.spec.WidthSpec;

/**
 * Test class for {@link PLScriptValueParser}.
 *
 * @author Philip Helger
 */
public final class PLScriptValueParserTest
{
  private static final float DELTA = 0.0001f;

  @Test
  public void testLength ()
  {
    assertEquals (10f, PLScriptValueParser.parseLength ("10"), DELTA);
    assertEquals (12.5f, PLScriptValueParser.parseLength (" 12.5pt "), DELTA);
    assertEquals (PLConvert.mm2units (20), PLScriptValueParser.parseLength ("20mm"), DELTA);
    assertEquals (PLConvert.mm2units (20), PLScriptValueParser.parseLength ("2cm"), DELTA);
    assertEquals (72f, PLScriptValueParser.parseLength ("1in"), DELTA);
    for (final String s : new String [] { "", "abc", "10px", "1 0" })
      try
      {
        PLScriptValueParser.parseLength (s);
        fail (s);
      }
      catch (final PLScriptException ex)
      {
        // expected
      }
  }

  @Test
  public void testRect ()
  {
    assertArrayEquals (new float [] { 5, 5, 5, 5 }, PLScriptValueParser.parseRect ("5"), DELTA);
    assertArrayEquals (new float [] { 5, 10, 5, 10 }, PLScriptValueParser.parseRect ("5 10"), DELTA);
    assertArrayEquals (new float [] { 1, 2, 3, 2 }, PLScriptValueParser.parseRect ("1 2 3"), DELTA);
    assertArrayEquals (new float [] { 1, 2, 3, 4 }, PLScriptValueParser.parseRect ("1  2 3 4"), DELTA);
  }

  @Test
  public void testColor ()
  {
    assertEquals (new PLColor (0, 0x33, 0x66), PLScriptValueParser.parseColor ("#003366"));
    assertEquals (new PLColor (1, 2, 3), PLScriptValueParser.parseColor ("rgb(1, 2,3)"));
    assertEquals (PLColor.LIGHT_GRAY, PLScriptValueParser.parseColor ("light-gray"));
    assertEquals (PLColor.RED, PLScriptValueParser.parseColor ("RED"));
  }

  @Test
  public void testWidthSpec ()
  {
    assertEquals (WidthSpec.star (), PLScriptValueParser.parseWidthSpec ("*"));
    assertEquals (WidthSpec.auto (), PLScriptValueParser.parseWidthSpec ("auto"));
    assertEquals (WidthSpec.perc (25), PLScriptValueParser.parseWidthSpec ("25%"));
    assertEquals (WidthSpec.abs (72), PLScriptValueParser.parseWidthSpec ("1in"));
    assertEquals (3, PLScriptValueParser.parseWidthSpecs ("* 50 10%").size ());
    try
    {
      PLScriptValueParser.parseWidthSpec ("2*");
      fail ();
    }
    catch (final PLScriptException ex)
    {
      // expected
    }
  }

  @Test
  public void testBorderStyle ()
  {
    assertNull (PLScriptValueParser.parseBorderStyle ("none"));
    final BorderStyleSpec aBSS = PLScriptValueParser.parseBorderStyle ("0.5 gray dash 3 1");
    assertEquals (0.5f, aBSS.getLineWidth (), DELTA);
    assertEquals (PLColor.GRAY, aBSS.getColor ());
    assertEquals (PLColor.BLACK, PLScriptValueParser.parseBorderStyle ("2").getColor ());
  }
}
