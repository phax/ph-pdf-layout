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
package com.helger.pdflayout.richtext.markup;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import com.helger.collection.commons.ICommonsList;
import com.helger.pdflayout.base.PLColor;
import com.helger.pdflayout.richtext.annotation.PLAnchorAnnotation;
import com.helger.pdflayout.richtext.annotation.PLHyperlinkAnnotation;
import com.helger.pdflayout.richtext.annotation.PLStrikethroughAnnotation;
import com.helger.pdflayout.richtext.annotation.PLUnderlineAnnotation;
import com.helger.pdflayout.richtext.color.PLCMYKColor;
import com.helger.pdflayout.richtext.markup.IPLMarkupToken.BoldToggle;
import com.helger.pdflayout.richtext.markup.IPLMarkupToken.Color;
import com.helger.pdflayout.richtext.markup.IPLMarkupToken.ItalicToggle;

/**
 * Tests {@link PLMarkupParser}.
 *
 * @author Philip Helger
 */
public final class PLMarkupParserTest
{
  @Test
  public void testPlainText ()
  {
    final ICommonsList <IPLMarkupToken> aTokens = new PLMarkupParser ().parse ("Hello world");
    assertEquals (1, aTokens.size ());
    assertTrue (aTokens.get (0) instanceof IPLMarkupToken.Text);
    assertEquals ("Hello world", ((IPLMarkupToken.Text) aTokens.get (0)).getText ());
  }

  @Test
  public void testHardBreakAfterAnyNumberOfSpaces ()
  {
    for (final String sSpaces : new String [] { "  ", "   ", "          " })
    {
      final ICommonsList <IPLMarkupToken> aTokens = new PLMarkupParser ().parse ("foo" + sSpaces + "\nbar");
      assertEquals (3, aTokens.size ());
      assertEquals ("foo", ((IPLMarkupToken.Text) aTokens.get (0)).getText ());
      assertTrue (aTokens.get (1) instanceof IPLMarkupToken.NewLine);
      assertEquals ("bar", ((IPLMarkupToken.Text) aTokens.get (2)).getText ());
    }
  }

  @Test
  public void testHardBreakAfterBackslashes ()
  {
    // One backslash is the marker
    ICommonsList <IPLMarkupToken> aTokens = new PLMarkupParser ().parse ("foo\\\nbar");
    assertEquals (3, aTokens.size ());
    assertEquals ("foo", ((IPLMarkupToken.Text) aTokens.get (0)).getText ());
    assertTrue (aTokens.get (1) instanceof IPLMarkupToken.NewLine);

    // Two backslashes are an escaped backslash
    aTokens = new PLMarkupParser ().parse ("foo\\\\\nbar");
    assertEquals (3, aTokens.size ());
    assertEquals ("foo\\", ((IPLMarkupToken.Text) aTokens.get (0)).getText ());
    assertTrue (aTokens.get (1) instanceof IPLMarkupToken.SoftBreak);

    // An escaped backslash and the marker: the backslash stays text
    aTokens = new PLMarkupParser ().parse ("foo\\\\\\\nbar");
    assertEquals (3, aTokens.size ());
    assertEquals ("foo\\", ((IPLMarkupToken.Text) aTokens.get (0)).getText ());
    assertTrue (aTokens.get (1) instanceof IPLMarkupToken.NewLine);
    assertEquals ("bar", ((IPLMarkupToken.Text) aTokens.get (2)).getText ());

    // Only backslashes before the marker
    aTokens = new PLMarkupParser ().parse ("\\\\\\\nbar");
    assertEquals (3, aTokens.size ());
    assertEquals ("\\", ((IPLMarkupToken.Text) aTokens.get (0)).getText ());
    assertTrue (aTokens.get (1) instanceof IPLMarkupToken.NewLine);
  }

  @Test (timeout = 10_000)
  public void testLongRunOfBackslashesIsLinear ()
  {
    // Every position of the run must not start a new scan
    for (final int nCount : new int [] { 1_000_000, 1_000_001 })
    {
      final ICommonsList <IPLMarkupToken> aTokens = new PLMarkupParser ().parse ("\\".repeat (nCount) + "x");
      assertEquals (1, aTokens.size ());
    }
  }

