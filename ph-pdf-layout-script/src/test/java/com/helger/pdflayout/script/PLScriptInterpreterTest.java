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
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import javax.imageio.ImageIO;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.junit.Test;

import com.helger.collection.commons.CommonsLinkedHashMap;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsOrderedMap;
import com.helger.io.resource.ClassPathResource;
import com.helger.pdflayout.PDFCreationException;
import com.helger.pdflayout.PageLayoutPDF;
import com.helger.pdflayout.base.IPLElement;
import com.helger.pdflayout.base.IPLRenderableObject;
import com.helger.pdflayout.element.box.PLBox;
import com.helger.pdflayout.element.image.AbstractPLImage;
import com.helger.pdflayout.element.list.PLBulletPointList;
import com.helger.pdflayout.element.table.PLTable;
import com.helger.pdflayout.element.text.PLText;
import com.helger.pdflayout.element.vbox.PLVBox;
import com.helger.pdflayout.richtext.element.PLRichText;
import com.helger.pdflayout.richtext.markup.IPLMarkupToken;
import com.helger.pdflayout.richtext.markup.PLMarkupParser;
import com.helger.pdflayout.script.expr.PLScriptFunctionRegistry;
import com.helger.pdflayout.script.expr.PLScriptValues;
import com.helger.pdflayout.spec.PreloadFont;
import com.helger.pdflayout.tagging.EPLStructureRole;

/**
 * End-to-end tests for {@link PLScriptInterpreter}: scripts are evaluated, rendered and the text of
 * the created PDF is checked.
 *
 * @author Philip Helger
 */
public final class PLScriptInterpreterTest
{
  private static final File TARGET_DIR = new File ("target/test-pdfs");
  private static final String NS = "xmlns='" + PLScript.NAMESPACE_URI + "' version='" + PLScript.VERSION_1_0 + "'";

  @NonNull
  private static String _renderAndGetText (@NonNull final PLScript aScript,
                                           @Nullable final Map <String, ?> aData,
                                           @NonNull final String sFilename,
                                           @NonNull final PLScriptInterpreter aInterpreter) throws PDFCreationException,
                                                                                                IOException
  {
    final PageLayoutPDF aPDF = aInterpreter.createLayout (aScript, aData);
    TARGET_DIR.mkdirs ();
    final File aFile = new File (TARGET_DIR, sFilename);
    aPDF.renderTo (aFile);
    try (final PDDocument aDoc = Loader.loadPDF (aFile))
    {
      return new PDFTextStripper ().getText (aDoc);
    }
  }

  @NonNull
  private static String _renderAndGetText (@NonNull final String sXML,
                                           @Nullable final Map <String, ?> aData,
                                           @NonNull final String sFilename) throws PDFCreationException, IOException
  {
    return _renderAndGetText (PLScript.parse (sXML), aData, sFilename, new PLScriptInterpreter ());
  }

  @NonNull
  private static String _doc (@NonNull final String sPageSetContent)
  {
    return "<document " + NS + "><pageset>" + sPageSetContent + "</pageset></document>";
  }

  private static void _assertContains (@NonNull final String sText, @NonNull final String... aExpected)
  {
    for (final String sExpected : aExpected)
      assertTrue ("Missing '" + sExpected + "' in:\n" + sText, sText.contains (sExpected));
  }

  @NonNull
  private static Map <String, Object> _map (@NonNull final Object... aKeyValues)
  {
    // Keeps the order and allows null values
    final ICommonsOrderedMap <String, Object> ret = new CommonsLinkedHashMap <> ();
    for (int i = 0; i < aKeyValues.length; i += 2)
      ret.put ((String) aKeyValues[i], aKeyValues[i + 1]);
    return ret;
  }

  @NonNull
  private static Map <String, Object> _createInvoice (final boolean bPaid)
  {
    return _map ("number",
                 "2026-001",
                 "currency",
                 "EUR",
                 "paid",
                 Boolean.valueOf (bPaid),
                 "terms",
                 Integer.valueOf (30),
                 "reference",
                 "INV_2026*001",
                 "seller",
                 _map ("name", "Seller Ltd", "address", List.of ("1 Main Street", "1010 Vienna")),
                 "buyer",
                 _map ("name", "Buyer plc", "address", List.of ("2 High Street", "London")),
                 "lines",
                 List.of (_map ("name",
                                "Consulting",
                                "qty",
                                Integer.valueOf (10),
                                "amount",
                                new BigDecimal ("1000.00"),
                                "details",
                                List.of ("Analysis", "Design", "Review")),
                          _map ("name", "Licence", "qty", Integer.valueOf (1), "amount", new BigDecimal ("234.50"))));
  }

