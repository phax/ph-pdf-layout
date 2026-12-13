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
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsHashMap;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsMap;
import com.helger.io.resource.ClassPathResource;
import com.helger.pdflayout.PDFCreationException;
import com.helger.pdflayout.element.table.EPLTableGridType;

/**
 * Creates the reference PDFs of <code>PLTableTest</code> (ph-pdf-layout) with the script
 * <code>scripts/reference/table.xml</code> and compares them pixel by pixel.
 *
 * @author Philip Helger
 */
public final class PLScriptTableReferenceTest
{
  private static final PLScript SCRIPT = PLScript.read (new ClassPathResource ("scripts/reference/table.xml"));
  private static final String LINES_5 = "Line 1\n  Line 2\nLine 3\n  Line 4\nLine 5";
  private static final String LINES_8 = "Line 1\n  Line 2\nLine 3\n  Line 4\nLine 5\n  Line 6\nLine 7\n  Line 8";
  private static final String LINES_9 = "Line 1\n  Line 2\nLine 3\n  Line 4\nLine 5\n  Line 6\nLine 7\n  Line 8\nLine 9";
  private static final String DUMMY = "This is a dummy text to fill the table cell. Some other real information expected here in practice. ";

  private static void _compare (@NonNull final String sTest,
                                @NonNull final Map <String, Object> aData) throws PDFCreationException
  {
    final ICommonsMap <String, Object> aAllData = new CommonsHashMap <> (aData);
    aAllData.put ("test", sTest);
    PLScriptTestComparer.renderAndCompare (new PLScriptInterpreter ().createLayout (SCRIPT, aAllData),
                                           "pltable/" + sTest + ".pdf");
  }

  @NonNull
  private static Map <String, Object> _gridTypes ()
  {
    final ICommonsList <Map <String, Object>> ret = new CommonsArrayList <> ();
    for (final EPLTableGridType e : EPLTableGridType.values ())
      ret.add (Map.of ("name", e.name (), "id", e.getID ()));
    return Map.of ("gridTypes", ret);
  }

  @Test
  public void testBasic () throws PDFCreationException
  {
    _compare ("basic", Map.of ());
  }

  @Test
  public void testTableWithStyleVariations () throws PDFCreationException
  {
    _compare ("variations", Map.of ());
  }

  @Test
  public void testGridTypes () throws PDFCreationException
  {
    _compare ("grid-types", _gridTypes ());
  }

  @Test
  public void testPartialGridTypes () throws PDFCreationException
  {
    _compare ("grid-types-partial", _gridTypes ());
  }

  @Test
  public void testGridTypesColspan () throws PDFCreationException
  {
    _compare ("grid-types-colspan", _gridTypes ());
  }

  @Test
  public void testNestedTable () throws PDFCreationException
  {
    _compare ("nested", Map.of ());
  }

  @Test
  public void testManyAutoHeightRows () throws PDFCreationException
  {
    _compare ("many-rows", Map.of ());
  }

  @Test
  public void testCellSpawningPage () throws PDFCreationException
  {
    final String sText = StringHelper.getRepeated ("Lorem ipsum dolor sit amet, consetetur sadipscing elitr, sed diam nonumy eirmod tempor invidunt ut labore et dolore magna aliquyam erat, sed diam voluptua. At vero eos et accusam et justo duo dolores et ea rebum. Stet clita kasd gubergren, no sea takimata sanctus est Lorem ipsum dolor sit amet. Lorem ipsum dolor sit amet, consetetur sadipscing elitr, sed diam nonumy eirmod tempor invidunt ut labore et dolore magna aliquyam erat, sed diam voluptua. At vero eos et accusam et justo duo dolores et ea rebum. Stet clita kasd gubergren, no sea takimata sanctus est Lorem ipsum dolor sit amet.\n",
                                                   10);
    _compare ("cell-spawning-page", Map.of ("text", sText));
  }

  @Test
  public void testCellSpawningPage2 () throws PDFCreationException
  {
    _compare ("cell-spawning-page2", Map.of ("text", LINES_9));
  }

  @Test
  public void testCellSpawningPageInnerTable () throws PDFCreationException
  {
    _compare ("cell-spawning-page-inner-table", Map.of ("text", LINES_9));
  }

  @Test
  public void testColSpanRightAlign () throws PDFCreationException
  {
    _compare ("colspan-right-align",
              Map.of ("longText", StringHelper.getRepeated (DUMMY, 6), "mediumText", StringHelper.getRepeated (DUMMY, 2)));
  }

  @Test
  public void testDifferentColWidthTypes () throws PDFCreationException
  {
    _compare ("different-width-types", Map.of ("text", LINES_5));
  }

  @Test
  public void testDifferentColWidthTypesNotFullWidth () throws PDFCreationException
  {
    _compare ("different-width-types-not-full-width", Map.of ("text", LINES_5));
  }

  @Test
  public void testDifferentColWidthTypesTooWide () throws PDFCreationException
  {
    _compare ("different-width-types-too-wide", Map.of ("text", LINES_5));
  }

  @Test
  public void testWithImage () throws PDFCreationException
  {
    _compare ("table-with-images", Map.of ());
  }

  @Test
  public void testColumnWidthStar () throws PDFCreationException
  {
    _compare ("column-width-star", Map.of ());
  }

  @Test
  public void testIssue21 () throws PDFCreationException
  {
    _compare ("issue21", Map.of ("text", LINES_5));
  }

  @Test
  public void testIssue21BoxWithPadding () throws PDFCreationException
  {
    _compare ("issue21a", Map.of ("text", LINES_5));
  }

  @Test
  public void testIssue30NonSplittableRows () throws PDFCreationException
  {
    _compare ("issue30", Map.of ("text", LINES_8));
  }
}
