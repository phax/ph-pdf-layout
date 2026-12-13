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
package com.helger.pdflayout.element.text;

import static com.helger.pdflayout.render.PLRenderHelper.fillAndRenderBorderRounded;

import java.io.IOException;
import java.util.List;
import java.util.function.UnaryOperator;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.CheckForSigned;
import com.helger.annotation.Nonempty;
import com.helger.annotation.Nonnegative;
import com.helger.annotation.OverridingMethodsMustInvokeSuper;
import com.helger.annotation.style.OverrideOnDemand;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.base.CGlobal;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.state.EChange;
import com.helger.base.string.StringHelper;
import com.helger.base.string.StringImplode;
import com.helger.base.string.StringReplace;
import com.helger.base.tostring.ToStringGenerator;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsMap;
import com.helger.collection.commons.ICommonsOrderedMap;
import com.helger.pdflayout.base.AbstractPLInlineElement;
import com.helger.pdflayout.base.EPLPlaceholder;
import com.helger.pdflayout.base.IPLHasHorizontalAlignment;
import com.helger.pdflayout.base.IPLSplittableObject;
import com.helger.pdflayout.base.PLElementWithSize;
import com.helger.pdflayout.base.PLSplitResult;
import com.helger.pdflayout.debug.PLDebugLog;
import com.helger.pdflayout.pdfbox.PDPageContentStreamWithCache;
import com.helger.pdflayout.render.PLRenderHelper;
import com.helger.pdflayout.render.PagePreRenderContext;
import com.helger.pdflayout.render.PageRenderContext;
import com.helger.pdflayout.render.PreparationContext;
import com.helger.pdflayout.spec.EHorzAlignment;
import com.helger.pdflayout.spec.FontSpec;
import com.helger.pdflayout.spec.LoadedFont;
import com.helger.pdflayout.spec.SizeSpec;
import com.helger.pdflayout.spec.TextAndWidthSpec;
import com.helger.pdflayout.tagging.EPLStructureRole;

/**
 * Render text
 *
 * @author Philip Helger
 * @param <IMPLTYPE>
 *        Implementation type
 */
