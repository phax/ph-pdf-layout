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
import static org.junit.Assert.fail;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Map;

import javax.imageio.ImageIO;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.junit.Test;

import com.helger.base.string.StringHex;
import com.helger.collection.commons.CommonsLinkedHashMap;
import com.helger.collection.commons.ICommonsOrderedMap;
import com.helger.pdflayout.PageLayoutPDF;
import com.helger.pdflayout.base.IPLRenderableObject;
import com.helger.pdflayout.element.box.PLBox;
import com.helger.pdflayout.element.vbox.PLVBox;
import com.helger.pdflayout.richtext.element.PLRichText;
import com.helger.pdflayout.script.expr.PLScriptFunctionRegistry;
import com.helger.pdflayout.spec.EHorzAlignment;
import com.helger.xml.microdom.IMicroDocument;
import com.helger.xml.microdom.IMicroElement;
import com.helger.xml.microdom.serialize.MicroReader;

/**
 * Regression tests for the findings of the review of pull request 71.
 *
 * @author Philip Helger
 */
public final class PLScriptRegressionTest
{
  private static final String NS = "xmlns='" + PLScript.NAMESPACE_URI + "' version='" + PLScript.VERSION_1_0 + "'";

  @NonNull
  private static String _doc (@NonNull final String sBody)
  {
    return "<document " + NS + "><pageset>" + sBody + "</pageset></document>";
  }

  private static void _assertError (@NonNull final PLScriptInterpreter aInterpreter,
                                    @NonNull final String sXML,
                                    @Nullable final Map <String, ?> aData,
                                    @NonNull final String sExpectedMessagePart)
  {
    try
    {
      aInterpreter.createLayout (PLScript.parse (sXML), aData);
      fail ("Expected an error containing '" + sExpectedMessagePart + "'");
    }
    catch (final PLScriptException ex)
    {
      assertTrue (ex.getMessage (), ex.getDetailMessage ().contains (sExpectedMessagePart));
    }
  }

  @NonNull
  private static String _getText (@NonNull final PageLayoutPDF aPDF) throws Exception
  {
    final File aFile = new File ("target/test-pdfs/script-regression.pdf");
    aFile.getParentFile ().mkdirs ();
    aPDF.renderTo (aFile);
    try (final PDDocument aDoc = Loader.loadPDF (aFile))
    {
      return new PDFTextStripper ().getText (aDoc);
    }
  }

  @Test
  public void testStyleInheritanceDepth ()
  {
    final StringBuilder aSB = new StringBuilder ("<document " + NS + "><style id='s0' color='red' />");
    for (int i = 1; i <= 150; ++i)
      aSB.append ("<style id='s").append (i).append ("' extends='s").append (i - 1).append ("' />");
    aSB.append ("<pageset><text style='s150'>x</text></pageset></document>");
    try
    {
      PLScript.parse (aSB.toString ());
      fail ();
    }
    catch (final PLScriptException ex)
    {
      assertTrue (ex.getMessage (), ex.getDetailMessage ().contains ("The style inheritance is nested too deeply"));
    }
  }

  @Test
  public void testListLimits ()
  {
    final PLScriptInterpreter aInterpreter = new PLScriptInterpreter ().setMaxListSize (100);
    final ICommonsOrderedMap <String, Object> aMap = new CommonsLinkedHashMap <> ();
    for (int i = 0; i < 101; ++i)
      aMap.put ("k" + i, Integer.valueOf (i));
    for (final String sExpr : new String [] { "split (repeat ('a,', 100), ',')",
                                              "flatten ([range (0, 100), 1])",
                                              "keys (m)",
                                              "entries (m)" })
      _assertError (aInterpreter,
                    _doc ("<text>#{size (" + sExpr + ")}</text>"),
                    Map.of ("m", aMap),
                    "maximum of 100 list elements");
    _assertError (new PLScriptInterpreter ().setMaxListSize (1),
                  _doc ("<text>#{size ([1, 2])}</text>"),
                  null,
                  "maximum of 1 list elements");
  }

