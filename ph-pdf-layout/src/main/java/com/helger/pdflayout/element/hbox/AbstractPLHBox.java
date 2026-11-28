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
package com.helger.pdflayout.element.hbox;

import java.io.IOException;
import java.util.function.Consumer;
import java.util.function.ObjIntConsumer;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.CheckForSigned;
import com.helger.annotation.Nonnegative;
import com.helger.annotation.OverridingMethodsMustInvokeSuper;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.state.EChange;
import com.helger.base.tostring.ToStringGenerator;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.pdflayout.base.AbstractPLElement;
import com.helger.pdflayout.base.AbstractPLRenderableObject;
import com.helger.pdflayout.base.IPLRenderableObject;
import com.helger.pdflayout.base.IPLSplittableObject;
import com.helger.pdflayout.base.IPLVisitor;
import com.helger.pdflayout.base.PLElementWithSize;
import com.helger.pdflayout.base.PLSplitResult;
import com.helger.pdflayout.debug.PLDebugLog;
import com.helger.pdflayout.element.special.PLSpacerXY;
import com.helger.pdflayout.render.PageRenderContext;
import com.helger.pdflayout.render.PreparationContext;
import com.helger.pdflayout.spec.SizeSpec;
import com.helger.pdflayout.spec.WidthSpec;

/**
 * Horizontal box - groups several columns. Each column was a width with one of the supported types:
 * <ul>
 * <li><b>absolute</b> - the width is explicitly specified in user units</li>
 * <li><b>percentage</b> - the width is specified in percentage of the surrounding element</li>
 * <li><b>star</b> - the width of all columns with this type is evenly spaced on the available
 * width. So if at least one 'star' width column is available, the hbox uses the complete available
 * width.</li>
 * <li><b>auto</b> - the width of the column is determined by the width of the content. The maximum
 * width assigned to this column type is the same as for 'star' width columns.</li>
 * </ul>
 *
 * @author Philip Helger
 * @param <IMPLTYPE>
 *        Implementation type
 */
