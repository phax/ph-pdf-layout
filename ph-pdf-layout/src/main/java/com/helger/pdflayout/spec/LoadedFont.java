/*
 * Copyright (C) 2014-2026 Philip Helger (www.helger.com)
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
package com.helger.pdflayout.spec;

import java.io.IOException;
import java.io.OutputStream;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntFunction;

import org.apache.pdfbox.pdmodel.font.PDCIDFont;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDFontDescriptor;
import org.apache.pdfbox.pdmodel.font.PDFontHelper;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.helger.annotation.CheckForSigned;
import com.helger.annotation.Nonnegative;
import com.helger.annotation.WillNotClose;
import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.annotation.style.MustImplementEqualsAndHashcode;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.hashcode.HashCodeGenerator;
import com.helger.base.io.nonblocking.NonBlockingByteArrayOutputStream;
import com.helger.base.string.StringHelper;
import com.helger.base.tostring.ToStringGenerator;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.map.IntFloatMap;
import com.helger.collection.map.IntObjectMap;
import com.helger.pdflayout.PLConvert;
import com.helger.pdflayout.debug.PLDebugLog;

/**
 * This class represents a wrapper around a {@link PDFont} that is uniquely assigned to a
 * PDDocument. Instances hold lazily populated per-codepoint caches. Note that the underlying
 * {@link PDFont} is also not thread-safe in PDFBox.
 *
 * @author Philip Helger
 */
@NotThreadSafe
@MustImplementEqualsAndHashcode
public class LoadedFont
{
  private static final class EncodedCodePoint
  {
    private final int m_nCodePoint;
    private final byte [] m_aEncoded;
    // Lazy inited
    private volatile Integer m_aEncodedValue;
    // Was the code point already added to the font subset?
    private boolean m_bAddedToSubset = false;

    private EncodedCodePoint (final int nCodePoint, final byte @NonNull [] aEncoded)
    {
      m_nCodePoint = nCodePoint;
      m_aEncoded = aEncoded;
    }

    /**
     * @return The effective code point use.
     */
    public int getCodePoint ()
    {
      return m_nCodePoint;
    }

    public void writeEncodedBytes (@NonNull @WillNotClose final OutputStream aOS) throws IOException
    {
      aOS.write (m_aEncoded);
    }

    private static int _toInt (final byte @NonNull [] aEncoded)
    {
      int ret = 0;
      for (final byte b : aEncoded)
      {
        ret <<= 8;
        ret |= (b + 256) % 256;
      }
      return ret;
    }

    public int getEncodedIntValue ()
    {
      Integer ret = m_aEncodedValue;
      if (ret == null)
      {
        // Lazy init
        ret = m_aEncodedValue = Integer.valueOf (_toInt (m_aEncoded));
      }
      return ret.intValue ();
    }
  }

  private static final Logger LOGGER = LoggerFactory.getLogger (LoadedFont.class);
  // Code points below this value are cached in arrays instead of maps
  private static final int DIRECT_CACHE_SIZE = 256;

  /** The underlying PDFBox font */
  private final PDFont m_aFont;
  /**
   * The fallback character to be used in case an unmappable character is contained
   */
  private final int m_nFallbackCodePoint;
  /**
   * The callback for a code point that the font does not have.
   */
  private final IPLMissingCodePointCallback m_aMissingCodePointCallback;
  // Status vars
  private final float m_fLineHeight;
  private final float m_fDescent;
  private final boolean m_bFontWillBeSubset;
  private final IntObjectMap <EncodedCodePoint> m_aEncodedCodePointCache = new IntObjectMap <> ();
  private final IntFloatMap m_aCodePointWidthCache = new IntFloatMap ();
  // Faster caches for the most common code points
  private final EncodedCodePoint [] m_aEncodedCodePointDirectCache = new EncodedCodePoint [DIRECT_CACHE_SIZE];
  private final float [] m_aCodePointWidthDirectCache = new float [DIRECT_CACHE_SIZE];

  @Deprecated (forRemoval = true, since = "8.4.2")
  public LoadedFont (@NonNull final PDFont aFont,
                     final int nFallbackCodePoint,
                     @CheckForSigned final float fCustomLineHeight)
  {
    this (aFont, nFallbackCodePoint, fCustomLineHeight, null);
  }

