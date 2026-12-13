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

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.Immutable;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.pdflayout.PLConvert;
import com.helger.pdflayout.base.PLColor;
import com.helger.pdflayout.spec.BorderStyleSpec;
import com.helger.pdflayout.spec.EValueUOMType;
import com.helger.pdflayout.spec.HeightSpec;
import com.helger.pdflayout.spec.LineDashPatternSpec;
import com.helger.pdflayout.spec.WidthSpec;

/**
 * Parser for the attribute value syntax of the script language: lengths, rectangles, colours,
 * width and height specs, border styles and page sizes.
 *
 * @author Philip Helger
 */
@Immutable
public final class PLScriptValueParser
{
  private static final Pattern WHITESPACE = Pattern.compile ("\\s+");
  private static final Pattern LENGTH = Pattern.compile ("(-?\\d+(?:\\.\\d+)?|-?\\.\\d+)\\s*(pt|mm|cm|in)?");
  private static final Pattern HEX_COLOR = Pattern.compile ("#(\\p{XDigit}{6})");
  private static final Pattern RGB_COLOR = Pattern.compile ("rgb\\(\\s*(\\d{1,3})\\s*,\\s*(\\d{1,3})\\s*,\\s*(\\d{1,3})\\s*\\)");

  private PLScriptValueParser ()
  {}

  @NonNull
  private static String [] _split (@NonNull final String sValue)
  {
    final String sTrimmed = sValue.trim ();
    if (sTrimmed.isEmpty ())
      return new String [0];
    return WHITESPACE.split (sTrimmed);
  }

  /**
   * Parse a length: a number with an optional unit <code>pt</code> (default), <code>mm</code>,
   * <code>cm</code> or <code>in</code>.
   *
   * @param sValue
   *        The source value. May not be <code>null</code>.
   * @return The length in PDF units (points).
   * @throws PLScriptException
   *         if the value is not a length
   */
  public static float parseLength (@NonNull final String sValue)
  {
    final Matcher aMatcher = LENGTH.matcher (sValue.trim ());
    if (!aMatcher.matches ())
      throw new PLScriptException ("Invalid length '" + sValue + "'");
    final float fValue = Float.parseFloat (aMatcher.group (1));
    final String sUnit = aMatcher.group (2);
    if (sUnit == null || "pt".equals (sUnit))
      return fValue;
    switch (sUnit)
    {
      case "mm":
        return PLConvert.mm2units (fValue);
      case "cm":
        return PLConvert.mm2units (fValue * 10);
      case "in":
        return fValue * 72;
      default:
        throw new IllegalStateException ("Unexpected unit " + sUnit);
    }
  }

  /**
   * Parse 1 to 4 lengths in CSS order (top, right, bottom, left).
   *
   * @param sValue
   *        Source value. May not be <code>null</code>.
   * @return An array with 4 elements: top, right, bottom, left.
   * @throws PLScriptException
   *         on invalid values
   */
  public static float @NonNull [] parseRect (@NonNull final String sValue)
  {
    final String [] aParts = _split (sValue);
    final float [] f = new float [aParts.length];
    for (int i = 0; i < aParts.length; ++i)
      f[i] = parseLength (aParts[i]);
    switch (f.length)
    {
      case 1:
        return new float [] { f[0], f[0], f[0], f[0] };
      case 2:
        return new float [] { f[0], f[1], f[0], f[1] };
      case 3:
        return new float [] { f[0], f[1], f[2], f[1] };
      case 4:
        return f;
      default:
        throw new PLScriptException ("Expected 1 to 4 lengths but found '" + sValue + "'");
    }
  }

