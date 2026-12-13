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
import org.jspecify.annotations.Nullable;
import org.junit.Test;

import com.helger.base.string.StringHelper;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsHashMap;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsMap;
import com.helger.font.alegreya_sans.EFontResourceAlegreyaSans;
import com.helger.font.anaheim.EFontResourceAnaheim;
import com.helger.font.api.IHasFontResource;
import com.helger.font.exo2.EFontResourceExo2;
import com.helger.font.kurinto.mono.EFontResourceKurintoMono;
import com.helger.font.kurinto.sans.EFontResourceKurintoSans;
import com.helger.font.lato2.EFontResourceLato2;
import com.helger.font.markazi.EFontResourceMarkazi;
import com.helger.font.noto_sans_hk.EFontResourceNotoSansHK;
import com.helger.font.noto_sans_sc.EFontResourceNotoSansSC;
import com.helger.font.noto_sans_tc.EFontResourceNotoSansTC;
import com.helger.font.open_sans.EFontResourceOpenSans;
import com.helger.font.roboto.EFontResourceRoboto;
import com.helger.font.source_sans_pro.EFontResourceSourceSansPro;
import com.helger.io.resource.ClassPathResource;
import com.helger.pdflayout.PDFCreationException;
import com.helger.pdflayout.richtext.run.PLFontFamily;
import com.helger.pdflayout.spec.EHorzAlignment;
import com.helger.pdflayout.spec.PreloadFont;

/**
 * Creates the reference PDFs of <code>PLTextTest</code> or <code>PLRoundedTextFuncTest</code>
 * (ph-pdf-layout) with the script <code>scripts/reference/text.xml</code> and compares them pixel by
 * pixel. The fonts are registered from Java, as each test uses exactly one font file.
 *
 * @author Philip Helger
 */
public abstract class AbstractPLScriptTextReferenceTest
{
  private static final PLScript SCRIPT = PLScript.read (new ClassPathResource ("scripts/reference/text.xml"));
  private static final String RTF = "{\\rtf1\\deff0{\\fonttbl{\\f0 Times New Roman;}{\\f1 Verdana;}}{\\colortbl\\red0\\green0\\blue0 ;\\red0\\green0\\blue255 ;}{\\*\\listoverridetable}{\\stylesheet {\\ql Normal;}{\\*\\cs1 Default Paragraph Font;}{\\*\\cs2\\sbasedon1\\f1\\fs20 Line Number;}{\\*\\cs3\\ul\\cf1 Hyperlink;}{\\*\\ts4\\tsrowd\\ql\\trautofit1\\tscellpaddfl3\\tscellpaddl108\\tscellpaddfr3\\tscellpaddr108\\tsvertalt\\cltxlrtb Normal Table;}{\\*\\ts5\\tsrowd\\sbasedon4\\ql\\trbrdrt\\brdrs\\brdrw10\\trbrdrl\\brdrs\\brdrw10\\trbrdrb\\brdrs\\brdrw10\\trbrdrr\\brdrs\\brdrw10\\trautofit1\\tscellpaddfl3\\tscellpaddl108\\tscellpaddfr3\\tscellpaddr108\\tsvertalt\\cltxlrtb Table Simple 1;}}\\nouicompat\\splytwnine\\htmautsp\\sectd\\pard\\plain\\ql{\\f1\\fs20\\cf0 vielen Dank f\\u252\\'fcr Ihre Bestellung.}\\f1\\fs20\\cf0\\par}{\\rtf1\\deff0{\\fonttbl{\\f0 Times New Roman;}}{\\colortbl\\red0\\green0\\blue0 ;\\red0\\green0\\blue255 ;}{\\*\\listoverridetable}{\\stylesheet {\\ql Normal;}{\\*\\cs1 Default Paragraph Font;}{\\*\\cs2\\sbasedon1 Line Number;}{\\*\\cs3\\ul\\cf1 Hyperlink;}{\\*\\ts4\\tsrowd\\ql\\trautofit1\\tscellpaddfl3\\tscellpaddl108\\tscellpaddfr3\\tscellpaddr108\\tsvertalt\\cltxlrtb Normal Table;}{\\*\\ts5\\tsrowd\\sbasedon4\\ql\\trbrdrt\\brdrs\\brdrw10\\trbrdrl\\brdrs\\brdrw10\\trbrdrb\\brdrs\\brdrw10\\trbrdrr\\brdrs\\brdrw10\\trautofit1\\tscellpaddfl3\\tscellpaddl108\\tscellpaddfr3\\tscellpaddr108\\tsvertalt\\cltxlrtb Table Simple 1;}}\\nouicompat\\splytwnine\\htmautsp\\sectd\\pard\\plain\\ql\\par}";
  private static final String GERMAN = "Xaver schreibt für Wikipedia zum Spaß quälend lang über Yoga, Soja und Öko.\n" +
                                       "Die heiße Zypernsonne quälte Max und Victoria ja böse auf dem Weg bis zur Küste.\n" +
                                       "Tataa: €";
  private static final String CJK = "Ascii line 1\n" + "Ascii line 2\n" + "他们所有的设备和仪器彷佛都是有生命的。\n" + "Ascii before EOL\n" + "Ascii EOL";
  private static final String CJK_ASCII_ONLY = "Ascii line 3\n" + "Ascii line 4\n" + "Ascii 5";

