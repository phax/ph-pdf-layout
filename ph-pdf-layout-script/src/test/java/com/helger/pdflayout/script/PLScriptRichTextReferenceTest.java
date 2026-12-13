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
import org.jspecify.annotations.Nullable;
import org.junit.Test;

import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsHashMap;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsMap;
import com.helger.io.resource.ClassPathResource;
import com.helger.pdflayout.PDFCreationException;

/**
 * Creates the reference PDFs of the <code>PLRichText*Test</code> classes (ph-pdf-layout-richtext)
 * with the script <code>scripts/reference/richtext.xml</code> and compares them pixel by pixel. The
 * markup texts are copied from these tests.
 *
 * @author Philip Helger
 */
public final class PLScriptRichTextReferenceTest
{
  private static final PLScript SCRIPT = PLScript.read (new ClassPathResource ("scripts/reference/richtext.xml"));

  private static void _compare (@NonNull final String sName,
                                @NonNull final String sTest,
                                @NonNull final Map <String, Object> aData) throws PDFCreationException
  {
    final ICommonsMap <String, Object> aAllData = new CommonsHashMap <> (aData);
    aAllData.put ("test", sTest);
    PLScriptTestComparer.renderAndCompare (new PLScriptInterpreter ().createLayout (SCRIPT, aAllData),
                                           "richtext/richtext-" + sName + ".pdf");
  }

  /**
   * Compare a document that consists of rich texts only.
   */
  private static void _compareTexts (@NonNull final String sName,
                                     @Nullable final String sOrientation,
                                     @Nullable final String sMargin,
                                     @NonNull final ICommonsList <Map <String, Object>> aItems) throws PDFCreationException
  {
    final ICommonsMap <String, Object> aData = new CommonsHashMap <> ();
    aData.put ("orientation", sOrientation);
    aData.put ("margin", sMargin);
    aData.put ("items", aItems);
    _compare (sName, "texts", aData);
  }

  @NonNull
  private static Map <String, Object> _item (@NonNull final String sText,
                                             final float fFontSize,
                                             @Nullable final Float aLineSpacing)
  {
    final ICommonsMap <String, Object> ret = new CommonsHashMap <> ();
    ret.put ("text", sText);
    ret.put ("size", Float.valueOf (fFontSize));
    ret.put ("lineSpacing", aLineSpacing);
    return ret;
  }

  @Test
  public void testMarkup () throws PDFCreationException
  {
    final String sText1 = "Lorem ipsum dolor sit amet, consetetur sadipscing elitr, " + "sed diam nonumy eirmod tempor invidunt ut labore et dolore magna " + "aliquyam erat, *sed diam* voluptua. At vero eos et **accusam et justo** " + "duo dolores et ea rebum.  \nStet clita kasd gubergren, no sea takimata " + "sanctus est **Lorem ipsum *dolor** sit* amet. Lorem ipsum dolor sit amet, " + "consetetur sadipscing elitr, sed diam nonumy eirmod tempor invidunt " + "ut labore et dolore magna aliquyam erat, **sed diam voluptua.  \n" + "At vero eos et accusam** et justo duo dolores et ea rebum. Stet clita kasd " + "gubergren, no sea takimata sanctus est Lorem ipsum dolor sit amet.";
    _compareTexts ("markup",
                   null,
                   null,
                   new CommonsArrayList <> (_item (sText1, 11f, null),
                                           _item ("Markup supports **bold**, *italic*, and **even *mixed** markup*.", 11f, null),
                                           _item ("Escape \\* with \\\\\\* and \\** with \\\\\\** in markup.", 11f, null),
                                           _item ("And now also {color:#ff0000}c{color:#00ff00}o{color:#0000ff}l{color:#00cccc}o{color:#cc00cc}r{color:#000000}.", 11f, null),
                                           _item ("You can alternate the position and thickness of an __underline__, " + "so you may also use this to __{0.25:}strike through__ or blacken __{0.25:20}things__ out.", 11f, null),
                                           _item ("Inline metrics: water H{_}2{_}O, areas in m{^}2{^} and m{^}3{^}, " + "{_}subscript{_} and {^}superscript{^}.", 11f, null)));
  }