  /**
   * Constructor
   *
   * @param aFont
   *        The underlying font. May not be <code>null</code>.
   * @param nFallbackCodePoint
   *        The code point to be used for a code point that is not part of the font.
   * @param fCustomLineHeight
   *        The line height of the font, if it is greater than 0.
   * @param aMissingCodePointCallback
   *        The callback for a code point that is not part of the font. May be <code>null</code>.
   * @since 8.4.2
   */
  public LoadedFont (@NonNull final PDFont aFont,
                     final int nFallbackCodePoint,
                     @CheckForSigned final float fCustomLineHeight,
                     @Nullable final IPLMissingCodePointCallback aMissingCodePointCallback)
  {
    ValueEnforcer.notNull (aFont, "Font");
    m_aFont = aFont;
    m_nFallbackCodePoint = nFallbackCodePoint;
    m_aMissingCodePointCallback = aMissingCodePointCallback;

    PDFontDescriptor aFD = aFont.getFontDescriptor ();
    if (aFD == null)
    {
      if (aFont instanceof final PDType0Font aType0Font)
      {
        final PDCIDFont aDescendantFont = aType0Font.getDescendantFont ();
        if (aDescendantFont != null)
          aFD = aDescendantFont.getFontDescriptor ();
      }
    }
    if (aFD == null)
      throw new IllegalArgumentException ("Failed to determine FontDescriptor from specified font " + aFont);

    if (fCustomLineHeight > 0)
    {
      // Font height from parsing TTF/OTF
      m_fLineHeight = fCustomLineHeight;
    }
    else
    {
      // That's the overall font bounding box from the <code>head</code> table of the font
      m_fLineHeight = aFD.getFontBoundingBox ().getHeight ();
    }

    m_fDescent = aFD.getDescent ();
    m_bFontWillBeSubset = m_aFont.willBeSubset ();
    // -1 means "not yet cached"
    Arrays.fill (m_aCodePointWidthDirectCache, -1f);
  }

  /**
   * @return The underlying font. Never <code>null</code>.
   */
  @NonNull
  public final PDFont getFont ()
  {
    return m_aFont;
  }

  @Nonnegative
  public final float getDescent (@Nonnegative final float fFontSize)
  {
    return PLConvert.getForFontSize (m_fDescent, fFontSize);
  }

  @Nonnegative
  public final float getTextHeight (@Nonnegative final float fFontSize)
  {
    return PLConvert.getForFontSize (m_fLineHeight, fFontSize);
  }

  @NonNull
  public static EncodedCodePoint encodeCodepointWithFallback (@NonNull final PDFont aFont,
                                                              final int nCodepoint,
                                                              final int nFallbackCodepoint) throws IOException
  {
    try
    {
      // multi-byte encoding with 1 to 4 bytes
      final byte [] aEncodedBytes = PDFontHelper.encode (aFont, nCodepoint);
      return new EncodedCodePoint (nCodepoint, aEncodedBytes);
    }
    catch (final IllegalArgumentException ex)
    {
      if (PLDebugLog.isDebugFont ())
        PLDebugLog.debugFont (aFont.toString (), "No code point " + nCodepoint + " in this font - " + ex.getMessage ());
      try
      {
        // Use fallback code point
        final byte [] aEncodedBytes = PDFontHelper.encode (aFont, nFallbackCodepoint);
        return new EncodedCodePoint (nFallbackCodepoint, aEncodedBytes);
      }
      catch (final IllegalArgumentException ex2)
      {
        if (PLDebugLog.isDebugFont ())
          PLDebugLog.debugFont (aFont.toString (),
                                "No fallback code point " +
                                                   nFallbackCodepoint +
                                                   " in this font - " +
                                                   ex2.getMessage ());
        throw ex2;
      }
    }
  }

  @NonNull
  private EncodedCodePoint _getEncodedCodePoint (final int nCodePoint) throws IOException
  {
    final boolean bDirect = nCodePoint >= 0 && nCodePoint < DIRECT_CACHE_SIZE;
    // Fast path: shared read lock
    EncodedCodePoint aECP;
    if (bDirect)
      aECP = m_aEncodedCodePointDirectCache[nCodePoint];
    else
      aECP = m_aEncodedCodePointCache.get (nCodePoint);
    if (aECP == null)
    {
      aECP = encodeCodepointWithFallback (m_aFont, nCodePoint, m_nFallbackCodePoint);
      if (bDirect)
        m_aEncodedCodePointDirectCache[nCodePoint] = aECP;
      else
        m_aEncodedCodePointCache.put (nCodePoint, aECP);
      if (m_aMissingCodePointCallback != null && aECP.getCodePoint () != nCodePoint)
        m_aMissingCodePointCallback.onMissingCodePoint (m_aFont, nCodePoint, aECP.getCodePoint ());
    }
    return aECP;
  }

