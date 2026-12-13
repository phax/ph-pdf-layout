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
package com.helger.pdflayout.element.text;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.Test;

import com.helger.pdflayout.PageLayoutPDF;
import com.helger.pdflayout.base.EPLPlaceholder;
import com.helger.pdflayout.base.PLPageSet;
import com.helger.pdflayout.spec.FontSpec;
import com.helger.pdflayout.spec.PreloadFont;

/**
 * Test the placeholders of {@link PLText}, also when the text is split over pages.
 *
 * @author Philip Helger
 */
public final class PLTextPlaceholderSplitTest
{
  private static final FontSpec FONT = new FontSpec (PreloadFont.REGULAR, 10);
  private static final String LITERAL = "$" + "{total-page-count}";

  @Test
  public void testText ()
  {
    final PLText aText = new PLText ("Page ", FONT).addPlaceholder (EPLPlaceholder.TOTAL_PAGE_NUMBER)
                                                  .addText (" of ")
                                                  .addPlaceholder (EPLPlaceholder.TOTAL_PAGE_COUNT)
                                                  .addText (" ")
                                                  .addPlaceholder ("custom");
    assertTrue (aText.hasPlaceholders ());
    assertEquals ("Page " +
                  EPLPlaceholder.TOTAL_PAGE_NUMBER.getVariable () +
                  " of " +
                  EPLPlaceholder.TOTAL_PAGE_COUNT.getVariable () +
                  " $" +
                  "{custom}",
                  aText.getText ());
    // Plain text is never a placeholder
    assertFalse (new PLText (LITERAL, FONT).hasPlaceholders ());
    // The internal markers are no valid text
    assertEquals ("a\uFFFDb", new PLText ("a\uFDD0b", FONT).getText ());
  }

  @Test
  public void testMaxPlaceholders ()
  {
    // The markers are the noncharacters U+FDD0 to U+FDEF - see the Javadoc of MAX_PLACEHOLDERS before
    // changing this value
    assertEquals ("MAX_PLACEHOLDERS must not be increased", 32, AbstractPLText.MAX_PLACEHOLDERS);

    final PLText aText = new PLText ("", FONT);
    for (int i = 0; i < AbstractPLText.MAX_PLACEHOLDERS; ++i)
      aText.addPlaceholder ("p" + i);
    // The same placeholder again is fine
    aText.addPlaceholder ("p0");
    try
    {
      aText.addPlaceholder ("one-too-many");
      fail ();
    }
    catch (final IllegalStateException ex)
    {
      // expected
    }
  }

  @Test
  public void testPlaceholderInSplitText () throws Exception
  {
    final PLText aText = new PLText ("START ", FONT).addPlaceholder (EPLPlaceholder.TOTAL_PAGE_COUNT)
                                                   .addText (" " + LITERAL + "\n");
    for (int i = 0; i < 120; ++i)
      aText.addText ("Line " + i + "\n");
    aText.addText ("END ").addPlaceholder (EPLPlaceholder.TOTAL_PAGE_COUNT).addText (" " + LITERAL);
    aText.setVertSplittable (true);

    final PLPageSet aPS = new PLPageSet (PDRectangle.A5);
    aPS.addElement (aText);
    final File aFile = new File ("pdf/pltext/placeholder-split.pdf");
    aFile.getParentFile ().mkdirs ();
    new PageLayoutPDF ().addPageSet (aPS).renderTo (aFile);

    try (final PDDocument aDoc = Loader.loadPDF (aFile))
    {
      final int nPages = aDoc.getNumberOfPages ();
      assertTrue (nPages > 1);
      final String sText = new PDFTextStripper ().getText (aDoc);
      // The placeholder is replaced on the first and on the last page, the plain text stays
      assertTrue (sText, sText.contains ("START " + nPages + " " + LITERAL));
      assertTrue (sText, sText.contains ("END " + nPages + " " + LITERAL));
    }
  }
}