  /**
   * A font and the texts to be rendered with it.
   */
  private record FontTexts (PreloadFont font, List <String> texts)
  {}

  private final String m_sReferenceDir;
  private final Integer m_aBorderRadius;

  /**
   * @param sReferenceDir
   *        The folder of the reference PDFs below <code>example-files</code>.
   * @param aBorderRadius
   *        The border radius of all texts. May be <code>null</code>.
   */
  protected AbstractPLScriptTextReferenceTest (@NonNull final String sReferenceDir, @Nullable final Integer aBorderRadius)
  {
    m_sReferenceDir = sReferenceDir;
    m_aBorderRadius = aBorderRadius;
  }

  private void _compare (@NonNull final String sReferenceName,
                         @NonNull final String sTest,
                         @NonNull final PLScriptInterpreter aInterpreter,
                         @NonNull final Map <String, Object> aData) throws PDFCreationException
  {
    final ICommonsMap <String, Object> aAllData = new CommonsHashMap <> (aData);
    aAllData.put ("test", sTest);
    aAllData.put ("radius", m_aBorderRadius);
    PLScriptTestComparer.renderAndCompare (aInterpreter.createLayout (SCRIPT, aAllData),
                                           m_sReferenceDir + "/" + sReferenceName + ".pdf");
  }

  private void _compare (@NonNull final String sTest, @NonNull final Map <String, Object> aData) throws PDFCreationException
  {
    _compare (sTest, sTest, new PLScriptInterpreter (), aData);
  }

  /**
   * Register each font as its own family and render all its texts.
   */
  private void _compareFonts (@NonNull final String sReferenceName,
                              @NonNull final FontTexts... aFontTexts) throws PDFCreationException
  {
    final PLScriptInterpreter aInterpreter = new PLScriptInterpreter ();
    final ICommonsList <Map <String, Object>> aEntries = new CommonsArrayList <> ();
    int nIndex = 0;
    for (final FontTexts aFT : aFontTexts)
    {
      final String sFamily = "f" + nIndex++;
      aInterpreter.registerFontFamily (sFamily, PLFontFamily.ofSingle (aFT.font ()));
      for (final String sText : aFT.texts ())
        aEntries.add (Map.of ("font", sFamily, "text", sText));
    }
    _compare (sReferenceName, "fonts", aInterpreter, Map.of ("entries", aEntries));
  }

  @NonNull
  private static PreloadFont _font (@NonNull final IHasFontResource aFont, final boolean bHHEA)
  {
    final PreloadFont ret = PreloadFont.createEmbedding (aFont.getFontResource ());
    if (bHHEA)
      ret.setUseFontLineHeightFromHHEA ();
    return ret;
  }

  @NonNull
  private static String _ascii ()
  {
    final StringBuilder aSB = new StringBuilder ();
    for (int i = 32; i <= 0x7e; ++i)
      aSB.append ((char) i);
    return aSB.toString ();
  }

  @Test
  public void testBasic () throws PDFCreationException
  {
    _compare ("basic", Map.of ("rtf", RTF, "ascii", _ascii ()));
  }

  @Test
  public void testBasicWithLineSpacing () throws PDFCreationException
  {
    _compare ("line-spacing", Map.of ("rtf", RTF, "ascii", _ascii (), "longText", StringHelper.getRepeated (GERMAN, 48)));
  }

  @Test
  public void testCustomFontOpenSans () throws PDFCreationException
  {
    _compareFonts ("font-open-sans", new FontTexts (_font (EFontResourceOpenSans.OPEN_SANS_NORMAL, false), List.of (GERMAN)));
  }

