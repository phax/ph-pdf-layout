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
package com.helger.pdflayout.element.table;

import java.io.IOException;
import java.util.function.Consumer;
import java.util.function.ObjIntConsumer;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.base.numeric.mutable.MutableInt;
import com.helger.pdflayout.base.AbstractPLRenderableObject;
import com.helger.pdflayout.base.IPLRenderableObject;
import com.helger.pdflayout.base.PLColor;
import com.helger.pdflayout.element.hbox.AbstractPLHBox;
import com.helger.pdflayout.element.hbox.PLHBoxColumn;
import com.helger.pdflayout.render.PageRenderContext;
import com.helger.pdflayout.render.PreparationContext;
import com.helger.pdflayout.spec.BorderStyleSpec;
import com.helger.pdflayout.spec.MarginSpec;
import com.helger.pdflayout.spec.PaddingSpec;
import com.helger.pdflayout.spec.SizeSpec;
import com.helger.pdflayout.spec.WidthSpec;
import com.helger.pdflayout.tagging.EPLStructureRole;

/**
 * A special HBox representing a table row.
 *
 * @author Philip Helger
 */
public class PLTableRow extends AbstractPLHBox <PLTableRow>
{
  public PLTableRow ()
  {}

  @Override
  @NonNull
  protected AbstractPLRenderableObject <?> internalCreateVertSplitEmptyElement (@NonNull final IPLRenderableObject <?> aSrcObject,
                                                                                final float fWidth,
                                                                                final float fHeight,
                                                                                @Nullable final String sID)
  {
    final PLTableCell ret = new PLTableCell (null);
    ret.setID (sID);
    ret.setBasicDataFrom ((PLTableCell) aSrcObject);
    ret.prepare (new PreparationContext (null, fWidth, fHeight));
    return ret;
  }

  @NonNull
  public PLTableRow internalCreateNewVertSplitObject (@NonNull final PLTableRow aBase)
  {
    final PLTableRow ret = new PLTableRow ();
    ret.setBasicDataFrom (aBase);
    return ret;
  }

  @Nullable
  private PLTableCell _getCellStartingAtEffectiveIndex (final int nEffectiveIndex)
  {
    int nCurIndex = 0;
    for (final PLHBoxColumn aColumn : getColumns ())
    {
      if (nCurIndex > nEffectiveIndex)
        break;
      final PLTableCell aCell = (PLTableCell) aColumn.getElement ();
      if (nCurIndex == nEffectiveIndex)
        return aCell;
      nCurIndex += aCell.getColSpan ();
    }
    return null;
  }

  /**
   * INTERNAL method. Do not call from outside! When a table is split, the row continuing the table
   * on the next page is usually not the first row of the table and may therefore have no top border
   * (e.g. with {@link EPLTableGridType#FULL}). This method creates a prepared copy of this prepared
   * row, in which every cell without a top border gets the top border of the cell in the reference
   * row that starts at the same effective column index. This row itself is not modified, because it
   * is also part of the original table.
   *
   * @param aReferenceRow
   *        The row to take the top borders from. Usually the first row of the table. May not be
   *        <code>null</code>.
   * @return <code>null</code> if no cell needs a different top border, the prepared copy otherwise.
   */
  @Nullable
  PLTableRow internalCreatePreparedCopyWithBorderTopFrom (@NonNull final PLTableRow aReferenceRow)
  {
    internalCheckAlreadyPrepared ();

    final int nColumnCount = getColumnCount ();
    final PLTableCell [] aNewCells = new PLTableCell [nColumnCount];
    final SizeSpec [] aNewColumnSizes = new SizeSpec [nColumnCount];
    final SizeSpec [] aNewElementSizes = new SizeSpec [nColumnCount];
    boolean bAnyChange = false;
    float fMaxColumnHeight = 0;
    int nEffectiveIndex = 0;
    for (int nIndex = 0; nIndex < nColumnCount; ++nIndex)
    {
      final PLTableCell aCell = getCellAtIndex (nIndex);
      SizeSpec aColumnSize = internalGetPreparedColumnSize (nIndex);
      PLTableCell aNewCell = aCell;

      if (aCell.getBorder ().getTop () == null)
      {
        final PLTableCell aReferenceCell = aReferenceRow._getCellStartingAtEffectiveIndex (nEffectiveIndex);
        if (aReferenceCell != null)
        {
          final BorderStyleSpec aBorderTop = aReferenceCell.getBorder ().getTop ();
          if (aBorderTop != null)
          {
            aNewCell = aCell.internalCreatePreparedCopyWithBorderTop (aBorderTop);
            aColumnSize = aColumnSize.withHeight (aColumnSize.getHeight () +
                                                  aNewCell.getOutlineYSum () -
                                                  aCell.getOutlineYSum ());
            bAnyChange = true;
          }
        }
      }

      aNewCells[nIndex] = aNewCell;
      aNewColumnSizes[nIndex] = aColumnSize;
      aNewElementSizes[nIndex] = internalGetPreparedElementSize (nIndex);
      fMaxColumnHeight = Math.max (fMaxColumnHeight, aColumnSize.getHeight ());
      nEffectiveIndex += aCell.getColSpan ();
    }

    if (!bAnyChange)
      return null;

    final PLTableRow ret = new PLTableRow ();
    ret.setBasicDataFrom (this);
    ret.internalCopyIdentityFrom (this);
    for (int nIndex = 0; nIndex < nColumnCount; ++nIndex)
      ret.addCell (aNewCells[nIndex], getColumnAtIndex (nIndex).getWidth ());

    final SizeSpec aPreparedSize = getPreparedSize ();
    final float fNewHeight = Math.max (aPreparedSize.getHeight (), fMaxColumnHeight);
    ret.internalMarkAsPreparedWithColumnSizes (aPreparedSize.withHeight (fNewHeight),
                                               aNewColumnSizes,
                                               aNewElementSizes);
    return ret;
  }

