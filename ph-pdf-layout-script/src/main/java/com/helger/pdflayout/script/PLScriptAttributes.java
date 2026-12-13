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
import java.util.function.Function;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.collection.commons.CommonsHashSet;
import com.helger.collection.commons.CommonsLinkedHashMap;
import com.helger.collection.commons.CommonsLinkedHashSet;
import com.helger.collection.commons.ICommonsOrderedMap;
import com.helger.collection.commons.ICommonsOrderedSet;
import com.helger.collection.commons.ICommonsSet;
import com.helger.pdflayout.base.PLColor;
import com.helger.pdflayout.script.expr.PLScriptValues;
import com.helger.pdflayout.spec.BorderStyleSpec;
import com.helger.pdflayout.spec.EHorzAlignment;
import com.helger.pdflayout.spec.EVertAlignment;
import com.helger.pdflayout.spec.HeightSpec;
import com.helger.pdflayout.spec.WidthSpec;
import com.helger.xml.microdom.IMicroAttribute;
import com.helger.xml.microdom.IMicroElement;

/**
 * The effective attributes of one script element: pre-evaluated defaults (e.g. cell defaults from
 * a table row), overridden by the referenced styles, overridden by the element's own attributes.
 * Values are evaluated lazily in the element's scope. A value that evaluates to <code>null</code>
 * or the empty string counts as "not set".
 *
 * @author Philip Helger
 */
@NotThreadSafe
final class PLScriptAttributes
{
  static final String ATTR_STYLE = "style";

  private static final class Entry
  {
    private final String m_sTemplate;
    private final Object m_aValue;

    Entry (@Nullable final String sTemplate, @Nullable final Object aValue)
    {
      m_sTemplate = sTemplate;
      m_aValue = aValue;
    }
  }

  private final PLScript m_aScript;
  private final IMicroElement m_aElement;
  private final PLScriptScope m_aScope;
  private final ICommonsOrderedMap <String, Entry> m_aEntries = new CommonsLinkedHashMap <> ();
  private final ICommonsOrderedSet <String> m_aOwnNames = new CommonsLinkedHashSet <> ();
  private final ICommonsSet <String> m_aUsedNames = new CommonsHashSet <> ();

  PLScriptAttributes (@NonNull final PLScript aScript,
                      @NonNull final IMicroElement aElement,
                      @NonNull final PLScriptScope aScope,
                      @Nullable final Map <String, Object> aDefaults)
  {
    m_aScript = aScript;
    m_aElement = aElement;
    m_aScope = aScope;

    if (aDefaults != null)
      aDefaults.forEach ( (k, v) -> m_aEntries.put (k, new Entry (null, v)));

    // Styles
    final String sStyleTemplate = aElement.getAttributeValue (ATTR_STYLE);
    if (sStyleTemplate != null)
    {
      final String sStyles = PLScriptValues.getAsString (aScript.getTemplate (sStyleTemplate).evaluate (aScope)).trim ();
      if (!sStyles.isEmpty ())
        for (final String sStyleID : sStyles.split ("\\s+"))
        {
          final ICommonsOrderedMap <String, String> aStyle = aScript.getStyle (sStyleID);
          if (aStyle == null)
            throw new PLScriptException ("Unknown style '" + sStyleID + "'");
          aStyle.forEach ( (k, v) -> m_aEntries.put (k, new Entry (v, null)));
        }
    }

    // Own attributes
    for (final IMicroAttribute aAttr : PLScriptXML.getAllAttributes (aElement))
    {
      if (aAttr.hasNamespaceURI ())
        continue;
      final String sName = aAttr.getAttributeName ();
      if (sName.startsWith ("xmlns") || ATTR_STYLE.equals (sName))
        continue;
      m_aEntries.put (sName, new Entry (aAttr.getAttributeValue (), null));
      m_aOwnNames.add (sName);
    }
  }

  @Nullable
  private Object _evaluate (@NonNull final String sName)
  {
    m_aUsedNames.add (sName);
    final Entry aEntry = m_aEntries.get (sName);
    if (aEntry == null)
      return null;
    final Object ret = aEntry.m_sTemplate != null ? m_aScript.getTemplate (aEntry.m_sTemplate).evaluate (m_aScope)
                                                  : aEntry.m_aValue;
    if (ret instanceof final CharSequence aCS && aCS.toString ().trim ().isEmpty ())
      return null;
    return ret;
  }

