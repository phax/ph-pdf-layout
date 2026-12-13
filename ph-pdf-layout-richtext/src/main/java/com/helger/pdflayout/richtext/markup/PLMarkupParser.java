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

import java.util.regex.Matcher;

import org.jspecify.annotations.NonNull;

import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;

/**
 * Parses a markup string into a list of {@link IPLMarkupToken tokens}.
 * <p>
 * The algorithm mirrors the one used in the predecessor {@code rst.pdfbox.layout} library: the
 * input is split successively by each registered marker factory. Each split step replaces the
 * matched marker with the corresponding token and unescapes the marker inside the surrounding plain
 * text segments. The order of factories matters — markers whose lexical form prefixes another
 * marker (e.g. bold {@code **} before italic {@code *}, or double-underscore underline before any
 * single-underscore marker) must come first.
 *
 * @author Philip Helger
 */
public final class PLMarkupParser
{
  /**
   * Default factory order:
   * <ol>
   * <li>HARD_BREAK (<code>  \n</code> or <code>\\\n</code>) — must run before NEWLINE so the
   * trigger characters are consumed together with the line ending.</li>
   * <li>NEWLINE (bare <code>\n</code>) — emits a soft break; splits lines so other markers don't
   * accidentally cross line breaks.</li>
   * <li>UNDERLINE (<code>__</code>) — kept early so a {@code __underline__} span is consumed in one
   * piece, before ITALIC_UNDERSCORE could split it into two italic toggles.</li>
   * <li>CODE (<code>`</code>) — independent of the other markers.</li>
   * <li>STRIKETHROUGH (<code>~~</code>) — independent of the other markers, kept next to
   * UNDERLINE.</li>
   * <li>METRICS (<code>{_}</code> / <code>{^}</code>) — runs before the curly-brace markers
   * HYPERLINK / ANCHOR / COLOR because all four start with <code>{</code>.</li>
   * <li>COLOR_CMYK (<code>{color_cmyk:C,M,Y,K}</code>)</li>
   * <li>BOLD (<code>**</code>) — Markdown-style; MUST run before ITALIC so the pair isn't consumed
   * as two italic toggles.</li>
   * <li>ITALIC (<code>*</code>) — Markdown-style; single asterisk not flanked by another
   * asterisk.</li>
   * <li>ITALIC_UNDERSCORE (<code>_</code>) — CommonMark alias for italic; single underscore not
   * flanked by another underscore.</li>
   * <li>COLOR (<code>{color:#xxxxxx}</code>)</li>
   * <li>HYPERLINK (<code>{link...}</code>)</li>
   * <li>ANCHOR (<code>{anchor:...}</code>)</li>
   * <li>PLACEHOLDER (<code>{placeholder:...}</code>)</li>
   * <li>BACKGROUND (<code>{bg:#xxxxxx}...{bg}</code>)</li>
   * </ol>
   */
  public static final ICommonsList <IPLMarkupCharacterFactory> DEFAULT_FACTORIES = new CommonsArrayList <> (PLMarkupCharacters.HARD_BREAK,
                                                                                                            PLMarkupCharacters.NEWLINE,
                                                                                                            PLMarkupCharacters.UNDERLINE,
                                                                                                            PLMarkupCharacters.STRIKETHROUGH,
                                                                                                            PLMarkupCharacters.CODE,
                                                                                                            PLMarkupCharacters.METRICS,
                                                                                                            PLMarkupCharacters.COLOR_CMYK,
                                                                                                            PLMarkupCharacters.BOLD,
                                                                                                            PLMarkupCharacters.ITALIC,
                                                                                                            PLMarkupCharacters.ITALIC_UNDERSCORE,
                                                                                                            PLMarkupCharacters.COLOR,
                                                                                                            PLMarkupCharacters.HYPERLINK,
                                                                                                            PLMarkupCharacters.ANCHOR,
                                                                                                            PLMarkupCharacters.PLACEHOLDER,
                                                                                                            PLMarkupCharacters.BACKGROUND);

  private final ICommonsList <IPLMarkupCharacterFactory> m_aFactories;

