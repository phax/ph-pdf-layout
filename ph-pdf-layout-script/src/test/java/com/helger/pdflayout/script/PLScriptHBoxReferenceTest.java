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
 * Creates the reference PDFs of <code>PLHBoxTest</code> (ph-pdf-layout) with the script
 * <code>scripts/reference/hbox.xml</code> and compares them pixel by pixel.
 *
 * @author Philip Helger
 */
public final class PLScriptHBoxReferenceTest
{
  private static final PLScript SCRIPT = PLScript.read (new ClassPathResource ("scripts/reference/hbox.xml"));
  private static final String URL = "http://portal-dev.ecosio.com/outbox?25-1.ILinkListener-mailboxPanel-messagesGrid-receivedMessagesTable-body-rows-1-cells-5-cell-1-container-detailBar-editLink";
  /** The Java test uses a string of 19 URLs twice */
  private static final String URLS = StringHelper.getRepeated (URL, 38);

  private static void _compare (@NonNull final String sTest,
                                @NonNull final Map <String, Object> aData) throws PDFCreationException
  {
    final ICommonsMap <String, Object> aAllData = new CommonsHashMap <> (aData);
    aAllData.put ("test", sTest);
    PLScriptTestComparer.renderAndCompare (new PLScriptInterpreter ().createLayout (SCRIPT, aAllData),
                                           "plhbox/" + sTest + ".pdf");
  }

  @Test
  public void testStarWidthInline () throws PDFCreationException
  {
    _compare ("star-inline", Map.of ());
  }

  @Test
  public void testStarWidthBlock () throws PDFCreationException
  {
    _compare ("star-block", Map.of ());
  }

  @Test
  public void testPercWidthInline () throws PDFCreationException
  {
    _compare ("perc-inline", Map.of ());
  }

  @Test
  public void testPercWidthBlock () throws PDFCreationException
  {
    _compare ("perc-block", Map.of ());
  }

  @Test
  public void testAbsoluteWidthInline () throws PDFCreationException
  {
    _compare ("abs-inline", Map.of ());
  }

  @Test
  public void testAbsoluteWidthBlock () throws PDFCreationException
  {
    _compare ("abs-block", Map.of ());
  }

  @Test
  public void testAutoWidthInline () throws PDFCreationException
  {
    _compare ("auto-inline", Map.of ());
  }

  @Test
  public void testAutoWidthBlock () throws PDFCreationException
  {
    _compare ("auto-block", Map.of ("s", "This is a test String"));
  }

  @Test
  public void testAutoWidthBlockBehaveLikeStar () throws PDFCreationException
  {
    _compare ("auto-block-like-star", Map.of ("s", "This is a test String. That is followed by a String which is also followed by some text just so that the text gets long enough to create 'star' like behaviour!"));
  }

  @Test
  public void testAutoWidthAdvanced () throws PDFCreationException
  {
    _compare ("star-advanced", Map.of ("s1", "This is a test", "s2", "This is also a test string but much much much much longer as the other one. Can you believe this???? No this is not believable"));
  }

  @Test
  public void testHBoxWithPageBreak () throws PDFCreationException
  {
    _compare ("splittable-text", Map.of ("s", URLS));
  }

  @Test
  public void testHBoxWithPageBreakPartial () throws PDFCreationException
  {
    _compare ("splittable-partially-filled", Map.of ("s", URLS));
  }

  @Test
  public void testHBoxWithAlignmentOnElement () throws PDFCreationException
  {
    _compare ("alignment", Map.of ());
  }
}