public abstract class AbstractPLHBox <IMPLTYPE extends AbstractPLHBox <IMPLTYPE>> extends
                                     AbstractPLRenderableObject <IMPLTYPE> implements
                                     IPLSplittableObject <IMPLTYPE, IMPLTYPE>
{
  private final ICommonsList <PLHBoxColumn> m_aColumns = new CommonsArrayList <> ();
  private boolean m_bVertSplittable = DEFAULT_VERT_SPLITTABLE;

  /** prepared column size (with outline of contained element) */
  private SizeSpec [] m_aPreparedColumnSizes;
  /** prepared element size (without outline) */
  private SizeSpec [] m_aPreparedElementSizes;

  public AbstractPLHBox ()
  {}

  @Override
  @NonNull
  @OverridingMethodsMustInvokeSuper
  public IMPLTYPE setBasicDataFrom (@NonNull final IMPLTYPE aSource)
  {
    super.setBasicDataFrom (aSource);
    setVertSplittable (aSource.isVertSplittable ());
    return thisAsT ();
  }

  /**
   * @return The number of columns. Always &ge; 0.
   */
  @Nonnegative
  public int getColumnCount ()
  {
    return m_aColumns.size ();
  }

  /**
   * @return All columns. Never <code>null</code>.
   */
  @NonNull
  @ReturnsMutableCopy
  public ICommonsList <PLHBoxColumn> getAllColumns ()
  {
    return m_aColumns.getClone ();
  }

  /**
   * @return All columns. Never <code>null</code>.
   */
  @NonNull
  @ReturnsMutableCopy
  public Iterable <PLHBoxColumn> getColumns ()
  {
    return m_aColumns;
  }

  public void forEachColumn (@NonNull final Consumer <? super PLHBoxColumn> aConsumer)
  {
    m_aColumns.forEach (aConsumer);
  }

  public void forEachColumnByIndex (@NonNull final ObjIntConsumer <? super PLHBoxColumn> aConsumer)
  {
    m_aColumns.forEachByIndex (aConsumer);
  }

  @Nullable
  public PLHBoxColumn getColumnAtIndex (@Nonnegative final int nIndex)
  {
    return m_aColumns.getAtIndex (nIndex);
  }

  @Nullable
  public PLHBoxColumn getFirstColumn ()
  {
    return m_aColumns.getFirstOrNull ();
  }

  @Nullable
  public PLHBoxColumn getLastColumn ()
  {
    return m_aColumns.getLastOrNull ();
  }

  @Nullable
  public IPLRenderableObject <?> getColumnElementAtIndex (@Nonnegative final int nIndex)
  {
    final PLHBoxColumn aColumn = getColumnAtIndex (nIndex);
    return aColumn == null ? null : aColumn.getElement ();
  }

  @Nullable
  public IPLRenderableObject <?> getFirstColumnElement ()
  {
    final PLHBoxColumn aColumn = getFirstColumn ();
    return aColumn == null ? null : aColumn.getElement ();
  }

  @Nullable
  public IPLRenderableObject <?> getLastColumnElement ()
  {
    final PLHBoxColumn aColumn = getLastColumn ();
    return aColumn == null ? null : aColumn.getElement ();
  }

  private void _addAndReturnColumn (@CheckForSigned final int nIndex, @NonNull final PLHBoxColumn aColumn)
  {
    internalCheckNotPrepared ();
    if (nIndex < 0 || nIndex >= m_aColumns.size ())
      m_aColumns.add (aColumn);
    else
      m_aColumns.add (nIndex, aColumn);
  }

  @NonNull
  public PLHBoxColumn addAndReturnColumn (@NonNull final IPLRenderableObject <?> aElement,
                                          @NonNull final WidthSpec aWidth)
  {
    return addAndReturnColumn (-1, aElement, aWidth);
  }

  @NonNull
  public IMPLTYPE addColumn (@NonNull final IPLRenderableObject <?> aElement, @NonNull final WidthSpec aWidth)
  {
    addAndReturnColumn (-1, aElement, aWidth);
    return thisAsT ();
  }

  @NonNull
  public PLHBoxColumn addAndReturnColumn (@CheckForSigned final int nIndex,
                                          @NonNull final IPLRenderableObject <?> aElement,
                                          @NonNull final WidthSpec aWidth)
  {
    final PLHBoxColumn aColumn = new PLHBoxColumn (aElement, aWidth);
    _addAndReturnColumn (nIndex, aColumn);
    return aColumn;
  }

  @NonNull
  public IMPLTYPE addColumn (@CheckForSigned final int nIndex,
                             @NonNull final IPLRenderableObject <?> aElement,
                             @NonNull final WidthSpec aWidth)
  {
    addAndReturnColumn (nIndex, aElement, aWidth);
    return thisAsT ();
  }

  @NonNull
  public IMPLTYPE removeColumn (@Nonnegative final int nIndex)
  {
    ValueEnforcer.isGE0 (nIndex, "Index");
    internalCheckNotPrepared ();

    m_aColumns.removeAtIndex (nIndex);
    return thisAsT ();
  }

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

  public boolean containsAnyVertSplittableElement ()
  {
    return m_aColumns.containsAny (x -> x.getElement ().isVertSplittable ());
  }

  @Override
  @NonNull
  public EChange visit (@NonNull final IPLVisitor aVisitor) throws IOException
  {
    EChange ret = EChange.UNCHANGED;
    for (final PLHBoxColumn aColumn : m_aColumns)
      ret = ret.or (aColumn.getElement ().visit (aVisitor));
    return ret;
  }

  @Override
  @OverridingMethodsMustInvokeSuper
  protected SizeSpec onPrepare (@NonNull final PreparationContext aCtx)
  {
    m_aPreparedColumnSizes = new SizeSpec [m_aColumns.size ()];
    m_aPreparedElementSizes = new SizeSpec [m_aColumns.size ()];

    final float fElementWidth = aCtx.getAvailableWidth () - getOutlineXSum ();
    final float fElementHeight = aCtx.getAvailableHeight () - getOutlineYSum ();
    float fUsedWidthFull = 0;
    float fMaxColumnHeightFull = 0;
    float fMaxContentHeightNet = 0;

    int nStarColumns = 0;
    int nAutoColumns = 0;
    for (final PLHBoxColumn aColumn : m_aColumns)
      switch (aColumn.getWidth ().getType ())
      {
        case STAR:
          ++nStarColumns;
          break;
        case AUTO:
          ++nAutoColumns;
          break;
      }

    int nIndex = 0;
    float fRestWidth = fElementWidth;
    // 1. prepare all absolute width items
    {
      for (final PLHBoxColumn aColumn : m_aColumns)
      {
        if (aColumn.getWidth ().isAbsolute ())
        {
          final IPLRenderableObject <?> aElement = aColumn.getElement ();
          // Full width of this element
          final float fColumnWidth = aColumn.getWidth ().getEffectiveValue (fElementWidth);

          // Prepare child element
          final SizeSpec aElementPreparedSize = aElement.prepare (new PreparationContext (aCtx.getGlobalContext (),
                                                                                          fColumnWidth,
                                                                                          fElementHeight));

          // Update used width
          fUsedWidthFull += fColumnWidth;
          fRestWidth -= fColumnWidth;

          // Update used height
          fMaxContentHeightNet = Math.max (fMaxContentHeightNet, aElementPreparedSize.getHeight ());
          final float fColumnHeightFull = aElementPreparedSize.getHeight () + aElement.getOutlineYSum ();
          fMaxColumnHeightFull = Math.max (fMaxColumnHeightFull, fColumnHeightFull);

          // Remember width and height for element (without padding and margin)
          m_aPreparedColumnSizes[nIndex] = new SizeSpec (fColumnWidth, fColumnHeightFull);
          m_aPreparedElementSizes[nIndex] = aElementPreparedSize;
        }
        ++nIndex;
      }
    }

    // 2. prepare all auto widths items
    {
      // First pass: identify all auto columns that directly fit in their
      // available column width

      float fRemainingWidthAutoFull = 0;
      float fUsedWidthAutoTooWide = 0;

      // Full width of this element
      final float fAvailableAutoColumnWidth = nAutoColumns + nStarColumns == 0 ? 0
                                                                               : fRestWidth /
                                                                                 (nAutoColumns + nStarColumns);
      final float fAvailableAutoColumnWidthAll = fAvailableAutoColumnWidth * nAutoColumns;

      final SizeSpec [] aTooWideAutoCols = new SizeSpec [m_aColumns.size ()];

      nIndex = 0;
      for (final PLHBoxColumn aColumn : m_aColumns)
      {
        if (aColumn.getWidth ().isAuto ())
        {
          final IPLRenderableObject <?> aElement = aColumn.getElement ();

          // Prepare child element
          final SizeSpec aElementPreparedSize = aElement.prepare (new PreparationContext (aCtx.getGlobalContext (),
                                                                                          fAvailableAutoColumnWidthAll,
                                                                                          fElementHeight));

          // Use the used size of the element as the column width
          final float fColumnWidthFull = aElementPreparedSize.getWidth () + aElement.getOutlineXSum ();

          if (fColumnWidthFull <= fAvailableAutoColumnWidth)
          {
            // Update used width
            fUsedWidthFull += fColumnWidthFull;

            // What's left for other auto columns?
            fRemainingWidthAutoFull += fAvailableAutoColumnWidth - fColumnWidthFull;

            // Update used height
            fMaxContentHeightNet = Math.max (fMaxContentHeightNet, aElementPreparedSize.getHeight ());
            final float fColumnHeightFull = aElementPreparedSize.getHeight () + aElement.getOutlineYSum ();
            fMaxColumnHeightFull = Math.max (fMaxColumnHeightFull, fColumnHeightFull);

            // Remember width and height for element (without padding and
            // margin)
            m_aPreparedColumnSizes[nIndex] = new SizeSpec (fColumnWidthFull, fColumnHeightFull);
            m_aPreparedElementSizes[nIndex] = aElementPreparedSize;
          }
          else
          {
            // Remember prepared sized
            aTooWideAutoCols[nIndex] = aElementPreparedSize;

            // The whole column width remains
            fRemainingWidthAutoFull += fAvailableAutoColumnWidth;

            // What would be used ideally
            fUsedWidthAutoTooWide += fColumnWidthFull;
          }
        }
        ++nIndex;
      }

      // Second pass: split all too wide auto columns on fRemainingWidthAuto
      nIndex = 0;
      for (final PLHBoxColumn aColumn : m_aColumns)
      {
        // Only consider too-wide auto columns
        if (aColumn.getWidth ().isAuto () && aTooWideAutoCols[nIndex] != null)
        {
          final IPLRenderableObject <?> aElement = aColumn.getElement ();

          // Previously prepared size including outline
          final float fTooWideColumnWidth = aTooWideAutoCols[nIndex].getWidth () + aElement.getOutlineXSum ();

          // Percentage of used width compared to total used width of all too
          // wide columns (0-1)
          final float fAvailableColumnWidthPerc = fUsedWidthAutoTooWide == 0 ? 0
                                                                             : fTooWideColumnWidth /
                                                                               fUsedWidthAutoTooWide;

          // Use x% of remaining width
          final float fNewAvailableColumnWidth = fRemainingWidthAutoFull * fAvailableColumnWidthPerc;

          // Prepare child element
          if (aElement instanceof AbstractPLRenderableObject <?>)
            ((AbstractPLRenderableObject <?>) aElement).internalMarkAsNotPrepared ();
          final SizeSpec aElementPreparedSize = aElement.prepare (new PreparationContext (aCtx.getGlobalContext (),
                                                                                          fNewAvailableColumnWidth,
                                                                                          fElementHeight));

          // Use the used size of the element as the column width
          final float fColumnWidthWidth = aElementPreparedSize.getWidth () + aElement.getOutlineXSum ();
          // Update used width
          fUsedWidthFull += fColumnWidthWidth;

          // Update used height
          fMaxContentHeightNet = Math.max (fMaxContentHeightNet, aElementPreparedSize.getHeight ());
          final float fColumnHeightFull = aElementPreparedSize.getHeight () + aElement.getOutlineYSum ();
          fMaxColumnHeightFull = Math.max (fMaxColumnHeightFull, fColumnHeightFull);

          // Remember width and height for element (without padding and margin)
          m_aPreparedColumnSizes[nIndex] = new SizeSpec (fColumnWidthWidth, fColumnHeightFull);
          m_aPreparedElementSizes[nIndex] = aElementPreparedSize;
        }
        ++nIndex;
      }

      // remaining unused parts of auto columns is automatically available to
      // star width columns (based on fUsedWidthFull)
    }

    // 3. prepare all star widths items
    {
      fRestWidth = fElementWidth - fUsedWidthFull;
      nIndex = 0;
      for (final PLHBoxColumn aColumn : m_aColumns)
      {
        if (aColumn.getWidth ().isStar ())
        {
          final IPLRenderableObject <?> aElement = aColumn.getElement ();

          // Full width of this element
          if (nStarColumns == 0)
            throw new IllegalStateException ("Internal inconsistency");
          final float fColumnWidthFull = fRestWidth / nStarColumns;

          // Prepare child element
          final SizeSpec aElementPreparedSize = aElement.prepare (new PreparationContext (aCtx.getGlobalContext (),
                                                                                          fColumnWidthFull,
                                                                                          fElementHeight));

          // Update used width
          fUsedWidthFull += fColumnWidthFull;
          // Don't change rest-width!

          // Update used height
          fMaxContentHeightNet = Math.max (fMaxContentHeightNet, aElementPreparedSize.getHeight ());
          final float fColumnHeightFull = aElementPreparedSize.getHeight () + aElement.getOutlineYSum ();
          fMaxColumnHeightFull = Math.max (fMaxColumnHeightFull, fColumnHeightFull);

          // Remember width and height for element (without padding and margin)
          m_aPreparedColumnSizes[nIndex] = new SizeSpec (fColumnWidthFull, fColumnHeightFull);
          m_aPreparedElementSizes[nIndex] = aElementPreparedSize;
        }
        ++nIndex;
      }
    }

    // Set min size for block elements
    {
      nIndex = 0;
      for (final PLHBoxColumn aColumn : m_aColumns)
      {
        final IPLRenderableObject <?> aElement = aColumn.getElement ();
        if (aElement instanceof AbstractPLElement <?>)
        {
          final AbstractPLElement <?> aRealElement = (AbstractPLElement <?>) aElement;
          // Set minimum column width and height as prepared width
          aRealElement.setMinSize (m_aPreparedColumnSizes[nIndex].getWidth () - aRealElement.getOutlineXSum (),
                                   fMaxContentHeightNet);
        }
        ++nIndex;
      }
    }

    // Small consistency check (with rounding included)
    if (PLDebugLog.isDebugPrepare ())
    {
      if (fUsedWidthFull - fElementWidth > 0.01)
        PLDebugLog.debugPrepare (this,
                                 "uses more width (" + fUsedWidthFull + ") than available (" + fElementWidth + ")!");
      if (fMaxColumnHeightFull - fElementHeight > 0.01 && !isVertSplittable ())
        PLDebugLog.debugPrepare (this,
                                 "uses more height (" +
                                       fMaxColumnHeightFull +
                                       ") than available (" +
                                       fElementHeight +
                                       ")!");
    }

    return new SizeSpec (fUsedWidthFull, fMaxColumnHeightFull);
  }

  @Override
  protected void onMarkAsNotPrepared ()
  {
    m_aPreparedColumnSizes = null;
    m_aPreparedElementSizes = null;
    for (final PLHBoxColumn aColumn : m_aColumns)
      if (aColumn.getElement () instanceof AbstractPLRenderableObject <?>)
        ((AbstractPLRenderableObject <?>) aColumn.getElement ()).internalMarkAsNotPrepared ();
  }

  /**
   * @param nIndex
   *        The 0-based column index.
   * @return The prepared size of the column including the outline of its element. Only available
   *         after preparation.
   * @since 8.4.6
   */
  @NonNull
  protected final SizeSpec internalGetPreparedColumnSize (@Nonnegative final int nIndex)
  {
    internalCheckAlreadyPrepared ();
    return m_aPreparedColumnSizes[nIndex];
  }

  /**
   * @param nIndex
   *        The 0-based column index.
   * @return The prepared size of the element in the column, excluding its outline. Only available
   *         after preparation.
   * @since 8.4.6
   */
  @NonNull
  protected final SizeSpec internalGetPreparedElementSize (@Nonnegative final int nIndex)
  {
    internalCheckAlreadyPrepared ();
    return m_aPreparedElementSizes[nIndex];
  }

  /**
   * INTERNAL method. Do not call from outside! Mark this HBox as prepared, if all its columns are
   * already prepared, without preparing them again.
   *
   * @param aPreparedSize
   *        The prepared size of this HBox. May not be <code>null</code>.
   * @param aColumnSizes
   *        The prepared size of each column. One entry per column. May not be <code>null</code>.
   * @param aElementSizes
   *        The prepared size of each column element. One entry per column. May not be
   *        <code>null</code>.
   * @since 8.4.6
   */
  protected final void internalMarkAsPreparedWithColumnSizes (@NonNull final SizeSpec aPreparedSize,
                                                              @NonNull final SizeSpec [] aColumnSizes,
                                                              @NonNull final SizeSpec [] aElementSizes)
  {
    ValueEnforcer.isTrue (aColumnSizes.length == m_aColumns.size (), "Column size count mismatch");
    ValueEnforcer.isTrue (aElementSizes.length == m_aColumns.size (), "Element size count mismatch");

    internalMarkAsPrepared (aPreparedSize);
    m_aPreparedColumnSizes = aColumnSizes;
    m_aPreparedElementSizes = aElementSizes;
  }

  /**
   * Create an empty element that is to be used as a place holder for splitting. The returned object
   * must be prepared!
   *
   * @param aSrcObject
   *        Source element of the hbox to be split
   * @param fWidth
   *        Column width
   * @param fHeight
   *        Column height
   * @param sID
   *        Internal object ID
   * @return Never <code>null</code>.
   */
  @NonNull
  protected AbstractPLRenderableObject <?> internalCreateVertSplitEmptyElement (@NonNull final IPLRenderableObject <?> aSrcObject,
                                                                                final float fWidth,
                                                                                final float fHeight,
                                                                                @NonNull final String sID)
  {
    return PLSpacerXY.createPrepared (fWidth, fHeight, sID);
  }

  @NonNull
  public final PLSplitResult splitElementVert (final float fAvailableWidth, final float fAvailableHeight)
  {
    return splitElementVert (fAvailableWidth, fAvailableHeight, false);
  }

  @Override
  @NonNull
  public final PLSplitResult splitElementVert (final float fAvailableWidth,
                                               final float fAvailableHeight,
                                               final boolean bForce)
  {
    if (fAvailableHeight <= 0)
      return PLSplitResult.allOnSecond ();

    final int nCols = m_aColumns.size ();

    // Check if height is exceeded
    {
      boolean bAnySplittingPossibleAndNecessary = false;
      for (int i = 0; i < nCols; ++i)
      {
        // Is the current element higher and splittable?
        final IPLRenderableObject <?> aColumnElement = getColumnElementAtIndex (i);
        if (IPLSplittableObject.canSplitVert (aColumnElement, bForce))
        {
          final float fColumnHeightFull = m_aPreparedColumnSizes[i].getHeight ();
          if (fColumnHeightFull > fAvailableHeight)
          {
            bAnySplittingPossibleAndNecessary = true;
            break;
          }
        }
      }

      if (!bAnySplittingPossibleAndNecessary)
      {
        // Splitting makes no sense
        if (PLDebugLog.isDebugSplit ())
          PLDebugLog.debugSplit (this,
                                 "No need to split because all splittable elements easily fit into the available height (" +
                                       fAvailableHeight +
                                       ")");
        return PLSplitResult.allOnFirst ();
      }
    }

    final AbstractPLHBox <?> aHBox1 = internalCreateNewVertSplitObject (thisAsT ()).internalMarkAsSplitFragment (this,
                                                                                                                 true,
                                                                                                                 "-1")
                                                                                   .setVertSplittable (false);
    final AbstractPLHBox <?> aHBox2 = internalCreateNewVertSplitObject (thisAsT ()).internalMarkAsSplitFragment (this,
                                                                                                                 false,
                                                                                                                 "-2")
                                                                                   .setVertSplittable (true);

    // Fill all columns with empty content
    for (int i = 0; i < nCols; ++i)
    {
      final PLHBoxColumn aColumn = getColumnAtIndex (i);
      final WidthSpec aColumnWidth = aColumn.getWidth ();
      final float fColumnWidth = m_aPreparedColumnSizes[i].getWidth ();
      final float fColumnHeight = fAvailableHeight;

      // Create empty element with the same width as the original element but a zero height
      final IPLRenderableObject <?> aSrcElement = aColumn.getElement ();
      aHBox1.addColumn (internalCreateVertSplitEmptyElement (aSrcElement,
                                                             fColumnWidth,
                                                             fColumnHeight,
                                                             aSrcElement.getID () + "-1-col-" + i), aColumnWidth);
      aHBox2.addColumn (internalCreateVertSplitEmptyElement (aSrcElement,
                                                             fColumnWidth,
                                                             fColumnHeight,
                                                             aSrcElement.getID () + "-2-col-" + i), aColumnWidth);
    }

    float fHBox1MaxHeightNet = 0;
    float fHBox2MaxHeightNet = 0;
    float fHBox1MaxHeightFull = 0;
    float fHBox2MaxHeightFull = 0;
    final SizeSpec [] aHBox1ColumnSizes = new SizeSpec [m_aPreparedColumnSizes.length];
    final SizeSpec [] aHBox2ColumnSizes = new SizeSpec [m_aPreparedColumnSizes.length];
    final SizeSpec [] aHBox1ElementSizes = new SizeSpec [m_aPreparedElementSizes.length];
    final SizeSpec [] aHBox2ElementSizes = new SizeSpec [m_aPreparedElementSizes.length];

    // Start splitting columns
    int nColsOnFirst = 0;
    int nColsSplit = 0;
    int nColsOnSecond = 0;
    for (int nCol = 0; nCol < nCols; nCol++)
    {
      final IPLRenderableObject <?> aColumnElement = getColumnElementAtIndex (nCol);
      final boolean bIsSplittable = IPLSplittableObject.canSplitVert (aColumnElement, bForce);
      final float fColumnWidth = m_aPreparedColumnSizes[nCol].getWidth ();
      final float fColumnHeight = m_aPreparedColumnSizes[nCol].getHeight ();
      final float fElementWidthNet = m_aPreparedElementSizes[nCol].getWidth ();

      final PLSplitResult aSplitResult;
      if (fColumnHeight > fAvailableHeight)
      {
        if (bIsSplittable)
        {
          final float fSplitWidth = fElementWidthNet;
          final float fSplitHeight = fAvailableHeight - aColumnElement.getOutlineYSum ();
          if (PLDebugLog.isDebugSplit ())
            PLDebugLog.debugSplit (this,
                                   "Trying to split " +
                                         aColumnElement.getDebugID () +
                                         " (Column " +
                                         nCol +
                                         ") with height " +
                                         fColumnHeight +
                                         " into pieces for remaining size " +
                                         PLDebugLog.getWH (fSplitWidth, fSplitHeight));

          // Use width and height without padding and margin!
          aSplitResult = aColumnElement.getAsSplittable ().splitElementVert (fSplitWidth, fSplitHeight, bForce);
          if (aSplitResult.getSplitResultType ().isSplit ())
          {
            final IPLRenderableObject <?> aHBox1Element = aSplitResult.getFirstElement ().getElement ();
            aHBox1.getColumnAtIndex (nCol).internalSetElement (aHBox1Element);

            final IPLRenderableObject <?> aHBox2Element = aSplitResult.getSecondElement ().getElement ();
            aHBox2.getColumnAtIndex (nCol).internalSetElement (aHBox2Element);

            // Use the full height, because the column itself has no padding or
            // margin!
            aHBox1ColumnSizes[nCol] = new SizeSpec (fColumnWidth, aSplitResult.getFirstElement ().getHeightFull ());
            aHBox2ColumnSizes[nCol] = new SizeSpec (fColumnWidth, aSplitResult.getSecondElement ().getHeightFull ());
            aHBox1ElementSizes[nCol] = new SizeSpec (fElementWidthNet, aSplitResult.getFirstElement ().getHeight ());
            aHBox2ElementSizes[nCol] = new SizeSpec (fElementWidthNet, aSplitResult.getSecondElement ().getHeight ());
            nColsSplit++;

            if (PLDebugLog.isDebugSplit ())
              PLDebugLog.debugSplit (this,
                                     "Split column element " +
                                           aColumnElement.getDebugID () +
                                           " (Column " +
                                           nCol +
                                           ") into pieces: " +
                                           aHBox1Element.getDebugID () +
                                           " (" +
                                           aSplitResult.getFirstElement ().getWidth () +
                                           " + " +
                                           aHBox1Element.getOutlineXSum () +
                                           " & " +
                                           aSplitResult.getFirstElement ().getHeight () +
                                           " + " +
                                           aHBox1Element.getOutlineYSum () +
                                           ") and " +
                                           aHBox2Element.getDebugID () +
                                           " (" +
                                           aSplitResult.getSecondElement ().getWidth () +
                                           " + " +
                                           aHBox2Element.getOutlineXSum () +
                                           " & " +
                                           aSplitResult.getSecondElement ().getHeight () +
                                           " + " +
                                           aHBox2Element.getOutlineYSum () +
                                           ") for available height " +
                                           fAvailableHeight);
          }
          else
          {
            if (PLDebugLog.isDebugSplit ())
              PLDebugLog.debugSplit (this,
                                     "Failed to split column element " +
                                           aColumnElement.getDebugID () +
                                           " (Column " +
                                           nCol +
                                           ") with height " +
                                           fColumnHeight +
                                           " into pieces for available height " +
                                           fAvailableHeight +
                                           " (" +
                                           aSplitResult.getSplitResultType () +
                                           ")");
          }
        }
        else
        {
          // Too large, and not splittable
          aSplitResult = PLSplitResult.allOnSecond ();
        }
      }
      else
      {
        // Fits on the first page
        aSplitResult = PLSplitResult.allOnFirst ();
      }

      final boolean bTo1 = aSplitResult.getSplitResultType ().isAllOnFirst ();
      final boolean bTo2 = !bTo1 && aSplitResult.getSplitResultType ().isAllOnSecond ();

      if (bTo1)
      {
        aHBox1.getColumnAtIndex (nCol).internalSetElement (aColumnElement);
        // HBox2 already contains an empty element

        // Use "as-is sizes" and not render sizes
        aHBox1ColumnSizes[nCol] = new SizeSpec (fColumnWidth,
                                                aColumnElement.getPreparedHeight () + aColumnElement.getOutlineYSum ());
        aHBox2ColumnSizes[nCol] = new SizeSpec (fColumnWidth, 0);
        aHBox1ElementSizes[nCol] = new SizeSpec (fElementWidthNet, aColumnElement.getPreparedHeight ());
        aHBox2ElementSizes[nCol] = new SizeSpec (fElementWidthNet, 0);

        nColsOnFirst++;
      }
      else
        if (bTo2)
        {
          // HBox1 already contains an empty element
          aHBox2.getColumnAtIndex (nCol).internalSetElement (aColumnElement);

          // Use "as-is sizes" and not render sizes
          aHBox1ColumnSizes[nCol] = new SizeSpec (fColumnWidth, 0);
          aHBox2ColumnSizes[nCol] = new SizeSpec (fColumnWidth,
                                                  aColumnElement.getPreparedHeight () +
                                                                aColumnElement.getOutlineYSum ());
          aHBox1ElementSizes[nCol] = new SizeSpec (fElementWidthNet, 0);
          aHBox2ElementSizes[nCol] = new SizeSpec (fElementWidthNet, aColumnElement.getPreparedHeight ());

          nColsOnSecond++;
        }

      // calculate max column height
      fHBox1MaxHeightNet = Math.max (fHBox1MaxHeightNet, aHBox1ElementSizes[nCol].getHeight ());
      fHBox2MaxHeightNet = Math.max (fHBox2MaxHeightNet, aHBox2ElementSizes[nCol].getHeight ());
      fHBox1MaxHeightFull = Math.max (fHBox1MaxHeightFull, aHBox1ColumnSizes[nCol].getHeight ());
      fHBox2MaxHeightFull = Math.max (fHBox2MaxHeightFull, aHBox2ColumnSizes[nCol].getHeight ());
    }
    assert nCols == nColsOnFirst + nColsSplit + nColsOnSecond;

    if (nCols == nColsOnFirst || fHBox2MaxHeightNet <= 0f)
    {
      // All columns remain on the first page
      if (PLDebugLog.isDebugSplit ())
        PLDebugLog.debugSplit (this, "No column was split because all its content fits on the first page!");
      return PLSplitResult.allOnFirst ();
    }

    if (nCols == nColsOnSecond || fHBox1MaxHeightNet <= 0f)
    {
      // All columns will be placed on the second page
      if (PLDebugLog.isDebugSplit ())
        PLDebugLog.debugSplit (this, "No column was split because all its content fits only on the second page!");
      return PLSplitResult.allOnSecond ();
    }

    // Set min size for block elements
    {
      for (int nIndex = 0; nIndex < m_aColumns.size (); ++nIndex)
      {
        final IPLRenderableObject <?> aElement1 = aHBox1.getColumnElementAtIndex (nIndex);
        if (aElement1 instanceof AbstractPLElement <?>)
        {
          // Set minimum column width and height as prepared width
          final AbstractPLElement <?> aRealElement1 = (AbstractPLElement <?>) aElement1;
          aRealElement1.setMinSize (m_aPreparedColumnSizes[nIndex].getWidth () - aRealElement1.getOutlineXSum (),
                                    fHBox1MaxHeightNet);
        }
        else
          if (aElement1 instanceof PLSpacerXY)
          {
            ((PLSpacerXY) aElement1).setHeight (fHBox1MaxHeightNet);
            aHBox1ElementSizes[nIndex] = aHBox1ElementSizes[nIndex].withHeight (fHBox1MaxHeightNet);
            aHBox1ColumnSizes[nIndex] = aHBox1ColumnSizes[nIndex].withHeight (fHBox1MaxHeightFull);
          }

        final IPLRenderableObject <?> aElement2 = aHBox2.getColumnElementAtIndex (nIndex);
        if (aElement2 instanceof AbstractPLElement <?>)
        {
          // Set minimum column width and height as prepared width
          final AbstractPLElement <?> aRealElement2 = (AbstractPLElement <?>) aElement2;
          aRealElement2.setMinSize (m_aPreparedColumnSizes[nIndex].getWidth () - aRealElement2.getOutlineXSum (),
                                    fHBox2MaxHeightNet);
        }
        else
          if (aElement2 instanceof PLSpacerXY)
          {
            ((PLSpacerXY) aElement2).setHeight (fHBox2MaxHeightNet);
            aHBox2ElementSizes[nIndex] = aHBox2ElementSizes[nIndex].withHeight (fHBox2MaxHeightNet);
            aHBox2ColumnSizes[nIndex] = aHBox2ColumnSizes[nIndex].withHeight (fHBox2MaxHeightFull);
          }
      }
    }

    // mark new hboxes as prepared
    aHBox1.internalMarkAsPrepared (new SizeSpec (fAvailableWidth, fHBox1MaxHeightFull));
    aHBox2.internalMarkAsPrepared (new SizeSpec (fAvailableWidth, fHBox2MaxHeightFull));
    // set prepared column sizes
    aHBox1.m_aPreparedColumnSizes = aHBox1ColumnSizes;
    aHBox2.m_aPreparedColumnSizes = aHBox2ColumnSizes;
    // set prepared element sizes
    aHBox1.m_aPreparedElementSizes = aHBox1ElementSizes;
    aHBox2.m_aPreparedElementSizes = aHBox2ElementSizes;

    return PLSplitResult.createSplit (new PLElementWithSize (aHBox1,
                                                             new SizeSpec (fAvailableWidth, fHBox1MaxHeightFull)),
                                      new PLElementWithSize (aHBox2,
                                                             new SizeSpec (fAvailableWidth, fHBox2MaxHeightFull)));
  }

  @Override
  protected void onRender (@NonNull final PageRenderContext aCtx) throws IOException
  {
    float fCurX = aCtx.getStartLeft ();
    final float fStartY = aCtx.getStartTop ();

    int nIndex = 0;
    for (final PLHBoxColumn aColumn : m_aColumns)
    {
      final IPLRenderableObject <?> aElement = aColumn.getElement ();
      final float fColumnWidth = m_aPreparedColumnSizes[nIndex].getWidth ();
      final float fColumnHeight = m_aPreparedColumnSizes[nIndex].getHeight ();

      final PageRenderContext aItemCtx = new PageRenderContext (aCtx, fCurX, fStartY, fColumnWidth, fColumnHeight);
      aElement.render (aItemCtx);

      // Update X-pos
      fCurX += fColumnWidth;
      ++nIndex;
    }
  }

  @Override
  public String toString ()
  {
    return ToStringGenerator.getDerived (super.toString ())
                            .append ("Columns", m_aColumns)
                            .append ("VertSplittable", m_bVertSplittable)
                            .appendIfNotNull ("PreparedColumnSize", m_aPreparedColumnSizes)
                            .appendIfNotNull ("PreparedElementSize", m_aPreparedElementSizes)
                            .getToString ();
  }
}
