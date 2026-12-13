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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.Map;

import org.jspecify.annotations.NonNull;
import org.junit.Test;

import com.helger.collection.commons.CommonsArrayList;
import com.helger.pdflayout.PDFCreationException;
import com.helger.pdflayout.PageLayoutPDF;
import com.helger.pdflayout.element.text.PLText;
import com.helger.pdflayout.richtext.run.PLFontFamily;
import com.helger.pdflayout.spec.PreloadFont;

/**
 * Test class for <code>&lt;font-family&gt;</code> declarations and {@link PLScriptFontResolver}.
 *
 * @author Philip Helger
 */
public final class PLScriptFontFamilyTest
{
  private static final String NS = "xmlns='" + PLScript.NAMESPACE_URI + "' version='" + PLScript.VERSION_1_0 + "'";

  @NonNull
  private static PreloadFont _getFontOfFirstText (@NonNull final String sXML)
  {
    final PageLayoutPDF aPDF = new PLScriptInterpreter ().createLayout (PLScript.parse (sXML), null);
    final PLText aText = (PLText) aPDF.getAllPageSets ().getFirstOrNull ().getAllElements ().getFirstOrNull ();
    return aText.getFontSpec ().getPreloadFont ();
  }

  @Test
  public void testReference () throws PDFCreationException
  {
    // The first font does not exist, so "Open Sans" from the class path is used
    final String sXML = "<document " +
                        NS +
                        ">" +
                        "<font-family id='body' fonts=\"'Does Not Exist', Open Sans, helvetica\" />" +
                        "<pageset margin='40' font-family='body'><text>#{s}</text></pageset></document>";
    final String s = "Xaver schreibt für Wikipedia zum Spaß quälend lang über Yoga, Soja und Öko.\n" +
                     "Die heiße Zypernsonne quälte Max und Victoria ja böse auf dem Weg bis zur Küste.\n" +
                     "Tataa: €";
    PLScriptTestComparer.renderAndCompare (new PLScriptInterpreter ().createLayout (PLScript.parse (sXML),
                                                                                     Map.of ("s", s)),
                                           "pltext/font-open-sans.pdf");
  }

  @Test
  public void testFallback ()
  {
    // A standard font family as the last candidate
    assertSame (PreloadFont.TIMES,
                _getFontOfFirstText ("<document " +
                                     NS +
                                     "><font-family id='x' fonts='NoSuchFont, times' />" +
                                     "<pageset><text font-family='x'>a</text></pageset></document>"));
    // Nothing available: helvetica
    assertSame (PreloadFont.REGULAR,
                _getFontOfFirstText ("<document " +
                                     NS +
                                     "><font-family id='x' fonts='NoSuchFont, \"Other Font\"' />" +
                                     "<pageset><text font-family='x'>a</text></pageset></document>"));
    // A family declared before can be a candidate; the variants are kept
    assertSame (PreloadFont.MONOSPACE_BOLD,
                _getFontOfFirstText ("<document " +
                                     NS +
                                     "><font-family id='a' fonts='courier' /><font-family id='b' fonts='NoSuchFont, a' />" +
                                     "<pageset><text font-family='b' font-weight='bold'>a</text></pageset></document>"));
  }

  @Test
  public void testVariants ()
  {
    final PLFontFamily aFamily = PLScriptFontResolver.createFromFontResources ("open sans", false);
    final PreloadFont aRegular = aFamily.resolve (false, false);
    final PreloadFont aBold = aFamily.resolve (true, false);
    final PreloadFont aItalic = aFamily.resolve (false, true);
    final PreloadFont aBoldItalic = aFamily.resolve (true, true);
    // The IDs consist of name, type, style and weight
    assertEquals ("Open Sans:ttf:regular:400", aRegular.getID ());
    assertTrue (aBold.getID (), !aBold.getID ().contains ("italic") && aBold.getID ().endsWith (":700"));
    assertEquals ("Open Sans:ttf:italic:400", aItalic.getID ());
    assertTrue (aBoldItalic.getID (), aBoldItalic.getID ().contains ("italic") && aBoldItalic.getID ().endsWith (":700"));
    assertNotEquals (aRegular, aBold);

    assertNull (PLScriptFontResolver.createFromFontResources ("No such font", false));
  }

  @Test
  public void testFontList ()
  {
    assertEquals (new CommonsArrayList <> ("Open Sans", "Lato 2", "helvetica"),
                  PLScript.splitFontList (" 'Open Sans' , \"Lato 2\",helvetica "));
  }

  @Test
  public void testErrors ()
  {
    for (final String sXML : new String [] { "<document " + NS + "><font-family fonts='times' /><pageset /></document>",
                                             "<document " + NS + "><font-family id='a' /><pageset /></document>",
                                             "<document " + NS + "><font-family id='a' fonts='times,' /><pageset /></document>",
                                             "<document " + NS + "><font-family id='a' fonts='times' src='x' /><pageset /></document>",
                                             "<document " +
                                                                                                                         NS +
                                                                                                                         "><font-family id='a' fonts='times' /><font-family id='a' fonts='courier' /><pageset /></document>" })
      try
      {
        PLScript.parse (sXML);
        fail (sXML);
      }
      catch (final PLScriptException ex)
      {
        // expected
      }
  }
}