  @Test (timeout = 10_000)
  public void testManyUnclosedLinksAreLinear ()
  {
    final String sText = "{link[".repeat (200_000);
    final ICommonsList <IPLMarkupToken> aTokens = new PLMarkupParser ().parse (sText);
    assertEquals (1, aTokens.size ());
    assertEquals (sText, ((IPLMarkupToken.Text) aTokens.get (0)).getText ());

    // With a closing brace at the end only the last opening can use it
    assertTrue (new PLMarkupParser ().parse (sText + "https://x]}").size () > 1);
  }

  @Test
  public void testLinkSchemeAllowlist ()
  {
    // Allowed schemes and internal anchors
    assertEquals (3, new PLMarkupParser ().parse ("{link[https://example.org]}a{link}").size ());
    assertEquals (3, new PLMarkupParser ().parse ("{link[#anchor]}a{link}").size ());
    // Like for PLExternalLink: other schemes and relative URIs are rejected
    for (final String sURI : new String [] { "javascript:alert(1)", "file:///etc/passwd", "relative" })
      try
      {
        new PLMarkupParser ().parse ("{link[" + sURI + "]}a{link}");
        fail (sURI);
      }
      catch (final IllegalArgumentException ex)
      {
        assertTrue (ex.getMessage (), ex.getMessage ().contains ("is not in the allowlist"));
      }
  }

  @Test
  public void testLinkTargetMustNotContainBraces ()
  {
    assertEquals (1, new PLMarkupParser ().parse ("{link[http://a/{b}]}").size ());
    assertEquals (2, new PLMarkupParser ().parse ("{link[http://a/?q=[1]]}text").size ());
  }

  @Test (timeout = 10_000)
  public void testLongRunOfSpacesIsLinear ()
  {
    final String sSpaces = " ".repeat (1_000_000);
    final ICommonsList <IPLMarkupToken> aTokens = new PLMarkupParser ().parse ("x" + sSpaces + "x");
    assertEquals (1, aTokens.size ());
    assertEquals ("x" + sSpaces + "x", ((IPLMarkupToken.Text) aTokens.get (0)).getText ());
  }

  @Test
  public void testBold ()
  {
    final ICommonsList <IPLMarkupToken> aTokens = new PLMarkupParser ().parse ("hi **bold** world");
    // Text, BoldToggle, Text(bold), BoldToggle, Text
    assertEquals (5, aTokens.size ());
    assertTrue (aTokens.get (0) instanceof IPLMarkupToken.Text);
    assertEquals ("hi ", ((IPLMarkupToken.Text) aTokens.get (0)).getText ());
    assertTrue (aTokens.get (1) instanceof IPLMarkupToken.BoldToggle);
    assertEquals ("bold", ((IPLMarkupToken.Text) aTokens.get (2)).getText ());
    assertTrue (aTokens.get (3) instanceof IPLMarkupToken.BoldToggle);
    assertEquals (" world", ((IPLMarkupToken.Text) aTokens.get (4)).getText ());
  }

  @Test
  public void testItalic ()
  {
    final ICommonsList <IPLMarkupToken> aTokens = new PLMarkupParser ().parse ("hi *italic* world");
    // Text, ItalicToggle, Text(italic), ItalicToggle, Text
    assertEquals (5, aTokens.size ());
    assertEquals ("hi ", ((IPLMarkupToken.Text) aTokens.get (0)).getText ());
    assertTrue (aTokens.get (1) instanceof IPLMarkupToken.ItalicToggle);
    assertEquals ("italic", ((IPLMarkupToken.Text) aTokens.get (2)).getText ());
    assertTrue (aTokens.get (3) instanceof IPLMarkupToken.ItalicToggle);
    assertEquals (" world", ((IPLMarkupToken.Text) aTokens.get (4)).getText ());
  }

  @Test
  public void testItalicNotMatchedInsideBold ()
  {
    // The text "**bold**" must produce 1 bold-open + Text + 1 bold-close,
    // NOT four italic markers.
    final ICommonsList <IPLMarkupToken> aTokens = new PLMarkupParser ().parse ("**bold**");
    assertEquals (3, aTokens.size ());
    assertTrue (aTokens.get (0) instanceof IPLMarkupToken.BoldToggle);
    assertEquals ("bold", ((IPLMarkupToken.Text) aTokens.get (1)).getText ());
    assertTrue (aTokens.get (2) instanceof IPLMarkupToken.BoldToggle);
  }

