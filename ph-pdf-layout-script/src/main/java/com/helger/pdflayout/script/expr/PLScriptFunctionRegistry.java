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
package com.helger.pdflayout.script.expr;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.NumberFormat;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoField;
import java.time.temporal.ChronoUnit;
import java.time.temporal.Temporal;
import java.util.Currency;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.Nonempty;
import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsHashMap;
import com.helger.collection.commons.CommonsLinkedHashMap;
import com.helger.collection.commons.CommonsTreeSet;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsMap;
import com.helger.collection.commons.ICommonsOrderedMap;
import com.helger.collection.commons.ICommonsSortedSet;
import com.helger.pdflayout.script.PLScriptException;

/**
 * The set of functions available in script expressions. {@link #createWithBuiltIns()} creates a
 * registry with all built-in functions.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public class PLScriptFunctionRegistry
{
  private static final Pattern VALID_NAME = Pattern.compile ("[A-Za-z_][A-Za-z0-9_]*");
  private static final ICommonsOrderedMap <String, ChronoUnit> PLUS_UNITS = new CommonsLinkedHashMap <> ();
  private static final ICommonsOrderedMap <String, ChronoField> FIELDS = new CommonsLinkedHashMap <> ();

  static
  {
    PLUS_UNITS.put ("plusYears", ChronoUnit.YEARS);
    PLUS_UNITS.put ("plusMonths", ChronoUnit.MONTHS);
    PLUS_UNITS.put ("plusWeeks", ChronoUnit.WEEKS);
    PLUS_UNITS.put ("plusDays", ChronoUnit.DAYS);
    PLUS_UNITS.put ("plusHours", ChronoUnit.HOURS);
    PLUS_UNITS.put ("plusMinutes", ChronoUnit.MINUTES);
    PLUS_UNITS.put ("plusSeconds", ChronoUnit.SECONDS);
    FIELDS.put ("year", ChronoField.YEAR);
    FIELDS.put ("month", ChronoField.MONTH_OF_YEAR);
    FIELDS.put ("day", ChronoField.DAY_OF_MONTH);
    FIELDS.put ("dayOfWeek", ChronoField.DAY_OF_WEEK);
    FIELDS.put ("dayOfYear", ChronoField.DAY_OF_YEAR);
    FIELDS.put ("hour", ChronoField.HOUR_OF_DAY);
    FIELDS.put ("minute", ChronoField.MINUTE_OF_HOUR);
    FIELDS.put ("second", ChronoField.SECOND_OF_MINUTE);
  }

  private final ICommonsMap <String, IPLScriptFunction> m_aFunctions = new CommonsHashMap <> ();

  public PLScriptFunctionRegistry ()
  {}

  private static void _checkArgCount (@NonNull final String sName,
                                      @NonNull final List <Object> aArgs,
                                      final int nMin,
                                      final int nMax)
  {
    final int nCount = aArgs.size ();
    if (nCount < nMin || nCount > nMax)
      throw new PLScriptException ("Function '" +
                                   sName +
                                   "' expects " +
                                   (nMin == nMax ? Integer.toString (nMin) : nMin + " to " + nMax) +
                                   " argument(s) but got " +
                                   nCount);
  }

  private static int _getAsInt (@Nullable final Object aValue)
  {
    try
    {
      return PLScriptValues.getAsBigDecimal (aValue).intValueExact ();
    }
    catch (final ArithmeticException ex)
    {
      throw new PLScriptException ("The value '" + PLScriptValues.getAsString (aValue) + "' is not an integer");
    }
  }

  @NonNull
  private static String _getAlphaIndex (final int nIndex)
  {
    // 0 -> a, 25 -> z, 26 -> aa
    final StringBuilder aSB = new StringBuilder ();
    int n = nIndex + 1;
    while (n > 0)
    {
      n--;
      aSB.insert (0, (char) ('a' + n % 26));
      n /= 26;
    }
    return aSB.toString ();
  }

  /**
   * Get a list index as a lower case letter sequence: 0 is "a", 25 is "z", 26 is "aa".
   *
   * @param nIndex
   *        0-based index. Must be &ge; 0.
   * @return The letter sequence. Never <code>null</code>.
   */
  @NonNull
  public static String getAlphaIndex (final int nIndex)
  {
    if (nIndex < 0)
      throw new IllegalArgumentException ("Index must be >= 0: " + nIndex);
    return _getAlphaIndex (nIndex);
  }

  @NonNull
  private static Locale _getLocale (@NonNull final IPLExpressionContext aCtx,
                                    @NonNull final List <Object> aArgs,
                                    final int nIndex)
  {
    if (aArgs.size () > nIndex && aArgs.get (nIndex) != null)
    {
      final String sTag = PLScriptValues.getAsString (aArgs.get (nIndex)).trim ();
      if (!sTag.isEmpty ())
        return Locale.forLanguageTag (sTag);
    }
    return aCtx.getLocale ();
  }

  @NonNull
  private static ZoneId _getZone (@NonNull final IPLExpressionContext aCtx)
  {
    return aCtx.getClock ().getZone ();
  }

  @Nullable
  private static String _getOptString (@NonNull final List <Object> aArgs, final int nIndex)
  {
    return aArgs.size () > nIndex && aArgs.get (nIndex) != null ? PLScriptValues.getAsString (aArgs.get (nIndex)) : null;
  }

  private void _registerBuiltIns ()
  {
    register ("size", (c, a) -> {
      _checkArgCount ("size", a, 1, 1);
      final Object aValue = a.get (0);
      if (aValue == null)
        return BigDecimal.ZERO;
      if (aValue instanceof final CharSequence aCS)
        return BigDecimal.valueOf (aCS.length ());
      if (aValue instanceof final Map <?, ?> aMap)
        return BigDecimal.valueOf (aMap.size ());
      return BigDecimal.valueOf (PLScriptValues.getAsList (aValue).size ());
    });
    register ("empty", (c, a) -> {
      _checkArgCount ("empty", a, 1, 1);
      return Boolean.valueOf (PLScriptValues.isEmpty (a.get (0)));
    });
    register ("default", (c, a) -> {
      _checkArgCount ("default", a, 2, 2);
      final Object aValue = a.get (0);
      return aValue == null || aValue instanceof final CharSequence aCS && aCS.length () == 0 ? a.get (1) : aValue;
    });
    register ("str", (c, a) -> {
      _checkArgCount ("str", a, 1, 1);
      return PLScriptValues.getAsString (a.get (0));
    });
    register ("upper", (c, a) -> {
      _checkArgCount ("upper", a, 1, 1);
      return PLScriptValues.getAsString (a.get (0)).toUpperCase (Locale.ROOT);
    });
    register ("lower", (c, a) -> {
      _checkArgCount ("lower", a, 1, 1);
      return PLScriptValues.getAsString (a.get (0)).toLowerCase (Locale.ROOT);
    });
    register ("trim", (c, a) -> {
      _checkArgCount ("trim", a, 1, 1);
      return PLScriptValues.getAsString (a.get (0)).trim ();
    });
    register ("repeat", (c, a) -> {
      _checkArgCount ("repeat", a, 2, 2);
      final int nCount = _getAsInt (a.get (1));
      if (nCount < 0)
        throw new PLScriptException ("Function 'repeat' requires a count >= 0");
      final String sValue = PLScriptValues.getAsString (a.get (0));
      final StringBuilder aSB = new StringBuilder (sValue.length () * nCount);
      for (int i = 0; i < nCount; ++i)
        aSB.append (sValue);
      return aSB.toString ();
    });
    register ("concat", (c, a) -> {
      final StringBuilder aSB = new StringBuilder ();
      for (final Object aValue : a)
        aSB.append (PLScriptValues.getAsString (aValue));
      return aSB.toString ();
    });
    register ("join", (c, a) -> {
      _checkArgCount ("join", a, 2, 2);
      final String sSep = PLScriptValues.getAsString (a.get (1));
      final StringBuilder aSB = new StringBuilder ();
      for (final Object aValue : PLScriptValues.getAsList (a.get (0)))
      {
        if (aSB.length () > 0)
          aSB.append (sSep);
        aSB.append (PLScriptValues.getAsString (aValue));
      }
      return aSB.toString ();
    });
    register ("contains", (c, a) -> {
      _checkArgCount ("contains", a, 2, 2);
      final Object aContainer = a.get (0);
      final Object aSearch = a.get (1);
      if (aContainer == null)
        return Boolean.FALSE;
      if (aContainer instanceof final Map <?, ?> aMap)
        return Boolean.valueOf (aMap.containsKey (PLScriptValues.getAsString (aSearch)));
      if (PLScriptValues.isList (aContainer))
        return Boolean.valueOf (PLScriptValues.getAsList (aContainer)
                                              .containsAny (x -> PLScriptValues.isEqual (x, aSearch)));
      return Boolean.valueOf (PLScriptValues.getAsString (aContainer).contains (PLScriptValues.getAsString (aSearch)));
    });
    register ("keys", (c, a) -> {
      _checkArgCount ("keys", a, 1, 1);
      final Object aValue = a.get (0);
      if (aValue == null)
        return new CommonsArrayList <> ();
      if (aValue instanceof final Map <?, ?> aMap)
        return new CommonsArrayList <Object> (aMap.keySet ());
      throw new PLScriptException ("Function 'keys' requires a map");
    });
    register ("entries", (c, a) -> {
      _checkArgCount ("entries", a, 1, 1);
      final Object aValue = a.get (0);
      if (aValue == null)
        return new CommonsArrayList <> ();
      if (aValue instanceof final Map <?, ?> aMap)
        return PLScriptValues.getMapEntries (aMap);
      throw new PLScriptException ("Function 'entries' requires a map");
    });
    register ("range", (c, a) -> {
      _checkArgCount ("range", a, 2, 2);
      final int nFrom = _getAsInt (a.get (0));
      final int nTo = _getAsInt (a.get (1));
      final ICommonsList <Object> ret = new CommonsArrayList <> ();
      for (int i = nFrom; i < nTo; ++i)
        ret.add (BigDecimal.valueOf (i));
      return ret;
    });
    register ("sum", (c, a) -> {
      _checkArgCount ("sum", a, 1, 2);
      final String sField = a.size () > 1 ? PLScriptValues.getAsString (a.get (1)) : null;
      BigDecimal ret = BigDecimal.ZERO;
      for (final Object aElement : PLScriptValues.getAsList (a.get (0)))
      {
        final Object aValue = sField == null ? aElement : PLScriptValues.getMember (aElement, sField);
        if (aValue != null)
          ret = ret.add (PLScriptValues.getAsBigDecimal (aValue));
      }
      return ret;
    });
    register ("round", (c, a) -> {
      _checkArgCount ("round", a, 1, 2);
      final int nScale = a.size () > 1 ? _getAsInt (a.get (1)) : 0;
      return PLScriptValues.getAsBigDecimal (a.get (0)).setScale (nScale, RoundingMode.HALF_UP);
    });
    register ("formatNumber", (c, a) -> {
      _checkArgCount ("formatNumber", a, 1, 3);
      if (a.get (0) == null)
        return "";
      final Locale aLocale = _getLocale (c, a, 2);
      final String sPattern = a.size () > 1 && a.get (1) != null ? PLScriptValues.getAsString (a.get (1)) : "";
      final DecimalFormat aFormat;
      if (sPattern.isEmpty ())
      {
        final NumberFormat aNF = NumberFormat.getNumberInstance (aLocale);
        if (!(aNF instanceof DecimalFormat))
          throw new PLScriptException ("The locale '" + aLocale.toLanguageTag () + "' has no decimal number format");
        aFormat = (DecimalFormat) aNF;
      }
      else
        try
        {
          aFormat = new DecimalFormat (sPattern, DecimalFormatSymbols.getInstance (aLocale));
        }
        catch (final IllegalArgumentException ex)
        {
          throw new PLScriptException ("Invalid number pattern '" + sPattern + "'", ex);
        }
      aFormat.setRoundingMode (RoundingMode.HALF_UP);
      return aFormat.format (PLScriptValues.getAsBigDecimal (a.get (0)));
    });
    register ("formatCurrency", (c, a) -> {
      _checkArgCount ("formatCurrency", a, 2, 3);
      if (a.get (0) == null)
        return "";
      final Locale aLocale = _getLocale (c, a, 2);
      final String sCurrency = PLScriptValues.getAsString (a.get (1)).trim ();
      final NumberFormat aFormat = NumberFormat.getCurrencyInstance (aLocale);
      try
      {
        final Currency aCurrency = Currency.getInstance (sCurrency);
        aFormat.setCurrency (aCurrency);
        aFormat.setMinimumFractionDigits (aCurrency.getDefaultFractionDigits ());
        aFormat.setMaximumFractionDigits (aCurrency.getDefaultFractionDigits ());
      }
      catch (final IllegalArgumentException ex)
      {
        throw new PLScriptException ("Unknown ISO 4217 currency code '" + sCurrency + "'");
      }
      aFormat.setRoundingMode (RoundingMode.HALF_UP);
      return aFormat.format (PLScriptValues.getAsBigDecimal (a.get (0)));
    });
    register ("formatPercent", (c, a) -> {
      _checkArgCount ("formatPercent", a, 1, 3);
      if (a.get (0) == null)
        return "";
      final Locale aLocale = _getLocale (c, a, 2);
      final NumberFormat aFormat = NumberFormat.getPercentInstance (aLocale);
      if (a.size () > 1 && a.get (1) != null)
      {
        final int nDigits = _getAsInt (a.get (1));
        aFormat.setMinimumFractionDigits (nDigits);
        aFormat.setMaximumFractionDigits (nDigits);
      }
      aFormat.setRoundingMode (RoundingMode.HALF_UP);
      return aFormat.format (PLScriptValues.getAsBigDecimal (a.get (0)));
    });
    register ("locale", (c, a) -> {
      _checkArgCount ("locale", a, 0, 0);
      return c.getLocale ().toLanguageTag ();
    });
    register ("now", (c, a) -> {
      _checkArgCount ("now", a, 0, 0);
      return ZonedDateTime.now (c.getClock ());
    });
    register ("today", (c, a) -> {
      _checkArgCount ("today", a, 0, 0);
      return LocalDate.now (c.getClock ());
    });
    register ("date", (c, a) -> {
      _checkArgCount ("date", a, 1, 3);
      if (a.size () == 1)
        return PLScriptDateTimes.getAsDate (a.get (0), _getZone (c));
      _checkArgCount ("date", a, 3, 3);
      try
      {
        return LocalDate.of (_getAsInt (a.get (0)), _getAsInt (a.get (1)), _getAsInt (a.get (2)));
      }
      catch (final DateTimeException ex)
      {
        throw new PLScriptException ("Invalid date: " + ex.getMessage (), ex);
      }
    });
    register ("time", (c, a) -> {
      _checkArgCount ("time", a, 1, 3);
      if (a.size () == 1)
        return PLScriptDateTimes.getAsTime (a.get (0), _getZone (c));
      try
      {
        return LocalTime.of (_getAsInt (a.get (0)), _getAsInt (a.get (1)), a.size () > 2 ? _getAsInt (a.get (2)) : 0);
      }
      catch (final DateTimeException ex)
      {
        throw new PLScriptException ("Invalid time: " + ex.getMessage (), ex);
      }
    });
    register ("dateTime", (c, a) -> {
      _checkArgCount ("dateTime", a, 1, 2);
      if (a.size () == 1)
        return PLScriptDateTimes.getAsDateTime (a.get (0), _getZone (c));
      final LocalDate aDate = PLScriptDateTimes.getAsDate (a.get (0), _getZone (c));
      final LocalTime aTime = PLScriptDateTimes.getAsTime (a.get (1), _getZone (c));
      return aDate == null || aTime == null ? null : LocalDateTime.of (aDate, aTime);
    });
    register ("formatDate", (c, a) -> {
      _checkArgCount ("formatDate", a, 1, 3);
      return PLScriptDateTimes.format (PLScriptDateTimes.EKind.DATE, a.get (0), _getOptString (a, 1), _getLocale (c, a, 2), _getZone (c));
    });
    register ("formatTime", (c, a) -> {
      _checkArgCount ("formatTime", a, 1, 3);
      return PLScriptDateTimes.format (PLScriptDateTimes.EKind.TIME, a.get (0), _getOptString (a, 1), _getLocale (c, a, 2), _getZone (c));
    });
    register ("formatDateTime", (c, a) -> {
      _checkArgCount ("formatDateTime", a, 1, 3);
      return PLScriptDateTimes.format (PLScriptDateTimes.EKind.DATE_TIME,
                                       a.get (0),
                                       _getOptString (a, 1),
                                       _getLocale (c, a, 2),
                                       _getZone (c));
    });
    for (final Map.Entry <String, ChronoUnit> aEntry : PLUS_UNITS.entrySet ())
    {
      final String sName = aEntry.getKey ();
      final ChronoUnit eUnit = aEntry.getValue ();
      register (sName, (c, a) -> {
        _checkArgCount (sName, a, 2, 2);
        final Temporal aTemporal = PLScriptDateTimes.getAsTemporal (a.get (0), _getZone (c));
        if (aTemporal == null)
          return null;
        try
        {
          return aTemporal.plus (_getAsInt (a.get (1)), eUnit);
        }
        catch (final DateTimeException ex)
        {
          throw new PLScriptException ("Function '" + sName + "' cannot be applied to '" + aTemporal + "'", ex);
        }
      });
    }
    for (final Map.Entry <String, ChronoField> aEntry : FIELDS.entrySet ())
    {
      final String sName = aEntry.getKey ();
      final ChronoField eField = aEntry.getValue ();
      register (sName, (c, a) -> {
        _checkArgCount (sName, a, 1, 1);
        final Temporal aTemporal = PLScriptDateTimes.getAsTemporal (a.get (0), _getZone (c));
        if (aTemporal == null)
          return null;
        try
        {
          return BigDecimal.valueOf (aTemporal.get (eField));
        }
        catch (final DateTimeException ex)
        {
          throw new PLScriptException ("Function '" + sName + "' cannot be applied to '" + aTemporal + "'", ex);
        }
      });
    }
    register ("daysBetween", (c, a) -> {
      _checkArgCount ("daysBetween", a, 2, 2);
      final LocalDate aFrom = PLScriptDateTimes.getAsDate (a.get (0), _getZone (c));
      final LocalDate aTo = PLScriptDateTimes.getAsDate (a.get (1), _getZone (c));
      if (aFrom == null || aTo == null)
        return null;
      return BigDecimal.valueOf (ChronoUnit.DAYS.between (aFrom, aTo));
    });
    register ("alpha", (c, a) -> {
      _checkArgCount ("alpha", a, 1, 1);
      final int nIndex = _getAsInt (a.get (0));
      if (nIndex < 0)
        throw new PLScriptException ("Function 'alpha' requires an index >= 0");
      return _getAlphaIndex (nIndex);
    });
    register ("raw", (c, a) -> {
      _checkArgCount ("raw", a, 1, 1);
      return new PLRawMarkup (PLScriptValues.getAsString (a.get (0)));
    });
  }

  /**
   * Register a function. An existing function with the same name is replaced.
   *
   * @param sName
   *        The function name. Must be a valid expression name.
   * @param aFunction
   *        The function. May not be <code>null</code>.
   * @return this for chaining
   */
  @NonNull
  public final PLScriptFunctionRegistry register (@NonNull @Nonempty final String sName,
                                                  @NonNull final IPLScriptFunction aFunction)
  {
    ValueEnforcer.notEmpty (sName, "Name");
    if (!VALID_NAME.matcher (sName).matches ())
      throw new IllegalArgumentException ("Invalid function name '" + sName + "'");
    ValueEnforcer.notNull (aFunction, "Function");
    m_aFunctions.put (sName, aFunction);
    return this;
  }

  @Nullable
  public IPLScriptFunction getFunction (@Nullable final String sName)
  {
    return m_aFunctions.get (sName);
  }

  @NonNull
  @ReturnsMutableCopy
  public ICommonsSortedSet <String> getAllFunctionNames ()
  {
    return new CommonsTreeSet <> (m_aFunctions.keySet ());
  }

  @NonNull
  @ReturnsMutableCopy
  public PLScriptFunctionRegistry getClone ()
  {
    final PLScriptFunctionRegistry ret = new PLScriptFunctionRegistry ();
    ret.m_aFunctions.putAll (m_aFunctions);
    return ret;
  }

  /**
   * @return A new registry containing all built-in functions. Never <code>null</code>.
   */
  @NonNull
  @ReturnsMutableCopy
  public static PLScriptFunctionRegistry createWithBuiltIns ()
  {
    final PLScriptFunctionRegistry ret = new PLScriptFunctionRegistry ();
    ret._registerBuiltIns ();
    return ret;
  }
}