  /**
   * Remove the backslash of an escaped backslash and of an escaped curly brace. This must happen
   * after all factories: several of them start with a curly brace, so if one removed the backslash,
   * the next one would see a marker. It is a linear scan: an escaped backslash must not make the next
   * character look escaped.
   */
  @NonNull
  private static String _unescapeText (@NonNull final String sText)
  {
    if (sText.indexOf ('\\') < 0)
      return sText;

    final int nLength = sText.length ();
    final StringBuilder aSB = new StringBuilder (nLength);
    int nIndex = 0;
    while (nIndex < nLength)
    {
      final char cChar = sText.charAt (nIndex);
      if (cChar == '\\' && nIndex + 1 < nLength)
      {
        final char cNext = sText.charAt (nIndex + 1);
        if (cNext == '\\' || cNext == '{' || cNext == '}')
        {
          aSB.append (cNext);
          nIndex += 2;
          continue;
        }
      }
      aSB.append (cChar);
      nIndex++;
    }
    return aSB.toString ();
  }

  /** Creates a parser using {@link #DEFAULT_FACTORIES}. */
  public PLMarkupParser ()
  {
    this (DEFAULT_FACTORIES);
  }

  public PLMarkupParser (@NonNull final ICommonsList <IPLMarkupCharacterFactory> aFactories)
  {
    m_aFactories = aFactories.getClone ();
  }

  /**
   * Tokenises the given markup string. The result interleaves {@link IPLMarkupToken.Text Text}
   * tokens (plain text segments) with marker tokens (style toggles, color changes, annotations,
   * newlines).
   *
   * @param sMarkup
   *        the markup string to parse.
   * @return the tokenised representation.
   */
  @NonNull
  @ReturnsMutableCopy
  public ICommonsList <IPLMarkupToken> parse (@NonNull final String sMarkup)
  {
    // Start with a single text segment.
    ICommonsList <Object> aSegments = new CommonsArrayList <> ();
    aSegments.add (sMarkup);

    // Split by each factory in turn.
    for (final IPLMarkupCharacterFactory aFactory : m_aFactories)
    {
      aSegments = _splitOnce (aFactory, aSegments);
    }

    // Unescape any remaining backslash pairs and curly braces in the plain text.
    final ICommonsList <IPLMarkupToken> aResult = new CommonsArrayList <> ();
    for (final Object aSegment : aSegments)
    {
      if (aSegment instanceof final String sPlain)
      {
        if (!sPlain.isEmpty ())
        {
          aResult.add (new IPLMarkupToken.Text (_unescapeText (sPlain)));
        }
      }
      else
        if (aSegment instanceof final IPLMarkupToken aToken)
        {
          aResult.add (aToken);
        }
    }
    return aResult;
  }

  /**
   * Splits every {@link String} segment in {@code aIn} by the factory's pattern, keeping non-String
   * segments unchanged. Matched regions are replaced by tokens; surrounding plain text is
   * unescaped.
   */
  @NonNull
  private static ICommonsList <Object> _splitOnce (@NonNull final IPLMarkupCharacterFactory aFactory,
                                                   @NonNull final ICommonsList <Object> aIn)
  {
    final ICommonsList <Object> aOut = new CommonsArrayList <> ();
    boolean bBeginOfLine = true;
    for (final Object aCurrent : aIn)
    {
      if (aCurrent instanceof final String sCurrent)
      {
        int nBegin = 0;
        if (!aFactory.patternMatchesBeginOfLine () || bBeginOfLine)
        {
          final Matcher aMatcher = aFactory.getPattern ().matcher (sCurrent);
          while (aMatcher.find ())
          {
            final String sPart = sCurrent.substring (nBegin, aFactory.getTextEnd (aMatcher));
            nBegin = aMatcher.end ();

            if (!sPart.isEmpty ())
            {
              aOut.add (aFactory.unescape (sPart));
            }

            aOut.add (aFactory.createToken (sCurrent, aMatcher));
          }
        }

        if (nBegin < sCurrent.length ())
        {
          aOut.add (aFactory.unescape (sCurrent.substring (nBegin)));
        }
      }
      else
      {
        aOut.add (aCurrent);
      }
      // begin-of-line tracking: a line ending (hard or soft) resets to true,
      // any other token resets to false
      if (aCurrent instanceof IPLMarkupToken.NewLine || aCurrent instanceof IPLMarkupToken.SoftBreak)
        bBeginOfLine = true;
      else
        bBeginOfLine = false;
    }
    return aOut;
  }
}