  /**
   * Parse a colour: <code>#rrggbb</code>, <code>rgb(r, g, b)</code> or a colour name.
   *
   * @param sValue
   *        Source value. May not be <code>null</code>.
   * @return The colour. Never <code>null</code>.
   * @throws PLScriptException
   *         on invalid values
   */
  @NonNull
  public static PLColor parseColor (@NonNull final String sValue)
  {
    final String s = sValue.trim ().toLowerCase (Locale.ROOT);
    Matcher aMatcher = HEX_COLOR.matcher (s);
    if (aMatcher.matches ())
    {
      final int nRGB = Integer.parseInt (aMatcher.group (1), 16);
      return new PLColor ((nRGB >> 16) & 0xff, (nRGB >> 8) & 0xff, nRGB & 0xff);
    }
    aMatcher = RGB_COLOR.matcher (s);
    if (aMatcher.matches ())
    {
      final int r = Integer.parseInt (aMatcher.group (1));
      final int g = Integer.parseInt (aMatcher.group (2));
      final int b = Integer.parseInt (aMatcher.group (3));
      if (r > 255 || g > 255 || b > 255)
        throw new PLScriptException ("Invalid colour '" + sValue + "'");
      return new PLColor (r, g, b);
    }
    switch (s)
    {
      case "white":
        return PLColor.WHITE;
      case "light-gray":
        return PLColor.LIGHT_GRAY;
      case "gray":
        return PLColor.GRAY;
      case "dark-gray":
        return PLColor.DARK_GRAY;
      case "black":
        return PLColor.BLACK;
      case "red":
        return PLColor.RED;
      case "pink":
        return PLColor.PINK;
      case "orange":
        return PLColor.ORANGE;
      case "yellow":
        return PLColor.YELLOW;
      case "green":
        return PLColor.GREEN;
      case "magenta":
        return PLColor.MAGENTA;
      case "cyan":
        return PLColor.CYAN;
      case "blue":
        return PLColor.BLUE;
      default:
        throw new PLScriptException ("Invalid colour '" + sValue + "'");
    }
  }

  @NonNull
  private static EValueUOMType _parseSpec (@NonNull final String sValue, final float @NonNull [] aOutValue)
  {
    final String s = sValue.trim ();
    if ("auto".equals (s))
      return EValueUOMType.AUTO;
    if ("*".equals (s))
      return EValueUOMType.STAR;
    if (s.endsWith ("*"))
      throw new PLScriptException ("Weighted star values like '" +
                                   s +
                                   "' are not supported - use '*' or a percentage");
    if (s.endsWith ("%"))
    {
      try
      {
        aOutValue[0] = Float.parseFloat (s.substring (0, s.length () - 1).trim ());
      }
      catch (final NumberFormatException ex)
      {
        throw new PLScriptException ("Invalid percentage '" + s + "'");
      }
      return EValueUOMType.PERCENTAGE;
    }
    aOutValue[0] = parseLength (s);
    return EValueUOMType.ABSOLUTE;
  }

  /**
   * Parse a width spec: <code>auto</code>, <code>*</code>, a percentage or a length.
   *
   * @param sValue
   *        Source value. May not be <code>null</code>.
   * @return The width spec. Never <code>null</code>.
   */
  @NonNull
  public static WidthSpec parseWidthSpec (@NonNull final String sValue)
  {
    final float [] aValue = new float [1];
    final EValueUOMType eType = _parseSpec (sValue, aValue);
    switch (eType)
    {
      case AUTO:
        return WidthSpec.auto ();
      case STAR:
        return WidthSpec.star ();
      case PERCENTAGE:
        return WidthSpec.perc (aValue[0]);
      default:
        return WidthSpec.abs (aValue[0]);
    }
  }

  /**
   * Parse a list of width specs separated by whitespace.
   *
   * @param sValue
   *        Source value. May not be <code>null</code>.
   * @return The list. Never <code>null</code> nor empty.
   */
  @NonNull
  public static ICommonsList <WidthSpec> parseWidthSpecs (@NonNull final String sValue)
  {
    final ICommonsList <WidthSpec> ret = new CommonsArrayList <> ();
    for (final String sPart : _split (sValue))
      ret.add (parseWidthSpec (sPart));
    if (ret.isEmpty ())
      throw new PLScriptException ("At least one width is required");
    return ret;
  }