  @Test
  public void testMargin () throws PDFCreationException
  {
    final String sText1 = "Lorem ipsum dolor sit amet, consetetur sadipscing elitr, " + "sed diam nonumy eirmod tempor invidunt ut labore et dolore magna " + "aliquyam erat, sed diam voluptua. At vero eos et accusam et justo " + "duo dolores et ea rebum.";
    final String sText2 = "short text, right aligned with some margin";
    _compareTexts ("margin",
                   null,
                   "40 150 40 150",
                   new CommonsArrayList <> (_item (sText1, 11f, null),
                                           _item (sText2, 11f, null),
                                           _item (sText1, 11f, null)));
  }

  @Test
  public void testLineSpacing () throws PDFCreationException
  {
    final String sText = "**Lorem ipsum** dolor sit amet, consetetur sadipscing elitr, " + "sed diam nonumy eirmod tempor invidunt ut labore et dolore magna " + "aliquyam erat, *sed diam* voluptua." + "At vero eos et **accusam et justo** " + "duo dolores et ea rebum.  \n  \nStet clita kasd gubergren, no sea takimata " + "sanctus est **Lorem ipsum dolor sit** amet.";
    _compareTexts ("linespacing",
                   null,
                   null,
                   new CommonsArrayList <> (_item (sText, 11f, Float.valueOf (1.0f)),
                                           _item (sText, 11f, Float.valueOf (1.5f)),
                                           _item (sText, 11f, Float.valueOf (2.0f))));
  }

  @Test
  public void testBackgroundModes () throws PDFCreationException
  {
    final float fFontSize = 12f;
    final float fFontSizeLarge = 20f;
    _compareTexts ("background",
                   null,
                   null,
                   new CommonsArrayList <> (_item ("TIGHT: default extent (no qualifier).", fFontSize, null),
                                           _item ("Before {bg:#ffff00}highlighted yellow{bg} after.", fFontSize, null),
                                           _item ("Explicit qualifier: before {bg:tight:#c0ffc0}highlighted green{bg} after.", fFontSize, null),
                                           _item ("Three spans on one line: {bg:#ffd0d0}red{bg} {bg:#d0ffd0}green{bg} {bg:#d0d0ff}blue{bg}.", fFontSize, null),
                                           _item ("Tight wrap: lead-in text {bg:#ffe0c0}lorem ipsum dolor sit amet " + "consectetur adipiscing elit sed do eiusmod tempor incididunt ut " + "labore et dolore magna aliqua{bg} trailing text.", fFontSize, null),
                                           _item ("Tight large: before {bg:#ffff00}highlighted yellow{bg} after.", fFontSizeLarge, null),
                                           _item ("Tight + styles: {bg:#ffe0a0}plain, **bold**, *italic*, ***bold-italic*** and __underlined__{bg}.", fFontSize, null),
                                           _item ("Tight + sub/sup: {bg:#c0e0ff}water H{_}2{_}O and area m{^}2{^} inside{bg}.", fFontSize, null),
                                           _item ("LINE_HEIGHT: qualifier {bg:line:#...}.", fFontSize, null),
                                           _item ("Before {bg:line:#ffff00}highlighted yellow{bg} after.", fFontSize, null),
                                           _item ("Before {bg:line:#c0ffc0}highlighted green{bg} after.", fFontSize, null),
                                           _item ("Three spans on one line: {bg:line:#ffd0d0}red{bg} {bg:line:#d0ffd0}green{bg} {bg:line:#d0d0ff}blue{bg}.", fFontSize, null),
                                           _item ("Line-height wrap: lead-in text {bg:line:#ffe0c0}lorem ipsum dolor sit amet " + "consectetur adipiscing elit sed do eiusmod tempor incididunt ut " + "labore et dolore magna aliqua{bg} trailing text.", fFontSize, null),
                                           _item ("Line-height large: before {bg:line:#ffff00}highlighted yellow{bg} after.", fFontSizeLarge, null),
                                           _item ("Line-height + styles: {bg:line:#ffe0a0}plain, **bold**, *italic*, ***bold-italic*** and __underlined__{bg}.", fFontSize, null),
                                           _item ("Line-height + sub/sup: {bg:line:#c0e0ff}water H{_}2{_}O and area m{^}2{^} inside{bg}.", fFontSize, null)));
  }

