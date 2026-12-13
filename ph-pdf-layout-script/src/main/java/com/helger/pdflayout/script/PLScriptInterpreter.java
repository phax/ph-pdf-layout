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

import java.time.Clock;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.Nonempty;
import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.collection.commons.CommonsHashMap;
import com.helger.collection.commons.ICommonsMap;
import com.helger.pdflayout.PageLayoutPDF;
import com.helger.pdflayout.render.IPreRenderContextCustomizer;
import com.helger.pdflayout.richtext.run.PLFontFamily;
import com.helger.pdflayout.script.expr.IPLExpressionContext;
import com.helger.pdflayout.script.expr.IPLScriptFunction;
import com.helger.pdflayout.script.expr.PLScriptFunctionRegistry;
import com.helger.pdflayout.spec.EHorzAlignment;
import com.helger.pdflayout.spec.FontSpec;
import com.helger.pdflayout.spec.PreloadFont;

/**
 * Evaluates {@link PLScript}s into {@link PageLayoutPDF} objects. The interpreter holds the
 * configuration (font families, functions and the resource resolver) and can be reused for any
 * number of evaluations, but it must not be modified while an evaluation is running.
 *
 * <pre>
 * final PLScript aScript = PLScript.read (new ClassPathResource ("invoice.xml"));
 * final PageLayoutPDF aPDF = new PLScriptInterpreter ().createLayout (aScript, Map.of ("invoice", aData));
 * aPDF.renderTo (new File ("invoice.pdf"));
 * </pre>
 *
 * @author Philip Helger
 */
@NotThreadSafe
public class PLScriptInterpreter
{
  /** The default locale, if neither the interpreter nor the script define one */
  public static final Locale DEFAULT_LOCALE = Locale.ROOT;
  /** The default maximum duration of one call of a script function */
  public static final Duration DEFAULT_MAX_FUNCTION_DURATION = Duration.ofSeconds (5);
  /** The default maximum duration of all calls of script functions in one evaluation */
  public static final Duration DEFAULT_MAX_TOTAL_FUNCTION_DURATION = Duration.ofSeconds (60);
  /** The default maximum duration of one evaluation */
  public static final Duration DEFAULT_MAX_EVALUATION_DURATION = Duration.ofSeconds (60);
  /** The default maximum length of a string created by an expression */
  public static final int DEFAULT_MAX_STRING_LENGTH = IPLExpressionContext.DEFAULT_MAX_STRING_LENGTH;
  /** The default maximum size of a list created by an expression */
  public static final int DEFAULT_MAX_LIST_SIZE = IPLExpressionContext.DEFAULT_MAX_LIST_SIZE;
  /** The default maximum number of elements created by one evaluation */
  public static final int DEFAULT_MAX_ELEMENT_COUNT = 500_000;
  /** The default maximum size of an image in bytes (resource or data URL) */
  public static final long DEFAULT_MAX_RESOURCE_SIZE = 10L * 1024 * 1024;
  /** The default maximum number of pixels (width * height) of an image */
  public static final long DEFAULT_MAX_IMAGE_PIXELS = 50_000_000L;

  private final ICommonsMap <String, PLFontFamily> m_aFontFamilies = new CommonsHashMap <> ();
  /** Font families created from font resources, by lower case font name and HHEA flag */
  private final ICommonsMap <String, PLFontFamily> m_aFontResourceFamilies = new CommonsHashMap <> ();
  private final PLScriptFunctionRegistry m_aFunctions = PLScriptFunctionRegistry.createWithBuiltIns ();
  private IPLScriptResourceResolver m_aResourceResolver = IPLScriptResourceResolver.createDefault (null);
  private Locale m_aDefaultLocale = DEFAULT_LOCALE;
  private Clock m_aClock = Clock.systemDefaultZone ();
  private Duration m_aMaxFunctionDuration = DEFAULT_MAX_FUNCTION_DURATION;
  private Duration m_aMaxTotalFunctionDuration = DEFAULT_MAX_TOTAL_FUNCTION_DURATION;
  private Duration m_aMaxEvaluationDuration = DEFAULT_MAX_EVALUATION_DURATION;
  private int m_nMaxStringLength = DEFAULT_MAX_STRING_LENGTH;
  private int m_nMaxListSize = DEFAULT_MAX_LIST_SIZE;
  private int m_nMaxElementCount = DEFAULT_MAX_ELEMENT_COUNT;
  private long m_nMaxResourceSize = DEFAULT_MAX_RESOURCE_SIZE;
  private long m_nMaxImagePixels = DEFAULT_MAX_IMAGE_PIXELS;
  private IPreRenderContextCustomizer m_aPreRenderContextCustomizer;