  @Test
  public void testInvoice () throws Exception
  {
    final PLScript aScript = PLScript.read (new ClassPathResource ("scripts/invoice.xml"));

    String sText = _renderAndGetText (aScript,
                                      Map.of ("invoice", _createInvoice (false)),
                                      "script-invoice-open.pdf",
                                      new PLScriptInterpreter ());
    _assertContains (sText,
                     "Invoice 2026-001",
                     "Seller Ltd",
                     "1010 Vienna",
                     "Buyer plc",
                     "Consulting",
                     "a. Analysis",
                     "c. Review",
                     "1,000.00",
                     "234.50",
                     "1,234.50 EUR",
                     "Please pay 1,234.50 EUR within 30 days.",
                     // Data is escaped and not interpreted as markup
                     "Reference: INV_2026*001",
                     "Page 1 of 1");

    // Same script, other data
    sText = _renderAndGetText (aScript,
                               Map.of ("invoice", _createInvoice (true)),
                               "script-invoice-paid.pdf",
                               new PLScriptInterpreter ());
    _assertContains (sText, "Paid - thank you.");
    assertTrue (!sText.contains ("Please pay"));
  }

  @Test
  public void testNestedListsWithRecursiveMacro () throws Exception
  {
    final Map <String, Object> aChapters = _map ("chapters",
                                                 List.of (_map ("label",
                                                                "Introduction",
                                                                "children",
                                                                List.of (_map ("label", "Motivation"),
                                                                         _map ("label",
                                                                               "Goals",
                                                                               "children",
                                                                               List.of (_map ("label", "Primary goal"),
                                                                                        _map ("label", "Secondary goal"))))),
                                                          _map ("label", "Design", "children", List.of ()),
                                                          _map ("label", "Summary")));
    final String sText = _renderAndGetText (PLScript.read (new ClassPathResource ("scripts/tree.xml")),
                                            aChapters,
                                            "script-tree.pdf",
                                            new PLScriptInterpreter ());
    _assertContains (sText,
                     "Table of contents",
                     "1. Introduction",
                     "a. Motivation",
                     "b. Goals",
                     "Primary goal",
                     "2. Design",
                     "3. Summary",
                     // the matrix of squares from a list literal of lists
                     "1 4 9",
                     "49 64 81");
  }

  @Test
  public void testControlFlow () throws Exception
  {
    final String sText = _renderAndGetText (_doc ("<let name='x' value='3' />" +
                                                  "<for-each var='i' in='range(0, x)' status='s'>" +
                                                  "  <text>Item #{s.number}/#{s.count}#{s.last ? ' (last)' : ''}</text>" +
                                                  "</for-each>" +
                                                  "<for-each var='e' in='m'><text>#{e.key}=#{e.value}</text></for-each>" +
                                                  "<if test='empty(nothing)'><text>nothing is empty</text></if>" +
                                                  "<let name='x' value='x * 2' /><text>x is now #{x}</text>" +
                                                  "<text>Line 1<br/>   Line  2   </text>"),
                                            _map ("m", _map ("a", "1", "b", "2"), "nothing", null),
                                            "script-control.pdf");
    _assertContains (sText,
                     "Item 1/3",
                     "Item 3/3 (last)",
                     "a=1",
                     "b=2",
                     "nothing is empty",
                     "x is now 6",
                     "Line 1\nLine 2");
  }

  @Test
  public void testSlotStylesAndCustomFunction () throws Exception
  {
    final String sXML = "<document " +
                        NS +
                        " font-family='times'>" +
                        "<style id='base' font-size='12' />" +
                        "<style id='warn' extends='base' color='red' border='1 red' padding='4' />" +
                        "<macro name='panel'><param name='title' /><param name='suffix' default='\"!\"' />" +
                        "  <box style='warn'><vbox><text font-weight='bold'>#{title}#{suffix}</text><slot /></vbox></box>" +
                        "</macro>" +
                        "<pageset size='A5'>" +
                        "  <let name='who' value='\"caller\"' />" +
                        "  <call macro='panel' title='Attention'><text>Slot sees the #{who} scope: #{greet(who)}</text></call>" +
                        "  <hbox><col width='30%'>left</col><col width='20' /><col>right</col></hbox>" +
                        "  <link href='https://github.com/phax/ph-pdf-layout'>Project page</link>" +
                        "</pageset></document>";
    final PLScriptInterpreter aInterpreter = new PLScriptInterpreter ().registerFunction ("greet",
                                                                                         (c, a) -> "Hello " +
                                                                                              PLScriptValues.getAsString (a.get (0)));
    final String sText = _renderAndGetText (PLScript.parse (sXML), null, "script-slot.pdf", aInterpreter);
    _assertContains (sText, "Attention!", "Slot sees the caller scope: Hello caller", "left", "right", "Project page");
  }

