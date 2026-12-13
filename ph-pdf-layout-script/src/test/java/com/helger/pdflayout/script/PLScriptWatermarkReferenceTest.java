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

import java.util.List;
import java.util.Map;

import org.jspecify.annotations.NonNull;
import org.junit.Test;

import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsLinkedHashMap;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsOrderedMap;
import com.helger.io.resource.ClassPathResource;
import com.helger.pdflayout.PDFCreationException;

/**
 * Creates the reference PDFs of <code>PLTextWatermarkFuncTest</code> (ph-pdf-layout) with the script
 * <code>scripts/watermark.xml</code> and compares them pixel by pixel.
 *
 * @author Philip Helger
 */
public final class PLScriptWatermarkReferenceTest
{
  private static final String TEXT = "Lorem ipsum dolor sit amet, consectetur adipiscing elit, sed do eiusmod tempor incididunt ut labore et dolore magna aliqua. ";
  private static final PLScript SCRIPT = PLScript.read (new ClassPathResource ("scripts/watermark.xml"));

  /**
   * A watermark as map. Keys with a <code>null</code> value are not set.
   */
  @NonNull
  private static Map <String, Object> _wm (@NonNull final Object... aKeyValues)
  {
    final ICommonsOrderedMap <String, Object> ret = new CommonsLinkedHashMap <> ();
    ret.put ("text", aKeyValues[0]);
    for (int i = 1; i < aKeyValues.length; i += 2)
      ret.put ((String) aKeyValues[i], aKeyValues[i + 1]);
    return ret;
  }

  @SafeVarargs
  private static void _compare (final int nParagraphs,
                                @NonNull final String sReferencePath,
                                @NonNull final Map <String, Object>... aWatermarks) throws PDFCreationException
  {
    final ICommonsList <Map <String, Object>> aList = new CommonsArrayList <> (aWatermarks);
    PLScriptTestComparer.renderAndCompare (new PLScriptInterpreter ().createLayout (SCRIPT,
                                                                                     Map.of ("text",
                                                                                             TEXT,
                                                                                             "paragraphs",
                                                                                             Integer.valueOf (nParagraphs),
                                                                                             "watermarks",
                                                                                             List.copyOf (aList))),
                                           sReferencePath);
  }

  @Test
  public void testCenterDefault () throws PDFCreationException
  {
    _compare (10, "watermark/center-default.pdf", _wm ("DRAFT"));
  }

  @Test
  public void testCenterNoRotation () throws PDFCreationException
  {
    _compare (10, "watermark/center-rotation-0.pdf", _wm ("DRAFT", "rotation", Integer.valueOf (0)));
  }

  @Test
  public void testCenterNegativeRotation () throws PDFCreationException
  {
    _compare (10, "watermark/center-rotation-minus-45.pdf", _wm ("COPY", "rotation", Integer.valueOf (-45)));
  }

  @Test
  public void testCenterOpacity () throws PDFCreationException
  {
    _compare (10,
              "watermark/center-opacity.pdf",
              _wm ("CONFIDENTIAL", "size", Integer.valueOf (60), "color", "red", "opacity", "0.3"));
  }

  @Test
  public void testTop () throws PDFCreationException
  {
    _compare (10, "watermark/top.pdf", _wm ("Top watermark", "size", Integer.valueOf (14), "color", "blue", "position", "top"));
  }

  @Test
  public void testBottom () throws PDFCreationException
  {
    _compare (10,
              "watermark/bottom.pdf",
              _wm ("Bottom watermark", "size", Integer.valueOf (14), "color", "blue", "position", "bottom"));
  }

  @Test
  public void testBottomRight () throws PDFCreationException
  {
    _compare (10,
              "watermark/bottom-right.pdf",
              _wm ("Bottom right watermark", "size", Integer.valueOf (8), "color", "gray", "position", "bottom-right"));
  }

  @Test
  public void testEdgeDistance () throws PDFCreationException
  {
    _compare (10,
              "watermark/edge-distance.pdf",
              _wm ("Top, 30 pt", "size", Integer.valueOf (14), "position", "top", "edge", Integer.valueOf (30)),
              _wm ("Bottom, 0 pt", "size", Integer.valueOf (14), "position", "bottom", "edge", Integer.valueOf (0)));
  }

  @Test
  public void testAllPositionsOnSeveralPages () throws PDFCreationException
  {
    _compare (40,
              "watermark/all-positions-several-pages.pdf",
              _wm ("DRAFT", "opacity", "0.5"),
              _wm ("Top", "size", Integer.valueOf (14), "position", "top"),
              _wm ("Bottom", "size", Integer.valueOf (14), "position", "bottom"),
              _wm ("Bottom right", "size", Integer.valueOf (8), "position", "bottom-right"));
  }
}
