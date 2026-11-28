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
package com.helger.pdflayout.base;

import org.jspecify.annotations.NonNull;

import com.helger.annotation.Nonnegative;

/**
 * Base interface for a splittable element
 *
 * @author Philip Helger
 * @param <IMPLTYPE>
 *        Implementation type
 * @param <SPLITTYPE>
 *        Type to be split
 */
public interface IPLSplittableObject <IMPLTYPE extends IPLSplittableObject <IMPLTYPE, ?>, SPLITTYPE extends IPLSplittableObject <?, ?>>
                                     extends
                                     IPLObject <IMPLTYPE>
{
  boolean DEFAULT_VERT_SPLITTABLE = true;

  /**
   * Create a new object of the same type as this object.
   *
   * @param aBase
   *        The source object to copy data from.
   * @return Never <code>null</code>.
   */
  @NonNull
  SPLITTYPE internalCreateNewVertSplitObject (@NonNull SPLITTYPE aBase);

  /**
   * @return <code>true</code> if this element is vertically splittable, <code>false</code>
   *         otherwise. The default is {@link #DEFAULT_VERT_SPLITTABLE}.
   */
  @Override
  boolean isVertSplittable ();

  /**
   * Change the vertical splitability of this object.
   *
   * @param bVertSplittable
   *        <code>true</code> if this element is splittable, <code>false</code> otherwise.
   * @return this for chaining
   */
  @NonNull
  IMPLTYPE setVertSplittable (boolean bVertSplittable);

  /**
   * Split this element vertically into sub-elements according to the available height. Splitting is
   * always done after preparation and must return prepared objects!
   *
   * @param fAvailableWidth
   *        The available width without outline of the element.
   * @param fAvailableHeight
   *        The available height without outline of this element. Must be &ge; 0.
   * @return Never <code>null</code>. The splitting result type should explain the status.
   */
  @NonNull
  PLSplitResult splitElementVert (@Nonnegative float fAvailableWidth, @Nonnegative float fAvailableHeight);

  /**
   * Split this element vertically into sub-elements according to the available height. Splitting is
   * always done after preparation and must return prepared objects! In forced mode, contained
   * elements are split even if they are not vertically splittable. This is used for elements that
   * do not fit onto an empty page. The default implementation ignores the forced mode.
   *
   * @param fAvailableWidth
   *        The available width without outline of the element.
   * @param fAvailableHeight
   *        The available height without outline of this element. Must be &ge; 0.
   * @param bForce
   *        <code>true</code> to split contained elements even if they are not vertically splittable,
   *        <code>false</code> for the regular splitting.
   * @return Never <code>null</code>. The splitting result type should explain the status.
   * @since 8.4.6
   */
  @NonNull
  default PLSplitResult splitElementVert (@Nonnegative final float fAvailableWidth,
                                          @Nonnegative final float fAvailableHeight,
                                          final boolean bForce)
  {
    return splitElementVert (fAvailableWidth, fAvailableHeight);
  }

  /**
   * Check if the provided object can be split vertically.
   *
   * @param aObject
   *        The object to check. May not be <code>null</code>.
   * @param bForce
   *        <code>true</code> for the forced mode, in which every splittable object can be split,
   *        independent of {@link IPLObject#isVertSplittable()}.
   * @return <code>true</code> if the object can be split.
   * @since 8.4.6
   */
  static boolean canSplitVert (@NonNull final IPLObject <?> aObject, final boolean bForce)
  {
    return bForce ? aObject instanceof IPLSplittableObject <?, ?> : aObject.isVertSplittable ();
  }
}