  private float _getCodePointWidth (final int nCodePoint) throws IOException
  {
    final boolean bDirect = nCodePoint >= 0 && nCodePoint < DIRECT_CACHE_SIZE;
    // Fast path: shared read lock
    float fWidth;
    if (bDirect)
      fWidth = m_aCodePointWidthDirectCache[nCodePoint];
    else
      fWidth = m_aCodePointWidthCache.get (nCodePoint, -1f);
    if (fWidth < 0)
    {
      final EncodedCodePoint aECP = _getEncodedCodePoint (nCodePoint);
      fWidth = m_aFont.getWidth (aECP.getEncodedIntValue ());
      if (bDirect)
        m_aCodePointWidthDirectCache[nCodePoint] = fWidth;
      else
        m_aCodePointWidthCache.put (nCodePoint, fWidth);
    }
    return fWidth;
  }

  @Nonnegative
  public float getStringWidth (@NonNull final String sText, @Nonnegative final float fFontSize) throws IOException
  {
    if (false)
    {
      // Toooo slow
      return PLConvert.getForFontSize (m_aFont.getStringWidth (sText), fFontSize);
    }

    float fWidth = 0;

    // Iterate on code point basis
    int nCPOfs = 0;
    final int nLength = sText.length ();
    while (nCPOfs < nLength)
    {
      final int nCP = sText.codePointAt (nCPOfs);
      nCPOfs += Character.charCount (nCP);

      // Use code point cache for maximum performance
      fWidth += _getCodePointWidth (nCP);
    }
    // The width is in 1000 unit of text space, ie 333 or 777
    return PLConvert.getForFontSize (fWidth, fFontSize);
  }

  /**
   * A quick version to encode the passed text so that it can be written with
   * <code>COSWriter.writeString</code>
   *
   * @param sText
   *        Text to be written.
   * @return The byte array that can be written with the COSWrite. Never <code>null</code>.
   * @throws IOException
   *         In case something goes wrong
   */
  public byte @NonNull [] getEncodedForPageContentStream (@NonNull final String sText) throws IOException
  {
    // Minimum is 1*string length
    // Maximum is 4*string length
    try (final NonBlockingByteArrayOutputStream aBAOS = new NonBlockingByteArrayOutputStream (sText.length () * 2))
    {
      int nCPOfs = 0;
      while (nCPOfs < sText.length ())
      {
        final int nCP = sText.codePointAt (nCPOfs);
        nCPOfs += Character.charCount (nCP);

        final EncodedCodePoint aECP = _getEncodedCodePoint (nCP);
        if (m_bFontWillBeSubset && !aECP.m_bAddedToSubset)
        {
          // Add each code point only once, and not once per occurrence
          m_aFont.addToSubset (aECP.getCodePoint ());
          aECP.m_bAddedToSubset = true;
        }
        aECP.writeEncodedBytes (aBAOS);
      }
      return aBAOS.toByteArray ();
    }
  }

  private void _getLineFitToWidthForward (@NonNull final String sLine,
                                          @Nonnegative final float fFontSize,
                                          @Nonnegative final float fMaxWidth,
                                          @Nullable final IntFunction <String> aSpecialCodePoints,
                                          @NonNull final List <TextAndWidthSpec> ret) throws IOException
  {
    String sCurLine = sLine;
    float fSumWidth = 0f;
    int nCodePointOffset = 0;
    int nCodePointOffsetOfLastWhitespace = 0;
    float fSumWidthOfLastWhitespace = 0f;
    boolean bLastWhitespaceWasNewline = false;
    boolean bWarnedOnTooSmallMaxWidth = false;

    // For each code point
    while (nCodePointOffset < sCurLine.length ())
    {
      final int nCodePoint = sCurLine.codePointAt (nCodePointOffset);
      // A special code point has the width of its replacement text
      final String sSpecial = aSpecialCodePoints == null ? null : aSpecialCodePoints.apply (nCodePoint);
      final float fCodePointWidth = sSpecial != null ? getStringWidth (sSpecial, fFontSize)
                                                     : PLConvert.getForFontSize (_getCodePointWidth (nCodePoint),
                                                                                 fFontSize);
      if (Character.isWhitespace (nCodePoint))
      {
        // Whitespace is considered a word break and allows us to break the line
        // here, so remember it before the increment
        nCodePointOffsetOfLastWhitespace = nCodePointOffset;
        fSumWidthOfLastWhitespace = fSumWidth;
        bLastWhitespaceWasNewline = nCodePoint == '\r' || nCodePoint == '\n';
      }
      final float fNewWidth = fSumWidth + fCodePointWidth;

      boolean bSplitNow = fNewWidth > fMaxWidth;
      if (bSplitNow && nCodePointOffset == 0)
      {
        if (!bWarnedOnTooSmallMaxWidth)
        {
          LOGGER.warn ("The provided max width (" +
                       fMaxWidth +
                       ") is too small to hold a single character! Will create an overlap! Problem string=<" +
                       sLine +
                       ">");
          bWarnedOnTooSmallMaxWidth = true;
        }
        bSplitNow = false;
      }
      if (bSplitNow)
      {
        // Maximum width reached
        if (nCodePointOffsetOfLastWhitespace > 0)
        {
          // Use everything up to but excluding the last whitespace
          final String sPart = sCurLine.substring (0, nCodePointOffsetOfLastWhitespace);
          // Skip whitespace char in this case
          sCurLine = sCurLine.substring (nCodePointOffsetOfLastWhitespace + 1);
          ret.add (new TextAndWidthSpec (sPart, fSumWidthOfLastWhitespace, bLastWhitespaceWasNewline));
        }
        else
        {
          // No whitespace - use up to but excluding last char
          final String sPart = sCurLine.substring (0, nCodePointOffset);
          sCurLine = sCurLine.substring (nCodePointOffset);
          ret.add (new TextAndWidthSpec (sPart, fSumWidth, false));
        }
        // Reset counter for the rest of the line
        fSumWidth = 0f;
        nCodePointOffset = 0;
        fSumWidthOfLastWhitespace = 0f;
        nCodePointOffsetOfLastWhitespace = 0;
      }
      else
      {
        // Add current char
        nCodePointOffset += Character.charCount (nCodePoint);
        fSumWidth = fNewWidth;
      }
    }
    // Add the rest (even if it is empty, otherwise empty lines won't get
    // printed)
    ret.add (new TextAndWidthSpec (sCurLine, fSumWidth, true));
  }

