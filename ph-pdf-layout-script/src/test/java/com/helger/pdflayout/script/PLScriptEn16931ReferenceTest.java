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
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.text.PDFTextStripper;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.junit.Test;

import com.helger.base.codec.base64.Base64;
import com.helger.base.io.stream.StreamHelper;
import com.helger.base.string.StringHelper;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsHashMap;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsMap;
import com.helger.io.resource.ClassPathResource;
import com.helger.pdflayout.PDFCreationException;
import com.helger.pdflayout.PageLayoutPDF;
import com.helger.pdflayout.richtext.markup.IPLMarkupToken;
import com.helger.pdflayout.richtext.markup.PLMarkupParser;
import com.helger.pdflayout.script.expr.PLScriptValues;

/**
 * Creates the PDFs of the minimal and the full example invoice of EN 16931:2026 with the script
 * <code>scripts/reference/en16931.xml</code> and compares them pixel by pixel with the reference
 * PDFs <code>en16931/*-invoice-en.pdf</code>. The reference PDFs were created by phlox
 * (https://github.com/phax/phlox) with the same version of ph-pdf-layout.
 *
 * @author Philip Helger
 */
public final class PLScriptEn16931ReferenceTest
{
  private static final PLScript SCRIPT = PLScript.read (new ClassPathResource ("scripts/reference/en16931.xml"));

  /** The page margin: 20 mm */
  private static final float MARGIN = 56.692913f;
  private static final float CONTENT_WIDTH = PDRectangle.A4.getWidth () - (MARGIN + MARGIN);
  private static final float BODY_FONT_SIZE = 10f;
  private static final float TABLE_HEADER_FONT_SIZE = 7.5f;
  private static final float MIN_COLUMN_WIDTH = 14f;
  /** The gap between the cells of a row */
  private static final float ROW_GAP = 14f;