  public PLScriptInterpreter ()
  {
    m_aFontFamilies.put (PLScriptTextProps.DEFAULT_FONT_FAMILY, PLFontFamily.regular ());
    m_aFontFamilies.put ("times", PLFontFamily.timesNewRoman ());
    m_aFontFamilies.put ("courier", PLFontFamily.monospace ());
    m_aFontFamilies.put ("symbol", PLFontFamily.ofSingle (PreloadFont.SYMBOL));
    m_aFontFamilies.put ("zapf-dingbats", PLFontFamily.ofSingle (PreloadFont.ZAPF_DINGBATS));
  }

  /**
   * Register a font family that can be referenced with the <code>font-family</code> attribute. An
   * existing family with the same name is replaced.
   *
   * @param sName
   *        The name used in scripts. May neither be <code>null</code> nor empty.
   * @param aFontFamily
   *        The font family. May not be <code>null</code>.
   * @return this for chaining
   */
  @NonNull
  public final PLScriptInterpreter registerFontFamily (@NonNull @Nonempty final String sName,
                                                       @NonNull final PLFontFamily aFontFamily)
  {
    ValueEnforcer.notEmpty (sName, "Name");
    ValueEnforcer.notNull (aFontFamily, "FontFamily");
    m_aFontFamilies.put (sName, aFontFamily);
    return this;
  }

  /**
   * @param sName
   *        The font family name. May be <code>null</code>.
   * @return The font family or <code>null</code> if no family with this name is registered.
   */
  @Nullable
  public final PLFontFamily getFontFamily (@Nullable final String sName)
  {
    return m_aFontFamilies.get (sName);
  }

  /**
   * Get a font family made of the font resources with the provided name, as found on the class path
   * (the <code>ph-fonts-*</code> libraries). The fonts are loaded once per interpreter.
   *
   * @param sFontName
   *        The font name, e.g. <code>Open Sans</code>. Case insensitive. May not be
   *        <code>null</code>.
   * @param bHheaLineHeight
   *        <code>true</code> to use the line height of the HHEA table.
   * @return <code>null</code> if no font resource with this name is on the class path.
   */
  @Nullable
  final PLFontFamily getFontResourceFamily (@NonNull final String sFontName, final boolean bHheaLineHeight)
  {
    final String sKey = sFontName.toLowerCase (Locale.ROOT) + (bHheaLineHeight ? "|hhea" : "");
    if (m_aFontResourceFamilies.containsKey (sKey))
      return m_aFontResourceFamilies.get (sKey);
    final PLFontFamily ret = PLScriptFontResolver.createFromFontResources (sFontName, bHheaLineHeight);
    m_aFontResourceFamilies.put (sKey, ret);
    return ret;
  }

  /**
   * Register a function that can be called in script expressions. A function registered before with
   * the same name is replaced. A built-in function cannot be replaced.
   *
   * @param sName
   *        The function name. Must be a valid expression name.
   * @param aFunction
   *        The function. May not be <code>null</code>.
   * @return this for chaining
   * @throws IllegalArgumentException
   *         if the name is invalid or the name of a built-in function
   */
  @NonNull
  public final PLScriptInterpreter registerFunction (@NonNull @Nonempty final String sName,
                                                     @NonNull final IPLScriptFunction aFunction)
  {
    m_aFunctions.register (sName, aFunction);
    return this;
  }

  @NonNull
  final PLScriptFunctionRegistry getFunctionRegistry ()
  {
    return m_aFunctions;
  }

  /**
   * @return The resolver for resources referenced from scripts, e.g. images. Never
   *         <code>null</code>.
   */
  @NonNull
  public final IPLScriptResourceResolver getResourceResolver ()
  {
    return m_aResourceResolver;
  }