  @Test
  public void testHelloDoc () throws PDFCreationException
  {
    _compareTexts ("hellodoc",
                   null,
                   null,
                   new CommonsArrayList <> (_item ("Hello **world**", 20f, null)));
  }

  @Test
  public void testLandscape () throws PDFCreationException
  {
    final String sText = "Lorem ipsum dolor sit amet, consetetur sadipscing elitr, " + "sed diam nonumy eirmod tempor invidunt ut labore et dolore magna " + "aliquyam erat, *sed diam* voluptua. At vero eos et **accusam et justo** " + "duo dolores et ea rebum.  \n  \nStet clita kasd gubergren, no sea takimata " + "sanctus est **Lorem ipsum dolor sit** amet.";
    _compareTexts ("landscape",
                   "landscape",
                   null,
                   new CommonsArrayList <> (_item ("**Format A4 in Landscape**", 20f, null),
                                           _item (sText, 11f, null),
                                           _item (sText, 11f, null)));
  }

  @Test
  public void testLinks () throws PDFCreationException
  {
    _compareTexts ("links",
                   null,
                   null,
                   new CommonsArrayList <> (_item ("This is a link to {link[https://github.com/phax/ph-pdf-layout]}ph-pdf-layout{link}.", 11f, null),
                                           _item ("Now the same link with color instead of underline {color:#ff5000}{link:none[https://github.com/phax/ph-pdf-layout]}ph-pdf-layout{link}{color:#000000}.", 11f, null),
                                           _item ("And here comes a link to an internal anchor name {color:#ff5000}{link[#hello]}hello{link}{color:#000000}.", 11f, null),
                                           _item ("{anchor:hello}Here{anchor} comes the internal anchor named **hello**.", 15f, null)));
  }

  @Test
  public void testMultiplePages () throws PDFCreationException
  {
    final String sText = ("Lorem ipsum dolor sit amet, consetetur sadipscing elitr, " + "sed diam nonumy eirmod tempor invidunt ut labore et dolore magna " + "aliquyam erat, *sed diam* voluptua. At vero eos et **accusam et justo** " + "duo dolores et ea rebum.  \n  \nStet clita kasd gubergren, no sea takimata " + "sanctus est **Lorem ipsum dolor sit** amet. Lorem ipsum dolor sit amet, " + "consetetur sadipscing elitr, sed diam nonumy eirmod tempor invidunt " + "ut labore et dolore magna aliquyam erat, **sed diam voluptua**.  \n  \n" + "At vero eos et accusam et justo duo dolores et ea rebum. Stet clita kasd " + "gubergren, no sea takimata sanctus est Lorem ipsum dolor sit amet.").repeat (3);
    _compareTexts ("multiplepages",
                   null,
                   null,
                   new CommonsArrayList <> (_item (sText, 11f, null),
                                           _item (sText, 14f, null),
                                           _item (sText, 11f, null)));
  }

  @Test
  public void testAligned () throws PDFCreationException
  {
    _compare ("aligned", "aligned", Map.of ());
  }

  @Test
  public void testIndent () throws PDFCreationException
  {
    _compare ("indent", "indent", Map.of ());
  }

  @Test
  public void testFillBorder () throws PDFCreationException
  {
    _compare ("fill-border",
              "fill-border",
              Map.of ("lorem",
                      "Lorem ipsum dolor sit amet, consetetur sadipscing elitr, " +
                               "sed diam nonumy eirmod tempor invidunt ut labore et dolore magna " +
                               "aliquyam erat, sed diam voluptua. At vero eos et accusam et justo " +
                               "duo dolores et ea rebum. "));
  }
}
