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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.junit.Test;

import com.helger.base.string.StringHelper;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.io.resource.ClassPathResource;
import com.helger.pdflayout.PDFCreationException;
import com.helger.pdflayout.script.expr.PLScriptValues;

/**
 * Creates the PDF of the minimal example invoice of phlox (https://github.com/phax/phlox), the
 * visualiser of EN 16931 invoices, with the script <code>scripts/reference/phlox.xml</code> and
 * compares it pixel by pixel with the PDF created by phlox with its default template
 * (<code>phlox/minimal-invoice-en.pdf</code>, created with the same version of ph-pdf-layout).
 *
 * @author Philip Helger
 */
public final class PLScriptPhloxReferenceTest
{
  private static final PLScript SCRIPT = PLScript.read (new ClassPathResource ("scripts/reference/phlox.xml"));

  /** The page margin of phlox: 20 mm */
  private static final float MARGIN = 56.692913f;
  private static final float CONTENT_WIDTH = PDRectangle.A4.getWidth () - (MARGIN + MARGIN);
  private static final float BODY_FONT_SIZE = 10f;
  private static final float TABLE_HEADER_FONT_SIZE = 7.5f;
  private static final float MIN_COLUMN_WIDTH = 14f;
  /** The gap between the cells of a row */
  private static final float ROW_GAP = 14f;

  /**
   * The column widths of a table as calculated by phlox: each column gets the width of its longest
   * word first, so that amounts do not wrap, and the rest of the width is shared in proportion to
   * the longest content of the columns.
   *
   * @param aRows
   *        The texts of the cells, row by row. May not be <code>null</code>.
   * @param nHeaderRows
   *        The number of header rows at the beginning, which use a smaller font.
   * @param aCellPercent
   *        The width of the cell of a row the table is in, in percent, or <code>null</code> if the
   *        table is not in a row.
   * @return The widths as percentages, e.g. <code>"40.0% 60.0%"</code>.
   */
  @NonNull
  static String getPhloxColumnWidths (@NonNull final List <?> aRows,
                                      final int nHeaderRows,
                                      @Nullable final Float aCellPercent)
  {
    // In a row, the table has the width of its cell
    final float fContentWidth = aCellPercent == null ? CONTENT_WIDTH
                                                     : CONTENT_WIDTH * aCellPercent.floatValue () / 100f - ROW_GAP;
    final int nColumns = PLScriptValues.getAsList (aRows.get (0)).size ();
    final float [] aWeights = new float [nColumns];
    final int [] aLongestWords = new int [nColumns];
    final float fHeaderScale = TABLE_HEADER_FONT_SIZE * 1.1f / BODY_FONT_SIZE;
    for (int i = 0; i < nColumns; ++i)
      aWeights[i] = 9f;
    int nRow = 0;
    for (final Object aRow : aRows)
    {
      int nCol = 0;
      for (final Object aCell : PLScriptValues.getAsList (aRow))
      {
        if (nCol >= nColumns)
          break;
        final String sText = PLScriptValues.getAsString (aCell);
        aWeights[nCol] = Math.max (aWeights[nCol], Math.min (sText.length (), 40));
        int nWord = 0;
        for (final String sWord : StringHelper.getExploded (' ', sText))
          nWord = Math.max (nWord, sWord.length ());
        final int nWordLength = nRow < nHeaderRows ? Math.round (nWord * fHeaderScale) : nWord;
        aLongestWords[nCol] = Math.max (aLongestWords[nCol], nWordLength);
        nCol++;
      }
      nRow++;
    }

    final float fCharWidth = BODY_FONT_SIZE * 0.56f;
    final float [] aMin = new float [nColumns];
    float fMinSum = 0;
    float fWeightSum = 0;
    for (int i = 0; i < nColumns; ++i)
    {
      aMin[i] = aLongestWords[i] * fCharWidth + 8f;
      fMinSum += aMin[i];
      fWeightSum += aWeights[i];
    }
    final float fRest = Math.max (0f, fContentWidth - fMinSum);
    final float [] ret = new float [nColumns];
    float fSum = 0;
    for (int i = 0; i < nColumns; ++i)
    {
      ret[i] = aMin[i] + fRest * aWeights[i] / fWeightSum;
      fSum += ret[i];
    }
    for (int i = 0; i < nColumns; ++i)
      ret[i] = ret[i] * 100f / fSum;

    final float fMinPercent = MIN_COLUMN_WIDTH * 100f / fContentWidth;
    fSum = 0;
    for (int i = 0; i < nColumns; ++i)
      fSum += Math.max (ret[i], fMinPercent);
    if (fSum > 100.001f)
      for (int i = 0; i < nColumns; ++i)
        ret[i] = Math.max (ret[i], fMinPercent) * 100f / fSum;

    final StringBuilder aSB = new StringBuilder ();
    for (final float f : ret)
    {
      if (aSB.length () > 0)
        aSB.append (' ');
      aSB.append (Float.toString (f)).append ('%');
    }
    return aSB.toString ();
  }