  @Test
  public void testCustomFontLato2 () throws PDFCreationException
  {
    _compareFonts ("font-lato2",
                   new FontTexts (_font (EFontResourceLato2.LATO2_NORMAL, false), List.of (GERMAN)),
                   new FontTexts (_font (EFontResourceLato2.LATO2_BLACK, false), List.of (GERMAN)));
  }

  @Test
  public void testCustomFontKurintoSans () throws PDFCreationException
  {
    _compareFonts ("font-kurinto-sans",
                   new FontTexts (_font (EFontResourceKurintoSans.KURINTO_SANS_REGULAR, true), List.of (GERMAN)),
                   new FontTexts (_font (EFontResourceKurintoSans.KURINTO_SANS_BOLD, true), List.of (GERMAN)));
  }

  @Test
  public void testCustomFontKurintoMono () throws PDFCreationException
  {
    _compareFonts ("font-kurinto-mono",
                   new FontTexts (_font (EFontResourceKurintoMono.KURINTO_MONO_REGULAR, true), List.of (GERMAN)),
                   new FontTexts (_font (EFontResourceKurintoMono.KURINTO_MONO_BOLD, true), List.of (GERMAN)));
  }

  @Test
  public void testCustomFontMarkazi () throws PDFCreationException
  {
    final String s = "Ascii line 1\n" + "تراکنش ریالی\n" + "معاملة بالدولار\n" + "Ascii EOL";
    _compareFonts ("font-markazi",
                   new FontTexts (_font (EFontResourceMarkazi.MARKAZI_NORMAL, false), List.of (s)),
                   new FontTexts (_font (EFontResourceMarkazi.MARKAZI_BOLD, false), List.of (s)));
  }

  @Test
  public void testCustomFontNotoSansSC () throws PDFCreationException
  {
    _compareFonts ("font-noto-sans-sc",
                   new FontTexts (_font (EFontResourceNotoSansSC.NOTO_SANS_SC_REGULAR, true), List.of (CJK, CJK_ASCII_ONLY)),
                   new FontTexts (_font (EFontResourceNotoSansSC.NOTO_SANS_SC_BOLD, true), List.of (CJK, CJK_ASCII_ONLY)));
  }

  @Test
  public void testCustomFontNotoSansTC () throws PDFCreationException
  {
    _compareFonts ("font-noto-sans-tc",
                   new FontTexts (_font (EFontResourceNotoSansTC.NOTO_SANS_TC_REGULAR, true), List.of (CJK, CJK_ASCII_ONLY)),
                   new FontTexts (_font (EFontResourceNotoSansTC.NOTO_SANS_TC_BOLD, true), List.of (CJK, CJK_ASCII_ONLY)));
  }

  @Test
  public void testCustomFontNotoSansHK () throws PDFCreationException
  {
    _compareFonts ("font-noto-sans-hk",
                   new FontTexts (_font (EFontResourceNotoSansHK.NOTO_SANS_HK_REGULAR, true), List.of (CJK)),
                   new FontTexts (_font (EFontResourceNotoSansHK.NOTO_SANS_HK_BOLD, true), List.of (CJK)));
  }