  @Test
  public void testStringLimits ()
  {
    final PLScriptInterpreter aInterpreter = new PLScriptInterpreter ().setMaxStringLength (1000);
    _assertError (aInterpreter, _doc ("<text>#{formatPercent (0.5, 1001)}</text>"), null, "between 0 and 1000");
    _assertError (aInterpreter,
                  _doc ("<text>#{formatPercent (0.5, 1000)}</text>"),
                  null,
                  "maximum string length of 1000");
    // Doubling with a template in a macro argument
    _assertError (aInterpreter,
                  "<document " +
                                NS +
                                "><macro name='m'><param name='s' /><param name='n' /><if test='n gt 0'>" +
                                "<call macro='m' s='#{s}#{s}' n='#{n - 1}' /></if></macro>" +
                                "<pageset><call macro='m' s='x' n='#{40}' /></pageset></document>",
                  null,
                  "maximum string length of 1000");
    // A list that contains the same list several times grows exponentially as a string
    _assertError (new PLScriptInterpreter (),
                  "<document " +
                                              NS +
                                              "><function name='nest'><param name='x' /><param name='n' />" +
                                              "<return value='n eq 0 ? x : nest ([x, x], n - 1)' /></function>" +
                                              "<pageset><text>#{size (str (nest ([1], 40)))}</text></pageset></document>",
                  null,
                  "would be longer than");
    _assertError (aInterpreter,
                  "<document " +
                                NS +
                                "><function name='nest'><param name='x' /><param name='n' />" +
                                "<return value='n eq 0 ? x : nest ([x, x], n - 1)' /></function>" +
                                "<pageset><text>#{size (str (nest ([1], 10)))}</text></pageset></document>",
                  null,
                  "maximum string length of 1000");
  }

  @Test
  public void testStringLiteralWithTemplateStart () throws Exception
  {
    final String sXML = _doc ("<let name='v' value=\"'#{x}'\" />" +
                              "<if test=\"contains (v, '#{')\"><text>#{v} yes</text></if>");
    assertTrue (_getText (new PLScriptInterpreter ().createLayout (PLScript.parse (sXML), null)).contains ("#{x} yes"));
  }

  @Test
  public void testParsedDocumentIsCopied () throws Exception
  {
    final IMicroDocument aDoc = MicroReader.readMicroXML (_doc ("<text>original</text>"));
    final PLScript aScript = PLScript.parse (aDoc);
    // Change the passed document after parsing
    final IMicroElement aText = aDoc.getDocumentElement ().getFirstChildElement ().getFirstChildElement ();
    aText.removeAllChildren ();
    aText.addText ("changed");
    final String sText = _getText (new PLScriptInterpreter ().createLayout (aScript, null));
    assertTrue (sText, sText.contains ("original"));
  }

  @Test
  public void testGlobalVariableIsNoMacroArgument () throws Exception
  {
    final String sMacros = "<macro name='m'><param name='title' default=\"'Default'\" /><text>#{title}</text></macro>" +
                           "<macro name='r'><param name='title' /><text>#{title}</text></macro>";
    final String sXML = "<document " + NS + ">" + sMacros + "<pageset><call macro='m' /></pageset></document>";
    final String sText = _getText (new PLScriptInterpreter ().createLayout (PLScript.parse (sXML),
                                                                            Map.of ("title", "Global")));
    assertTrue (sText, sText.contains ("Default"));
    _assertError (new PLScriptInterpreter (),
                  "<document " + NS + ">" + sMacros + "<pageset><call macro='r' /></pageset></document>",
                  Map.of ("title", "Global"),
                  "requires the argument 'title'");
  }

  @Test
  public void testFormatTimeOfLocalDateTimeUsesZone () throws Exception
  {
    final PLScriptInterpreter aInterpreter = new PLScriptInterpreter ().setClock (Clock.fixed (Instant.parse ("2026-03-05T00:00:00Z"),
                                                                                               ZoneId.of ("Europe/Vienna")));
    final String sXML = _doc ("<text>#{formatTime (dateTime ('2026-03-05T08:30'), 'HH:mm VV')}</text>");
    final String sText = _getText (aInterpreter.createLayout (PLScript.parse (sXML), null));
    assertTrue (sText, sText.contains ("08:30 Europe/Vienna"));
  }

  @Test
  public void testJoin () throws Exception
  {
    final String sXML = _doc ("<text>[#{join (['', 'x'], ',')}] [#{join ([null, 'a', ''], '-')}] [#{join ([], ',')}]</text>");
    final String sText = _getText (new PLScriptInterpreter ().createLayout (PLScript.parse (sXML), null));
    assertTrue (sText, sText.contains ("[,x] [-a-] []"));
    // A single item of the maximum length fits: no separator is counted before it
    new PLScriptInterpreter ().setMaxStringLength (1)
                              .createLayout (PLScript.parse (_doc ("<text>#{join (['a'], ',')}</text>")), null);
  }

