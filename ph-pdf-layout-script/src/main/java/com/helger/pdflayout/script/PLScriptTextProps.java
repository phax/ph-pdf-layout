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

import java.util.function.Function;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.Immutable;
import com.helger.pdflayout.base.PLColor;
import com.helger.pdflayout.richtext.run.PLFontFamily;
import com.helger.pdflayout.spec.EHorzAlignment;
import com.helger.pdflayout.spec.FontSpec;
import com.helger.pdflayout.spec.PreloadFont;

/**
 * The inherited text properties (font family, weight, style, size, colour, line spacing and text
 * alignment). Instances are immutable; {@link #getDerived(PLScriptAttributes, Function)} creates
 * the properties of a child element.
 *
 * @author Philip Helger
 */
@Immutable
final class PLScriptTextProps
{
  static final String ATTR_FONT_FAMILY = "font-family";
  static final String ATTR_FONT_WEIGHT = "font-weight";
  static final String ATTR_FONT_STYLE = "font-style";
  static final String ATTR_FONT_SIZE = "font-size";
  static final String ATTR_COLOR = "color";
  static final String ATTR_LINE_SPACING = "line-spacing";
  static final String ATTR_TEXT_ALIGN = "text-align";
  static final String ATTR_ALIGN_TO = "align-to";

  static final String DEFAULT_FONT_FAMILY = "helvetica";
  static final float DEFAULT_FONT_SIZE = 10f;

  private final PLFontFamily m_aFontFamily;
  private final boolean m_bBold;
  private final boolean m_bItalic;
  private final float m_fFontSize;
  private final PLColor m_aColor;
  private final float m_fLineSpacing;
  private final EHorzAlignment m_eTextAlign;
  private final boolean m_bAlignToAvailableWidth;

  PLScriptTextProps (@NonNull final PLFontFamily aFontFamily,
                     final boolean bBold,
                     final boolean bItalic,
                     final float fFontSize,
                     @NonNull final PLColor aColor,
                     final float fLineSpacing,
                     @NonNull final EHorzAlignment eTextAlign,
                     final boolean bAlignToAvailableWidth)
  {
    m_aFontFamily = aFontFamily;
    m_bBold = bBold;
    m_bItalic = bItalic;
    m_fFontSize = fFontSize;
    m_aColor = aColor;
    m_fLineSpacing = fLineSpacing;
    m_eTextAlign = eTextAlign;
    m_bAlignToAvailableWidth = bAlignToAvailableWidth;
  }

  @NonNull
  PLFontFamily getFontFamily ()
  {
    return m_aFontFamily;
  }

  /**
   * @return The font family for rich text: <code>font-weight</code> and <code>font-style</code>
   *         select the base variant, and the bold and italic markup is relative to it - like the
   *         nesting of <code>&lt;b&gt;</code> in a bold element in HTML.
   */
  @NonNull
  PLFontFamily getRichTextFontFamily ()
  {
    final PLFontFamily f = m_aFontFamily;
    if (m_bBold && m_bItalic)
      return PLFontFamily.ofSingle (f.getBoldItalic ());
    if (m_bBold)
      return new PLFontFamily (f.getBold (), f.getBold (), f.getBoldItalic (), f.getBoldItalic ());
    if (m_bItalic)
      return new PLFontFamily (f.getItalic (), f.getBoldItalic (), f.getItalic (), f.getBoldItalic ());
    return f;
  }

  @NonNull
  PreloadFont getPreloadFont ()
  {
    return m_aFontFamily.resolve (m_bBold, m_bItalic);
  }

  float getFontSize ()
  {
    return m_fFontSize;
  }

  @NonNull
  PLColor getColor ()
  {
    return m_aColor;
  }

  float getLineSpacing ()
  {
    return m_fLineSpacing;
  }

  @NonNull
  EHorzAlignment getTextAlign ()
  {
    return m_eTextAlign;
  }

  /**
   * @return <code>true</code> if centred and right aligned texts are placed within the available
   *         width (<code>align-to="available"</code>), <code>false</code> if they are only aligned
   *         relative to their own widest line, like in ph-pdf-layout (<code>align-to="text"</code>).
   */
  boolean isAlignToAvailableWidth ()
  {
    return m_bAlignToAvailableWidth;
  }

  @NonNull
  FontSpec getFontSpec ()
  {
    return new FontSpec (getPreloadFont (), m_fFontSize, m_aColor);
  }

  @NonNull
  private static <T> T _nvl (@Nullable final T aValue, @NonNull final T aDefault)
  {
    return aValue != null ? aValue : aDefault;
  }

  /**
   * Create the text properties of an element: every text property attribute present on the
   * element (directly or via a style) overrides the inherited value.
   *
   * @param aAttrs
   *        The element attributes. May not be <code>null</code>.
   * @param aFontFamilyResolver
   *        Resolves a font family name. Returns <code>null</code> for unknown names.
   * @return The derived properties. Never <code>null</code>.
   */
  @NonNull
  PLScriptTextProps getDerived (@NonNull final PLScriptAttributes aAttrs,
                                @NonNull final Function <String, PLFontFamily> aFontFamilyResolver)
  {
    PLFontFamily aFontFamily = m_aFontFamily;
    final String sFamily = aAttrs.getString (ATTR_FONT_FAMILY);
    if (sFamily != null)
    {
      aFontFamily = aFontFamilyResolver.apply (sFamily.trim ());
      if (aFontFamily == null)
        throw new PLScriptException ("Unknown font family '" + sFamily + "'");
    }

    boolean bBold = m_bBold;
    final String sWeight = aAttrs.getString (ATTR_FONT_WEIGHT);
    if (sWeight != null)
      bBold = aAttrs.getChoice (ATTR_FONT_WEIGHT, sWeight, "normal", "bold") == 1;

    boolean bItalic = m_bItalic;
    final String sStyle = aAttrs.getString (ATTR_FONT_STYLE);
    if (sStyle != null)
      bItalic = aAttrs.getChoice (ATTR_FONT_STYLE, sStyle, "normal", "italic") == 1;

    final Float aFontSize = aAttrs.getLength (ATTR_FONT_SIZE);
    if (aFontSize != null && aFontSize.floatValue () <= 0)
      throw new PLScriptException ("The font size must be > 0");

    final PLColor aColor = aAttrs.getColor (ATTR_COLOR);
    final Float aLineSpacing = aAttrs.getFloat (ATTR_LINE_SPACING);
    final EHorzAlignment eTextAlign = aAttrs.getHorzAlignment (ATTR_TEXT_ALIGN);
    boolean bAlignToAvailableWidth = m_bAlignToAvailableWidth;
    final String sAlignTo = aAttrs.getString (ATTR_ALIGN_TO);
    if (sAlignTo != null)
      bAlignToAvailableWidth = aAttrs.getChoice (ATTR_ALIGN_TO, sAlignTo, "available", "text") == 0;

    return new PLScriptTextProps (aFontFamily,
                                  bBold,
                                  bItalic,
                                  aFontSize != null ? aFontSize.floatValue () : m_fFontSize,
                                  _nvl (aColor, m_aColor),
                                  aLineSpacing != null ? aLineSpacing.floatValue () : m_fLineSpacing,
                                  _nvl (eTextAlign, m_eTextAlign),
                                  bAlignToAvailableWidth);
  }
}