  /**
   * The column widths of a table: each column gets the width of its longest word first, so that
   * amounts do not wrap, and the rest of the width is shared in proportion to the longest content
   * of the columns.
   *
   * @param aRows
   *        The rich text markup of the cells, row by row. The length of a cell is the length of its
   *        texts, and the words are taken from each text separately: a line break or an emphasis
   *        ends a text. May not be <code>null</code>.
   * @param nHeaderRows
   *        The number of header rows at the beginning, which use a smaller font.
   * @param aCellPercent
   *        The width of the cell of a row the table is in, in percent, or <code>null</code> if the
   *        table is not in a row.
   * @return The widths as percentages, e.g. <code>"40.0% 60.0%"</code>.
   */
  @NonNull
  static String getEn16931ColumnWidths (@NonNull final List <?> aRows,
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
        int nLength = 0;
        int nWord = 0;
        for (final IPLMarkupToken aToken : new PLMarkupParser ().parse (PLScriptValues.getAsString (aCell)))
          if (aToken instanceof final IPLMarkupToken.Text aText)
          {
            nLength += aText.getText ().length ();
            for (final String sWord : StringHelper.getExploded (' ', aText.getText ()))
              nWord = Math.max (nWord, sWord.length ());
          }
        aWeights[nCol] = Math.max (aWeights[nCol], Math.min (nLength, 40));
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
    return new PLScriptInterpreter ().registerFunction ("en16931ColumnWidths",
                                                        (c, a) -> getEn16931ColumnWidths (PLScriptValues.getAsList (a
                                                                                                                     .get (0)),
                                                                                          PLScriptValues.getAsBigDecimal (a.get (1))
                                                                                                        .intValue (),
                                                                                          a.size () > 2 &&
                                                                                                                      a.get (2) != null ? Float.valueOf (PLScriptValues.getAsBigDecimal (a.get (2))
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

  /**
   * @return A map from alternating keys and values, ignoring the keys with a <code>null</code>
   *         value.
   */
  @NonNull
  private static Map <String, Object> _map (@NonNull final Object... aKeyValues)
  {
    final ICommonsMap <String, Object> ret = new CommonsHashMap <> ();
    for (int i = 0; i < aKeyValues.length; i += 2)
      if (aKeyValues[i + 1] != null)
        ret.put ((String) aKeyValues[i], aKeyValues[i + 1]);
    return ret;
  }

  @NonNull
  private static BigDecimal _bd (@NonNull final String s)
  {
    return new BigDecimal (s);
  }

  @NonNull
  private static Map <String, Object> _address (@NonNull final String sLine1, @NonNull final String sLine2)
  {
    return _map ("lines", List.of (sLine1, sLine2), "countryName", "Austria");
  }

  /**
   * @return The full example invoice of EN 16931:2026 (<code>d25a-full-invoice-ubl.xml</code>),
   *         with the names of the codes in English.
   */
  @NonNull
  private static Map <String, Object> _createFullInvoice ()
  {
    // The EPC QR code of the credit transfer, as data URL
    final String sQRCode = "data:image/png;base64," +
                           Base64.encodeBytes (StreamHelper.getAllBytes (new ClassPathResource ("images/en16931-epc-qrcode.png")));
    final Map <String, Object> aLine = _map ("id",
                                             "1",
                                             "name",
                                             "Widget",
                                             "description",
                                             "A round widget",
                                             "sellerItemIdentifier",
                                             "SELLER-ART-1",
                                             "buyerItemIdentifier",
                                             "BUYER-ART-1",
                                             "standardIdentifier",
                                             "0160:1234567890128",
                                             "classification",
                                             _map ("identifier", "TST:CLASS-1", "version", "TST:1.0"),
                                             "originCountryName",
                                             "Austria",
                                             "attributes",
                                             List.of (_map ("name", "Colour", "value", "Blue"),
                                                      _map ("name", "Weight", "value", "2", "unit", "kg")),
                                             "quantity",
                                             _bd ("4"),
                                             "unitName",
                                             "one",
                                             "price",
                                             _bd ("25.00"),
                                             "grossPrice",
                                             _bd ("30.00"),
                                             "priceDiscount",
                                             _bd ("5.00"),
                                             "baseQuantity",
                                             _bd ("1"),
                                             "baseQuantityUnitName",
                                             "one",
                                             "vatCategoryName",
                                             "Standard rate",
                                             "vatRate",
                                             _bd ("20.00"),
                                             "netAmount",
                                             _bd ("100.00"),
                                             "allowances",
                                             List.of (_map ("reasonCodeName",
                                                            "Discount",
                                                            "reason",
                                                            "Line discount",
                                                            "baseAmount",
                                                            _bd ("100.00"),
                                                            "percentage",
                                                            _bd ("10.00"),
                                                            "amount",
                                                            _bd ("10.00"))),
                                             "charges",
                                             List.of (_map ("reasonCodeName",
                                                            "Freight service",
                                                            "reason",
                                                            "Line freight",
                                                            "baseAmount",
                                                            _bd ("100.00"),
                                                            "amount",
                                                            _bd ("10.00"))),
                                             "note",
                                             "Line one note",
                                             "objectIdentifier",
                                             "AVE:OBJ-1",
                                             "period",
                                             _map ("start",
                                                   LocalDate.of (2026, 1, 1),
                                                   "end",
                                                   LocalDate.of (2026, 1, 31)),
                                             "buyerAccountingReference",
                                             "LINE-COST-CENTRE");
    return _map ("number",
                 "D25A-FULL-INV-1",
                 "issueDate",
                 LocalDate.of (2026, 1, 15),
                 "dueDate",
                 LocalDate.of (2026, 2, 14),
                 "taxPointDate",
                 LocalDate.of (2026, 1, 10),
                 "currency",
                 "EUR",
                 "currencySymbol",
                 "€",
                 "vatCurrency",
                 "USD",
                 "vatCurrencySymbol",
                 "$",
                 "buyerReference",
                 "BUYER-REF-4711 (ADE)",
                 "typeCode",
                 "380",
                 "typeCodeName",
                 "Commercial invoice",
                 "seller",
                 _map ("name",
                       "Seller Ltd",
                       "tradingName",
                       "Seller Trading Name",
                       "address",
                       _address ("Main Street 1", "1010 Vienna"),
                       "identifier",
                       "0088:4035811234567",
                       "vatIdentifier",
                       "ATU12345678",
                       "legalRegistrationIdentifier",
                       "0198:FN123456x"),
                 "buyer",
                 _map ("name",
                       "Buyer Ltd",
                       "address",
                       _address ("Buyer Street 2", "5020 Salzburg"),
                       "vatIdentifier",
                       "ATU87654321"),
                 "delivery",
                 _map ("name",
                       "Delivery Site",
                       "address",
                       _address ("Delivery Road 7", "4020 Linz"),
                       "locationIdentifier",
                       "0088:4035811111111",
                       "date",
                       LocalDate.of (2026, 1, 12)),
                 "payee",
                 _map ("name",
                       "Payee Ltd",
                       "identifier",
                       "0088:4035822222222",
                       "legalRegistrationIdentifier",
                       "0198:FN999999z"),
                 "taxRepresentative",
                 _map ("name",
                       "Tax Rep GmbH",
                       "address",
                       _address ("Rep Street 3", "1020 Vienna"),
                       "vatIdentifier",
                       "ATU11111111"),
                 "invoicingPeriod",
                 _map ("start", LocalDate.of (2026, 1, 1), "end", LocalDate.of (2026, 1, 31)),
                 "references",
                 _map ("project",
                       "PROJECT-7",
                       "contract",
                       "CONTRACT-42",
                       "purchaseOrder",
                       "PO-2026-0001",
                       "salesOrder",
                       "SO-2026-9",
                       "receivingAdvice",
                       "RECEIPT-4",
                       "despatchAdvice",
                       "DESPATCH-3",
                       "tenderOrLot",
                       "TENDER-5",
                       "invoicedObject",
                       "AVE:METER-9",
                       "buyerAccounting",
                       "COST-CENTRE-1",
                       "precedingInvoices",
                       List.of (_map ("reference", "PREV-INV-1", "issueDate", LocalDate.of (2025, 12, 15)),
                                _map ("reference", "PREV-INV-2"))),
                 "notes",
                 List.of (_map ("subjectName", "General information", "text", "Header note")),
                 "lines",
                 List.of (aLine),
                 "allowances",
                 List.of (_map ("reason",
                                "Volume discount",
                                "reasonCodeName",
                                "Discount",
                                "baseAmount",
                                _bd ("100.00"),
                                "percentage",
                                _bd ("5.00"),
                                "amount",
                                _bd ("5.00"),
                                "vatCategoryName",
                                "Standard rate",
                                "vatRate",
                                _bd ("20.00"))),
                 "charges",
                 List.of (_map ("reason",
                                "Freight",
                                "reasonCodeName",
                                "Freight service",
                                "baseAmount",
                                _bd ("100.00"),
                                "amount",
                                _bd ("15.00"),
                                "vatCategoryName",
                                "Standard rate",
                                "vatRate",
                                _bd ("20.00"))),
                 "vatBreakdown",
                 List.of (_map ("categoryCode",
                                "S",
                                "categoryName",
                                "Standard rate",
                                "taxableAmount",
                                _bd ("100.00"),
                                "rate",
                                _bd ("20.00"),
                                "taxAmount",
                                _bd ("20.00")),
                          _map ("categoryCode",
                                "AE",
                                "categoryName",
                                "VAT Reverse charge",
                                "exemptionReasonCodeName",
                                "Reverse charge",
                                "exemptionReason",
                                "Reverse charge",
                                "taxableAmount",
                                _bd ("50.00"),
                                "rate",
                                _bd ("0.00"),
                                "taxAmount",
                                _bd ("0.00"))),
                 "totals",
                 _map ("lineNet",
                       _bd ("100.00"),
                       "allowances",
                       _bd ("5.00"),
                       "charges",
                       _bd ("15.00"),
                       "withoutVat",
                       _bd ("110.00"),
                       "vat",
                       _bd ("22.00"),
                       "vatInAccountingCurrency",
                       _bd ("24.20"),
                       "withVat",
                       _bd ("132.00"),
                       "paid",
                       _bd ("32.00"),
                       "due",
                       _bd ("100.00")),
                 "payment",
                 _map ("meansCodeName",
                       "SEPA credit transfer",
                       "meansText",
                       "SEPA credit transfer",
                       "remittanceInformation",
                       "REMIT-1",
                       "creditTransfers",
                       List.of (_map ("accountName",
                                      "Seller Account",
                                      "accountIdentifier",
                                      "AT611904300234573201",
                                      "bic",
                                      "GIBAATWWXXX")),
                       "qrCode",
                       sQRCode),
                 "paymentTerms",
                 List.of ("Net 30 days"),
                 "supportingDocuments",
                 List.of (_map ("reference",
                                "DOC-916",
                                "description",
                                "Supporting document",
                                "url",
                                "https://example.org/doc")),
                 "specificationId",
                 "urn:cen.eu:en16931:2026",
                 "businessProcess",
                 "urn:fdc:peppol.eu:2017:poacc:billing:01:1.0");
  }

  @Test
  public void testColumnWidths ()
  {
    // The widths of the tables of the minimal invoice
    assertEquals ("46.30191% 53.69809%",
                  getEn16931ColumnWidths (List.of (List.of ("Invoice issue date", "January 15, 2026"),
                                                   List.of ("Invoice currency code", "EUR"),
                                                   List.of ("Invoice type code", "380 — Commercial invoice")),
                                          0,
                                          Float.valueOf (100)));
    assertEquals ("48.340454% 51.659542%",
                  getEn16931ColumnWidths (List.of (List.of ("Amount due", "€\u00a0120.00")), 0, Float.valueOf (42)));
  }

  @Test
  public void testFullInvoice () throws PDFCreationException
  {
    PLScriptTestComparer.renderAndCompare (_createInterpreter ().createLayout (SCRIPT,
                                                                               Map.of ("invoice",
                                                                                       _createFullInvoice ())),
                                           "en16931/full-invoice-en.pdf");
  }

  @Test
  public void testParameters () throws Exception
  {
    // Change a label and the language, and keep all other defaults
    final PageLayoutPDF aPDF = _createInterpreter ().createLayout (SCRIPT,
                                                                   Map.of ("invoice",
                                                                           _createMinimalInvoice (),
                                                                           "language",
                                                                           "de",
                                                                           "formats",
                                                                           Map.of ("date", "d. MMMM yyyy"),
                                                                           "labels",
                                                                           Map.of ("BT-2", "Rechnungsdatum")));
    final File aFile = new File ("target/test-pdfs/en16931-parameters.pdf");
    aFile.getParentFile ().mkdirs ();
    aPDF.renderTo (aFile);
    try (final PDDocument aDoc = Loader.loadPDF (aFile))
    {
      final String sText = new PDFTextStripper ().getText (aDoc);
      assertTrue (sText,
                  sText.contains ("Rechnungsdatum 15. Jänner 2026") ||
                         sText.contains ("Rechnungsdatum 15. Januar 2026"));
      assertTrue (sText, sText.contains ("Invoice currency code"));
    }
  }

  @Test
  public void testMinimalInvoice () throws PDFCreationException
  {
    PLScriptTestComparer.renderAndCompare (_createInterpreter ().createLayout (SCRIPT,
                                                                               Map.of ("invoice",
                                                                                       _createMinimalInvoice ())),
                                           "en16931/minimal-invoice-en.pdf");
  }
}