  @Test
  public void testBlockMarkersInValues () throws Exception
  {
    // Values never create list items or resets; raw() may
    final String sXML = _doc ("<richtext-blocks>#{a}\nText #{b}\n#{raw ('-+item')}</richtext-blocks>");
    final String sText = _getText (new PLScriptInterpreter ().createLayout (PLScript.parse (sXML),
                                                                            Map.of ("a",
                                                                                    "-!keep this",
                                                                                    "b",
                                                                                    "x -+ y\n-# z")));
    assertTrue (sText, sText.contains ("-!keep this"));
    assertTrue (sText, sText.contains ("Text x -+ y"));
    assertTrue (sText, sText.contains ("-# z"));
    assertTrue (sText, sText.contains ("\u2022 item"));
  }

  @Test
  public void testXMLErrorIsReported ()
  {
    try
    {
      PLScript.parse ("<document " + NS + "><pageset></document>");
      fail ();
    }
    catch (final PLScriptException ex)
    {
      // The reason of the XML parser is part of the message
      assertTrue (ex.getMessage (), ex.getDetailMessage ().startsWith ("Failed to parse the script XML: "));
      assertTrue (ex.getMessage (), ex.getDetailMessage ().contains ("pageset"));
    }
  }

  @Test
  public void testRichTextBlocksCountAsElements ()
  {
    final String sXML = _doc ("<richtext-blocks>#{raw (repeat ('-+x\\n', n))}</richtext-blocks>");
    _assertError (new PLScriptInterpreter ().setMaxElementCount (100),
                  sXML,
                  Map.of ("n", Integer.valueOf (1000)),
                  "Maximum number of 100 elements exceeded");
    // The page set and the blocks element are elements too
    new PLScriptInterpreter ().setMaxElementCount (100)
                              .createLayout (PLScript.parse (sXML), Map.of ("n", Integer.valueOf (98)));
  }

  @Test
  public void testReplaceRegexChecksTheExpandedLength () throws Exception
  {
    // A trillion characters if the groups were expanded first
    _assertError (new PLScriptInterpreter (),
                  _doc ("<text>#{size (replaceRegex (repeat ('a', 1000000), '(.*)', repeat ('$1', 1000000)))}</text>"),
                  null,
                  "maximum string length");
    // References to groups still work
    final String sXML = _doc ("<text>#{replaceRegex ('abc', '(b)', '[$1]')} #{replaceRegex ('abc', '(?&lt;x&gt;b)', '&lt;$" +
                              "{x}&gt;')} #{replaceRegex ('abc', 'b', '\\\\$')}</text>");
    final String sText = _getText (new PLScriptInterpreter ().createLayout (PLScript.parse (sXML), null));
    assertTrue (sText, sText.contains ("a[b]c a<b>c a$c"));
  }

  @Test
  public void testEscapeMarkupChecksTheLength ()
  {
    _assertError (new PLScriptInterpreter ().setMaxStringLength (1000),
                  _doc ("<text>#{size (escapeMarkup (repeat ('*', 501)))}</text>"),
                  null,
                  "maximum string length of 1000");
  }

  @Test
  public void testRichTextBlocksUseTextProperties ()
  {
    final PageLayoutPDF aPDF = new PLScriptInterpreter ().createLayout (PLScript.parse (_doc ("<richtext-blocks line-spacing='2' text-align='right'>Text\n-+item</richtext-blocks>")),
                                                                        null);
    final PLVBox aBlocks = (PLVBox) aPDF.getAllPageSets ().getFirstOrNull ().getAllElements ().get (0);
    assertEquals (2, aBlocks.getRowCount ());
    for (int i = 0; i < aBlocks.getRowCount (); ++i)
    {
      IPLRenderableObject <?> aElement = aBlocks.getRowAtIndex (i).getElement ();
      // With align-to="available", right aligned text is in a full width box
      if (aElement instanceof final PLBox aBox)
        aElement = aBox.getElement ();
      final PLRichText aRichText = (PLRichText) aElement;
      assertEquals (2f, aRichText.getLineSpacing (), 0.0001f);
      assertEquals (EHorzAlignment.RIGHT, aRichText.getHorzAlign ());
    }
  }

