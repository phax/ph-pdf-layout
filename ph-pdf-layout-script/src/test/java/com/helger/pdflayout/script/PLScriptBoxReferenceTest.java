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
import org.junit.Test;

import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsHashMap;
import com.helger.collection.commons.ICommonsMap;
import com.helger.io.resource.ClassPathResource;
import com.helger.pdflayout.PDFCreationException;
import com.helger.pdflayout.spec.EHorzAlignment;
import com.helger.pdflayout.spec.EVertAlignment;

/**
 * Creates the reference PDFs of <code>PLBoxTest</code> and <code>PLRoundedBoxFuncTest</code>
 * (ph-pdf-layout) with the script <code>scripts/reference/box.xml</code> and compares them pixel by
 * pixel.
 *
 * @author Philip Helger
 */
public final class PLScriptBoxReferenceTest
{
  private static final PLScript SCRIPT = PLScript.read (new ClassPathResource ("scripts/reference/box.xml"));

  private static void _compare (@NonNull final String sTest, final boolean bRounded) throws PDFCreationException
  {
    final ICommonsMap <String, Object> aData = new CommonsHashMap <> ();
    aData.put ("test", sTest);
    aData.put ("rounded", Boolean.valueOf (bRounded));
    aData.put ("horzAligns", new CommonsArrayList <> (EHorzAlignment.values (), EHorzAlignment::getID));
    aData.put ("vertAligns", new CommonsArrayList <> (EVertAlignment.values (), EVertAlignment::getID));
    PLScriptTestComparer.renderAndCompare (new PLScriptInterpreter ().createLayout (SCRIPT, aData),
                                           (bRounded ? "plroundedbox/" : "plbox/") + sTest + ".pdf");
  }

  @Test
  public void testBasic () throws PDFCreationException
  {
    _compare ("basic", false);
  }

  @Test
  public void testRoundedBasic () throws PDFCreationException
  {
    _compare ("basic", true);
  }

  @Test
  public void testAlignment () throws PDFCreationException
  {
    _compare ("alignment", false);
  }

  @Test
  public void testRoundedAlignment () throws PDFCreationException
  {
    _compare ("alignment", true);
  }

  @Test
  public void testNestedAlignment () throws PDFCreationException
  {
    _compare ("alignment-nested", false);
  }

  @Test
  public void testRoundedNestedAlignment () throws PDFCreationException
  {
    _compare ("alignment-nested", true);
  }

  @Test
  public void testPageBreak () throws PDFCreationException
  {
    _compare ("pagebreak", false);
  }

  @Test
  public void testRoundedPageBreak () throws PDFCreationException
  {
    _compare ("pagebreak", true);
  }

  @Test
  public void testPageBreakSplittable () throws PDFCreationException
  {
    _compare ("splittable-pagebreak", false);
  }

  @Test
  public void testRoundedPageBreakSplittable () throws PDFCreationException
  {
    _compare ("splittable-pagebreak", true);
  }
}