  @Test
  public void testBoldContainingItalic ()
  {
    // "**bold *and italic* bold**" — italic nested inside bold.
    final ICommonsList <IPLMarkupToken> aTokens = new PLMarkupParser ().parse ("**bold *and italic* bold**");
    // BoldToggle, Text("bold "), ItalicToggle, Text("and italic"), ItalicToggle, Text(" bold"),
    // BoldToggle
    assertEquals (7, aTokens.size ());
    assertTrue (aTokens.get (0) instanceof IPLMarkupToken.BoldToggle);
    assertEquals ("bold ", ((IPLMarkupToken.Text) aTokens.get (1)).getText ());
    assertTrue (aTokens.get (2) instanceof IPLMarkupToken.ItalicToggle);
    assertEquals ("and italic", ((IPLMarkupToken.Text) aTokens.get (3)).getText ());
    assertTrue (aTokens.get (4) instanceof IPLMarkupToken.ItalicToggle);
    assertEquals (" bold", ((IPLMarkupToken.Text) aTokens.get (5)).getText ());
    assertTrue (aTokens.get (6) instanceof IPLMarkupToken.BoldToggle);
  }

  @Test
  public void testItalicNotMatchedInsideUnderline ()
  {
    // The text "__under__" should produce 1 underline-open + Text + 1 underline-close,
    // NOT four italic markers.
    final ICommonsList <IPLMarkupToken> aTokens = new PLMarkupParser ().parse ("__under__");
    assertEquals (3, aTokens.size ());
    assertTrue (aTokens.get (0) instanceof IPLMarkupToken.AnnotationToggle);
    assertTrue (aTokens.get (1) instanceof IPLMarkupToken.Text);
    assertEquals ("under", ((IPLMarkupToken.Text) aTokens.get (1)).getText ());
    assertTrue (aTokens.get (2) instanceof IPLMarkupToken.AnnotationToggle);

    final IPLMarkupToken.AnnotationToggle aOpen = (IPLMarkupToken.AnnotationToggle) aTokens.get (0);
    assertTrue (aOpen.getAnnotation () instanceof PLUnderlineAnnotation);
  }

  @Test
  public void testStrikethrough ()
  {
    final ICommonsList <IPLMarkupToken> aTokens = new PLMarkupParser ().parse ("a ~~gone~~ b");
    // Text, toggle, Text(gone), toggle, Text
    assertEquals (5, aTokens.size ());
    assertEquals ("a ", ((IPLMarkupToken.Text) aTokens.get (0)).getText ());
    assertTrue (aTokens.get (1) instanceof IPLMarkupToken.AnnotationToggle);
    assertTrue (((IPLMarkupToken.AnnotationToggle) aTokens.get (1)).getAnnotation () instanceof PLStrikethroughAnnotation);
    assertEquals ("gone", ((IPLMarkupToken.Text) aTokens.get (2)).getText ());
    assertTrue (aTokens.get (3) instanceof IPLMarkupToken.AnnotationToggle);
    assertEquals (" b", ((IPLMarkupToken.Text) aTokens.get (4)).getText ());
  }

  @Test
  public void testSingleTildeIsPlainText ()
  {
    final ICommonsList <IPLMarkupToken> aTokens = new PLMarkupParser ().parse ("about ~5 minutes, ~6 at most");
    assertEquals (1, aTokens.size ());
    assertEquals ("about ~5 minutes, ~6 at most", ((IPLMarkupToken.Text) aTokens.get (0)).getText ());
  }

  @Test
  public void testEscapedStrikethrough ()
  {
    final ICommonsList <IPLMarkupToken> aTokens = new PLMarkupParser ().parse ("\\~~literal\\~~");
    assertEquals (1, aTokens.size ());
    assertEquals ("~~literal~~", ((IPLMarkupToken.Text) aTokens.get (0)).getText ());
  }