  /**
   * Parse a height spec: <code>auto</code>, <code>*</code>, a percentage or a length.
   *
   * @param sValue
   *        Source value. May not be <code>null</code>.
   * @return The height spec. Never <code>null</code>.
   */
  @NonNull
  public static HeightSpec parseHeightSpec (@NonNull final String sValue)
  {
    final float [] aValue = new float [1];
    final EValueUOMType eType = _parseSpec (sValue, aValue);
    switch (eType)
    {
      case AUTO:
        return HeightSpec.auto ();
      case STAR:
        return HeightSpec.star ();
      case PERCENTAGE:
        return HeightSpec.perc (aValue[0]);
      default:
        return HeightSpec.abs (aValue[0]);
    }
  }

  /**
   * Parse a border style: <code>width [colour] [dash d1 d2 ...]</code> or <code>none</code>.
   *
   * @param sValue
   *        Source value. May not be <code>null</code>.
   * @return The border style or <code>null</code> for <code>none</code>.
   */
  @Nullable
  public static BorderStyleSpec parseBorderStyle (@NonNull final String sValue)
  {
    final String [] aParts = _split (sValue);
    if (aParts.length == 0)
      throw new PLScriptException ("Empty border style");
    if (aParts.length == 1 && "none".equals (aParts[0]))
      return null;

    final float fWidth = parseLength (aParts[0]);
    int nIndex = 1;
    PLColor aColor = BorderStyleSpec.DEFAULT_COLOR;
    LineDashPatternSpec aDash = BorderStyleSpec.DEFAULT_LINE_DASH_PATTERN;
    if (nIndex < aParts.length && !"dash".equals (aParts[nIndex]))
    {
      aColor = parseColor (aParts[nIndex]);
      nIndex++;
    }
    if (nIndex < aParts.length)
    {
      if (!"dash".equals (aParts[nIndex]))
        throw new PLScriptException ("Invalid border style '" + sValue + "'");
      nIndex++;
      final int nCount = aParts.length - nIndex;
      if (nCount == 0)
        throw new PLScriptException ("Missing dash lengths in border style '" + sValue + "'");
      final float [] aPattern = new float [nCount];
      for (int i = 0; i < nCount; ++i)
        aPattern[i] = parseLength (aParts[nIndex + i]);
      aDash = new LineDashPatternSpec (aPattern, 0);
    }
    return new BorderStyleSpec (aColor, aDash, fWidth);
  }

  /**
   * Parse a named page size.
   *
   * @param sValue
   *        Source value like <code>A4</code> or <code>letter</code>. May not be <code>null</code>.
   * @return The page size. Never <code>null</code>.
   */
  @NonNull
  public static PDRectangle parsePageSize (@NonNull final String sValue)
  {
    switch (sValue.trim ().toLowerCase (Locale.ROOT))
    {
      case "a0":
        return PDRectangle.A0;
      case "a1":
        return PDRectangle.A1;
      case "a2":
        return PDRectangle.A2;
      case "a3":
        return PDRectangle.A3;
      case "a4":
        return PDRectangle.A4;
      case "a5":
        return PDRectangle.A5;
      case "a6":
        return PDRectangle.A6;
      case "letter":
        return PDRectangle.LETTER;
      case "legal":
        return PDRectangle.LEGAL;
      case "tabloid":
        return PDRectangle.TABLOID;
      default:
        throw new PLScriptException ("Unknown page size '" + sValue + "'");
    }
  }

  /**
   * Parse a boolean: <code>true</code> or <code>false</code>.
   *
   * @param sValue
   *        Source value. May not be <code>null</code>.
   * @return The boolean value.
   */
  public static boolean parseBoolean (@NonNull final String sValue)
  {
    switch (sValue.trim ())
    {
      case "true":
        return true;
      case "false":
        return false;
      default:
        throw new PLScriptException ("Invalid boolean '" + sValue + "' - use 'true' or 'false'");
    }
  }
}