  /**
   * {@inheritDoc} A table row.
   */
  @Override
  @Nullable
  protected EPLStructureRole getDefaultStructureRole ()
  {
    return EPLStructureRole.TR;
  }

  @Override
  protected void onRender (@NonNull final PageRenderContext aCtx) throws IOException
  {
    // No further ado
    super.onRender (aCtx);
  }

  public void addCell (@NonNull final PLTableCell aCell, @NonNull final WidthSpec aWidth)
  {
    addColumn (aCell, aWidth);
  }

  @Nullable
  public PLTableCell getCellAtIndex (final int nIndex)
  {
    final PLHBoxColumn aColumn = getColumnAtIndex (nIndex);
    return aColumn == null ? null : (PLTableCell) aColumn.getElement ();
  }

  @Nullable
  public PLTableCell getFirstCell ()
  {
    return getCellAtIndex (0);
  }

  @Nullable
  public PLTableCell getLastCell ()
  {
    return getCellAtIndex (getColumnCount () - 1);
  }

  public void forEachCell (@NonNull final Consumer <? super PLTableCell> aConsumer)
  {
    forEachColumn (x -> aConsumer.accept ((PLTableCell) x.getElement ()));
  }

  public void forEachCell (@NonNull final ObjIntConsumer <? super PLTableCell> aConsumer)
  {
    forEachColumnByIndex ((x, idx) -> aConsumer.accept ((PLTableCell) x.getElement (), idx));
  }

  public void forEachCell (@NonNull final IPLTableCellConsumer aConsumer)
  {
    final MutableInt aEffectiveIndex = new MutableInt (0);
    forEachColumnByIndex ((x, idx) -> {
      final PLTableCell aCell = (PLTableCell) x.getElement ();
      final int nColSpan = aCell.getColSpan ();
      aConsumer.accept (aCell, idx, aEffectiveIndex.intValue (), aEffectiveIndex.intValue () + nColSpan);
      aEffectiveIndex.inc (nColSpan);
    });
  }

  public void forEachCell (final int nStartIncl,
                           final int nEndIncl,
                           @NonNull final Consumer <? super PLTableCell> aConsumer)
  {
    forEachCell ((x, idx) -> {
      if (idx >= nStartIncl && idx <= nEndIncl)
        aConsumer.accept (x);
    });
  }

  public void forEachCell (final int nStartIncl,
                           final int nEndIncl,
                           @NonNull final ObjIntConsumer <? super PLTableCell> aConsumer)
  {
    forEachCell ((x, idx) -> {
      if (idx >= nStartIncl && idx <= nEndIncl)
        aConsumer.accept (x, idx);
    });
  }

  public void forEachCell (@NonNull final IPLTableCellFilter aFilter, @NonNull final IPLTableCellConsumer aConsumer)
  {
    forEachCell ((x, idx, esidx, eeidx) -> {
      if (aFilter.test (x, idx, esidx, eeidx))
        aConsumer.accept (x, idx, esidx, eeidx);
    });
  }