  @Test
  public void testStrikethroughDoesNotDisturbOtherMarkers ()
  {
    final ICommonsList <IPLMarkupToken> aTokens = new PLMarkupParser ().parse ("**b** ~~s~~ *i* __u__");
    int nBold = 0;
    int nItalic = 0;
    int nStrike = 0;
    int nUnderline = 0;
    for (final IPLMarkupToken aToken : aTokens)
    {
      if (aToken instanceof IPLMarkupToken.BoldToggle)
        nBold++;
      else
        if (aToken instanceof IPLMarkupToken.ItalicToggle)
          nItalic++;
        else
          if (aToken instanceof final IPLMarkupToken.AnnotationToggle aToggle)
          {
            if (aToggle.getAnnotation () instanceof PLStrikethroughAnnotation)
              nStrike++;
            else
              if (aToggle.getAnnotation () instanceof PLUnderlineAnnotation)
                nUnderline++;
          }
    }
    assertEquals (2, nBold);
    assertEquals (2, nItalic);
    assertEquals (2, nStrike);
    assertEquals (2, nUnderline);
  }

  @Test
  public void testCode ()
  {
    final ICommonsList <IPLMarkupToken> aTokens = new PLMarkupParser ().parse ("call `foo()` now");
    // Text, toggle, Text, toggle, Text
    assertEquals (5, aTokens.size ());
    assertEquals ("call ", ((IPLMarkupToken.Text) aTokens.get (0)).getText ());
    assertTrue (aTokens.get (1) instanceof IPLMarkupToken.CodeToggle);
    assertEquals ("foo()", ((IPLMarkupToken.Text) aTokens.get (2)).getText ());
    assertTrue (aTokens.get (3) instanceof IPLMarkupToken.CodeToggle);
    assertEquals (" now", ((IPLMarkupToken.Text) aTokens.get (4)).getText ());
  }

  @Test
  public void testEscapedBacktickAndBacktickRun ()
  {
    final ICommonsList <IPLMarkupToken> aEscaped = new PLMarkupParser ().parse ("a \\`b\\` c");
    assertEquals (1, aEscaped.size ());
    assertEquals ("a `b` c", ((IPLMarkupToken.Text) aEscaped.get (0)).getText ());

    // A run of more than one backtick is not a marker
    final ICommonsList <IPLMarkupToken> aRun = new PLMarkupParser ().parse ("a ``b`` c");
    assertEquals (1, aRun.size ());
  }

  @Test
  public void testEscapedBraces ()
  {
    // Text that is no marker, a marker, and a backslash in front of a brace
    for (final String [] aPair : new String [] [] { { "\\{a\\}", "{a}" },
                                                    { "\\{color:#112233\\}", "{color:#112233}" },
                                                    { "\\{color:#112233}", "{color:#112233}" },
                                                    { "\\{link[http://x]\\}", "{link[http://x]}" },
                                                    { "\\{link[http://x]}", "{link[http://x]}" },
                                                    { "\\{bg:#112233\\}\\{bg\\}", "{bg:#112233}{bg}" },
                                                    { "\\{\\_\\}", "{_}" },
                                                    { "\\\\\\{a", "\\{a" } })
    {
      final ICommonsList <IPLMarkupToken> aTokens = new PLMarkupParser ().parse (aPair[0]);
      assertEquals (aPair[0], 1, aTokens.size ());
      assertEquals (aPair[1], ((IPLMarkupToken.Text) aTokens.get (0)).getText ());
    }

    // An escaped backslash does not escape the marker after it
    final ICommonsList <IPLMarkupToken> aTokens = new PLMarkupParser ().parse ("\\\\{color:#112233}");
    assertEquals (2, aTokens.size ());
    assertEquals ("\\", ((IPLMarkupToken.Text) aTokens.get (0)).getText ());
    assertTrue (aTokens.get (1) instanceof Color);
  }

  @Test
  public void testEscapedBackslashInFrontOfMarker ()
  {
    final ICommonsList <IPLMarkupToken> aTokens = new PLMarkupParser ().parse ("a\\\\**b**");
    assertEquals (4, aTokens.size ());
    assertEquals ("a\\", ((IPLMarkupToken.Text) aTokens.get (0)).getText ());
    assertTrue (aTokens.get (1) instanceof BoldToggle);
    assertEquals ("b", ((IPLMarkupToken.Text) aTokens.get (2)).getText ());
    assertTrue (aTokens.get (3) instanceof BoldToggle);
  }

