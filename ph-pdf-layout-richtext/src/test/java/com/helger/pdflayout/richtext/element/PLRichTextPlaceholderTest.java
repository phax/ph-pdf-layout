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
package com.helger.pdflayout.richtext.element;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.IOException;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.text.PDFTextStripper;
import org.jspecify.annotations.NonNull;
import org.junit.Test;

import com.helger.base.io.nonblocking.NonBlockingByteArrayOutputStream;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.pdflayout.PDFCreationException;
import com.helger.pdflayout.PageLayoutPDF;
import com.helger.pdflayout.base.PLColor;
import com.helger.pdflayout.base.PLPageSet;
import com.helger.pdflayout.element.text.PLText;
import com.helger.pdflayout.richtext.markup.PLMarkupParser;
import com.helger.pdflayout.richtext.run.PLFontFamily;
import com.helger.pdflayout.richtext.run.PLRichTextRun;
import com.helger.pdflayout.richtext.run.PLRichTextRunBuilder;
import com.helger.pdflayout.spec.FontSpec;
import com.helger.pdflayout.spec.PreloadFont;

/**
 * Tests the placeholders of the page in a {@link PLRichText}.
 *
 * @author Philip Helger
 */
public final class PLRichTextPlaceholderTest
{
  private static final String LITERAL = "$" + "{total-page-count}";

  @NonNull
  private static String _getText (@NonNull final PLPageSet aPS, final int nPage) throws IOException,
                                                                                  PDFCreationException
  {
    try (final NonBlockingByteArrayOutputStream aOS = new NonBlockingByteArrayOutputStream ())
    {
      new PageLayoutPDF ().addPageSet (aPS).renderTo (aOS);
      try (final PDDocument aDoc = Loader.loadPDF (aOS.toByteArray ()))
      {
        final PDFTextStripper aStripper = new PDFTextStripper ();
        if (nPage > 0)
        {
          aStripper.setStartPage (nPage);
          aStripper.setEndPage (nPage);
        }
        return aStripper.getText (aDoc);
      }
    }
  }

  @NonNull
  private static PLPageSet _createPageSetWithFooter ()
  {
    final PLPageSet aPS = new PLPageSet (PDRectangle.A6).setMargin (20);
    for (int i = 0; i < 40; ++i)
      aPS.addElement (new PLText ("line " + i, new FontSpec (PreloadFont.REGULAR, 10f)));
    aPS.setPageFooter (PLRichText.createFromMarkup ("**Page** {placeholder:total-page-number} of {placeholder:total-page-count} " +
                                                    "$\\{total-page-count\\}",
                                                    PLFontFamily.regular (),
                                                    8f,
                                                    PLColor.BLACK));
    return aPS;
  }

  @Test
  public void testMarkupToken ()
  {
    final ICommonsList <PLRichTextRun> aRuns = new PLRichTextRunBuilder (PLFontFamily.regular (), 10f, PLColor.BLACK).build (new PLMarkupParser ().parse ("a {placeholder:total-page-count} \\{placeholder:x\\}"));
    assertEquals (3, aRuns.size ());
    assertTrue (aRuns.get (1).isPlaceholder ());
    assertEquals (LITERAL, aRuns.get (1).getPlaceholder ());
    // An escaped token is text
    assertEquals (" {placeholder:x}", aRuns.get (2).getText ());
  }

  @Test
  public void testReplaced () throws IOException, PDFCreationException
  {
    // The placeholder token is replaced, "${...}" in the text is plain text
    final String sPage1 = _getText (_createPageSetWithFooter (), 1);
    assertTrue (sPage1, sPage1.contains ("Page 1 of 2 " + LITERAL));
    final String sPage2 = _getText (_createPageSetWithFooter (), 2);
    assertTrue (sPage2, sPage2.contains ("Page 2 of 2 " + LITERAL));
  }

  @Test
  public void testValueIsNeverWrapped () throws IOException, PDFCreationException
  {
    // A value with spaces that is wider than the footer stays one piece
    final PLPageSet aPS = new PLPageSet (PDRectangle.A6).setMargin (20);
    aPS.addElement (new PLText ("body", new FontSpec (PreloadFont.REGULAR, 10f)));
    aPS.setPageFooter (PLRichText.createFromMarkup ("A {placeholder:custom} B", PLFontFamily.regular (), 10f, PLColor.BLACK));
    aPS.setPreRenderContextCustomizer (aCtx -> aCtx.addPlaceholder ("$" + "{custom}",
                                                                    "one two three four five six seven eight nine ten eleven twelve"));
    final String sText = _getText (aPS, 1);
    assertTrue (sText, sText.contains ("one two three four five six seven eight nine ten eleven twelve"));
  }

  @Test
  public void testRunsFromLinesKeepTheBaseline ()
  {
    final FontSpec aFont = new FontSpec (PreloadFont.REGULAR, 10f);
    final ICommonsList <PLRichTextSegment> aSegments = new CommonsArrayList <> ();
    aSegments.add (new PLRichTextSegment ("x", aFont, null, 1f, new CommonsArrayList <> (), -0.4f));
    aSegments.add (new PLRichTextSegment ("2", aFont, null, 1f, new CommonsArrayList <> (), 0.15f, LITERAL));
    final ICommonsList <PLRichTextRun> aRuns = PLRichText.getRunsFromLines (new CommonsArrayList <> (new PLRichTextLine (aSegments,
                                                                                                                       2f,
                                                                                                                       true)));
    assertEquals (2, aRuns.size ());
    assertEquals (-0.4f, aRuns.get (0).getBaselineOffsetScale (), 0f);
    assertTrue (aRuns.get (1).isPlaceholder ());
    assertEquals (LITERAL, aRuns.get (1).getPlaceholder ());
    assertEquals (0.15f, aRuns.get (1).getBaselineOffsetScale (), 0f);
  }

  @Test
  public void testPlaceholderInSplitText () throws IOException, PDFCreationException
  {
    final StringBuilder aSB = new StringBuilder ("START {placeholder:total-page-count}  \n");
    for (int i = 0; i < 120; ++i)
      aSB.append ("Line ").append (i).append ("  \n");
    aSB.append ("END {placeholder:total-page-count}");
    final PLPageSet aPS = new PLPageSet (PDRectangle.A5);
    aPS.addElement (PLRichText.createFromMarkup (aSB.toString (), PLFontFamily.regular (), 10, PLColor.BLACK));

    final String sText = _getText (aPS, -1);
    // The number of pages is the number of the last "Line"
    assertTrue (sText, sText.contains ("START 3"));
    assertTrue (sText, sText.contains ("END 3"));
  }
}