  @Test
  public void testLocaleAndDates () throws Exception
  {
    final String sXML = "<document " +
                        NS +
                        " locale='de-DE' title='Report #{formatDate(today())}'><pageset>" +
                        "<text>Total: #{formatNumber(amount, '#,##0.00')} / #{formatCurrency(amount, 'EUR', 'en-GB')}</text>" +
                        "<text>Due: #{formatDate(plusDays(issued, 14), 'long')}</text>" +
                        "<text>Created: #{formatDateTime(now(), 'dd.MM.yyyy HH:mm')}</text>" +
                        "<if test='issued lt today()'><text>Issued in the past</text></if>" +
                        "</pageset></document>";
    final PLScriptInterpreter aInterpreter = new PLScriptInterpreter ().setClock (Clock.fixed (Instant.parse ("2026-12-13T09:15:30Z"),
                                                                                             ZoneId.of ("Europe/Vienna")));
    final String sText = _renderAndGetText (PLScript.parse (sXML),
                                            _map ("amount", new BigDecimal ("1234.5"), "issued", LocalDate.of (2026, 11, 30)),
                                            "script-locale.pdf",
                                            aInterpreter);
    _assertContains (sText,
                     "Total: 1.234,50 / €1,234.50",
                     "Due: 14. Dezember 2026",
                     "Created: 13.12.2026 10:15",
                     "Issued in the past");
  }

  @Test
  public void testAlignComparison () throws Exception
  {
    final String sText = _renderAndGetText (PLScript.read (new ClassPathResource ("scripts/align-comparison.xml")),
                                            null,
                                            "script-align-comparison.pdf",
                                            new PLScriptInterpreter ());
    _assertContains (sText, "align-to=\"available\"", "align-to=\"text\"", "Page 1 of 1");
    _assertError (_doc ("<text align-to='page'>x</text>"), null, "Attribute 'align-to'", null);
  }

  @Test
  public void testValueWhitespaceIsKept ()
  {
    // Literal whitespace is normalised, whitespace of values is kept
    final PageLayoutPDF aPDF = new PLScriptInterpreter ().createLayout (PLScript.parse (_doc ("<text>\n   Start:  #{v}  \n</text>")),
                                                                        Map.of ("v", "a\n  b \n"));
    final PLText aText = (PLText) aPDF.getAllPageSets ().getFirstOrNull ().getAllElements ().getFirstOrNull ();
    assertEquals ("Start: a\n  b \n", aText.getText ());
  }

  @Test
  public void testRichTextBlocksIndentation ()
  {
    // The common indentation is removed, one more space is one more level
    final PageLayoutPDF aPDF = new PLScriptInterpreter ().createLayout (PLScript.parse (_doc ("<richtext-blocks>\n" +
                                                                                               "        -+Item #{v}\n" +
                                                                                               "         -+Sub item\n" +
                                                                                               "      </richtext-blocks>")),
                                                                        Map.of ("v", "*1*"));
    final PLVBox aVBox = (PLVBox) aPDF.getAllPageSets ().getFirstOrNull ().getAllElements ().getFirstOrNull ();
    assertEquals (2, aVBox.getRowCount ());
    final IPLElement <?> aItem = (IPLElement <?>) aVBox.getRowElementAtIndex (0);
    final IPLElement <?> aSubItem = (IPLElement <?>) aVBox.getRowElementAtIndex (1);
    assertTrue (aSubItem.getMarginLeft () > aItem.getMarginLeft ());
  }

  @Test
  public void testRichTextFontWeightAndRowSplittable ()
  {
    final PageLayoutPDF aPDF = new PLScriptInterpreter ().createLayout (PLScript.parse (_doc ("<richtext font-weight='bold'>a *b*</richtext>" +
                                                                                               "<richtext font-style='italic'>a **b**</richtext>" +
                                                                                               "<table widths='*'><row splittable='false'><cell>x</cell></row><row><cell>y</cell></row></table>" +
                                                                                               "<list type='decimal' rich-marker='true'><item>a</item><item marker='*'>b</item></list>")),
                                                                        null);
    final ICommonsList <? extends IPLRenderableObject <?>> aElements = aPDF.getAllPageSets ()
                                                                         .getFirstOrNull ()
                                                                         .getAllElements ();
    // Bold is the base, the markup toggles italic
    final PLRichText aBold = (PLRichText) aElements.get (0);
    assertEquals (PreloadFont.REGULAR_BOLD, aBold.getAllRuns ().get (0).getFontSpec ().getPreloadFont ());
    assertEquals (PreloadFont.REGULAR_BOLD_ITALIC, aBold.getAllRuns ().get (1).getFontSpec ().getPreloadFont ());
    final PLRichText aItalic = (PLRichText) aElements.get (1);
    assertEquals (PreloadFont.REGULAR_ITALIC, aItalic.getAllRuns ().get (0).getFontSpec ().getPreloadFont ());
    assertEquals (PreloadFont.REGULAR_BOLD_ITALIC, aItalic.getAllRuns ().get (1).getFontSpec ().getPreloadFont ());
    final PLTable aTable = (PLTable) aElements.get (2);
    // Rich text markers, escaped
    final PLBulletPointList aList = (PLBulletPointList) aElements.get (3);
    final PLRichText aMarker1 = (PLRichText) aList.getBulletPointCreator ().getBulletPointElement (0);
    assertEquals ("1.", aMarker1.getAllRuns ().get (0).getText ());
    final PLRichText aMarker2 = (PLRichText) aList.getBulletPointCreator ().getBulletPointElement (1);
    assertEquals ("*", aMarker2.getAllRuns ().get (0).getText ());
    assertFalse (aTable.getRowAtIndex (0).isVertSplittable ());
    assertTrue (aTable.getRowAtIndex (1).isVertSplittable ());
  }

