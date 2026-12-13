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

import org.jspecify.annotations.NonNull;
import org.junit.Test;

import com.helger.collection.commons.CommonsHashMap;
import com.helger.collection.commons.ICommonsMap;
import com.helger.io.resource.ClassPathResource;
import com.helger.pdflayout.PDFCreationException;
import com.helger.pdflayout.base.EPLPlaceholder;

/**
 * Creates the reference PDFs of <code>PLPageSetTest</code> (ph-pdf-layout) with the script
 * <code>scripts/reference/pageset.xml</code> and compares them pixel by pixel. The test with the
 * watermark created by a document customizer is not ported, as document customizers are Java only.
 *
 * @author Philip Helger
 */
public final class PLScriptPageSetReferenceTest
{
  private static final PLScript SCRIPT = PLScript.read (new ClassPathResource ("scripts/reference/pageset.xml"));

  private static void _compare (@NonNull final String sTest) throws PDFCreationException
  {
    final StringBuilder aPlaceholders = new StringBuilder ();
    for (final EPLPlaceholder e : new EPLPlaceholder [] { EPLPlaceholder.PAGESET_INDEX,
                                                          EPLPlaceholder.PAGESET_NUMBER,
                                                          EPLPlaceholder.PAGESET_COUNT,
                                                          EPLPlaceholder.PAGESET_PAGE_INDEX,
                                                          EPLPlaceholder.PAGESET_PAGE_NUMBER,
                                                          EPLPlaceholder.PAGESET_PAGE_COUNT,
                                                          EPLPlaceholder.TOTAL_PAGE_INDEX,
                                                          EPLPlaceholder.TOTAL_PAGE_NUMBER,
                                                          EPLPlaceholder.TOTAL_PAGE_COUNT })
      aPlaceholders.append (e.getVariable ()).append (" / ");
    aPlaceholders.append ("${custom-var}");

    final StringBuilder aLines = new StringBuilder ();
    for (int i = 0; i < 80; ++i)
      aLines.append ("Line ").append (i).append ('\n');

    final ICommonsMap <String, Object> aData = new CommonsHashMap <> ();
    aData.put ("test", sTest);
    aData.put ("header", "This is a page header that is repeated on every page.\nIt can have multiple lines etc.\n");
    aData.put ("footer", "This is a page footer that is repeated on every page.\nIt can have multiple lines etc.\n");
    aData.put ("placeholders", aPlaceholders.toString ());
    aData.put ("lines", aLines.toString ());
    PLScriptTestComparer.renderAndCompare (new PLScriptInterpreter ().createLayout (SCRIPT, aData),
                                           "plpageset/" + sTest + ".pdf");
  }

  @Test
  public void testHeader () throws PDFCreationException
  {
    _compare ("header");
  }

  @Test
  public void testHeaderAligned () throws PDFCreationException
  {
    _compare ("header-aligned");
  }

  @Test
  public void testHeaderTableAligned () throws PDFCreationException
  {
    _compare ("header-table-aligned");
  }

  @Test
  public void testFooter () throws PDFCreationException
  {
    _compare ("footer");
  }

  @Test
  public void testFooterAligned () throws PDFCreationException
  {
    _compare ("footer-aligned");
  }

  @Test
  public void testBoth () throws PDFCreationException
  {
    _compare ("both");
  }

  @Test
  public void testBothStyled () throws PDFCreationException
  {
    _compare ("both-styled");
  }

  @Test
  public void testWithPlaceholder () throws PDFCreationException
  {
    _compare ("placeholder");
  }

  @Test
  public void testWithPlaceholderCustomLeadingTrailing () throws PDFCreationException
  {
    _compare ("placeholder-custom-leading-trailing");
  }

  @Test
  public void testWithPlaceholderCustomTotal () throws PDFCreationException
  {
    _compare ("placeholder-custom-total");
  }

  @Test
  public void testMultiplePages () throws PDFCreationException
  {
    _compare ("multiple-pages");
  }

  @Test
  public void testFillColor () throws PDFCreationException
  {
    _compare ("fillcolor");
  }

  @Test
  public void testDifferentFirstPageHeaderFooter () throws PDFCreationException
  {
    _compare ("firstpage-different");
  }

  @Test
  public void testDifferentFirstPageHeader () throws PDFCreationException
  {
    _compare ("firstpage-different-header");
  }

  @Test
  public void testDifferentFirstPageFooter () throws PDFCreationException
  {
    _compare ("firstpage-different-footer");
  }

  @Test
  public void testNoFirstPageHeaderFooter () throws PDFCreationException
  {
    _compare ("firstpage-none");
  }

  @Test
  public void testOnlyFirstPageHeaderFooter () throws PDFCreationException
  {
    _compare ("firstpage-only");
  }

  @Test
  public void testFirstPageLarger () throws PDFCreationException
  {
    _compare ("firstpage-larger");
  }

  @Test
  public void testFirstPageSmaller () throws PDFCreationException
  {
    _compare ("firstpage-smaller");
  }
}
