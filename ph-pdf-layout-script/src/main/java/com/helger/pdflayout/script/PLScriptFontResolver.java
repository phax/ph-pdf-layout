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
import java.util.function.Function;
import java.util.function.Predicate;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.Immutable;
import com.helger.collection.commons.CommonsHashMap;
import com.helger.collection.commons.ICommonsMap;
import com.helger.collection.commons.ICommonsOrderedSet;
import com.helger.font.api.FontResourceManager;
import com.helger.font.api.IFontResource;
import com.helger.pdflayout.richtext.run.PLFontFamily;
import com.helger.pdflayout.spec.PreloadFont;

/**
 * Creates font families from the font resources on the class path (the <code>ph-fonts-*</code>
 * libraries, found via {@link FontResourceManager}).
 *
 * @author Philip Helger
 */
@Immutable
final class PLScriptFontResolver
{
  /** The weight of regular fonts */
  private static final int WEIGHT_REGULAR = 400;
  /** The weight of bold fonts */
  private static final int WEIGHT_BOLD = 700;
  /** Fonts with at least this weight are considered bold */
  private static final int WEIGHT_MIN_BOLD = 600;

  private PLScriptFontResolver ()
  {}

  private static boolean _isBold (@NonNull final IFontResource aFont)
  {
    return aFont.getFontWeight ().getWeight () >= WEIGHT_MIN_BOLD || aFont.getFontStyle ().isBold ();
  }

  /**
   * @return The font resource matching the filter with the weight closest to the provided one, or
   *         <code>null</code> if no font matches.
   */
  @Nullable
  private static IFontResource _getClosest (@NonNull final ICommonsOrderedSet <IFontResource> aFonts,
                                            @NonNull final Predicate <IFontResource> aFilter,
                                            final int nWeight)
  {
    IFontResource ret = null;
    int nBestDistance = Integer.MAX_VALUE;
    for (final IFontResource aFont : aFonts)
      if (aFilter.test (aFont))
      {
        final int nDistance = Math.abs (aFont.getFontWeight ().getWeight () - nWeight);
        if (nDistance < nBestDistance)
        {
          ret = aFont;
          nBestDistance = nDistance;
        }
      }
    return ret;
  }

  /**
   * Create a font family from all font resources with the provided font name. The regular, bold,
   * italic and bold italic variants are chosen by style and weight; a missing variant is replaced
   * by the closest existing one.
   *
   * @param sFontName
   *        The font name as defined by the font resources, e.g. <code>Open Sans</code>. Case
   *        insensitive. May not be <code>null</code>.
   * @param bHheaLineHeight
   *        <code>true</code> to use the line height of the HHEA table (recommended e.g. for Noto
   *        and Kurinto fonts).
   * @return <code>null</code> if no font resource with this name is on the class path.
   */
  @Nullable
  static PLFontFamily createFromFontResources (@NonNull final String sFontName, final boolean bHheaLineHeight)
  {
    final String sLCName = sFontName.toLowerCase (Locale.ROOT);
    final ICommonsOrderedSet <IFontResource> aFonts = FontResourceManager.getAllResources (x -> x.getFontName ()
                                                                                                  .toLowerCase (Locale.ROOT)
                                                                                                  .equals (sLCName));
    if (aFonts.isEmpty ())
      return null;

    IFontResource aRegular = _getClosest (aFonts, x -> !x.getFontStyle ().isItalic () && !_isBold (x), WEIGHT_REGULAR);
    if (aRegular == null)
      aRegular = _getClosest (aFonts, x -> !x.getFontStyle ().isItalic (), WEIGHT_REGULAR);
    if (aRegular == null)
      aRegular = _getClosest (aFonts, x -> true, WEIGHT_REGULAR);

    IFontResource aBold = _getClosest (aFonts, x -> !x.getFontStyle ().isItalic () && _isBold (x), WEIGHT_BOLD);
    if (aBold == null)
      aBold = aRegular;

    IFontResource aItalic = _getClosest (aFonts, x -> x.getFontStyle ().isItalic () && !_isBold (x), WEIGHT_REGULAR);
    if (aItalic == null)
      aItalic = aRegular;

    IFontResource aBoldItalic = _getClosest (aFonts, x -> x.getFontStyle ().isItalic () && _isBold (x), WEIGHT_BOLD);
    if (aBoldItalic == null)
      aBoldItalic = aItalic != aRegular ? aItalic : aBold;

    // Load each font resource only once
    final ICommonsMap <IFontResource, PreloadFont> aLoaded = new CommonsHashMap <> ();
    final Function <IFontResource, PreloadFont> aLoader = x -> aLoaded.computeIfAbsent (x, y -> {
      final PreloadFont ret = PreloadFont.createEmbedding (y);
      if (bHheaLineHeight)
        ret.setUseFontLineHeightFromHHEA ();
      return ret;
    });
    return new PLFontFamily (aLoader.apply (aRegular),
                             aLoader.apply (aBold),
                             aLoader.apply (aItalic),
                             aLoader.apply (aBoldItalic));
  }
}