  @NonNull
  private static PLScriptException _wrap (@NonNull final String sName, @NonNull final PLScriptException ex)
  {
    return new PLScriptException ("Attribute '" + sName + "': " + ex.getDetailMessage (), ex);
  }

  @Nullable
  private <T> T _convert (@NonNull final String sName, @NonNull final Function <String, T> aParser)
  {
    final Object aValue = _evaluate (sName);
    if (aValue == null)
      return null;
    try
    {
      return aParser.apply (PLScriptValues.getAsString (aValue));
    }
    catch (final PLScriptException ex)
    {
      throw _wrap (sName, ex);
    }
  }

  /**
   * @param sName
   *        Attribute name.
   * @return <code>true</code> if the attribute is present and its value is not <code>null</code>
   *         or empty. Marks the attribute as used.
   */
  boolean isSet (@NonNull final String sName)
  {
    return _evaluate (sName) != null;
  }

  /**
   * @param sName
   *        Attribute name.
   * @return <code>true</code> if an attribute with this name is present, without evaluating it.
   */
  boolean containsName (@NonNull final String sName)
  {
    return m_aEntries.containsKey (sName);
  }

  @Nullable
  Object getObject (@NonNull final String sName)
  {
    return _evaluate (sName);
  }

  @Nullable
  String getString (@NonNull final String sName)
  {
    final Object aValue = _evaluate (sName);
    return aValue == null ? null : PLScriptValues.getAsString (aValue);
  }

  @NonNull
  String getRequiredString (@NonNull final String sName)
  {
    final String ret = getString (sName);
    if (ret == null)
      throw new PLScriptException ("The attribute '" + sName + "' is required");
    return ret;
  }

  /**
   * Get a plain number (no unit).
   */
  @Nullable
  Float getFloat (@NonNull final String sName)
  {
    final Object aValue = _evaluate (sName);
    if (aValue == null)
      return null;
    try
    {
      return Float.valueOf (PLScriptValues.getAsBigDecimal (aValue).floatValue ());
    }
    catch (final PLScriptException ex)
    {
      throw _wrap (sName, ex);
    }
  }

  @Nullable
  Float getLength (@NonNull final String sName)
  {
    final Object aValue = _evaluate (sName);
    if (aValue == null)
      return null;
    if (aValue instanceof final Number aNumber)
      return Float.valueOf (aNumber.floatValue ());
    try
    {
      return Float.valueOf (PLScriptValueParser.parseLength (PLScriptValues.getAsString (aValue)));
    }
    catch (final PLScriptException ex)
    {
      throw _wrap (sName, ex);
    }
  }

  @Nullable
  Integer getInt (@NonNull final String sName)
  {
    final Object aValue = _evaluate (sName);
    if (aValue == null)
      return null;
    try
    {
      return Integer.valueOf (PLScriptValues.getAsBigDecimal (aValue).intValueExact ());
    }
    catch (final PLScriptException ex)
    {
      throw _wrap (sName, ex);
    }
    catch (final ArithmeticException ex)
    {
      throw new PLScriptException ("Attribute '" + sName + "': the value '" + aValue + "' is not an integer");
    }
  }

  @Nullable
  Boolean getBoolean (@NonNull final String sName)
  {
    final Object aValue = _evaluate (sName);
    if (aValue == null)
      return null;
    if (aValue instanceof final Boolean aBoolean)
      return aBoolean;
    try
    {
      return Boolean.valueOf (PLScriptValueParser.parseBoolean (PLScriptValues.getAsString (aValue)));
    }
    catch (final PLScriptException ex)
    {
      throw _wrap (sName, ex);
    }
  }

  /**
   * Find the index of a value in a list of allowed values.
   */
  int getChoice (@NonNull final String sName, @NonNull final String sValue, @NonNull final String... aAllowed)
  {
    final String sTrimmed = sValue.trim ();
    for (int i = 0; i < aAllowed.length; ++i)
      if (aAllowed[i].equals (sTrimmed))
        return i;
    throw new PLScriptException ("Attribute '" +
                                 sName +
                                 "': invalid value '" +
                                 sValue +
                                 "' - allowed are: " +
                                 String.join (", ", aAllowed));
  }

