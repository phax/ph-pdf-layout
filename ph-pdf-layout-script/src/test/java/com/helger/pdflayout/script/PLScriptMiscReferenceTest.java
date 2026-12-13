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
import static org.junit.Assert.assertNotNull;

import java.io.File;
import java.io.IOException;
import java.util.Map;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDDocumentOutline;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem;
import org.jspecify.annotations.NonNull;
import org.junit.Test;

import com.helger.base.string.StringHelper;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsHashMap;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsMap;
import com.helger.io.resource.ClassPathResource;
import com.helger.pdflayout.PDFCreationException;
import com.helger.pdflayout.base.EPLPlaceholder;

/**
 * Creates the reference PDFs of <code>PLExternalLinkTest</code>, <code>PageLayoutPDFTest</code> and
 * <code>PageLayoutPDF820FeaturesTest</code> (ph-pdf-layout) with the script
 * <code>scripts/reference/misc.xml</code> and compares them pixel by pixel.
 *
 * @author Philip Helger
 */
public final class PLScriptMiscReferenceTest
{
  private static final PLScript SCRIPT = PLScript.read (new ClassPathResource ("scripts/reference/misc.xml"));
  private static final String LID = "Lorem ipsum dolor sit amet, consetetur sadipscing elitr, sed diam nonumy eirmod tempor invidunt ut labore et dolore magna aliquyam erat, sed diam voluptua. At vero eos et accusam et justo duo dolores et ea rebum. Stet clita kasd gubergren, no sea takimata sanctus est Lorem ipsum dolor sit amet. Lorem ipsum dolor sit amet, consetetur sadipscing elitr, sed diam nonumy eirmod tempor invidunt ut labore et dolore magna aliquyam erat, sed diam voluptua. At vero eos et accusam et justo duo dolores et ea rebum. Stet clita kasd gubergren, no sea takimata sanctus est Lorem ipsum dolor sit amet.";

  private static void _compare (@NonNull final String sTest,
                                @NonNull final Map <String, Object> aData) throws PDFCreationException
  {
    final ICommonsMap <String, Object> aAllData = new CommonsHashMap <> (aData);
    aAllData.put ("test", sTest);
    PLScriptTestComparer.renderAndCompare (new PLScriptInterpreter ().createLayout (SCRIPT, aAllData), sTest + ".pdf");
  }

  @Test
  public void testBasic () throws PDFCreationException
  {
    final PLScriptInterpreter aInterpreter = new PLScriptInterpreter ();
    // Calculated from the page numbers while rendering
    aInterpreter.setPreRenderContextCustomizer (aCtx -> {
      final int nTotal = aCtx.getPlaceholderAsInt (EPLPlaceholder.TOTAL_PAGE_COUNT.getVariable (), -1);
      aCtx.addPlaceholder ("${pages-1}", nTotal - 1);
    });
    final ICommonsMap <String, Object> aData = new CommonsHashMap <> ();
    aData.put ("test", "test1");
    aData.put ("col1", "Spalte 1 mit Text Spalte 1 mit Text Spalte 1 mit Text Spalte 1 mit Text Spalte 1 mit Text Spalte 1 mit Text Spalte 1 mit Text Spalte 1 mit Text Spalte 1 mit Text Spalte 1 mit Text Spalte 1 mit Text Spalte 1 mit Text ");
    aData.put ("col2", "Spalte 2 mit Text Spalte 2 mit Text Spalte 2 mit Text Spalte 2 mit Text Spalte 2 mit Text Spalte 2 mit Text Spalte 2 mit Text Spalte 2 mit Text Spalte 2 mit Text Spalte 2 mit Text Spalte 2 mit Text Spalte 2 mit Text ");
    aData.put ("t", "Zeile 2\nZeile 3\nTäst Täst Täst Täst Täst Tästlangeswort Täst Täst Täst Täst Täst Tästlangeswort Täst Täst Täst Täst Täst Tästlangeswort Täst Täst Täst Täst Täst Tästlangeswort Täst Täst Täst Täst Täst Tästlangeswort Täst Täst Täst Täst Täst Tästlangeswort Täst Täst Täst Täst Täst Tästlangeswort Täst Täst Täst Täst Täst Tästlangeswort Täst Täst Täst Täst Täst Tästlangeswort Täst Täst Täst Täst Täst Tästlangeswort Täst Täst Täst Täst Täst Tästlangeswort Täst Täst Täst Täst Täst Tästlangeswort Täst Täst Täst Täst Täst Tästlangeswort Täst Täst Täst Täst Täst Tästlangeswort Täst Täst Täst Täst Täst Tästlangeswort Täst Täst Täst Täst Täst Tästlangeswort Täst Täst Täst Täst Täst Tästlangeswort Täst Täst Täst Täst Täst Tästlangeswort Täst Täst Täst Täst Täst Tästlangeswort Täst Täst Täst Täst Täst Tästlangeswort Täst Täst Täst Täst Täst Tästlangeswort Täst Täst Täst Täst Täst Tästlangeswort Täst Täst Täst Täst Täst Tästlangeswort ");
    aData.put ("squareSize", Float.valueOf (PDRectangle.A4.getWidth ()));
    PLScriptTestComparer.renderAndCompare (aInterpreter.createLayout (SCRIPT, aData), "test1.pdf");
  }

  @Test
  public void testExternalLinkBasic () throws PDFCreationException
  {
    _compare ("plexternallink/basic", Map.of ());
  }

  @Test
  public void testExternalLinkPageBreak () throws PDFCreationException
  {
    _compare ("plexternallink/pagebreak", Map.of ("andOn", StringHelper.getRepeated ("And on and on and on\n", 10)));
  }

  @Test
  public void testCreatePDFProperties () throws PDFCreationException
  {
    _compare ("test-properties", Map.of ("title", "Special chars €!\"§$%&/()=\uFFE5"));
  }

  @Test
  public void testPageLayoutPDFMarginPadding () throws PDFCreationException
  {
    _compare ("test2", Map.of ("lid", LID, "lidShort", LID.substring (0, LID.length () / 3)));
  }

  @Test
  public void testDINLetter () throws PDFCreationException
  {
    _compare ("test-din-letter", Map.of ());
  }

  @Test
  public void testCreate820FeaturesDemo () throws PDFCreationException, IOException
  {
    _compare ("test-820-features", Map.of ());

    // The outline is not visible in the pages, so check it separately
    try (final PDDocument aDoc = Loader.loadPDF (new File ("target/test-pdfs/reference/test-820-features.pdf")))
    {
      final PDDocumentOutline aOutline = aDoc.getDocumentCatalog ().getDocumentOutline ();
      assertNotNull (aOutline);
      final ICommonsList <String> aTitles = new CommonsArrayList <> ();
      for (final PDOutlineItem aItem : aOutline.children ())
      {
        aTitles.add (aItem.getTitle ());
        for (final PDOutlineItem aChild : aItem.children ())
          aTitles.add ("  " + aChild.getTitle ());
      }
      assertEquals (new CommonsArrayList <> ("1. Introduction",
                                             "  1.1 Why this library exists",
                                             "  1.2 Document model",
                                             "2. New in 8.2.0",
                                             "  2.1 Anchors and internal links",
                                             "  2.2 PDF outlines (bookmarks)",
                                             "3. Conclusion"),
                    aTitles);
    }
  }
}