  @Test
  public void testRole ()
  {
    final PageLayoutPDF aPDF = new PLScriptInterpreter ().createLayout (PLScript.parse (_doc ("<text role='h1'>Title</text><box role='BlockQuote'>x</box>")),
                                                                        null);
    final ICommonsList <? extends IPLRenderableObject <?>> aElements = aPDF.getAllPageSets ()
                                                                         .getFirstOrNull ()
                                                                         .getAllElements ();
    assertEquals (EPLStructureRole.H1, ((PLText) aElements.get (0)).getStructureRole ());
    assertEquals (EPLStructureRole.BLOCK_QUOTE, ((PLBox) aElements.get (1)).getStructureRole ());
    _assertError (_doc ("<text role='Heading'>x</text>"), null, "unknown structure role 'Heading'", null);
  }

  @NonNull
  private static String _getTextOfPage (@NonNull final PageLayoutPDF aPDF, final int nPage) throws Exception
  {
    TARGET_DIR.mkdirs ();
    final File aFile = new File (TARGET_DIR, "script-keep-together.pdf");
    aPDF.renderTo (aFile);
    try (final PDDocument aDoc = Loader.loadPDF (aFile))
    {
      final PDFTextStripper aStripper = new PDFTextStripper ();
      aStripper.setStartPage (nPage);
      aStripper.setEndPage (nPage);
      return aStripper.getText (aDoc);
    }
  }

  @Test
  public void testKeepTogether () throws Exception
  {
    // A text of about 70% of the page height after a text of 40%
    final String sXML = "<document " +
                        NS +
                        "><pageset size='A5' margin='20'>" +
                        "<text>#{lines (40, 'Filler')}</text>" +
                        "<text keep-together='#{ratio}'>#{lines (70, 'Kept')}</text>" +
                        "</pageset></document>";
    final PLScriptInterpreter aInterpreter = new PLScriptInterpreter ().registerFunction ("lines", (c, a) -> {
      // So many lines that they fill the percentage of the page
      final int nLines = PLScriptValues.getAsBigDecimal (a.get (0)).intValue () * 48 / 100;
      final StringBuilder aSB = new StringBuilder ();
      for (int i = 0; i < nLines; ++i)
        aSB.append (PLScriptValues.getAsString (a.get (1))).append (' ').append (i).append ('\n');
      return aSB.toString ().trim ();
    });
    // Kept together: the second text starts on page 2
    String sPage1 = _getTextOfPage (aInterpreter.createLayout (PLScript.parse (sXML), Map.of ("ratio", "90%")), 1);
    assertFalse (sPage1, sPage1.contains ("Kept 0"));
    // Higher than 50% of the page: it is split, and starts on page 1
    sPage1 = _getTextOfPage (aInterpreter.createLayout (PLScript.parse (sXML), Map.of ("ratio", "50%")), 1);
    assertTrue (sPage1, sPage1.contains ("Kept 0"));

    _assertError (_doc ("<box keep-together='90%' splittable='true'>x</box>"), null, "cannot be combined", null);
    _assertError (_doc ("<vbox keep-together='abc'><text>x</text></vbox>"), null, "Attribute 'keep-together'", null);
    _assertError (_doc ("<hbox keep-together='0%'><text>x</text></hbox>"), null, "must be > 0", null);
  }

