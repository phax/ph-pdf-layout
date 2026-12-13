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
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.zip.CRC32;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.junit.Test;

import com.helger.base.wrapper.Wrapper;
import com.helger.collection.commons.CommonsHashMap;
import com.helger.collection.commons.ICommonsMap;
import com.helger.io.resource.IReadableResource;
import com.helger.pdflayout.script.expr.PLExpressionParser;
import com.helger.pdflayout.script.expr.PLScriptValues;

/**
 * Tests for the limits that protect against untrusted scripts and data.
 *
 * @author Philip Helger
 */
public final class PLScriptSecurityTest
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

  private static void _assertError (@NonNull final String sXML,
                                    @Nullable final Map <String, ?> aData,
                                    @NonNull final String sExpectedMessagePart)
  {
    _assertError (new PLScriptInterpreter (), sXML, aData, sExpectedMessagePart);
  }

  @Test
  public void testNumbers ()
  {
    // A number with a huge exponent from the data
    _assertError (_doc ("<text>#{formatNumber (amount, '#,##0.00')}</text>"),
                  Map.of ("amount", "1e99999999"),
                  "has more than 1000 digits or an exponent beyond 1000");
    _assertError (_doc ("<text>#{amount}</text>"),
                  Map.of ("amount", new BigDecimal ("1e5000")),
                  "has more than 1000 digits");
    _assertError (_doc ("<text>#{1" + "0".repeat (1001) + "}</text>"), null, "has more than 1000 digits");
    _assertError (_doc ("<text>#{round (1, 1001)}</text>"), null, "The scale must be between -1000 and 1000");
    // The limit itself is fine
    new PLScriptInterpreter ().createLayout (PLScript.parse (_doc ("<text>#{formatNumber ('1e1000', '0')} #{round (1, 999)}</text>")),
                                             null);
    assertEquals (1000, PLScriptValues.MAX_NUMBER_DIGITS);
  }

  @Test
  public void testDefaultResourceResolver () throws Exception
  {
    final File aBaseDir = new File ("target/resolver-base").getAbsoluteFile ();
    aBaseDir.mkdirs ();
    final File aOutside = new File ("target/resolver-secret.txt").getAbsoluteFile ();
    Files.writeString (aOutside.toPath (), "secret");
    final File aNoImage = new File (aBaseDir, "no-image.txt");
    Files.writeString (aNoImage.toPath (), "no image");

    final IPLScriptResourceResolver aResolver = IPLScriptResourceResolver.createDefault (aBaseDir);
    for (final String sPath : new String [] { aOutside.getAbsolutePath (),
                                              "../resolver-secret.txt",
                                              "sub/../../resolver-secret.txt",
                                              "classpath:../x.png",
                                              "/etc/hosts",
                                              "\\\\server\\share\\x.png",
                                              "C:\\x.png",
                                              "file:/etc/hosts" })
      try
      {
        aResolver.getResource (sPath);
        fail (sPath);
      }
      catch (final PLScriptException ex)
      {
        // expected
      }
    final IReadableResource aRes = aResolver.getResource ("no-image.txt");
    assertNotNull (aRes);
    assertTrue (aRes.exists ());
    assertNotNull (aResolver.getResource ("classpath:images/test1.jpg"));

    // The same message for a missing file and a file that is no image
    final PLScriptInterpreter aInterpreter = new PLScriptInterpreter ().setResourceResolver (aResolver);
    _assertError (aInterpreter,
                  _doc ("<image src='#{src}' />"),
                  Map.of ("src", "no-image.txt"),
                  "The image 'no-image.txt' was not found or is no supported image");
    _assertError (aInterpreter,
                  _doc ("<image src='#{src}' />"),
                  Map.of ("src", "missing.txt"),
                  "The image 'missing.txt' was not found or is no supported image");
    _assertError (aInterpreter, _doc ("<image src='#{src}' />"), Map.of ("src", "/etc/hosts"), "must be relative");

    // The default of the interpreter is restricted too
    _assertError (_doc ("<image src='#{src}' />"), Map.of ("src", aOutside.getAbsolutePath ()), "must be relative");

    // The unrestricted resolver reads any file
    assertTrue (IPLScriptResourceResolver.createUnrestricted (aBaseDir).getResource (aOutside.getAbsolutePath ()).exists ());
  }

  @NonNull
  private static byte [] _createPNGHeader (final int nWidth, final int nHeight) throws Exception
  {
    final ByteArrayOutputStream aBAOS = new ByteArrayOutputStream ();
    aBAOS.write (new byte [] { (byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n' });
    final byte [] aChunk = new byte [17];
    System.arraycopy ("IHDR".getBytes (StandardCharsets.US_ASCII), 0, aChunk, 0, 4);
    for (int i = 0; i < 4; ++i)
    {
      aChunk[4 + i] = (byte) (nWidth >>> (24 - 8 * i));
      aChunk[8 + i] = (byte) (nHeight >>> (24 - 8 * i));
    }
    // Bit depth 8, colour type RGB, no interlace
    aChunk[12] = 8;
    aChunk[13] = 2;
    aBAOS.write (new byte [] { 0, 0, 0, 13 });
    aBAOS.write (aChunk);
    final CRC32 aCRC = new CRC32 ();
    aCRC.update (aChunk);
    final long nCRC = aCRC.getValue ();
    aBAOS.write (new byte [] { (byte) (nCRC >>> 24), (byte) (nCRC >>> 16), (byte) (nCRC >>> 8), (byte) nCRC });
    return aBAOS.toByteArray ();
  }

  @Test
  public void testImageLimits () throws Exception
  {
    // A tiny file that claims a huge image
    final String sBomb = "data:image/png;base64," + Base64.getEncoder ().encodeToString (_createPNGHeader (100_000, 100_000));
    _assertError (_doc ("<image src='#{src}' />"),
                  Map.of ("src", sBomb),
                  "has 10000000000 pixels, more than the maximum of 50000000");

    // Size of a data URL
    final String sLarge = "data:image/png;base64," + Base64.getEncoder ().encodeToString (new byte [3000]);
    _assertError (new PLScriptInterpreter ().setMaxResourceSize (1000),
                  _doc ("<image src='#{src}' />"),
                  Map.of ("src", sLarge),
                  "is larger than the maximum of 1000 bytes");
    // Size of a resource
    _assertError (new PLScriptInterpreter ().setMaxResourceSize (1000),
                  _doc ("<image src='classpath:images/test1.jpg' />"),
                  null,
                  "is larger than the maximum of 1000 bytes");
    // Pixels of a real image
    _assertError (new PLScriptInterpreter ().setMaxImagePixels (100),
                  _doc ("<image src='classpath:images/test1.jpg' />"),
                  null,
                  "more than the maximum of 100");
  }

  @Test
  public void testStringAndListSizes ()
  {
    final PLScriptInterpreter aInterpreter = new PLScriptInterpreter ().setMaxStringLength (1000).setMaxListSize (100);
    for (final String sExpr : new String [] { "repeat ('ab', 501)",
                                              "repeat ('ab', 1500000000)",
                                              "padLeft ('a', 1001)",
                                              "padRight ('a', 2000000000)",
                                              "repeat ('a', 600) + repeat ('a', 600)",
                                              "concat (repeat ('a', 600), repeat ('a', 600))",
                                              "join ([repeat ('a', 600), repeat ('a', 600)], '')",
                                              "replace (repeat ('a', 100), 'a', 'bbbbbbbbbbbbbbbbbbbb')",
                                              "replaceRegex (repeat ('a', 100), 'a', 'bbbbbbbbbbbbbbbbbbbb')" })
      _assertError (aInterpreter, _doc ("<text>#{size (" + sExpr + ")}</text>"), null, "maximum string length of 1000");
    for (final String sExpr : new String [] { "range (0, 101)",
                                              "range (0, 2000000000)",
                                              "range (0, 60) + range (0, 60)",
                                              "[x for x in range (0, 60) + range (0, 40) + [1]]",
                                              "flatten ([range (0, 60), range (0, 60)])" })
      _assertError (aInterpreter, _doc ("<text>#{size (" + sExpr + ")}</text>"), null, "maximum of 100 list elements");

    // A function that doubles a string
    _assertError (aInterpreter,
                  "<document " +
                                NS +
                                "><function name='dbl'><param name='s' /><param name='n' />" +
                                "<return value=\"n eq 0 ? s : dbl (s + s, n - 1)\" /></function>" +
                                "<pageset><text>#{size (dbl ('x', 33))}</text></pageset></document>",
                  null,
                  "maximum string length of 1000");

    // At the limit
    aInterpreter.createLayout (PLScript.parse (_doc ("<text>#{size (repeat ('a', 1000))} #{size (range (0, 100))}</text>")),
                               null);
  }

  @Test
  public void testEvaluationDuration ()
  {
    final PLScriptInterpreter aInterpreter = new PLScriptInterpreter ().setMaxEvaluationDuration (Duration.ofMillis (100))
                                                                       .setMaxListSize (10_000_000);
    assertEquals (PLScriptInterpreter.DEFAULT_MAX_EVALUATION_DURATION, new PLScriptInterpreter ().getMaxEvaluationDuration ());
    // Many iterations
    _assertError (aInterpreter,
                  _doc ("<for-each var='i' in='#{range (0, 5000000)}'><let name='x' value='i' /></for-each>"),
                  null,
                  "Maximum evaluation duration of 100 ms exceeded");
    // Nested list comprehensions
    _assertError (aInterpreter,
                  _doc ("<text>#{size ([x for x in range (0, 100000) if size ([y for y in range (0, 100000) if false]) gt 0])}</text>"),
                  null,
                  "Maximum evaluation duration of 100 ms exceeded");
    // Exponential macro recursion
    _assertError (aInterpreter,
                  "<document " +
                                NS +
                                "><macro name='m'><param name='n' /><if test='n gt 0'><call macro='m' n='#{n - 1}' />" +
                                "<call macro='m' n='#{n - 1}' /></if></macro><pageset><call macro='m' n='#{40}' /></pageset></document>",
                  null,
                  "Maximum evaluation duration of 100 ms exceeded");
    // A regular expression that runs very long ("catastrophic backtracking")
    _assertError (aInterpreter,
                  _doc ("<text>#{matches (v, '(a|aa)+\\\\1c')}</text>"),
                  Map.of ("v", "a".repeat (40)),
                  "Maximum evaluation duration of 100 ms exceeded");
  }

  @Test
  public void testLinkSchemes ()
  {
    _assertError (_doc ("<link href='#{u}'><text>x</text></link>"), Map.of ("u", "javascript:alert(1)"), "javascript");
    _assertError (_doc ("<richtext>#{raw ('{link[' + u + ']}x{link}')}</richtext>"), Map.of ("u", "javascript:alert(1)"), "javascript");
    _assertError (_doc ("<richtext-blocks>#{raw ('{link[' + u + ']}x{link}')}</richtext-blocks>"),
                  Map.of ("u", "file:///etc/passwd"),
                  "is not in the allowlist");
    // Allowed schemes and internal links
    new PLScriptInterpreter ().createLayout (PLScript.parse (_doc ("<richtext anchor='top'>{link[https://example.org]}a{link} {link[mailto:a@example.org]}b{link} {link[#top]}c{link}</richtext>")),
                                             null);
  }

  @Test
  public void testElementCount ()
  {
    // The page set is an element too
    _assertError (new PLScriptInterpreter ().setMaxElementCount (100),
                  _doc ("<for-each var='i' in='#{range (0, 100)}'><text>x</text></for-each>"),
                  null,
                  "Maximum number of 100 elements exceeded");
    new PLScriptInterpreter ().setMaxElementCount (100)
                              .createLayout (PLScript.parse (_doc ("<for-each var='i' in='#{range (0, 99)}'><text>x</text></for-each>")),
                                             null);
  }

  @Test
  public void testNestingLimitRendersWithSmallStack () throws Exception
  {
    // The maximum XML depth with an expression of the maximum depth, rendered in a thread with a
    // stack of 1 MB (the default of Linux x64)
    final int nBoxes = PLScript.MAX_NESTING_DEPTH - 3;
    final int nParens = PLExpressionParser.MAX_NESTING_DEPTH - 1;
    final String sXML = _doc ("<box>".repeat (nBoxes) +
                              "<text>#{" +
                              "(".repeat (nParens) +
                              "1" +
                              ")".repeat (nParens) +
                              "}</text>" +
                              "</box>".repeat (nBoxes));
    final Wrapper <Throwable> aError = new Wrapper <> ();
    final Thread aThread = new Thread (null, () -> {
      try
      {
        new PLScriptInterpreter ().createLayout (PLScript.parse (sXML), null)
                                  .renderTo (new File ("target/script-nesting-limit.pdf"));
      }
      catch (final Throwable t)
      {
        aError.set (t);
      }
    }, "nesting-limit", 1024 * 1024);
    aThread.start ();
    aThread.join ();
    if (aError.isSet ())
      throw new AssertionError ("Failed at the nesting limit", aError.get ());
  }

  @Test
  public void testNesting ()
  {
    final int nMax = PLExpressionParser.MAX_NESTING_DEPTH;
    // Expressions
    new PLScriptInterpreter ().createLayout (PLScript.parse (_doc ("<text>#{" +
                                                                   "(".repeat (nMax - 1) +
                                                                   "1" +
                                                                   ")".repeat (nMax - 1) +
                                                                   "}</text>")),
                                             null);
    _assertError (_doc ("<text>#{" + "(".repeat (nMax) + "1" + ")".repeat (nMax) + "}</text>"), null, "nested too deeply");
    _assertError (_doc ("<text>#{" + "(".repeat (5000) + "1" + ")".repeat (5000) + "}</text>"), null, "nested too deeply");
    _assertError (_doc ("<text>#{1" + " + 1".repeat (5000) + "}</text>"), null, "nested too deeply");
    _assertError (_doc ("<text>#{" + "-".repeat (5000) + "1}</text>"), null, "nested too deeply");
    _assertError (_doc ("<text>#{" + "not ".repeat (5000) + "true}</text>"), null, "nested too deeply");
    _assertError (_doc ("<text>#{x" + ".a".repeat (5000) + "}</text>"), Map.of ("x", Map.of ()), "nested too deeply");

    // XML elements
    try
    {
      PLScript.parse ("<document " + NS + "><pageset>" + "<box>".repeat (5000) + "</box>".repeat (5000) + "</pageset></document>");
      fail ();
    }
    catch (final PLScriptException ex)
    {
      // Since JDK 25 the XML parser has the same limit of 100 levels ("jdk.xml.maxElementDepth")
      assertTrue (ex.getMessage (),
                  ex.getDetailMessage ().contains ("The elements are nested too deeply") ||
                                    ex.getDetailMessage ().contains ("jdk.xml.maxElementDepth"));
    }

    // Recursive macros with nested elements
    _assertError ("<document " +
                  NS +
                  "><macro name='m'><param name='n' /><box><box><box><box><if test='n gt 0'><call macro='m' n='#{n - 1}' /></if>" +
                  "</box></box></box></box></macro><pageset><call macro='m' n='#{60}' /></pageset></document>",
                  null,
                  "The evaluation is nested too deeply");

    // Deeply nested data
    final ICommonsMap <String, Object> aCycle = new CommonsHashMap <> ();
    aCycle.put ("self", List.of (aCycle));
    _assertError (_doc ("<text>#{str (data)}</text>"), Map.of ("data", List.of (aCycle)), "nested too deeply");

    // A regular expression on a long value
    _assertError (_doc ("<text>#{matches (v, '(a|b)*')}</text>"),
                  Map.of ("v", "ab".repeat (200_000)),
                  "the value is too long for the regular expression");
  }
}