public abstract class AbstractPLText <IMPLTYPE extends AbstractPLText <IMPLTYPE>> extends
                                     AbstractPLInlineElement <IMPLTYPE> implements
                                     IPLHasHorizontalAlignment <IMPLTYPE>,
                                     IPLSplittableObject <IMPLTYPE, IMPLTYPE>
{
  public static final float DEFAULT_LINE_SPACING = 1f;
  public static final int DEFAULT_MAX_ROWS = CGlobal.ILLEGAL_UINT;
  /**
   * @deprecated Placeholders are added with {@link #addPlaceholder(EPLPlaceholder)} and are always
   *             replaced; <code>${...}</code> in the text is plain text.
   */
  @Deprecated (forRemoval = true, since = "8.5.0")
  public static final boolean DEFAULT_REPLACE_PLACEHOLDERS = false;
  /**
   * The maximum number of different placeholders in one text. The same placeholder can be used any
   * number of times; only the number of different ones is limited.
   * <p>
   * <b>Do not increase this value.</b> Each different placeholder is stored in the internal text as
   * one marker character from U+FDD0 on (<code>PLACEHOLDER_MARKER_FIRST</code>). The markers must be characters
   * that never occur in real text, and the range U+FDD0 to U+FDEF is the only contiguous block of
   * such Unicode noncharacters in the Basic Multilingual Plane - it has exactly 32 code points. The
   * alternatives do not work:
   * </p>
   * <ul>
   * <li>U+FDF0 and following are real characters (Arabic ligatures such as U+FDF2 and U+FDFD).
   * They would be replaced by U+FFFD in every text and would turn into placeholders.</li>
   * <li>The Private Use Area (U+E000 to U+F8FF) is used by icon fonts, whose characters would turn
   * into placeholders.</li>
   * <li>The other noncharacters (U+FFFE, U+FFFF and U+nFFFE/U+nFFFF of the supplementary planes)
   * are not contiguous, and the supplementary ones need two <code>char</code>s (a surrogate pair):
   * line wrapping could split them, and the index calculation from a single <code>char</code>
   * would break.</li>
   * </ul>
   * <p>
   * 32 different placeholders per text are far more than needed: there are only 9 predefined
   * placeholders in {@link EPLPlaceholder}. If more are ever needed, the placeholders must be stored
   * differently (e.g. as separate parts of the text), not with more marker characters.
   * </p>
   */
  public static final int MAX_PLACEHOLDERS = 32;
  /**
   * The first code point that marks a placeholder in the internal text: the first of the 32 Unicode
   * noncharacters U+FDD0 to U+FDEF, which never occur in real text. Marker
   * <code>PLACEHOLDER_MARKER_FIRST + n</code> stands for the n-th different placeholder of the text.
   * See {@link #MAX_PLACEHOLDERS} for why the range cannot be extended.
   */
  private static final int PLACEHOLDER_MARKER_FIRST = 0xFDD0;
  public static final float DEFAULT_BORDER_RADIUS = 0f;

  private String m_sOriginalText;
  private String m_sTextWithPlaceholdersReplaced;
  private FontSpec m_aFontSpec;
  private float m_fLineSpacing = DEFAULT_LINE_SPACING;

  private EHorzAlignment m_eHorzAlign = DEFAULT_HORZ_ALIGNMENT;
  private int m_nMaxRows = DEFAULT_MAX_ROWS;
  private boolean m_bVertSplittable = DEFAULT_VERT_SPLITTABLE;
  /** The placeholders of the text, e.g. "${total-page-count}"; the index is the marker */
  private ICommonsList <String> m_aPlaceholders = new CommonsArrayList <> ();
  private float m_fBorderRadius = DEFAULT_BORDER_RADIUS;

  // prepare result
  private transient LoadedFont m_aLoadedFont;
  protected float m_fTextHeight;
  protected float m_fDescent;
  private float m_fCustomAscentFirstLine = 0f;
  protected int m_nPreparedLineCountUnmodified = CGlobal.ILLEGAL_UINT;
  protected ICommonsList <TextAndWidthSpec> m_aPreparedLinesUnmodified;
  protected ICommonsList <TextAndWidthSpec> m_aPreparedLines;

  @NonNull
  public static String getCleanedPLText (@Nullable final String sText)
  {
    if (StringHelper.isEmpty (sText))
    {
      return "";
    }
    // Unify line endings so that all "\r" are removed and only "\n" is
    // contained
    // Multiple \n after each other remain
    String sCleaned = sText;
    sCleaned = StringReplace.replaceAll (sCleaned, "\r\n", "\n");
    sCleaned = StringReplace.replaceAll (sCleaned, '\r', '\n');
    // The noncharacters that mark placeholders internally are replaced
    for (int i = 0; i < MAX_PLACEHOLDERS; ++i)
      sCleaned = StringReplace.replaceAll (sCleaned, (char) (PLACEHOLDER_MARKER_FIRST + i), '\uFFFD');
    return sCleaned;
  }

  private static boolean _isPlaceholderMarker (final int nCodePoint)
  {
    return nCodePoint >= PLACEHOLDER_MARKER_FIRST && nCodePoint < PLACEHOLDER_MARKER_FIRST + MAX_PLACEHOLDERS;
  }

  public AbstractPLText (@Nullable final String sText, @NonNull final FontSpec aFontSpec)
  {
    _setText (sText);
    m_aFontSpec = ValueEnforcer.notNull (aFontSpec, "FontSpec");
  }

  /**
   * Set the internal text fields from a text that is already cleaned.
   *
   * @param sCleanedText
   *        Text to use, as returned by {@link #getCleanedPLText(String)}. May not be
   *        <code>null</code>.
   */
  private void _setCleanedText (@NonNull final String sCleanedText)
  {
    m_sOriginalText = sCleanedText;
    m_sTextWithPlaceholdersReplaced = sCleanedText;
  }

  /**
   * Set the internal text fields
   *
   * @param sText
   *        Text to use. May be <code>null</code>.
   */
  private void _setText (@Nullable final String sText)
  {
    _setCleanedText (getCleanedPLText (sText));
  }

  @Override
  @NonNull
  @OverridingMethodsMustInvokeSuper
  public IMPLTYPE setBasicDataFrom (@NonNull final IMPLTYPE aSource)
  {
    super.setBasicDataFrom (aSource);
    setLineSpacing (aSource.getLineSpacing ());
    setHorzAlign (aSource.getHorzAlign ());
    setMaxRows (aSource.getMaxRows ());
    setVertSplittable (aSource.isVertSplittable ());
    setBorderRadius (aSource.getBorderRadius ());
    setCustomAscentFirstLine (aSource.getCustomAscentFirstLine ());
    return thisAsT ();
  }

  /**
   * Get the text with the placeholders created by a function.
   *
   * @param aPlaceholderText
   *        Gets a placeholder like <code>${total-page-count}</code> and returns its text. May not be
   *        <code>null</code>.
   * @return The text. Never <code>null</code>.
   */
  @NonNull
  private String _getTextWithPlaceholders (@NonNull final UnaryOperator <String> aPlaceholderText)
  {
    if (m_aPlaceholders.isEmpty ())
      return m_sOriginalText;
    final StringBuilder aSB = new StringBuilder (m_sOriginalText.length () + 16);
    final int nLen = m_sOriginalText.length ();
    for (int i = 0; i < nLen; ++i)
    {
      final char c = m_sOriginalText.charAt (i);
      if (_isPlaceholderMarker (c))
        aSB.append (aPlaceholderText.apply (m_aPlaceholders.get (c - PLACEHOLDER_MARKER_FIRST)));
      else
        aSB.append (c);
    }
    return aSB.toString ();
  }

  /**
   * @return The text, with newlines unified. Placeholders added with
   *         {@link #addPlaceholder(EPLPlaceholder)} are shown with their name, e.g.
   *         <code>${total-page-count}</code>. Never <code>null</code>.
   */
  @NonNull
  public final String getText ()
  {
    return _getTextWithPlaceholders (x -> x);
  }

  /**
   * Add text at the end. <code>${...}</code> in the text is plain text.
   *
   * @param sText
   *        The text to add. May be <code>null</code>.
   * @return this for chaining
   * @since 8.5.0
   */
  @NonNull
  public final IMPLTYPE addText (@Nullable final String sText)
  {
    internalCheckNotPrepared ();
    _setCleanedText (m_sOriginalText + getCleanedPLText (sText));
    return thisAsT ();
  }

  /**
   * Add a placeholder at the end, e.g. the page number. It is replaced with its value when the page
   * is rendered.
   *
   * @param ePlaceholder
   *        The placeholder. May not be <code>null</code>.
   * @return this for chaining
   * @since 8.5.0
   */
  @NonNull
  public final IMPLTYPE addPlaceholder (@NonNull final EPLPlaceholder ePlaceholder)
  {
    ValueEnforcer.notNull (ePlaceholder, "Placeholder");
    return _addPlaceholder (ePlaceholder.getVariable ());
  }

  /**
   * Add a custom placeholder at the end. Its value is defined for the page set with
   * {@link com.helger.pdflayout.render.PagePreRenderContext#addPlaceholder(String, String)} under
   * the name <code>${name}</code>. If there is no value, the placeholder is shown with its name.
   *
   * @param sName
   *        The name of the placeholder without <code>${</code> and <code>}</code>, e.g.
   *        <code>customer</code>. May neither be <code>null</code> nor empty.
   * @return this for chaining
   * @since 8.5.0
   */
  @NonNull
  public final IMPLTYPE addPlaceholder (@NonNull @Nonempty final String sName)
  {
    ValueEnforcer.notEmpty (sName, "Name");
    return _addPlaceholder ("${" + sName + "}");
  }

  @NonNull
  private IMPLTYPE _addPlaceholder (@NonNull final String sPlaceholder)
  {
    internalCheckNotPrepared ();
    int nIndex = m_aPlaceholders.indexOf (sPlaceholder);
    if (nIndex < 0)
    {
      if (m_aPlaceholders.size () >= MAX_PLACEHOLDERS)
        throw new IllegalStateException ("A text can contain at most " + MAX_PLACEHOLDERS + " different placeholders");
      m_aPlaceholders.add (sPlaceholder);
      nIndex = m_aPlaceholders.size () - 1;
    }
    _setCleanedText (m_sOriginalText + (char) (PLACEHOLDER_MARKER_FIRST + nIndex));
    return thisAsT ();
  }

  /**
   * @return <code>true</code> if the text contains at least one placeholder.
   * @since 8.5.0
   */
  public final boolean hasPlaceholders ()
  {
    return m_aPlaceholders.isNotEmpty ();
  }

  /**
   * @return <code>true</code> if the contained text has at least one character, <code>false</code>
   *         if it is empty.
   */
  public final boolean hasText ()
  {
    return m_sOriginalText.length () > 0;
  }

  /**
   * @return <code>true</code> if the text provided in the constructor contains no character,
   *         <code>false</code> otherwise.
   */
  public final boolean hasNoText ()
  {
    return m_sOriginalText.length () == 0;
  }

  /**
   * @return The font specification to be used as provided in the constructor. Never
   *         <code>null</code>.
   */
  @NonNull
  public final FontSpec getFontSpec ()
  {
    return m_aFontSpec;
  }

  /**
   * Set the font spec after the constructor. This can only be done before the text is prepared.
   *
   * @param aFontSpec
   *        The new font spec. Must not be <code>null</code>.
   * @return this for chaining
   * @since 7.3.5
   */
  @NonNull
  public final IMPLTYPE setFontSpec (@NonNull final FontSpec aFontSpec)
  {
    ValueEnforcer.notNull (aFontSpec, "FontSpec");

    if (isPrepared ())
      throw new IllegalStateException ("You cannot change the FontSpec after the object was already prepared");

    m_aFontSpec = aFontSpec;
    return thisAsT ();
  }

  /**
   * @return The line height factor. Defaults to {@link #DEFAULT_LINE_SPACING} which means 100%.
   */
  public final float getLineSpacing ()
  {
    return m_fLineSpacing;
  }

  /**
   * Set the line spacing to use. The line spacing is the distance between 2 consecutive lines. The
   * line spacing is not considered if there is a single line of text.
   *
   * @param fLineSpacing
   *        A value of 1 means 100%, 1.05 means 105% etc. Must be &gt; 0.
   * @return this for chaining
   */
  @NonNull
  public final IMPLTYPE setLineSpacing (@Nonnegative final float fLineSpacing)
  {
    ValueEnforcer.isGT0 (fLineSpacing, "LineSpacing");
    m_fLineSpacing = fLineSpacing;
    return thisAsT ();
  }

  @NonNull
  public final EHorzAlignment getHorzAlign ()
  {
    return m_eHorzAlign;
  }

  @NonNull
  public final IMPLTYPE setHorzAlign (@NonNull final EHorzAlignment eHorzAlign)
  {
    m_eHorzAlign = ValueEnforcer.notNull (eHorzAlign, "HorzAlign");
    return thisAsT ();
  }

  /**
   * @return The maximum number of rows to be rendered. If this value is &le; 0 than all rows are
   *         rendered. The default value is {@link #DEFAULT_MAX_ROWS} meaning all rows are rendered.
   */
  @CheckForSigned
  public final int getMaxRows ()
  {
    return m_nMaxRows;
  }

  /**
   * Set the maximum number of rows to render.
   *
   * @param nMaxRows
   *        Maximum number of rows. If &le; 0 than all lines are rendered.
   * @return this for chaining
   */
  @NonNull
  public final IMPLTYPE setMaxRows (final int nMaxRows)
  {
    m_nMaxRows = nMaxRows;
    return thisAsT ();
  }

  @Override
  public final boolean isVertSplittable ()
  {
    return m_bVertSplittable;
  }

  @NonNull
  public final IMPLTYPE setVertSplittable (final boolean bVertSplittable)
  {
    m_bVertSplittable = bVertSplittable;
    return thisAsT ();
  }

  /**
   * @return Always <code>false</code>: <code>${...}</code> in the text is plain text.
   * @deprecated Placeholders are added with {@link #addPlaceholder(EPLPlaceholder)} and are always
   *             replaced.
   */
  @Deprecated (forRemoval = true, since = "8.5.0")
  public final boolean isReplacePlaceholder ()
  {
    return false;
  }

  /**
   * Does nothing: <code>${...}</code> in the text is plain text.
   *
   * @param bReplacePlaceholder
   *        Ignored.
   * @return this for chaining
   * @deprecated Add placeholders with {@link #addPlaceholder(EPLPlaceholder)} or
   *             {@link #addPlaceholder(String)}; they are always replaced.
   */
  @Deprecated (forRemoval = true, since = "8.5.0")
  @NonNull
  public final IMPLTYPE setReplacePlaceholder (final boolean bReplacePlaceholder)
  {
    return thisAsT ();
  }

  /**
   * @return The border radius to use. Only values &gt; 0 will draw a radius.
   * @since v7.4.1
   */
  public final float getBorderRadius ()
  {
    return m_fBorderRadius;
  }

  /**
   * @return <code>true</code> if a border radius is defined, <code>false</code> if not.
   * @since v7.4.1
   */
  public final boolean hasBorderRadius ()
  {
    return m_fBorderRadius > 0f;
  }

  /**
   * Set the border radius to be used.
   *
   * @param fBorderRadius
   *        The actual border radius. Only values &gt; 0 will draw a radius.
   * @return this for chaining
   * @since v7.4.1
   */
  @NonNull
  public final IMPLTYPE setBorderRadius (final float fBorderRadius)
  {
    m_fBorderRadius = fBorderRadius;
    return thisAsT ();
  }

  /**
   * @return A custom ascent to the first line. Defaults to 0.
   * @since 5.1.0
   */
  public final float getCustomAscentFirstLine ()
  {
    return m_fCustomAscentFirstLine;
  }

  /**
   * Set a custom ascent to the first line
   *
   * @param fCustomAscentFirstLine
   *        The value to use. 0 means no change.
   * @return this for chaining
   * @since 5.1.0
   */
  @NonNull
  public final IMPLTYPE setCustomAscentFirstLine (final float fCustomAscentFirstLine)
  {
    m_fCustomAscentFirstLine = fCustomAscentFirstLine;
    return thisAsT ();
  }

  final void internalSetPreparedLines (@NonNull final ICommonsList <TextAndWidthSpec> aLines)
  {
    final int nLineCount = aLines.size ();
    m_nPreparedLineCountUnmodified = nLineCount;
    m_aPreparedLinesUnmodified = aLines;
    if (m_nMaxRows <= 0)
    {
      // Use all lines
      m_aPreparedLines = aLines;
    }
    else
    {
      // Use only a certain maximum number of rows
      if (nLineCount <= m_nMaxRows)
      {
        // We have less lines than the maximum
        m_aPreparedLines = aLines;
      }
      else
      {
        // Maximum number of lines exceeded - copy only the relevant lines
        m_aPreparedLines = new CommonsArrayList <> (m_nMaxRows);
        for (int i = 0; i < m_nMaxRows; ++i)
          m_aPreparedLines.add (aLines.get (i));
      }
    }
  }

  final void internalSetPreparedFontData (@NonNull final LoadedFont aLoadedFont,
                                          final float fTextHeight,
                                          final float fDescent)
  {
    ValueEnforcer.notNull (aLoadedFont, "LoadedFont");
    m_aLoadedFont = aLoadedFont;
    m_fTextHeight = fTextHeight;
    m_fDescent = fDescent;
  }

  // Call only once here - used read-only!
  private static final ICommonsMap <String, String> ESTIMATION_REPLACEMENTS = EPLPlaceholder.getEstimationReplacements ();

  /**
   * @return The text that is used to measure a placeholder while preparing: the estimation of a
   *         predefined placeholder, or the placeholder itself for a custom placeholder.
   */
  @NonNull
  private static String _getEstimation (@NonNull final String sPlaceholder)
  {
    final String ret = ESTIMATION_REPLACEMENTS.get (sPlaceholder);
    return ret != null ? ret : sPlaceholder;
  }

  /**
   * This method can only be called after loadedFont member was set!
   *
   * @param fAvailableWidth
   *        Available with
   * @param bAlreadyReplaced
   *        <code>true</code> if the text was already replaced
   * @return The new preparation size
   * @throws IOException
   *         On PDFBox error
   */
  @NonNull
  private SizeSpec _prepareText (final float fAvailableWidth, final boolean bAlreadyReplaced) throws IOException
  {
    final float fFontSize = m_aFontSpec.getFontSize ();
    m_fTextHeight = m_aLoadedFont.getTextHeight (fFontSize);
    m_fDescent = m_aLoadedFont.getDescent (fFontSize);

    if (hasNoText ())
    {
      // Nothing to do - empty
      // But keep the height distance!
      return new SizeSpec (0, m_fTextHeight);
    }

    // Split text into rows
    if (bAlreadyReplaced)
    {
      // The placeholders were replaced with their values
      internalSetPreparedLines (m_aLoadedFont.getFitToWidth (m_sTextWithPlaceholdersReplaced,
                                                             fFontSize,
                                                             fAvailableWidth));
    }
    else
      if (m_aPlaceholders.isEmpty ())
        internalSetPreparedLines (m_aLoadedFont.getFitToWidth (m_sOriginalText, fFontSize, fAvailableWidth));
      else
      {
        // The placeholders stay in the lines (so that they survive a split) and are measured with
        // the width of their estimation
        internalSetPreparedLines (m_aLoadedFont.getFitToWidth (m_sOriginalText,
                                                               fFontSize,
                                                               fAvailableWidth,
                                                               cp -> _isPlaceholderMarker (cp) ? _getEstimation (m_aPlaceholders.get (cp -
                                                                                                                                       PLACEHOLDER_MARKER_FIRST))
                                                                                               : null));
      }

    // Determine max width of all prepared lines
    float fMaxWidth = Float.MIN_VALUE;
    boolean bHasBlockJustifiedLine = false;
    for (final TextAndWidthSpec aTWS : m_aPreparedLines)
    {
      fMaxWidth = Math.max (fMaxWidth, aTWS.getWidth ());
      // BLOCK stretches all lines that are not the end of a paragraph
      if (!aTWS.isDisplayAsNewline ())
        bHasBlockJustifiedLine = true;
    }

    // For JUSTIFY and BLOCK alignment the lines are stretched to the full
    // available width. Therefore the element must claim that full width -
    // otherwise each text is only justified to its own widest line and different
    // texts end up with different widths (issue #69). This is only done if at
    // least one line is actually justified, so that single line texts and texts
    // measured with a very large available width (e.g. auto-sized columns) keep
    // their natural width.
    final boolean bStretchToAvailableWidth;
    if (m_eHorzAlign == EHorzAlignment.BLOCK)
      bStretchToAvailableWidth = bHasBlockJustifiedLine;
    else
      if (m_eHorzAlign == EHorzAlignment.JUSTIFY)
      {
        // JUSTIFY stretches all lines except the very last one
        bStretchToAvailableWidth = m_aPreparedLines.size () > 1;
      }
      else
        bStretchToAvailableWidth = false;

    final float fUsedWidth = bStretchToAvailableWidth ? fAvailableWidth : fMaxWidth;

    // Determine height by number of lines
    // No line spacing for the last line
    return new SizeSpec (fUsedWidth, getDisplayHeightOfLineCount (m_aPreparedLines.size (), false));
  }

  @Override
  protected SizeSpec onPrepare (@NonNull final PreparationContext aCtx)
  {
    final float fElementWidth = aCtx.getAvailableWidth () - getOutlineXSum ();

    // Load font into document
    try
    {
      m_aLoadedFont = aCtx.getGlobalContext ().getLoadedFont (m_aFontSpec);
      return _prepareText (fElementWidth, false);
    }
    catch (final IOException ex)
    {
      throw new IllegalStateException ("Failed to prepare text element: " + toString (), ex);
    }
  }

  @Override
  protected void onMarkAsNotPrepared ()
  {
    m_nPreparedLineCountUnmodified = CGlobal.ILLEGAL_UINT;
    m_aPreparedLinesUnmodified = null;
    m_aPreparedLines = null;
  }

  private void _setDisplayTextAfterPrepare (@NonNull final String sNewTextWithPlaceholdersReplaced,
                                            final float fAvailableWidth) throws IOException
  {
    internalMarkAsNotPrepared ();
    m_sTextWithPlaceholdersReplaced = sNewTextWithPlaceholdersReplaced;
    final SizeSpec aOnPrepareResult = _prepareText (fAvailableWidth, true);
    internalMarkAsPrepared (aOnPrepareResult);
  }

  /**
   * @return The total number of prepared lines, not taking the maxRows into consideration. Always
   *         &ge; 0.
   */
  @Nonnegative
  public int getPreparedLineCountUnmodified ()
  {
    internalCheckAlreadyPrepared ();
    return m_nPreparedLineCountUnmodified;
  }

  @NonNull
  @ReturnsMutableCopy
  public ICommonsList <TextAndWidthSpec> getAllPreparedLinesUnmodified ()
  {
    internalCheckAlreadyPrepared ();
    return new CommonsArrayList <> (m_aPreparedLinesUnmodified);
  }

  protected final float getDisplayHeightOfLineCount (@Nonnegative final int nLineCount,
                                                     final boolean bLineSpacingAlsoOnLastLine)
  {
    if (nLineCount == 0)
      return 0f;
    if (nLineCount == 1)
      return m_fTextHeight;

    if (bLineSpacingAlsoOnLastLine)
    {
      // Use text height and line spacing for each line separately
      return nLineCount * m_fTextHeight * m_fLineSpacing;
    }

    // The line spacing factor counts only between lines!
    return (nLineCount - 1) * m_fTextHeight * m_fLineSpacing + 1 * m_fTextHeight;
  }

  @NonNull
  private PLElementWithSize _splitGetCopy (final float fElementWidth,
                                           @NonNull @Nonempty final List <TextAndWidthSpec> aLines,
                                           final boolean bSplittableCopy,
                                           final boolean bIsFirstHalf,
                                           @NonNull final String sIDSuffix)
  {
    ValueEnforcer.notEmpty (aLines, "Lines");

    // Create a copy to be independent!
    final ICommonsList <TextAndWidthSpec> aLineCopy = new CommonsArrayList <> (aLines);

    // Excluding padding/margin
    final SizeSpec aSize = new SizeSpec (fElementWidth, getDisplayHeightOfLineCount (aLineCopy.size (), true));

    final String sTextContent = StringImplode.getImplodedMapped ('\n', aLineCopy, TextAndWidthSpec::getText);
    final AbstractPLText <?> aNewText = internalCreateNewVertSplitObject (thisAsT ()).internalMarkAsSplitFragment (this,
                                                                                                                   bIsFirstHalf,
                                                                                                                   sIDSuffix);
    // The prepared lines were created from cleaned text, so cleaning again is not needed. This
    // matters for long texts, that are split once per page.
    aNewText._setCleanedText (sTextContent);
    // The prepared lines still contain the placeholders
    aNewText.m_aPlaceholders = m_aPlaceholders.getClone ();
    // Set this explicitly after setBasicDataFrom!
    aNewText.setVertSplittable (bSplittableCopy);

    // Set min width/max width from source
    // Don't use the height, because on vertically split elements, the height is
    // dynamic
    aNewText.setMinWidth (getMinWidth ());
    aNewText.setMaxWidth (getMaxWidth ());

    aNewText.internalMarkAsPrepared (aSize);
    aNewText.internalSetPreparedLines (aLineCopy);
    aNewText.internalSetPreparedFontData (m_aLoadedFont, m_fTextHeight, m_fDescent);

    return new PLElementWithSize (aNewText, aSize);
  }

  @NonNull
  public final PLSplitResult splitElementVert (final float fElementWidth, final float fAvailableHeight)
  {
    if (fAvailableHeight <= 0)
      return PLSplitResult.allOnSecond ();

    // Get the lines in the correct order from top to bottom
    final ICommonsList <TextAndWidthSpec> aLines = m_aPreparedLines;

    int nSplitLineCount = (int) ((fAvailableHeight + (m_fLineSpacing - 1f) * m_fTextHeight) /
                                 (m_fTextHeight * m_fLineSpacing));
    if (false)
      nSplitLineCount = (int) (fAvailableHeight / (m_fTextHeight * m_fLineSpacing));

    if (nSplitLineCount <= 0)
    {
      // Splitting makes no sense because the resulting text 1 would be empty
      if (PLDebugLog.isDebugSplit ())
        PLDebugLog.debugSplit (this,
                               "Failed to split because the result would be " +
                                     nSplitLineCount +
                                     " lines for available height " +
                                     fAvailableHeight +
                                     " and line height " +
                                     (m_fTextHeight * m_fLineSpacing));
      return PLSplitResult.allOnSecond ();
    }

    if (nSplitLineCount >= aLines.size ())
    {
      // Splitting makes no sense because the resulting text 2 would be empty
      if (PLDebugLog.isDebugSplit ())
        PLDebugLog.debugSplit (this,
                               "Failed to split because the result of " +
                                     nSplitLineCount +
                                     " lines fits into the available height " +
                                     fAvailableHeight +
                                     " and line height " +
                                     (m_fTextHeight * m_fLineSpacing) +
                                     " (=" +
                                     getDisplayHeightOfLineCount (nSplitLineCount, true) +
                                     ")");
      return PLSplitResult.allOnFirst ();
    }

    // Calculate estimated height of the split lines
    final float fExpectedHeight = getDisplayHeightOfLineCount (nSplitLineCount, true);
    if (fExpectedHeight > fAvailableHeight)
    {
      // Show one line less
      --nSplitLineCount;
      if (nSplitLineCount <= 0)
      {
        // Splitting makes no sense
        if (PLDebugLog.isDebugSplit ())
          PLDebugLog.debugSplit (this,
                                 "Failed to split because the result would be " +
                                       nSplitLineCount +
                                       " lines for available height " +
                                       fAvailableHeight +
                                       " and expected height " +
                                       fExpectedHeight);
        return PLSplitResult.allOnSecond ();
      }
    }

    // First elements does not need to be splittable anymore
    final PLElementWithSize aText1 = _splitGetCopy (fElementWidth,
                                                    aLines.subList (0, nSplitLineCount),
                                                    false,
                                                    true,
                                                    "-1");
    // Second element may need additional splitting
    final PLElementWithSize aText2 = _splitGetCopy (fElementWidth,
                                                    aLines.subList (nSplitLineCount, aLines.size ()),
                                                    true,
                                                    false,
                                                    "-2");

    return PLSplitResult.createSplit (aText1, aText2);
  }

  @Override
  @NonNull
  public EChange beforeRender (@NonNull final PagePreRenderContext aCtx) throws IOException
  {
    if (m_aPlaceholders.isNotEmpty () && m_sOriginalText.chars ().anyMatch (AbstractPLText::_isPlaceholderMarker))
    {
      // Replace the placeholders with their values of this page; a placeholder without value is
      // shown with its name
      final ICommonsOrderedMap <String, String> aValues = aCtx.getAllPlaceholders ();
      final String sDisplayText = _getTextWithPlaceholders (x -> aValues.getOrDefault (x, x));
      _setDisplayTextAfterPrepare (sDisplayText, getPrepareAvailableSize ().getWidth ());
      return EChange.CHANGED;
    }
    return EChange.UNCHANGED;
  }

  @OverrideOnDemand
  protected void renderShape (@NonNull final PageRenderContext aCtx) throws IOException
  {
    // Fill and border
    if (hasBorderRadius ())
    {
      fillAndRenderBorderRounded (thisAsT (),
                                  aCtx,
                                  0f,
                                  0f,
                                  m_fBorderRadius,
                                  m_fBorderRadius,
                                  m_fBorderRadius,
                                  m_fBorderRadius);
    }
    else
      PLRenderHelper.fillAndRenderBorder (thisAsT (), aCtx, 0f, 0f);
  }

  /**
   * {@inheritDoc} A text is a paragraph.
   */
  @Override
  @Nullable
  protected EPLStructureRole getDefaultStructureRole ()
  {
    return EPLStructureRole.P;
  }

  @Override
  protected void onRender (@NonNull final PageRenderContext aCtx) throws IOException
  {
    if (hasNoText ())
    {
      // Nothing to do - empty text
      return;
    }

    renderShape (aCtx);

    final float fRenderLeft = aCtx.getStartLeft () + getOutlineLeft ();
    final float fRenderTop = aCtx.getStartTop () - getOutlineTop ();

    if (PLDebugLog.isDebugRender ())
      PLDebugLog.debugRender (this,
                              "Display at " +
                                    PLDebugLog.getXYWH (fRenderLeft,
                                                        fRenderTop,
                                                        getRenderWidth (),
                                                        getRenderHeight ()) +
                                    " with " +
                                    m_aPreparedLines.size () +
                                    " lines");

    final PDPageContentStreamWithCache aContentStream = aCtx.getContentStream ();

    aContentStream.beginText ();

    // Set font if changed
    aContentStream.setFont (m_aLoadedFont, m_aFontSpec);

    final float fTextHeight = m_fTextHeight;
    final float fPreparedWidth = getPreparedWidth ();
    final boolean bDoTextJustify = m_eHorzAlign == EHorzAlignment.JUSTIFY;
    final boolean bDoTextBlock = m_eHorzAlign == EHorzAlignment.BLOCK;

    int nIndex = 0;
    final int nMax = m_aPreparedLines.size ();
    for (final TextAndWidthSpec aTW : m_aPreparedLines)
    {
      final boolean bBeforeLastLine = nIndex < (nMax - 1);

      // Replace text (if any)
      final float fTextWidth = aTW.getWidth ();
      final String sDrawText = aTW.getText ();

      // Align text line by overall block width
      final float fIndentX = getIndentX (fPreparedWidth, fTextWidth);
      if (nIndex == 0)
      {
        // Initial move - only partial line height!
        aContentStream.moveTextPositionByAmount (fRenderLeft + fIndentX,
                                                 fRenderTop - fTextHeight - m_fDescent + m_fCustomAscentFirstLine);
      }
      else
        if (fIndentX != 0)
        {
          // Indent subsequent line
          aContentStream.moveTextPositionByAmount (fIndentX, 0);
        }

      if ((bDoTextJustify && bBeforeLastLine) || (bDoTextBlock && !aTW.isDisplayAsNewline ()))
      {
        // Justify the content of this line
        // Avoid division by zero
        float fCharSpacing = 0;
        if (sDrawText.length () > 1)
        {
          // Calculate width of space between each character (therefore -1)
          fCharSpacing = (fPreparedWidth - fTextWidth) / (sDrawText.length () - 1);
        }

        // Set for each line separately,
        aContentStream.setCharacterSpacing (fCharSpacing);
      }
      else
        if ((bDoTextJustify && !bBeforeLastLine) || (bDoTextBlock && aTW.isDisplayAsNewline ()))
        {
          // No justification for that line
          // Important to reset back to default after all (if any was set)
          if (nIndex > 0)
            aContentStream.setCharacterSpacing (0);
        }

      // Main draw string
      aContentStream.drawString (sDrawText);
      ++nIndex;

      // Goto next line
      // Handle indent per-line as when right alignment is used, the indentX may
      // differ from line to line
      if (bBeforeLastLine)
      {
        // Outdent and one line down, except for last line
        aContentStream.moveTextPositionByAmount (-fIndentX, -fTextHeight * m_fLineSpacing);
      }
    }

    aContentStream.endText ();
  }

  @Override
  public String toString ()
  {
    return ToStringGenerator.getDerived (super.toString ())
                            .append ("OriginalText", m_sOriginalText)
                            .append ("TextWithPlaceholdersReplaced", m_sTextWithPlaceholdersReplaced)
                            .append ("FontSpec", m_aFontSpec)
                            .append ("LineSpacing", m_fLineSpacing)
                            .append ("HorzAlign", m_eHorzAlign)
                            .append ("MaxRows", m_nMaxRows)
                            .append ("VertSplittable", m_bVertSplittable)
                            .append ("Placeholders", m_aPlaceholders)
                            .append ("BorderRadius", m_fBorderRadius)
                            .append ("CustomAscentFirstLine", m_fCustomAscentFirstLine)
                            .getToString ();
  }
}
