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

import static org.junit.Assert.assertTrue;

import java.io.File;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.Test;

import com.helger.pdflayout.PageLayoutPDF;
import com.helger.pdflayout.base.PLPageSet;
import com.helger.pdflayout.spec.FontSpec;
import com.helger.pdflayout.spec.PreloadFont;

/**
 * Test escaped placeholders in a {@link PLText} that is split over pages.
 *
 * @author Philip Helger
 */
public final class PLTextPlaceholderSplitTest
{
  @Test
  public void testEscapedPlaceholderInSplitText () throws Exception
  {
    final String sEscaped = "$$" + "{total-page-count}";
    final StringBuilder aSB = new StringBuilder ("START " + sEscaped + "\n");
    for (int i = 0; i < 120; ++i)
      aSB.append ("Line ").append (i).append ('\n');
    aSB.append ("END " + sEscaped);

    final PLPageSet aPS = new PLPageSet (PDRectangle.A5);
    aPS.addElement (new PLText (aSB.toString (), new FontSpec (PreloadFont.REGULAR, 10)).setReplacePlaceholder (true)
                                                                                        .setVertSplittable (true));
    final File aFile = new File ("pdf/pltext/placeholder-split.pdf");
    aFile.getParentFile ().mkdirs ();
    new PageLayoutPDF ().addPageSet (aPS).renderTo (aFile);

    try (final PDDocument aDoc = Loader.loadPDF (aFile))
    {
      assertTrue (aDoc.getNumberOfPages () > 1);
      final String sText = new PDFTextStripper ().getText (aDoc);
      // The escaped placeholder is shown literally on the first and on the last page
      final String sLiteral = "$" + "{total-page-count}";
      assertTrue (sText, sText.contains ("START " + sLiteral));
      assertTrue (sText, sText.contains ("END " + sLiteral));
    }
  }
}