  @Test
  public void testCustomFontMultiple () throws PDFCreationException
  {
    final String s = "Xaver schreibt für Wikipedia zum Spaß quälend lang über Yoga, Soja und Öko.\n" +
                     "Die heiße Zypernsonne quälte Max und Victoria ja böse auf dem Weg bis zur Küste.\n" +
                     "Tataa: € - and some specials: áàéèíìóòúù ÁÀÉÈÍÌÓÒÚÙ\n" +
                     "Arabic: <تراکنش ریالی>";
    final ICommonsList <FontTexts> aFontTexts = new CommonsArrayList <> ();
    for (final Map.Entry <String, PreloadFont> aEntry : PreloadFont.getAllStandard14PreloadFonts ().entrySet ())
      aFontTexts.add (new FontTexts (aEntry.getValue (), List.of ("[Standard] [" + aEntry.getKey () + "]: " + s + "\n")));
    for (final IHasFontResource aHasFont : new CommonsArrayList <> (EFontResourceAlegreyaSans.ALGREYA_SANS_NORMAL,
                                                                       EFontResourceAlegreyaSans.ALGREYA_SANS_BLACK,
                                                                       EFontResourceAnaheim.ANAHEIM_REGULAR,
                                                                       EFontResourceExo2.EXO2_NORMAL,
                                                                       EFontResourceExo2.EXO2_BLACK,
                                                                       EFontResourceLato2.LATO2_NORMAL,
                                                                       EFontResourceLato2.LATO2_BLACK,
                                                                       EFontResourceOpenSans.OPEN_SANS_NORMAL,
                                                                       EFontResourceOpenSans.OPEN_SANS_BOLD,
                                                                       EFontResourceRoboto.ROBOTO_NORMAL,
                                                                       EFontResourceRoboto.ROBOTO_BOLD,
                                                                       EFontResourceSourceSansPro.SOURCE_SANS_PRO_NORMAL,
                                                                       EFontResourceSourceSansPro.SOURCE_SANS_PRO_BOLD,
                                                                       EFontResourceMarkazi.MARKAZI_NORMAL,
                                                                       EFontResourceMarkazi.MARKAZI_BOLD,
                                                                       EFontResourceNotoSansHK.NOTO_SANS_HK_REGULAR,
                                                                       EFontResourceNotoSansHK.NOTO_SANS_HK_BLACK,
                                                                       EFontResourceNotoSansSC.NOTO_SANS_SC_REGULAR,
                                                                       EFontResourceNotoSansSC.NOTO_SANS_SC_BLACK,
                                                                       EFontResourceNotoSansTC.NOTO_SANS_TC_REGULAR,
                                                                       EFontResourceNotoSansTC.NOTO_SANS_TC_BLACK,
                                                                       EFontResourceKurintoMono.KURINTO_MONO_REGULAR,
                                                                       EFontResourceKurintoMono.KURINTO_MONO_BOLD,
                                                                       EFontResourceKurintoSans.KURINTO_SANS_REGULAR,
                                                                       EFontResourceKurintoSans.KURINTO_SANS_BOLD))
    {
      final String sFontName = aHasFont.getFontResource ().getFontName ();
      aFontTexts.add (new FontTexts (_font (aHasFont, sFontName.startsWith ("Kurinto ") || sFontName.startsWith ("Noto ")),
                                     List.of ("[External] [" + aHasFont.getFontResourceID () + "]: " + s + "\n")));
    }
    _compareFonts ("font-multiple", aFontTexts.toArray (new FontTexts [0]));
  }

  @Test
  public void testTextHorzAlignment () throws PDFCreationException
  {
    final String s = "Xaver schreibt für Wikipedia zum Spaß quälend lang über Yoga, Soja und Öko.\n" +
                     StringHelper.getRepeated ("Die heiße Zypernsonne quälte Max und Victoria ja böse auf dem Weg bis zur Küste.", 5) +
                     "\n" +
                     "Tataa: € - and some specials: áàéèíìóòúù ÁÀÉÈÍÌÓÒÚÙ\n" +
                     "Very short line";
    final String s2 = "!" + StringHelper.getRepeated ("Die heiße Zypernsonne quälte Max und Victoria ja böse auf dem Weg bis zur Küste.", 50);
    final ICommonsList <Map <String, Object>> aAligns = new CommonsArrayList <> ();
    for (final EHorzAlignment e : EHorzAlignment.values ())
      aAligns.add (Map.of ("id", e.getID (), "name", e.name ()));
    _compare ("horz-alignment", Map.of ("s", s, "s2", s2, "horzAligns", aAligns));
  }

  @Test
  public void testWithTextExceedingPage () throws PDFCreationException
  {
    final StringBuilder aSB = new StringBuilder ();
    for (int i = 0; i < 4000; ++i)
    {
      if (aSB.length () > 0)
        aSB.append (" - ");
      if ((i % 100) == 0)
        aSB.append ("<surprise>");
      aSB.append ("This is a dummy");
    }
    _compare ("split-vertically", Map.of ("longText", aSB.toString ()));
  }

  @Test
  public void testCenterIssue31 () throws PDFCreationException
  {
    _compare ("center-issue31", Map.of ("texts", List.of ("Hello centered world", "Hello centered world\nLine 2")));
  }

  @Test
  public void testCreateSimpleFooter () throws PDFCreationException
  {
    _compare ("simple-footer",
              Map.of ("footerParts",
                      List.of ("Name and whatever else you need",
                               "Streetname",
                               "Building number or complex, whatever is needed",
                               "Postal code or postbox",
                               "City or village",
                               "Country code",
                               "Country name",
                               "Anything",
                               "Just for testing purposes")));
  }
}