  @Test
  public void testDocumentParams () throws Exception
  {
    final String sXML = "<document " +
                        NS +
                        "><param name='title' default=\"'Default title'\" />" +
                        "<param name='theme' default=\"{fg: 'red', bg: 'white'}\" />" +
                        "<param name='required' required='false' />" +
                        "<pageset><text>#{title} #{theme.fg} #{theme.bg} #{required eq null}</text></pageset></document>";
    final PLScript aScript = PLScript.parse (sXML);
    _assertContains (_renderAndGetText (aScript, null, "script-params.pdf", new PLScriptInterpreter ()),
                     "Default title red white true");
    // The provided map is merged with the default
    _assertContains (_renderAndGetText (aScript,
                                        Map.of ("title", "Other", "theme", Map.of ("fg", "blue"), "required", "x"),
                                        "script-params.pdf",
                                        new PLScriptInterpreter ()),
                     "Other blue white false");

    _assertError ("<document " + NS + "><param name='p' /><pageset><text>#{p}</text></pageset></document>",
                  null,
                  "The script requires the parameter 'p'",
                  null);
    _assertError ("<document " + NS + "><param name='p' default='1 +' /><pageset /></document>",
                  null,
                  "Parameter 'p'",
                  null);
  }

  @Test
  public void testFunctions () throws Exception
  {
    final String sXML = "<document " +
                        NS +
                        ">" +
                        "<let name='currency' value=\"'EUR'\" />" +
                        "<function name='amount'><param name='x' /><param name='code' default='currency' />" +
                        "  <let name='formatted' value=\"formatNumber (x, '0.00')\" />" +
                        "  <return value=\"formatted + ' ' + code\" /></function>" +
                        "<function name='factorial'><param name='n' /><return value='n le 1 ? 1 : n * factorial (n - 1)' /></function>" +
                        "<function name='safeLink'><param name='url' />" +
                        "  <return value=\"matches (url, '(?i)https?://.+') ? 'link' : 'text'\" /></function>" +
                        "<pageset><text>#{amount (12.5)} #{amount (3, 'USD')} #{factorial (5)} #{safeLink ('https://x.org')} #{safeLink ('javascript:x')}</text></pageset>" +
                        "</document>";
    _assertContains (_renderAndGetText (PLScript.parse (sXML), null, "script-functions.pdf", new PLScriptInterpreter ()),
                     "12.50 EUR 3.00 USD 120 link text");

    final String sPrefix = "<document " + NS + ">";
    // A function only sees the global variables and its parameters
    _assertError (sPrefix +
                  "<function name='f'><return value='local' /></function>" +
                  "<pageset><let name='local' value='1' /><text>#{f ()}</text></pageset></document>",
                  null,
                  "Undefined variable 'local'",
                  null);
    _assertError (sPrefix + "<function name='f'><return value='f ()' /></function><pageset><text>#{f ()}</text></pageset></document>",
                  null,
                  "Maximum function nesting depth",
                  null);
    _assertError (sPrefix + "<function name='f'><param name='a' /><return value='a' /></function><pageset><text>#{f ()}</text></pageset></document>",
                  null,
                  "requires the argument 'a'",
                  null);
    _assertError (sPrefix + "<function name='f'><return value='1' /></function><pageset><text>#{f (1)}</text></pageset></document>",
                  null,
                  "expects at most 0 argument(s)",
                  null);
    // A function of the interpreter cannot be replaced by the script
    try
    {
      new PLScriptInterpreter ().registerFunction ("custom", (c, a) -> "x")
                                .createLayout (PLScript.parse (sPrefix +
                                                               "<function name='custom'><return value='1' /></function><pageset /></document>"),
                                               null);
      fail ();
    }
    catch (final PLScriptException ex)
    {
      assertTrue (ex.getMessage (), ex.getDetailMessage ().contains ("already exists"));
    }

    // Parse time errors
    for (final String sBody : new String [] { "<function name='f' />",
                                              "<function name='1f'><return value='1' /></function>",
                                              "<function name='f'><return value='1' /><let name='a' value='1' /></function>",
                                              "<function name='f'><let name='a' value='1' /><param name='p' /><return value='1' /></function>",
                                              "<function name='f'><text>x</text><return value='1' /></function>",
                                              "<function name='f'><return value='1' /></function><function name='f'><return value='2' /></function>" })
      try
      {
        PLScript.parse (sPrefix + sBody + "<pageset /></document>");
        fail (sBody);
      }
      catch (final PLScriptException ex)
      {
        // expected
      }
  }

  @Test
  public void testBuiltInFunctionsCannotBeReplaced ()
  {
    assertTrue (PLScriptFunctionRegistry.isBuiltInFunction ("upper"));
    assertFalse (PLScriptFunctionRegistry.isBuiltInFunction ("custom"));
    assertFalse (PLScriptFunctionRegistry.isBuiltInFunction (null));

    // Not from Java
    final PLScriptInterpreter aInterpreter = new PLScriptInterpreter ();
    try
    {
      aInterpreter.registerFunction ("upper", (c, a) -> "x");
      fail ();
    }
    catch (final IllegalArgumentException ex)
    {
      assertTrue (ex.getMessage (), ex.getMessage ().contains ("'upper' cannot be replaced"));
    }
    // A function registered from Java may be replaced from Java
    aInterpreter.registerFunction ("custom", (c, a) -> "x").registerFunction ("custom", (c, a) -> "y");

    // Not from the script: an error when parsing
    for (final String sName : new String [] { "upper", "round", "formatDate", "raw", "matches" })
      try
      {
        PLScript.parse ("<document " +
                        NS +
                        "><function name='" +
                        sName +
                        "'><return value='1' /></function><pageset /></document>");
        fail (sName);
      }
      catch (final PLScriptException ex)
      {
        assertTrue (ex.getMessage (), ex.getDetailMessage ().contains ("The built-in function '" + sName + "' cannot be replaced"));
      }
  }