  @NonNull
  @ReturnsMutableCopy
  public ICommonsList <TextAndWidthSpec> getFitToWidth (@Nullable final String sText,
                                                        @Nonnegative final float fFontSize,
                                                        @Nonnegative final float fMaxWidth) throws IOException
  {
    return getFitToWidth (sText, fFontSize, fMaxWidth, null);
  }

  /**
   * Split a text into lines that fit into the provided width.
   *
   * @param sText
   *        The text. May be <code>null</code>.
   * @param fFontSize
   *        The font size. Must be &gt; 0.
   * @param fMaxWidth
   *        The maximum width of a line. Must be &gt; 0.
   * @param aSpecialCodePoints
   *        A function that returns a replacement text for special code points, or
   *        <code>null</code> for normal code points. A special code point is measured with the width
   *        of its replacement text, but stays in the lines unchanged; it is never a line break
   *        opportunity. Used for placeholders. May be <code>null</code>.
   * @return The lines. Never <code>null</code>.
   * @throws IOException
   *         On PDFBox error
   * @since 8.5.0
   */
  @NonNull
  @ReturnsMutableCopy
  public ICommonsList <TextAndWidthSpec> getFitToWidth (@Nullable final String sText,
                                                        @Nonnegative final float fFontSize,
                                                        @Nonnegative final float fMaxWidth,
                                                        @Nullable final IntFunction <String> aSpecialCodePoints) throws IOException
  {
    ValueEnforcer.isGT0 (fFontSize, "FontSize");
    ValueEnforcer.isGT0 (fMaxWidth, "MaxWidth");

    // First split by the contained line breaks
    // In the constructor we ensured that only "\n" is used
    final String [] aLines = StringHelper.getExplodedArray ('\n', sText);

    final ICommonsList <TextAndWidthSpec> ret = new CommonsArrayList <> ();
    for (final String sLine : aLines)
      _getLineFitToWidthForward (sLine, fFontSize, fMaxWidth, aSpecialCodePoints, ret);

    return ret;
  }

  @Override
  public boolean equals (final Object o)
  {
    if (o == this)
      return true;
    if (o == null || !getClass ().equals (o.getClass ()))
      return false;
    final LoadedFont rhs = (LoadedFont) o;
    return m_aFont.equals (rhs.m_aFont);
  }

  @Override
  public int hashCode ()
  {
    return new HashCodeGenerator (this).append (m_aFont).getHashCode ();
  }

  @Override
  public String toString ()
  {
    return new ToStringGenerator (null).append ("Font", m_aFont)
                                       .append ("FallbackCodePoint", m_nFallbackCodePoint)
                                       .append ("BBHeight", m_fLineHeight)
                                       .append ("Descent", m_fDescent)
                                       .append ("FontWillBeSubset", m_bFontWillBeSubset)
                                       .getToString ();
  }
}