  @Test
  public void testDataURLSizeOfPercentEncoding () throws Exception
  {
    final ByteArrayOutputStream aBAOS = new ByteArrayOutputStream ();
    ImageIO.write (new BufferedImage (4, 4, BufferedImage.TYPE_INT_RGB), "png", aBAOS);
    final byte [] aBytes = aBAOS.toByteArray ();
    final StringBuilder aSB = new StringBuilder ("data:image/png,");
    for (final byte b : aBytes)
      aSB.append ('%').append (StringHex.getHexStringLeadingZero (b & 0xff, 2));
    final String sURL = aSB.toString ();
    assertEquals (aBytes.length, PLScriptDataURL.getMaxDecodedLength (sURL));
    assertEquals (6, PLScriptDataURL.getMaxDecodedLength ("data:;base64,QUJD\n REVG"));

    // Three times longer than the image, but the image fits
    new PLScriptInterpreter ().setMaxResourceSize (aBytes.length)
                              .createLayout (PLScript.parse (_doc ("<image src='#{u}' />")), Map.of ("u", sURL));
    _assertError (new PLScriptInterpreter ().setMaxResourceSize (aBytes.length - 1),
                  _doc ("<image src='#{u}' />"),
                  Map.of ("u", sURL),
                  "is larger than the maximum");
  }

  @Test
  public void testStrikeThroughAcrossValues () throws Exception
  {
    final String sXML = _doc ("<richtext>A #{a}#{b}#{c}#{d} B ~#{a}x</richtext>");
    final String sText = _getText (new PLScriptInterpreter ().createLayout (PLScript.parse (sXML),
                                                                            Map.of ("a",
                                                                                    "~",
                                                                                    "b",
                                                                                    "~secret",
                                                                                    "c",
                                                                                    "~",
                                                                                    "d",
                                                                                    "~")));
    assertTrue (sText, sText.contains ("A ~~secret~~ B ~~x"));
  }

  @Test (timeout = 5_000)
  public void testRepeatEmptyString () throws Exception
  {
    final String sXML = _doc ("<text>[#{repeat ('', 2147483647)}]</text>");
    assertTrue (_getText (new PLScriptInterpreter ().createLayout (PLScript.parse (sXML), null)).contains ("[]"));
  }

  @Test
  public void testDataURLSizeWithPadding ()
  {
    assertEquals (1, PLScriptDataURL.getMaxDecodedLength ("data:;base64,TQ=="));
    assertEquals (2, PLScriptDataURL.getMaxDecodedLength ("data:;base64,TWE="));
    assertEquals (3, PLScriptDataURL.getMaxDecodedLength ("data:;base64,TWFu"));
    // Without padding
    assertEquals (4, PLScriptDataURL.getMaxDecodedLength ("data:;base64,TWFuTQ"));
  }

  @Test
  public void testTextLengthIsLimited ()
  {
    final PLScriptInterpreter aInterpreter = new PLScriptInterpreter ().setMaxStringLength (1000);
    for (final String sElement : new String [] { "text", "richtext", "richtext-blocks" })
      _assertError (aInterpreter,
                    _doc ("<" + sElement + ">#{repeat ('x', 600)}#{repeat ('x', 600)}</" + sElement + ">"),
                    null,
                    "maximum string length of 1000");
    aInterpreter.createLayout (PLScript.parse (_doc ("<text>#{repeat ('x', 400)}#{repeat ('x', 400)}</text>")), null);
  }

  @Test
  public void testBlockMarkersAcrossValues () throws Exception
  {
    final String sXML = _doc ("<richtext-blocks>#{a}#{b}\n-#{c}\n#{raw ('-+item')}</richtext-blocks>");
    final String sText = _getText (new PLScriptInterpreter ().createLayout (PLScript.parse (sXML),
                                                                            Map.of ("a",
                                                                                    "-",
                                                                                    "b",
                                                                                    "!keep this",
                                                                                    "c",
                                                                                    "+x")));
    assertTrue (sText, sText.contains ("-!keep this"));
    assertTrue (sText, sText.contains ("-+x"));
    // raw() may create a list item
    assertTrue (sText, sText.contains ("\u2022 item"));
  }

  @Test
  public void testFormatNumberPattern ()
  {
    _assertError (new PLScriptInterpreter (),
                  _doc ("<text>#{formatNumber (1, '0.' + repeat ('0', 1001))}</text>"),
                  null,
                  "requires more than 1000 digits");
    _assertError (new PLScriptInterpreter ().setMaxStringLength (10),
                  _doc ("<text>#{formatNumber (1, '0.00000000000')}</text>"),
                  null,
                  "maximum string length of 10");
  }

  @Test
  public void testCloneKeepsProtectedBuiltIns ()
  {
    final PLScriptFunctionRegistry aClone = PLScriptFunctionRegistry.createWithBuiltIns ().getClone ();
    try
    {
      aClone.register ("upper", (c, a) -> "x");
      fail ();
    }
    catch (final IllegalArgumentException ex)
    {
      assertEquals ("The built-in function 'upper' cannot be replaced", ex.getMessage ());
    }
  }
}
