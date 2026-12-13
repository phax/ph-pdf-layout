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
package com.helger.pdflayout.richtext.element;

import java.io.File;

import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.junit.Test;

import com.helger.pdflayout.PDFCreationException;
import com.helger.pdflayout.PageLayoutPDF;
import com.helger.pdflayout.base.PLColor;
import com.helger.pdflayout.base.PLPageSet;
import com.helger.pdflayout.richtext.PLRichTextTestComparer;
import com.helger.pdflayout.richtext.run.PLFontFamily;
import com.helger.pdflayout.spec.BorderStyleSpec;
import com.helger.pdflayout.spec.EHorzAlignment;
import com.helger.pdflayout.spec.LineDashPatternSpec;

/**
 * Fill colour, border, padding and margin of a {@link PLRichText} must be drawn like for a
 * <code>PLText</code>, also when the text is split over pages.
 *
 * @author Philip Helger
 */
public final class PLRichTextFillBorderTest
{
  private static final PLFontFamily FONT_FAMILY = PLFontFamily.timesNewRoman ();
  private static final String LOREM = "Lorem ipsum dolor sit amet, consetetur sadipscing elitr, " +
                                      "sed diam nonumy eirmod tempor invidunt ut labore et dolore magna " +
                                      "aliquyam erat, sed diam voluptua. At vero eos et accusam et justo " +
                                      "duo dolores et ea rebum. ";

  @Test
  public void testFillBorder () throws PDFCreationException
  {
    final PLPageSet aPS = new PLPageSet (PDRectangle.A5).setMargin (30);

    aPS.addElement (PLRichText.createFromMarkup ("Fill only with **bold** text", FONT_FAMILY, 11f, PLColor.BLACK)
                              .setFillColor (new PLColor (0xff, 0xf2, 0xb3)));
    aPS.addElement (PLRichText.createFromMarkup ("Border and padding, *italic* text", FONT_FAMILY, 11f, PLColor.BLACK)
                              .setBorder (new BorderStyleSpec (PLColor.RED, 1f))
                              .setPadding (4)
                              .setMarginTop (6));
    aPS.addElement (PLRichText.createFromMarkup ("Fill, dashed border, padding and margin,\\\nover two lines and centred",
                                                 FONT_FAMILY,
                                                 11f,
                                                 PLColor.BLACK)
                              .setHorzAlign (EHorzAlignment.CENTER)
                              .setFillColor (new PLColor (0xe0, 0xe8, 0xff))
                              .setBorder (new BorderStyleSpec (PLColor.BLUE, new LineDashPatternSpec (3, 2), 0.5f))
                              .setPadding (3, 8)
                              .setMargin (6, 20));
    // Long text that is split over pages - every part gets fill and border
    aPS.addElement (PLRichText.createFromMarkup (LOREM.repeat (12), FONT_FAMILY, 11f, PLColor.BLACK)
                              .setFillColor (new PLColor (0xe8, 0xf5, 0xe8))
                              .setBorder (new BorderStyleSpec (PLColor.GREEN, 1f))
                              .setPadding (5)
                              .setMarginTop (6));

    final PageLayoutPDF aLayout = new PageLayoutPDF ().addPageSet (aPS);
    PLRichTextTestComparer.renderAndCompare (aLayout, new File ("target/test-pdfs/richtext-fill-border.pdf"));
  }
}