  /**
   * @param aResourceResolver
   *        The resolver for resources referenced from scripts. May not be <code>null</code>.
   * @return this for chaining
   * @see IPLScriptResourceResolver#createDefault(java.io.File)
   */
  @NonNull
  public final PLScriptInterpreter setResourceResolver (@NonNull final IPLScriptResourceResolver aResourceResolver)
  {
    ValueEnforcer.notNull (aResourceResolver, "ResourceResolver");
    m_aResourceResolver = aResourceResolver;
    return this;
  }

  /**
   * @return The locale used for formatting numbers, dates and times if the script has no
   *         <code>locale</code> attribute on <code>&lt;document&gt;</code>. Never
   *         <code>null</code>. Default is {@link #DEFAULT_LOCALE}.
   */
  @NonNull
  public final Locale getDefaultLocale ()
  {
    return m_aDefaultLocale;
  }

  /**
   * @param aDefaultLocale
   *        The locale used for formatting numbers, dates and times if the script has no
   *        <code>locale</code> attribute on <code>&lt;document&gt;</code>. May not be
   *        <code>null</code>.
   * @return this for chaining
   */
  @NonNull
  public final PLScriptInterpreter setDefaultLocale (@NonNull final Locale aDefaultLocale)
  {
    ValueEnforcer.notNull (aDefaultLocale, "DefaultLocale");
    m_aDefaultLocale = aDefaultLocale;
    return this;
  }

  /**
   * @return The clock for the script functions <code>now()</code> and <code>today()</code>. Its
   *         zone is used to convert instants and local date times. Never <code>null</code>.
   *         Default is the system clock in the system default zone.
   */
  @NonNull
  public final Clock getClock ()
  {
    return m_aClock;
  }

  /**
   * @param aClock
   *        The clock for the script functions <code>now()</code> and <code>today()</code>. Its zone
   *        is used to convert instants and local date times. May not be <code>null</code>. A fixed
   *        clock makes the output reproducible.
   * @return this for chaining
   */
  @NonNull
  public final PLScriptInterpreter setClock (@NonNull final Clock aClock)
  {
    ValueEnforcer.notNull (aClock, "Clock");
    m_aClock = aClock;
    return this;
  }

  /**
   * @return The maximum duration of one call of a <code>&lt;function&gt;</code> of a script,
   *         including the functions it calls. Never <code>null</code>. Default is
   *         {@link #DEFAULT_MAX_FUNCTION_DURATION}.
   */
  @NonNull
  public final Duration getMaxFunctionDuration ()
  {
    return m_aMaxFunctionDuration;
  }

  /**
   * @param aMaxFunctionDuration
   *        The maximum duration of one call of a <code>&lt;function&gt;</code> of a script,
   *        including the functions it calls. May not be <code>null</code> and must be positive. A
   *        call that takes longer ends the evaluation with an error. Functions registered from Java
   *        are not limited.
   * @return this for chaining
   */
  @NonNull
  public final PLScriptInterpreter setMaxFunctionDuration (@NonNull final Duration aMaxFunctionDuration)
  {
    ValueEnforcer.notNull (aMaxFunctionDuration, "MaxFunctionDuration");
    ValueEnforcer.isTrue (aMaxFunctionDuration.compareTo (Duration.ZERO) > 0, "MaxFunctionDuration must be positive");
    m_aMaxFunctionDuration = aMaxFunctionDuration;
    return this;
  }

  /**
   * @return The maximum duration of all calls of <code>&lt;function&gt;</code>s of a script in one
   *         evaluation. Never <code>null</code>. Default is
   *         {@link #DEFAULT_MAX_TOTAL_FUNCTION_DURATION}.
   */
  @NonNull
  public final Duration getMaxTotalFunctionDuration ()
  {
    return m_aMaxTotalFunctionDuration;
  }