  @Test
  public void testFunctionDuration ()
  {
    // fib (22) needs tens of thousands of calls
    final PLScript aScript = PLScript.parse ("<document " +
                                             NS +
                                             "><function name='fib'><param name='n' />" +
                                             "<return value='n lt 2 ? n : fib (n - 1) + fib (n - 2)' /></function>" +
                                             "<pageset><text>#{fib (n)}</text></pageset></document>");
    // The defaults are enough
    assertEquals (PLScriptInterpreter.DEFAULT_MAX_FUNCTION_DURATION, new PLScriptInterpreter ().getMaxFunctionDuration ());
    new PLScriptInterpreter ().createLayout (aScript, Map.of ("n", Integer.valueOf (10)));

    // Per call
    try
    {
      new PLScriptInterpreter ().setMaxFunctionDuration (Duration.ofMillis (1))
                                .createLayout (aScript, Map.of ("n", Integer.valueOf (22)));
      fail ();
    }
    catch (final PLScriptException ex)
    {
      assertTrue (ex.getMessage (), ex.getDetailMessage ().contains ("Maximum function duration of 1 ms per call exceeded in 'fib'"));
    }

    // In total: many short calls
    final PLScript aManyCalls = PLScript.parse ("<document " +
                                                NS +
                                                "><function name='fib'><param name='n' />" +
                                                "<return value='n lt 2 ? n : fib (n - 1) + fib (n - 2)' /></function>" +
                                                "<pageset><for-each var='i' in='#{range (1, 2000)}'><text>#{fib (8)}</text></for-each></pageset></document>");
    try
    {
      new PLScriptInterpreter ().setMaxTotalFunctionDuration (Duration.ofMillis (2)).createLayout (aManyCalls, null);
      fail ();
    }
    catch (final PLScriptException ex)
    {
      assertTrue (ex.getMessage (), ex.getDetailMessage ().contains ("Maximum function duration of 2 ms in total exceeded in 'fib'"));
    }

    try
    {
      new PLScriptInterpreter ().setMaxFunctionDuration (Duration.ZERO);
      fail ();
    }
    catch (final IllegalArgumentException ex)
    {
      // expected
    }
  }

  @Test
  public void testVersion ()
  {
    final String sNS = "xmlns='" + PLScript.NAMESPACE_URI + "'";
    assertEquals (PLScript.VERSION_1_0,
                  PLScript.parse ("<document " + sNS + " version='1.0'><pageset /></document>").getVersion ());
    for (final String [] aCase : new String [] [] { { "<document " + sNS + "><pageset /></document>",
                                                      "The attribute 'version' of <document> is required" },
                                                    { "<document " + sNS + " version='1.1'><pageset /></document>",
                                                      "The version '1.1' is not supported" },
                                                    { "<document " + sNS + " version='#{v}'><pageset /></document>",
                                                      "is not supported" },
                                                    { "<document version='1.0'><pageset /></document>",
                                                      "must be in the namespace" },
                                                    { "<document " + sNS + " version='1.0'><pageset xmlns='' /></document>",
                                                      "must be in the namespace" },
                                                    { "<document xmlns='urn:other' version='1.0'><pageset /></document>",
                                                      "unsupported namespace" } })
      try
      {
        new PLScriptInterpreter ().createLayout (PLScript.parse (aCase[0]), null);
        fail (aCase[0]);
      }
      catch (final PLScriptException ex)
      {
        assertTrue (ex.getMessage (), ex.getDetailMessage ().contains (aCase[1]));
      }
  }

  @NonNull
  private static float [] _getImageSize (@NonNull final String sImageAttrs, @NonNull final String sDataURL)
  {
    final PageLayoutPDF aPDF = new PLScriptInterpreter ().createLayout (PLScript.parse (_doc ("<image src='#{src}' " +
                                                                                              sImageAttrs +
                                                                                              " />")),
                                                                        Map.of ("src", sDataURL));
    final AbstractPLImage <?> aImage = (AbstractPLImage <?>) aPDF.getAllPageSets ().getFirstOrNull ().getAllElements ().get (0);
    return new float [] { aImage.getImageWidth (), aImage.getImageHeight () };
  }

