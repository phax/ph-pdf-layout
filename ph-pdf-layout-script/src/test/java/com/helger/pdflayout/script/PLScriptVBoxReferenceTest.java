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

import com.helger.base.string.StringHelper;
import com.helger.collection.commons.CommonsHashMap;
import com.helger.collection.commons.ICommonsMap;
import com.helger.io.resource.ClassPathResource;
import com.helger.pdflayout.PDFCreationException;

/**
 * Creates the reference PDFs of <code>PLVBoxTest</code> (ph-pdf-layout) with the script
 * <code>scripts/reference/vbox.xml</code> and compares them pixel by pixel.
 *
 * @author Philip Helger
 */
public final class PLScriptVBoxReferenceTest
{
  private static final PLScript SCRIPT = PLScript.read (new ClassPathResource ("scripts/reference/vbox.xml"));
  private static final String S1 = "This is a test";
  private static final String S2 = "This is also a test string \nbut much much much much longer as the other one. \nCan you believe this???? \nNo this is not believable\nThis\nshall\ncreate\nmore\nlines\n!";
  private static final String S2_SPLITTABLE = "This is also a test string \nbut much much much much longer as the other one. \nCan you believe this???? \nNo this is not believable\nThis\nshall\ncreate\nmore\nlines\n\n!";
  private static final String URL = "http://portal-dev.ecosio.com/outbox?25-1.ILinkListener-mailboxPanel-messagesGrid-receivedMessagesTable-body-rows-1-cells-5-cell-1-container-detailBar-editLink";
  private static final String TWO_LINES = "This is a test String\nwith 2 lines";

  private static void _compare (@NonNull final String sTest,
                                @NonNull final Map <String, Object> aData) throws PDFCreationException
  {
    final ICommonsMap <String, Object> aAllData = new CommonsHashMap <> (aData);
    aAllData.put ("test", sTest);
    PLScriptTestComparer.renderAndCompare (new PLScriptInterpreter ().createLayout (SCRIPT, aAllData),
                                           "plvbox/" + sTest + ".pdf");
  }

  @Test
  public void testBasic () throws PDFCreationException
  {
    _compare ("basic", Map.of ());
  }

  @Test
  public void testStarAutoStarFullWidth () throws PDFCreationException
  {
    _compare ("height-star", Map.of ());
  }

  @Test
  public void testStarAutoStarFullWidthNotFullWidth () throws PDFCreationException
  {
    _compare ("height-star-small", Map.of ());
  }

  @Test
  public void testAutoHeightAdvanced () throws PDFCreationException
  {
    _compare ("auto-advanced", Map.of ("s1", S1, "s2", S2));
  }

  @Test
  public void testAutoHeightAdvancedSplittable () throws PDFCreationException
  {
    _compare ("auto-advanced-splittable", Map.of ("s1", S1, "s3", StringHelper.getRepeated (S2_SPLITTABLE, 6)));
  }

  @Test
  public void testVBoxWithPageBreak () throws PDFCreationException
  {
    // The URL 56 times, then once more with "nk" replaced by "!!"
    final String s = StringHelper.getRepeated (URL, 56) + URL.substring (0, URL.length () - 2) + "!!";
    _compare ("splittable-text", Map.of ("s", s));
  }

  @Test
  public void testSplittableContentSplittable () throws PDFCreationException
  {
    _compare ("splittable-content-splittable", Map.of ("s", TWO_LINES));
  }

  @Test
  public void testSplittableContentFixed () throws PDFCreationException
  {
    _compare ("splittable-content-fixed", Map.of ("s", TWO_LINES));
  }
}
