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
package com.helger.pdflayout.element.list;

import java.io.IOException;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.Nonnegative;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.pdflayout.base.AbstractPLRenderableObject;
import com.helger.pdflayout.base.IPLRenderableObject;
import com.helger.pdflayout.base.IPLSplittableObject;
import com.helger.pdflayout.base.PLSplitResult;
import com.helger.pdflayout.element.table.PLTable;
import com.helger.pdflayout.element.table.PLTableCell;
import com.helger.pdflayout.render.PageRenderContext;
import com.helger.pdflayout.render.PreparationContext;
import com.helger.pdflayout.spec.SizeSpec;
import com.helger.pdflayout.spec.WidthSpec;
import com.helger.pdflayout.tagging.EPLStructureRole;

/**
 * A simple bullet point list. Internally it builds on the PLTable and uses two columns - one for
 * the bullet point itself and one for the main content.
 *
 * @author Philip Helger
 * @since 5.1.0
 */
public class PLBulletPointList extends AbstractPLRenderableObject <PLBulletPointList> implements
                               IPLSplittableObject <PLBulletPointList, PLTable>
{
  private final PLTable m_aTable;
  private final IBulletPointCreator m_aBulletPointCreator;

  /**
   * Constructor
   *
   * @param aWidthSpec
   *        The width of the left side that contains the "bullet". The rest is used for the content.
   *        May not be <code>null</code>.
   * @param aBulletPointCreator
   *        The callback to create the actual bullet point which might be any PL* object.
   */
  public PLBulletPointList (@NonNull final WidthSpec aWidthSpec, @NonNull final IBulletPointCreator aBulletPointCreator)
  {
    ValueEnforcer.notNull (aWidthSpec, "WidthSpec");
    ValueEnforcer.notNull (aBulletPointCreator, "BulletPointCreator");

    // Using different width types requires to NOT use a colspan
    // Tagged PDF: the list itself is the "L", so the table creates no structure element
    m_aTable = new PLTable (aWidthSpec, WidthSpec.star ()).setID ("bulletpoint-list").setStructureRole (null);
    m_aBulletPointCreator = aBulletPointCreator;
  }

  @NonNull
  public final PLTable getUnderlyingTable ()
  {
    return m_aTable;
  }

  @NonNull
  public final IBulletPointCreator getBulletPointCreator ()
  {
    return m_aBulletPointCreator;
  }

  @NonNull
  public PLBulletPointList addBulletPoint (@NonNull final IPLRenderableObject <?> aElement)
  {
    final int nBulletPointIndex = m_aTable.getRowCount ();
    final String sIDPrefix = "bulletpoint-" + nBulletPointIndex;

    final IPLRenderableObject <?> aBullet = m_aBulletPointCreator.getBulletPointElement (nBulletPointIndex);
    // Tagged PDF: the text of the bullet belongs directly to the label
    if (aBullet instanceof final AbstractPLRenderableObject <?> aRealBullet)
      aRealBullet.setStructureRole (null);
    final PLTableCell aCellLeft = new PLTableCell (aBullet).setID (sIDPrefix + "-itself")
                                                           .setStructureRole (EPLStructureRole.LBL);
    final PLTableCell aCellRight = new PLTableCell (aElement).setID (sIDPrefix + "-content")
                                                             .setStructureRole (EPLStructureRole.LBODY);

    m_aTable.addAndReturnRow (aCellLeft, aCellRight).setID (sIDPrefix + "-row").setStructureRole (EPLStructureRole.LI);
    return this;
  }

  @Override
  protected SizeSpec onPrepare (final PreparationContext aCtx)
  {
    return m_aTable.prepare (aCtx);
  }

  @Override
  protected void onMarkAsNotPrepared ()
  {
    m_aTable.internalMarkAsNotPrepared ();
  }

  /**
   * {@inheritDoc} A list.
   */
  @Override
  @Nullable
  protected EPLStructureRole getDefaultStructureRole ()
  {
    return EPLStructureRole.L;
  }

  @Override
  protected void onRender (final PageRenderContext aCtx) throws IOException
  {
    m_aTable.render (aCtx);
  }

  @NonNull
  public PLTable internalCreateNewVertSplitObject (@NonNull final PLTable aBase)
  {
    return m_aTable.internalCreateNewVertSplitObject (aBase);
  }

  public final boolean isVertSplittable ()
  {
    return m_aTable.isVertSplittable ();
  }

  @NonNull
  public final PLBulletPointList setVertSplittable (final boolean bVertSplittable)
  {
    m_aTable.setVertSplittable (bVertSplittable);
    return this;
  }

  @NonNull
  public final PLSplitResult splitElementVert (@Nonnegative final float fAvailableWidth,
                                               @Nonnegative final float fAvailableHeight)
  {
    return m_aTable.splitElementVert (fAvailableWidth, fAvailableHeight);
  }

  @Override
  @NonNull
  public final PLSplitResult splitElementVert (@Nonnegative final float fAvailableWidth,
                                               @Nonnegative final float fAvailableHeight,
                                               final boolean bForce)
  {
    return m_aTable.splitElementVert (fAvailableWidth, fAvailableHeight, bForce);
  }
}