  @Test
  public void testColor ()
  {
    final ICommonsList <IPLMarkupToken> aTokens = new PLMarkupParser ().parse ("hi {color:#ff0000}red{color:#000000} done");
    assertEquals (5, aTokens.size ());
    assertTrue (aTokens.get (1) instanceof IPLMarkupToken.Color);
    final IPLMarkupToken.Color aRed = (IPLMarkupToken.Color) aTokens.get (1);
    assertEquals (new PLColor (255, 0, 0), aRed.getColor ());
  }

  @Test
  public void testSoftBreak ()
  {
    // Bare \n is a CommonMark soft break — rendered later as a single space.
    final ICommonsList <IPLMarkupToken> aTokens = new PLMarkupParser ().parse ("line 1\nline 2");
    assertEquals (3, aTokens.size ());
    assertEquals ("line 1", ((IPLMarkupToken.Text) aTokens.get (0)).getText ());
    assertTrue (aTokens.get (1) instanceof IPLMarkupToken.SoftBreak);
    assertEquals ("line 2", ((IPLMarkupToken.Text) aTokens.get (2)).getText ());
  }

  @Test
  public void testHardBreakSpaces ()
  {
    // Two-or-more trailing spaces before the line ending = CommonMark hard break.
    final ICommonsList <IPLMarkupToken> aTokens = new PLMarkupParser ().parse ("line 1  \nline 2");
    assertEquals (3, aTokens.size ());
    assertEquals ("line 1", ((IPLMarkupToken.Text) aTokens.get (0)).getText ());
    assertTrue (aTokens.get (1) instanceof IPLMarkupToken.NewLine);
    assertEquals ("line 2", ((IPLMarkupToken.Text) aTokens.get (2)).getText ());
  }

  @Test
  public void testHardBreakBackslash ()
  {
    // Backslash before the line ending = CommonMark hard break.
    final ICommonsList <IPLMarkupToken> aTokens = new PLMarkupParser ().parse ("line 1\\\nline 2");
    assertEquals (3, aTokens.size ());
    assertEquals ("line 1", ((IPLMarkupToken.Text) aTokens.get (0)).getText ());
    assertTrue (aTokens.get (1) instanceof IPLMarkupToken.NewLine);
    assertEquals ("line 2", ((IPLMarkupToken.Text) aTokens.get (2)).getText ());
  }

  @Test
  public void testEscapedBackslashThenSoftBreak ()
  {
    // \\\n in the source = literal backslash + bare newline = soft break (NOT hard).
    final ICommonsList <IPLMarkupToken> aTokens = new PLMarkupParser ().parse ("line 1\\\\\nline 2");
    assertEquals (3, aTokens.size ());
    assertEquals ("line 1\\", ((IPLMarkupToken.Text) aTokens.get (0)).getText ());
    assertTrue (aTokens.get (1) instanceof IPLMarkupToken.SoftBreak);
    assertEquals ("line 2", ((IPLMarkupToken.Text) aTokens.get (2)).getText ());
  }

  @Test
  public void testItalicUnderscoreAlias ()
  {
    // CommonMark allows _italic_ as an alias for *italic*.
    final ICommonsList <IPLMarkupToken> aTokens = new PLMarkupParser ().parse ("hi _italic_ world");
    assertEquals (5, aTokens.size ());
    assertEquals ("hi ", ((IPLMarkupToken.Text) aTokens.get (0)).getText ());
    assertTrue (aTokens.get (1) instanceof IPLMarkupToken.ItalicToggle);
    assertEquals ("italic", ((IPLMarkupToken.Text) aTokens.get (2)).getText ());
    assertTrue (aTokens.get (3) instanceof IPLMarkupToken.ItalicToggle);
    assertEquals (" world", ((IPLMarkupToken.Text) aTokens.get (4)).getText ());
  }

  @Test
  public void testBoldItalicCombined ()
  {
    // ***foo*** is bold + italic around "foo" (CommonMark style).
    final ICommonsList <IPLMarkupToken> aTokens = new PLMarkupParser ().parse ("***foo***");
    // ItalicToggle, BoldToggle, Text("foo"), ItalicToggle, BoldToggle
    assertEquals (5, aTokens.size ());
    assertTrue (aTokens.get (0) instanceof IPLMarkupToken.ItalicToggle);
    assertTrue (aTokens.get (1) instanceof IPLMarkupToken.BoldToggle);
    assertEquals ("foo", ((IPLMarkupToken.Text) aTokens.get (2)).getText ());
    assertTrue (aTokens.get (3) instanceof IPLMarkupToken.ItalicToggle);
    assertTrue (aTokens.get (4) instanceof IPLMarkupToken.BoldToggle);
  }