  @Nullable
  PLColor getColor (@NonNull final String sName)
  {
    final Object aValue = _evaluate (sName);
    if (aValue == null)
      return null;
    if (aValue instanceof final PLColor aColor)
      return aColor;
    try
    {
      return PLScriptValueParser.parseColor (PLScriptValues.getAsString (aValue));
    }
    catch (final PLScriptException ex)
    {
      throw _wrap (sName, ex);
    }
  }

  @Nullable
  EHorzAlignment getHorzAlignment (@NonNull final String sName)
  {
    final String sValue = getString (sName);
    if (sValue == null)
      return null;
    final EHorzAlignment ret = EHorzAlignment.getFromIDOrNull (sValue.trim ());
    if (ret == null)
      throw new PLScriptException ("Attribute '" + sName + "': invalid value '" + sValue + "' - allowed are: left, center, right, justify, block");
    return ret;
  }

  @Nullable
  EVertAlignment getVertAlignment (@NonNull final String sName)
  {
    final String sValue = getString (sName);
    if (sValue == null)
      return null;
    final EVertAlignment ret = EVertAlignment.getFromIDOrNull (sValue.trim ());
    if (ret == null)
      throw new PLScriptException ("Attribute '" + sName + "': invalid value '" + sValue + "' - allowed are: top, middle, bottom");
    return ret;
  }

  @Nullable
  WidthSpec getWidthSpec (@NonNull final String sName)
  {
    final Object aValue = _evaluate (sName);
    if (aValue == null)
      return null;
    if (aValue instanceof final Number aNumber)
      return WidthSpec.abs (aNumber.floatValue ());
    try
    {
      return PLScriptValueParser.parseWidthSpec (PLScriptValues.getAsString (aValue));
    }
    catch (final PLScriptException ex)
    {
      throw _wrap (sName, ex);
    }
  }

  @Nullable
  HeightSpec getHeightSpec (@NonNull final String sName)
  {
    final Object aValue = _evaluate (sName);
    if (aValue == null)
      return null;
    if (aValue instanceof final Number aNumber)
      return HeightSpec.abs (aNumber.floatValue ());
    try
    {
      return PLScriptValueParser.parseHeightSpec (PLScriptValues.getAsString (aValue));
    }
    catch (final PLScriptException ex)
    {
      throw _wrap (sName, ex);
    }
  }

  float @Nullable [] getRect (@NonNull final String sName)
  {
    final Object aValue = _evaluate (sName);
    if (aValue == null)
      return null;
    if (aValue instanceof final Number aNumber)
    {
      final float f = aNumber.floatValue ();
      return new float [] { f, f, f, f };
    }
    return _convert (sName, PLScriptValueParser::parseRect);
  }

  /**
   * @return <code>null</code> if not set, otherwise a one element array with the border style
   *         (which is <code>null</code> for "none").
   */
  BorderStyleSpec @Nullable [] getBorderStyle (@NonNull final String sName)
  {
    return _convert (sName, s -> new BorderStyleSpec [] { PLScriptValueParser.parseBorderStyle (s) });
  }

  /**
   * Evaluate the provided attributes, for use as defaults of another element.
   *
   * @param aNames
   *        The names to evaluate.
   * @return A map with all attributes that are set. Never <code>null</code>.
   */
  @NonNull
  @ReturnsMutableCopy
  ICommonsOrderedMap <String, Object> getEvaluatedValues (@NonNull final Iterable <String> aNames)
  {
    final ICommonsOrderedMap <String, Object> ret = new CommonsLinkedHashMap <> ();
    for (final String sName : aNames)
    {
      final Object aValue = _evaluate (sName);
      if (aValue != null)
        ret.put (sName, aValue);
    }
    return ret;
  }

  /**
   * Ensure that all attributes written on the element itself were used.
   *
   * @throws PLScriptException
   *         if an unknown attribute is present
   */
  void checkAllOwnAttributesUsed ()
  {
    for (final String sName : m_aOwnNames)
      if (!m_aUsedNames.contains (sName))
        throw new PLScriptException ("Unknown attribute '" +
                                     sName +
                                     "' on element <" +
                                     PLScriptXML.getLocalName (m_aElement) +
                                     ">");
  }
}