  @NonNull
  private static PLScriptInterpreter _createInterpreter ()
  {
    return new PLScriptInterpreter ().registerFunction ("phloxColumnWidths",
                                                        (c, a) -> getPhloxColumnWidths (PLScriptValues.getAsList (a.get (0)),
                                                                                        PLScriptValues.getAsBigDecimal (a.get (1))
                                                                                                      .intValue (),
                                                                                        a.size () > 2 && a.get (2) != null ? Float.valueOf (PLScriptValues.getAsBigDecimal (a.get (2))
                                                                                                                                                         .floatValue ())
                                                                                                                           : null));
  }

  @NonNull
  private static Map <String, Object> _createMinimalInvoice ()
  {
    final ICommonsList <Object> aLines = new CommonsArrayList <> ();
    aLines.add (Map.of ("id",
                        "1",
                        "name",
                        "Test item",
                        "quantity",
                        new BigDecimal ("4"),
                        "unitName",
                        "one",
                        "price",
                        new BigDecimal ("25.00"),
                        "vatCategoryName",
                        "Standard rate",
                        "vatRate",
                        new BigDecimal ("20.00"),
                        "netAmount",
                        new BigDecimal ("100.00")));
    final ICommonsList <Object> aVat = new CommonsArrayList <> ();
    aVat.add (Map.of ("categoryName",
                      "Standard rate",
                      "taxableAmount",
                      new BigDecimal ("100.00"),
                      "rate",
                      new BigDecimal ("20.00"),
                      "taxAmount",
                      new BigDecimal ("20.00")));
    return Map.ofEntries (Map.entry ("typeLabel", "Invoice"),
                          Map.entry ("number", "D25A-MIN-INV-1"),
                          Map.entry ("issueDate", LocalDate.of (2026, 1, 15)),
                          Map.entry ("currency", "EUR"),
                          Map.entry ("currencySymbol", "€"),
                          Map.entry ("typeCode", "380"),
                          Map.entry ("typeCodeName", "Commercial invoice"),
                          Map.entry ("seller", Map.of ("name", "Seller Ltd")),
                          Map.entry ("buyer", Map.of ("name", "Buyer Ltd")),
                          Map.entry ("lines", aLines),
                          Map.entry ("vatBreakdown", aVat),
                          Map.entry ("totals",
                                     Map.of ("lineNet",
                                             new BigDecimal ("100.00"),
                                             "withoutVat",
                                             new BigDecimal ("100.00"),
                                             "vat",
                                             new BigDecimal ("20.00"),
                                             "withVat",
                                             new BigDecimal ("120.00"),
                                             "due",
                                             new BigDecimal ("120.00"))),
                          Map.entry ("specificationId", "urn:cen.eu:en16931:2026"),
                          Map.entry ("businessProcess", "urn:fdc:peppol.eu:2017:poacc:billing:01:1.0"));
  }

  @Test
  public void testColumnWidths ()
  {
    // The widths phlox calculated for the tables of the minimal invoice
    assertEquals ("46.30191% 53.69809%",
                  getPhloxColumnWidths (List.of (List.of ("Invoice issue date", "January 15, 2026"),
                                                 List.of ("Invoice currency code", "EUR"),
                                                 List.of ("Invoice type code", "380 — Commercial invoice")),
                                        0,
                                        Float.valueOf (100)));
    assertEquals ("48.340454% 51.659542%",
                  getPhloxColumnWidths (List.of (List.of ("Amount due", "€\u00a0120.00")), 0, Float.valueOf (42)));
  }

  @Test
  public void testMinimalInvoice () throws PDFCreationException
  {
    PLScriptTestComparer.renderAndCompare (_createInterpreter ().createLayout (SCRIPT,
                                                                                Map.of ("invoice", _createMinimalInvoice ())),
                                           "phlox/minimal-invoice-en.pdf");
  }
}