  @Test
  public void testImageFit () throws Exception
  {
    // An image of 200 x 100 pixels
    final ByteArrayOutputStream aBAOS = new ByteArrayOutputStream ();
    ImageIO.write (new BufferedImage (200, 100, BufferedImage.TYPE_INT_RGB), "png", aBAOS);
    final String sDataURL = "data:image/png;base64," + Base64.getEncoder ().encodeToString (aBAOS.toByteArray ());

    // fill (default): the box size
    assertArrayEquals (new float [] { 180, 69 }, _getImageSize ("width='180' height='69'", sDataURL), 0.001f);
    assertArrayEquals (new float [] { 180, 69 }, _getImageSize ("width='180' height='69' fit='fill'", sDataURL), 0.001f);
    // contain: limited by the height
    assertArrayEquals (new float [] { 138, 69 }, _getImageSize ("width='180' height='69' fit='contain'", sDataURL), 0.001f);
    // contain: limited by the width
    assertArrayEquals (new float [] { 100, 50 }, _getImageSize ("width='100' height='69' fit='contain'", sDataURL), 0.001f);
    // contain enlarges, scale-down does not
    assertArrayEquals (new float [] { 400, 200 }, _getImageSize ("width='400' height='300' fit='contain'", sDataURL), 0.001f);
    assertArrayEquals (new float [] { 200, 100 }, _getImageSize ("width='400' height='300' fit='scale-down'", sDataURL), 0.001f);
    assertArrayEquals (new float [] { 138, 69 }, _getImageSize ("width='180' height='69' fit='scale-down'", sDataURL), 0.001f);

    _assertError (_doc ("<image src='#{src}' width='100' fit='contain' />"), Map.of ("src", sDataURL), "requires both 'width' and 'height'", null);
    _assertError (_doc ("<image src='#{src}' width='100' height='10' fit='cover' />"), Map.of ("src", sDataURL), "fit", null);
  }

  @Test
  public void testPlaceholders () throws Exception
  {
    // Only <placeholder> elements are replaced; "${...}" from the script or the data is plain text
    final Map <String, ?> aData = Map.of ("v", "${total-page-count}", "a", "$", "b", "{total-page-count}");
    final String sXML = _doc ("<placeholder-value name='ph' value='#{v}' />" +
                              "<text>A <placeholder id='total-page-number'/>/<placeholder id='total-page-count'/> " +
                              "${total-page-count} #{v} #{a}#{b}</text>" +
                              "<richtext>B **<placeholder id='total-page-count'/>** ${total-page-count} #{v} #{a}#{b} " +
                              "#{raw ('**' + escapeMarkup (v) + '**')}</richtext>" +
                              "<text>C <placeholder id='ph'/> <placeholder id='undefined'/></text>" +
                              "<box>D <placeholder id='total-page-count'/></box>");
    _assertContains (_renderAndGetText (sXML, aData, "script-placeholders.pdf"),
                     "A 1/1 ${total-page-count} ${total-page-count} ${total-page-count}",
                     "B 1 ${total-page-count} ${total-page-count} ${total-page-count} ${total-page-count}",
                     // The value of a placeholder is shown as it is; an undefined one with its name
                     "C ${total-page-count} ${undefined}",
                     // Also in the text of an item
                     "D 1");

    _assertError (_doc ("<text><placeholder id='a b'/></text>"), null, "Invalid placeholder id 'a b'", null);
    _assertError (_doc ("<text><placeholder /></text>"), null, "The attribute 'id' is required", null);
    _assertError (_doc ("<text><placeholder id='x' name='y'/></text>"), null, "Unknown attribute 'name'", null);
  }

  @Test
  public void testEscapeMarkup ()
  {
    final String sOriginal = "a*b**c__d_e`f~~g~h{color:#ff0000}i\\j\\*k{_}";
    final StringBuilder aSB = new StringBuilder ();
    for (final IPLMarkupToken aToken : new PLMarkupParser ().parse (PLScriptEvaluator.escapeMarkup (sOriginal)))
    {
      assertTrue ("Unexpected token " + aToken, aToken instanceof IPLMarkupToken.Text);
      aSB.append (((IPLMarkupToken.Text) aToken).getText ());
    }
    assertEquals (sOriginal, aSB.toString ());
  }

  private static void _assertError (@NonNull final String sXML,
                                    @Nullable final Map <String, ?> aData,
                                    @NonNull final String sExpectedMessagePart,
                                    @Nullable final String sExpectedPath)
  {
    try
    {
      new PLScriptInterpreter ().createLayout (PLScript.parse (sXML), aData);
      fail ("Expected an error containing '" + sExpectedMessagePart + "'");
    }
    catch (final PLScriptException ex)
    {
      assertTrue (ex.getMessage (), ex.getDetailMessage ().contains (sExpectedMessagePart));
      if (sExpectedPath != null)
        assertEquals (ex.getMessage (), sExpectedPath, ex.getElementPath ());
    }
  }