  @Test
  public void testEscapedBold ()
  {
    // \** is a literal '**', the surrounding text must NOT be treated as bold.
    final ICommonsList <IPLMarkupToken> aTokens = new PLMarkupParser ().parse ("not \\**bold\\** here");
    assertEquals (1, aTokens.size ());
    assertEquals ("not **bold** here", ((IPLMarkupToken.Text) aTokens.get (0)).getText ());
  }

  @Test
  public void testEscapedItalic ()
  {
    // \* is a literal '*', the surrounding text must NOT be treated as italic.
    final ICommonsList <IPLMarkupToken> aTokens = new PLMarkupParser ().parse ("not \\*italic\\* here");
    assertEquals (1, aTokens.size ());
    assertEquals ("not *italic* here", ((IPLMarkupToken.Text) aTokens.get (0)).getText ());
  }

  @Test
  public void testHyperlink ()
  {
    final ICommonsList <IPLMarkupToken> aTokens = new PLMarkupParser ().parse ("see {link[https://example.com]}here{link} for more");
    // Text, AnnotationToggle(open), Text, AnnotationToggle(close), Text
    assertEquals (5, aTokens.size ());
    final IPLMarkupToken.AnnotationToggle aOpen = (IPLMarkupToken.AnnotationToggle) aTokens.get (1);
    final PLHyperlinkAnnotation aLink = (PLHyperlinkAnnotation) aOpen.getAnnotation ();
    assertEquals ("https://example.com", aLink.getUri ());
  }

  @Test
  public void testAnchor ()
  {
    final ICommonsList <IPLMarkupToken> aTokens = new PLMarkupParser ().parse ("see {anchor:title1}Title{anchor} below");
    assertEquals (5, aTokens.size ());
    final IPLMarkupToken.AnnotationToggle aOpen = (IPLMarkupToken.AnnotationToggle) aTokens.get (1);
    final PLAnchorAnnotation aAnchor = (PLAnchorAnnotation) aOpen.getAnnotation ();
    assertEquals ("title1", aAnchor.getName ());
  }

  @Test
  public void testCombined ()
  {
    final ICommonsList <IPLMarkupToken> aTokens = new PLMarkupParser ().parse ("**B** *I* {color:#00ff00}G");
    // **, B, **, " ", *, I, *, " ", {color}, G
    assertEquals (10, aTokens.size ());
    assertNotNull (aTokens.findFirst (BoldToggle.class::isInstance));
    assertNotNull (aTokens.findFirst (ItalicToggle.class::isInstance));
    assertNotNull (aTokens.findFirst (Color.class::isInstance));
  }

  @Test
  public void testSubscriptDefault ()
  {
    // x{_}foo{_}y -> Text("x"), MetricsToggle(open), Text("foo"), MetricsToggle(close), Text("y")
    final ICommonsList <IPLMarkupToken> aTokens = new PLMarkupParser ().parse ("x{_}foo{_}y");
    assertEquals (5, aTokens.size ());
    assertEquals ("x", ((IPLMarkupToken.Text) aTokens.get (0)).getText ());
    assertTrue (aTokens.get (1) instanceof IPLMarkupToken.MetricsToggle);
    final IPLMarkupToken.MetricsToggle aOpen = (IPLMarkupToken.MetricsToggle) aTokens.get (1);
    assertEquals (0.61f, aOpen.getFontScale (), 0.0001f);
    assertEquals (0.15f, aOpen.getBaselineOffsetScale (), 0.0001f);
    assertEquals ("foo", ((IPLMarkupToken.Text) aTokens.get (2)).getText ());
    assertTrue (aTokens.get (3) instanceof IPLMarkupToken.MetricsToggle);
    final IPLMarkupToken.MetricsToggle aClose = (IPLMarkupToken.MetricsToggle) aTokens.get (3);
    // Open and close share the same key so the run-builder can match them.
    assertEquals (aOpen.getKey (), aClose.getKey ());
    assertEquals ("y", ((IPLMarkupToken.Text) aTokens.get (4)).getText ());
  }

