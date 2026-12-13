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

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.Immutable;
import com.helger.collection.commons.ICommonsList;
import com.helger.pdflayout.base.IPLRenderableObject;
import com.helger.pdflayout.element.box.PLBox;
import com.helger.pdflayout.element.hbox.PLHBox;
import com.helger.pdflayout.element.table.PLTableRow;
import com.helger.pdflayout.element.text.PLText;
import com.helger.pdflayout.element.vbox.PLVBox;
import com.helger.pdflayout.render.PreparationContext;
import com.helger.pdflayout.richtext.element.PLRichText;
import com.helger.pdflayout.richtext.run.PLRichTextRun;
import com.helger.pdflayout.spec.FontSpec;
import com.helger.pdflayout.spec.SizeSpec;

/**
 * The elements for <code>keep-together</code>: an element is kept together (not vertically
 * splittable) as long as its height does not exceed a maximum. A higher element is split, so that a
 * very long block does not leave a page empty.
 *
 * @author Philip Helger
 */
@Immutable
final class PLScriptKeepTogether
{
  /** A box */
  static final class Box extends PLBox
  {
    private final float m_fMaxHeight;

    Box (@Nullable final IPLRenderableObject <?> aElement, final float fMaxHeight)
    {
      super (aElement);
      m_fMaxHeight = fMaxHeight;
      setVertSplittable (false);
    }

    @Override
    protected SizeSpec onPrepare (@NonNull final PreparationContext aCtx)
    {
      final SizeSpec ret = super.onPrepare (aCtx);
      setVertSplittable (ret.getHeight () > m_fMaxHeight);
      return ret;
    }
  }

  /** A vertical box */
  static final class VBox extends PLVBox
  {
    private final float m_fMaxHeight;

    VBox (final float fMaxHeight)
    {
      m_fMaxHeight = fMaxHeight;
      setVertSplittable (false);
    }

    @Override
    protected SizeSpec onPrepare (@NonNull final PreparationContext aCtx)
    {
      final SizeSpec ret = super.onPrepare (aCtx);
      setVertSplittable (ret.getHeight () > m_fMaxHeight);
      return ret;
    }
  }

  /** A horizontal box */
  static final class HBox extends PLHBox
  {
    private final float m_fMaxHeight;

    HBox (final float fMaxHeight)
    {
      m_fMaxHeight = fMaxHeight;
      setVertSplittable (false);
    }

    @Override
    protected SizeSpec onPrepare (@NonNull final PreparationContext aCtx)
    {
      final SizeSpec ret = super.onPrepare (aCtx);
      setVertSplittable (ret.getHeight () > m_fMaxHeight);
      return ret;
    }
  }

  /** A row of a table */
  static final class TableRow extends PLTableRow
  {
    private final float m_fMaxHeight;

    TableRow (final float fMaxHeight)
    {
      m_fMaxHeight = fMaxHeight;
      setVertSplittable (false);
    }

    @Override
    protected SizeSpec onPrepare (@NonNull final PreparationContext aCtx)
    {
      final SizeSpec ret = super.onPrepare (aCtx);
      setVertSplittable (ret.getHeight () > m_fMaxHeight);
      return ret;
    }
  }

  /** A text */
  static final class Text extends PLText
  {
    private final float m_fMaxHeight;

    Text (@NonNull final String sText, @NonNull final FontSpec aFontSpec, final float fMaxHeight)
    {
      super (sText, aFontSpec);
      m_fMaxHeight = fMaxHeight;
      setVertSplittable (false);
    }

    @Override
    protected SizeSpec onPrepare (@NonNull final PreparationContext aCtx)
    {
      final SizeSpec ret = super.onPrepare (aCtx);
      setVertSplittable (ret.getHeight () > m_fMaxHeight);
      return ret;
    }
  }

  /** A rich text */
  static final class RichText extends PLRichText
  {
    private final float m_fMaxHeight;

    RichText (@NonNull final ICommonsList <PLRichTextRun> aRuns, final float fMaxHeight)
    {
      super (aRuns);
      m_fMaxHeight = fMaxHeight;
      setVertSplittable (false);
    }

    @Override
    protected SizeSpec onPrepare (@NonNull final PreparationContext aCtx)
    {
      final SizeSpec ret = super.onPrepare (aCtx);
      setVertSplittable (ret.getHeight () > m_fMaxHeight);
      return ret;
    }
  }

  private PLScriptKeepTogether ()
  {}
}