  @NonNull
  public PLTableRow setFillColor (@Nullable final PLColor aFillColor)
  {
    forEachCell (x -> x.setFillColor (aFillColor));
    return this;
  }

  @NonNull
  public PLTableRow setBorder (@Nullable final BorderStyleSpec aBorder)
  {
    forEachCell (x -> x.setBorder (aBorder));
    return this;
  }

  @NonNull
  public PLTableRow setBorderTop (@Nullable final BorderStyleSpec aBorder)
  {
    forEachCell (x -> x.setBorderTop (aBorder));
    return this;
  }

  @NonNull
  public PLTableRow setBorderRight (@Nullable final BorderStyleSpec aBorder)
  {
    forEachCell (x -> x.setBorderRight (aBorder));
    return this;
  }

  @NonNull
  public PLTableRow setBorderBottom (@Nullable final BorderStyleSpec aBorder)
  {
    forEachCell (x -> x.setBorderBottom (aBorder));
    return this;
  }

  @NonNull
  public PLTableRow setBorderLeft (@Nullable final BorderStyleSpec aBorder)
  {
    forEachCell (x -> x.setBorderLeft (aBorder));
    return this;
  }

  @NonNull
  public PLTableRow setBorderX (@Nullable final BorderStyleSpec aBorder)
  {
    forEachCell (x -> x.setBorderX (aBorder));
    return this;
  }

  @NonNull
  public PLTableRow setBorderY (@Nullable final BorderStyleSpec aBorder)
  {
    forEachCell (x -> x.setBorderY (aBorder));
    return this;
  }

  @NonNull
  public PLTableRow setMargin (@NonNull final MarginSpec aMargin)
  {
    forEachCell (x -> x.setMargin (aMargin));
    return this;
  }

  @NonNull
  public PLTableRow setMargin (final float fMargin)
  {
    forEachCell (x -> x.setMargin (fMargin));
    return this;
  }

  @NonNull
  public PLTableRow setMarginTop (final float fMargin)
  {
    forEachCell (x -> x.setMarginTop (fMargin));
    return this;
  }

  @NonNull
  public PLTableRow setMarginRight (final float fMargin)
  {
    forEachCell (x -> x.setMarginRight (fMargin));
    return this;
  }

  @NonNull
  public PLTableRow setMarginBottom (final float fMargin)
  {
    forEachCell (x -> x.setMarginBottom (fMargin));
    return this;
  }

  @NonNull
  public PLTableRow setMarginLeft (final float fMargin)
  {
    forEachCell (x -> x.setMarginLeft (fMargin));
    return this;
  }

  @NonNull
  public PLTableRow setMarginX (final float fMargin)
  {
    forEachCell (x -> x.setMarginX (fMargin));
    return this;
  }

  @NonNull
  public PLTableRow setMarginY (final float fMargin)
  {
    forEachCell (x -> x.setMarginY (fMargin));
    return this;
  }

  @NonNull
  public PLTableRow setPadding (@NonNull final PaddingSpec aPadding)
  {
    forEachCell (x -> x.setPadding (aPadding));
    return this;
  }

  @NonNull
  public PLTableRow setPadding (final float fPadding)
  {
    forEachCell (x -> x.setPadding (fPadding));
    return this;
  }

  @NonNull
  public PLTableRow setPaddingTop (final float fPadding)
  {
    forEachCell (x -> x.setPaddingTop (fPadding));
    return this;
  }

  @NonNull
  public PLTableRow setPaddingRight (final float fPadding)
  {
    forEachCell (x -> x.setPaddingRight (fPadding));
    return this;
  }

  @NonNull
  public PLTableRow setPaddingBottom (final float fPadding)
  {
    forEachCell (x -> x.setPaddingBottom (fPadding));
    return this;
  }

  @NonNull
  public PLTableRow setPaddingLeft (final float fPadding)
  {
    forEachCell (x -> x.setPaddingLeft (fPadding));
    return this;
  }

  @NonNull
  public PLTableRow setPaddingX (final float fPadding)
  {
    forEachCell (x -> x.setPaddingX (fPadding));
    return this;
  }

  @NonNull
  public PLTableRow setPaddingY (final float fPadding)
  {
    forEachCell (x -> x.setPaddingY (fPadding));
    return this;
  }
}