  @Test
  public void testErrors ()
  {
    _assertError (_doc ("<text colour='red'>x</text>"), null, "Unknown attribute 'colour'", "/document/pageset[1]/text[1]");
    _assertError (_doc ("<text>a</text><text>#{foo}</text>"), null, "Undefined variable 'foo'", "/document/pageset[1]/text[2]");
    _assertError (_doc ("<para>x</para>"), null, "Unknown or misplaced element <para>", "/document/pageset[1]/para[1]");
    _assertError (_doc ("<table widths='* *'><for-each var='r' in='[1]'><row><cell>a<text>b</text></cell></row></for-each></table>"),
                  null,
                  "Text and elements cannot be mixed",
                  "/document/pageset[1]/table[1]/for-each[1]/row[1]/cell[1]");
    _assertError (_doc ("<table widths='*'>text</table>"), null, "Text is not allowed in <table>", null);
    _assertError (_doc ("<table widths='2* 1*'><row><cell>a</cell></row></table>"), null, "Weighted star values", null);
    _assertError (_doc ("<vbox><page-break /></vbox>"), null, "only allowed directly in a <pageset>", null);
    _assertError (_doc ("<text font-size='abc'>x</text>"), null, "Attribute 'font-size'", null);
    _assertError (_doc ("<call macro='nope' />"), null, "Unknown macro 'nope'", null);
    _assertError (_doc ("<slot />"), null, "only allowed inside a macro", null);
    _assertError ("<document " +
                  NS +
                  "><macro name='m'><param name='p' /><text>#{p}</text></macro><pageset><call macro='m' /></pageset></document>",
                  null,
                  "requires the argument 'p'",
                  null);
    _assertError ("<document " +
                  NS +
                  "><macro name='m'><text>#{outer}</text></macro><pageset><let name='outer' value='1' /><call macro='m' /></pageset></document>",
                  null,
                  "Undefined variable 'outer'",
                  "/document/macro[1]/text[1]");
    _assertError ("<document " +
                  NS +
                  "><macro name='m'><call macro='m' /></macro><pageset><call macro='m' /></pageset></document>",
                  null,
                  "Maximum macro nesting depth",
                  null);
    _assertError (_doc ("<list><item marker='x'>a</item></list>"), null, "not allowed in a list of the type 'bullet'", null);
    _assertError (_doc ("<list type='circle'><item marker='x'>a</item></list>"),
                  null,
                  "not allowed in a list of the type 'circle'",
                  null);
    _assertError (_doc ("<table widths='*' grid='full' grid-range='0 5 0 0'><row><cell>a</cell></row></table>"),
                  null,
                  "out of range",
                  null);
    _assertError (_doc ("<table widths='*' grid='full' grid-range='0 0'><row><cell>a</cell></row></table>"),
                  null,
                  "four numbers are required",
                  null);
    _assertError (_doc ("<table widths='*' grid-range='0 0 0 0'><row><cell>a</cell></row></table>"),
                  null,
                  "require the attribute 'grid'",
                  null);
    _assertError (_doc ("<image src='classpath:images/test1.png' encoding='original' />"),
                  null,
                  "only supported for JPEG images",
                  null);
    _assertError (_doc ("<placeholder-value name='a b' value='x' />"), null, "Invalid placeholder name 'a b'", null);
    _assertError ("<document " + NS + " total-page-count='5' leading-page-count='1'><pageset /></document>",
                  null,
                  "cannot be combined",
                  null);
    _assertError ("<document " + NS + "><outline><text>x</text></outline><pageset /></document>",
                  null,
                  "Only <entry> is allowed in <outline>",
                  null);
    _assertError ("<document " + NS + "><outline /><outline /><pageset /></document>", null, "Only one <outline>", null);
    _assertError ("<document " + NS + "><outline><entry target='x' /></outline><pageset /></document>",
                  null,
                  "'title' is required",
                  null);
    _assertError (_doc ("<list rich-marker='true'><item>a</item></list>"), null, "'rich-marker' is not allowed", null);
    _assertError ("<document " + NS + "><text>x</text></document>", null, "Only <pageset>", null);
    _assertError ("<document " + NS + " />", null, "no <pageset>", null);

    // Parse time errors
    for (final String sXML : new String [] { "<doc " + NS + " />",
                                             "<document " +
                                                                    NS +
                                                                    "><style id='a' extends='b' /><style id='b' extends='a' /></document>",
                                             "<document " + NS + "><style id='a' extends='x' /></document>",
                                             "<document xmlns='urn:other'><pageset /></document>" })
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