  @Test
  public void testSuperscriptCustomParams ()
  {
    // {^:0.5|-0.3}up{^} -> MetricsToggle(fontScale=0.5, baselineOffsetScale=-0.3), Text("up"),
    // MetricsToggle(close)
    final ICommonsList <IPLMarkupToken> aTokens = new PLMarkupParser ().parse ("{^:0.5|-0.3}up{^}");
    assertEquals (3, aTokens.size ());
    assertTrue (aTokens.get (0) instanceof IPLMarkupToken.MetricsToggle);
    final IPLMarkupToken.MetricsToggle aOpen = (IPLMarkupToken.MetricsToggle) aTokens.get (0);
    assertEquals (0.5f, aOpen.getFontScale (), 0.0001f);
    assertEquals (-0.3f, aOpen.getBaselineOffsetScale (), 0.0001f);
    assertEquals ("up", ((IPLMarkupToken.Text) aTokens.get (1)).getText ());
    assertTrue (aTokens.get (2) instanceof IPLMarkupToken.MetricsToggle);
  }

  @Test
  public void testColorCmyk ()
  {
    // The CMYK marker {color_cmyk:75,15,0,20} sets a CMYK colour without touching
    // the existing RGB-style {color:#rrggbb}. See ralfstuckert/pdfbox-layout#94.
    final ICommonsList <IPLMarkupToken> aTokens = new PLMarkupParser ().parse ("hi {color_cmyk:75,15,0,20}cyan-ish");
    assertEquals (3, aTokens.size ());
    assertTrue (aTokens.get (0) instanceof IPLMarkupToken.Text);
    assertTrue (aTokens.get (1) instanceof IPLMarkupToken.Color);
    final IPLMarkupToken.Color aColorToken = (IPLMarkupToken.Color) aTokens.get (1);
    assertTrue ("Expected a PLCMYKColor", aColorToken.getColor () instanceof PLCMYKColor);
    final PLCMYKColor aCmyk = (PLCMYKColor) aColorToken.getColor ();
    assertEquals (0.75f, aCmyk.getC (), 0.0001f);
    assertEquals (0.15f, aCmyk.getM (), 0.0001f);
    assertEquals (0f, aCmyk.getY (), 0.0001f);
    assertEquals (0.20f, aCmyk.getK (), 0.0001f);
    assertEquals ("cyan-ish", ((IPLMarkupToken.Text) aTokens.get (2)).getText ());
  }

  @Test
  public void testRgbColorMarkerUnchanged ()
  {
    // The original RGB marker MUST still work, identically — adding COLOR_CMYK
    // must not regress {color:#rrggbb}. See ralfstuckert/pdfbox-layout#94.
    final ICommonsList <IPLMarkupToken> aTokens = new PLMarkupParser ().parse ("{color:#ff0000}red");
    assertEquals (2, aTokens.size ());
    assertTrue (aTokens.get (0) instanceof IPLMarkupToken.Color);
    final IPLMarkupToken.Color aColorToken = (IPLMarkupToken.Color) aTokens.get (0);
    // Must NOT be a CMYK colour
    assertFalse (aColorToken.getColor () instanceof PLCMYKColor);
    assertEquals (255, aColorToken.getColor ().getRed ());
    assertEquals (0, aColorToken.getColor ().getGreen ());
    assertEquals (0, aColorToken.getColor ().getBlue ());
  }

  @Test
  public void testColorCmykFloatValues ()
  {
    final ICommonsList <IPLMarkupToken> aTokens = new PLMarkupParser ().parse ("{color_cmyk:12.5,0.0,50,99.9}x");
    assertEquals (2, aTokens.size ());
    final PLCMYKColor aCmyk = (PLCMYKColor) ((IPLMarkupToken.Color) aTokens.get (0)).getColor ();
    assertEquals (0.125f, aCmyk.getC (), 0.0001f);
    assertEquals (0f, aCmyk.getM (), 0.0001f);
    assertEquals (0.5f, aCmyk.getY (), 0.0001f);
    assertEquals (0.999f, aCmyk.getK (), 0.0001f);
  }
}
