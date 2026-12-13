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

import java.util.Map;

import org.jspecify.annotations.NonNull;
import org.junit.Test;

import com.helger.io.resource.ClassPathResource;
import com.helger.pdflayout.PDFCreationException;

/**
 * Creates the reference PDFs of <code>PLBorderFuncTest</code> (ph-pdf-layout) with the script
 * <code>scripts/reference/border.xml</code> and compares them pixel by pixel.
 *
 * @author Philip Helger
 */
public final class PLScriptBorderReferenceTest
{
  private static final PLScript SCRIPT = PLScript.read (new ClassPathResource ("scripts/reference/border.xml"));

  private static void _compare (@NonNull final String sTest) throws PDFCreationException
  {
    PLScriptTestComparer.renderAndCompare (new PLScriptInterpreter ().createLayout (SCRIPT, Map.of ("test", sTest)),
                                           "border/" + sTest + ".pdf");
  }

  @Test
  public void testDifferentBordersText () throws PDFCreationException
  {
    _compare ("text");
  }

  @Test
  public void testDifferentBordersHBox () throws PDFCreationException
  {
    _compare ("hbox");
  }

  @Test
  public void testDifferentBordersVBox () throws PDFCreationException
  {
    _compare ("vbox");
  }

  @Test
  public void testBorderWithHeaderAndFooter () throws PDFCreationException
  {
    _compare ("header-footer");
  }
}