  /**
   * @param aMaxTotalFunctionDuration
   *        The maximum duration of all calls of <code>&lt;function&gt;</code>s of a script in one
   *        evaluation. May not be <code>null</code> and must be positive. If it is exceeded, the
   *        evaluation ends with an error. Functions registered from Java are not limited.
   * @return this for chaining
   */
  @NonNull
  public final PLScriptInterpreter setMaxTotalFunctionDuration (@NonNull final Duration aMaxTotalFunctionDuration)
  {
    ValueEnforcer.notNull (aMaxTotalFunctionDuration, "MaxTotalFunctionDuration");
    ValueEnforcer.isTrue (aMaxTotalFunctionDuration.compareTo (Duration.ZERO) > 0,
                          "MaxTotalFunctionDuration must be positive");
    m_aMaxTotalFunctionDuration = aMaxTotalFunctionDuration;
    return this;
  }

  /**
   * @return The maximum duration of one evaluation (one call of
   *         {@link #createLayout(PLScript, Map)}). Never <code>null</code>. Default is
   *         {@link #DEFAULT_MAX_EVALUATION_DURATION}.
   */
  @NonNull
  public final Duration getMaxEvaluationDuration ()
  {
    return m_aMaxEvaluationDuration;
  }

  /**
   * @param aMaxEvaluationDuration
   *        The maximum duration of one evaluation (one call of
   *        {@link #createLayout(PLScript, Map)}), without the rendering of the PDF. May not be
   *        <code>null</code> and must be positive. If it is exceeded, the evaluation ends with an
   *        error.
   * @return this for chaining
   */
  @NonNull
  public final PLScriptInterpreter setMaxEvaluationDuration (@NonNull final Duration aMaxEvaluationDuration)
  {
    ValueEnforcer.notNull (aMaxEvaluationDuration, "MaxEvaluationDuration");
    ValueEnforcer.isTrue (aMaxEvaluationDuration.compareTo (Duration.ZERO) > 0, "MaxEvaluationDuration must be positive");
    m_aMaxEvaluationDuration = aMaxEvaluationDuration;
    return this;
  }

  /**
   * @return The maximum length of a string created by an expression or function. Default is
   *         {@link #DEFAULT_MAX_STRING_LENGTH}.
   */
  public final int getMaxStringLength ()
  {
    return m_nMaxStringLength;
  }

  /**
   * @param nMaxStringLength
   *        The maximum length of a string created by an expression or function. Must be &gt; 0.
   *        Strings of the input data are not limited.
   * @return this for chaining
   */
  @NonNull
  public final PLScriptInterpreter setMaxStringLength (final int nMaxStringLength)
  {
    ValueEnforcer.isGT0 (nMaxStringLength, "MaxStringLength");
    m_nMaxStringLength = nMaxStringLength;
    return this;
  }

  /**
   * @return The maximum size of a list created by an expression or function. Default is
   *         {@link #DEFAULT_MAX_LIST_SIZE}.
   */
  public final int getMaxListSize ()
  {
    return m_nMaxListSize;
  }

  /**
   * @param nMaxListSize
   *        The maximum size of a list created by an expression or function. Must be &gt; 0. Lists
   *        of the input data are not limited.
   * @return this for chaining
   */
  @NonNull
  public final PLScriptInterpreter setMaxListSize (final int nMaxListSize)
  {
    ValueEnforcer.isGT0 (nMaxListSize, "MaxListSize");
    m_nMaxListSize = nMaxListSize;
    return this;
  }

  /**
   * @return The maximum number of elements created by one evaluation. Default is
   *         {@link #DEFAULT_MAX_ELEMENT_COUNT}.
   */
  public final int getMaxElementCount ()
  {
    return m_nMaxElementCount;
  }

  /**
   * @param nMaxElementCount
   *        The maximum number of elements created by one evaluation. Must be &gt; 0.
   * @return this for chaining
   */
  @NonNull
  public final PLScriptInterpreter setMaxElementCount (final int nMaxElementCount)
  {
    ValueEnforcer.isGT0 (nMaxElementCount, "MaxElementCount");
    m_nMaxElementCount = nMaxElementCount;
    return this;
  }

  /**
   * @return The maximum size of an image in bytes, read by the resource resolver or contained in a
   *         data URL. Default is {@link #DEFAULT_MAX_RESOURCE_SIZE}.
   */
  public final long getMaxResourceSize ()
  {
    return m_nMaxResourceSize;
  }

