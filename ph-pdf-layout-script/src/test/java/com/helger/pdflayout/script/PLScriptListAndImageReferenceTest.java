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

import java.io.IOException;
import java.util.Map;

import org.jspecify.annotations.NonNull;
import org.junit.Test;

import com.helger.base.codec.base64.Base64;
import com.helger.base.io.stream.StreamHelper;
import com.helger.base.string.StringHelper;
import com.helger.collection.commons.CommonsHashMap;
import com.helger.collection.commons.ICommonsMap;
import com.helger.io.resource.ClassPathResource;
import com.helger.pdflayout.PDFCreationException;

/**
 * Creates the reference PDFs of <code>PLBulletPointListTest</code> and <code>PLImageTest</code>
 * (ph-pdf-layout) with the script <code>scripts/reference/list-image.xml</code> and compares them
 * pixel by pixel.
 *
 * @author Philip Helger
 */
public final class PLScriptListAndImageReferenceTest
{
  private static final PLScript SCRIPT = PLScript.read (new ClassPathResource ("scripts/reference/list-image.xml"));

  private static void _compare (@NonNull final String sTest,
                                @NonNull final Map <String, Object> aData) throws PDFCreationException
  {
    final ICommonsMap <String, Object> aAllData = new CommonsHashMap <> ();
    aAllData.put ("imageSrc", "classpath:images/test1.jpg");
    aAllData.putAll (aData);
    aAllData.put ("test", sTest);
    PLScriptTestComparer.renderAndCompare (new PLScriptInterpreter ().createLayout (SCRIPT, aAllData),
                                           sTest + ".pdf");
  }

  @Test
  public void testListBasic () throws PDFCreationException
  {
    _compare ("plbulletpointlist/basic", Map.of ());
  }

  @Test
  public void testListMultilineBullets () throws PDFCreationException
  {
    final String sText = StringHelper.getRepeated ("In typography, cap height is the height of a capital letter above the baseline for a particular typeface.[1] It specifically is the height of capital letters that are flat—such as H or I—as opposed to round letters such as O, or pointed letters like A, both of which may display overshoot. The height of the small letters is the x-height. ",
                                                   5);
    _compare ("plbulletpointlist/basic-multiline", Map.of ("text", sText));
  }

  @Test
  public void testListBigBullets () throws PDFCreationException
  {
    _compare ("plbulletpointlist/big-bullets", Map.of ());
  }

  @Test
  public void testListDifferentBulletSizes () throws PDFCreationException
  {
    _compare ("plbulletpointlist/different-bullet-sizes", Map.of ());
  }

  @Test
  public void testImageBasic () throws PDFCreationException
  {
    _compare ("plimage/basic", Map.of ());
  }

  @Test
  public void testImageTextOverImage () throws PDFCreationException
  {
    _compare ("plimage/text-over-image", Map.of ());
  }

  @Test
  public void testImageTextOverImageDataURL () throws PDFCreationException, IOException
  {
    // The same image as data URL, with line breaks like in an XML attribute
    final byte [] aBytes = StreamHelper.getAllBytes (new ClassPathResource ("images/test1.jpg"));
    final String sBase64 = Base64.encodeBytes (aBytes);
    final StringBuilder aDataURL = new StringBuilder ("data:image/jpeg;base64,");
    for (int i = 0; i < sBase64.length (); i += 76)
      aDataURL.append (sBase64, i, Math.min (i + 76, sBase64.length ())).append ("\n  ");
    _compare ("plimage/text-over-image", Map.of ("imageSrc", aDataURL.toString ()));
  }
}