  /**
   * @param nMaxResourceSize
   *        The maximum size of an image in bytes, read by the resource resolver or contained in a
   *        data URL. Must be &gt; 0.
   * @return this for chaining
   */
  @NonNull
  public final PLScriptInterpreter setMaxResourceSize (final long nMaxResourceSize)
  {
    ValueEnforcer.isGT0 (nMaxResourceSize, "MaxResourceSize");
    m_nMaxResourceSize = nMaxResourceSize;
    return this;
  }

  /**
   * @return The maximum number of pixels (width * height) of an image. Default is
   *         {@link #DEFAULT_MAX_IMAGE_PIXELS}.
   */
  public final long getMaxImagePixels ()
  {
    return m_nMaxImagePixels;
  }

  /**
   * @param nMaxImagePixels
   *        The maximum number of pixels (width * height) of an image. Must be &gt; 0. It is checked
   *        before the image is decoded, as a small file can contain an image with a very large size.
   * @return this for chaining
   */
  @NonNull
  public final PLScriptInterpreter setMaxImagePixels (final long nMaxImagePixels)
  {
    ValueEnforcer.isGT0 (nMaxImagePixels, "MaxImagePixels");
    m_nMaxImagePixels = nMaxImagePixels;
    return this;
  }

  /**
   * @return The customizer that is called before each page of every page set is rendered, or
   *         <code>null</code>. Default is <code>null</code>.
   */
  @Nullable
  public final IPreRenderContextCustomizer getPreRenderContextCustomizer ()
  {
    return m_aPreRenderContextCustomizer;
  }

  /**
   * Set a customizer that is called before each page of every page set is rendered, e.g. to add
   * placeholders that are calculated from the page numbers. Placeholders like
   * <code>${pages-1}</code> are passed through by the script and replaced by the rendering engine
   * in texts with <code>replace-placeholders="true"</code>. The placeholders of
   * <code>&lt;placeholder&gt;</code> are added before the customizer is called.
   *
   * <pre>
   * aInterpreter.setPreRenderContextCustomizer (aCtx -&gt; {
   *   final int nTotal = aCtx.getPlaceholderAsInt (EPLPlaceholder.TOTAL_PAGE_COUNT.getVariable (), -1);
   *   aCtx.addPlaceholder ("${pages-1}", nTotal - 1);
   * });
   * </pre>
   *
   * @param aPreRenderContextCustomizer
   *        The customizer. May be <code>null</code>.
   * @return this for chaining
   */
  @NonNull
  public final PLScriptInterpreter setPreRenderContextCustomizer (@Nullable final IPreRenderContextCustomizer aPreRenderContextCustomizer)
  {
    m_aPreRenderContextCustomizer = aPreRenderContextCustomizer;
    return this;
  }

  @NonNull
  final PLScriptTextProps getDefaultTextProps ()
  {
    return new PLScriptTextProps (m_aFontFamilies.get (PLScriptTextProps.DEFAULT_FONT_FAMILY),
                                  false,
                                  false,
                                  PLScriptTextProps.DEFAULT_FONT_SIZE,
                                  FontSpec.DEFAULT_COLOR,
                                  1f,
                                  EHorzAlignment.LEFT,
                                  true);
  }

  /**
   * Evaluate a script with the provided data.
   *
   * @param aScript
   *        The script to evaluate. May not be <code>null</code>.
   * @param aData
   *        The input data: each entry becomes a global variable. Values may be <code>null</code>,
   *        booleans, numbers, strings, lists, arrays and maps, nested to any depth. May be
   *        <code>null</code>.
   * @return The layout, ready to be rendered. Never <code>null</code>.
   * @throws PLScriptException
   *         on any error in the script or the data
   */
  @NonNull
  public PageLayoutPDF createLayout (@NonNull final PLScript aScript, @Nullable final Map <String, ?> aData)
  {
    ValueEnforcer.notNull (aScript, "Script");
    try
    {
      return new PLScriptEvaluator (aScript, this).evaluate (aData);
    }
    catch (final StackOverflowError ex)
    {
      // E.g. very deeply nested data
      throw new PLScriptException ("The script or the data is nested too deeply", ex);
    }
  }
}
