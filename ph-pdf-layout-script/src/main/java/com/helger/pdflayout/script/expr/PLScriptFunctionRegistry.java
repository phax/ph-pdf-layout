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
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.Nonempty;
import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsHashMap;
import com.helger.collection.commons.CommonsHashSet;
import com.helger.collection.commons.CommonsLinkedHashMap;
import com.helger.collection.commons.CommonsTreeSet;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsMap;
import com.helger.collection.commons.ICommonsOrderedMap;
import com.helger.collection.commons.ICommonsSet;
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
  /** The rounding mode of <code>round</code> and <code>roundTo</code> without explicit mode */
  public static final RoundingMode DEFAULT_ROUNDING_MODE = RoundingMode.HALF_UP;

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

  /**
   * The names of the built-in functions, created once. A holder class, so that the built-ins are
   * created after the static fields they use.
   */
  private static final class BuiltInNamesHolder
  {
    static final ICommonsSet <String> NAMES = new CommonsHashSet <> (createWithBuiltIns ().m_aFunctions.keySet ());
  }

  private final ICommonsMap <String, IPLScriptFunction> m_aFunctions = new CommonsHashMap <> ();
  /** The built-in functions of this registry, which cannot be replaced */
  private final ICommonsSet <String> m_aBuiltInNames = new CommonsHashSet <> ();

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

  /**
   * Get a rounding mode by name. The names of {@link RoundingMode} are accepted case insensitive,
   * with '-' or '_' as separator, e.g. <code>half-up</code> or <code>HALF_EVEN</code>.
   *
   * @param sName
   *        The name. <code>null</code> or empty means {@link #DEFAULT_ROUNDING_MODE}.
   * @return The rounding mode. Never <code>null</code>.
   * @throws PLScriptException
   *         if the name is unknown
   */
  @NonNull
  public static RoundingMode getRoundingMode (@Nullable final String sName)
  {
    if (sName == null || sName.trim ().isEmpty ())
      return DEFAULT_ROUNDING_MODE;
    final String sNormalized = sName.trim ().replace ('-', '_').toUpperCase (Locale.ROOT);
    for (final RoundingMode e : RoundingMode.values ())
      if (e != RoundingMode.UNNECESSARY && e.name ().equals (sNormalized))
        return e;
    throw new PLScriptException ("Unknown rounding mode '" +
                                 sName +
                                 "' - use one of half-up, half-down, half-even, up, down, ceiling or floor");
  }

  /**
   * Get a string index for substring, padding etc. Negative values count from the end, and the
   * result is limited to the range 0 to the length.
   */
  private static int _getStringIndex (@Nullable final Object aValue, final int nLength)
  {
    int ret = _getAsInt (aValue);
    if (ret < 0)
      ret += nLength;
    return Math.max (0, Math.min (ret, nLength));
  }

  @NonNull
  /**
   * A character sequence that checks the maximum duration of the evaluation while a regular
   * expression reads it, as the matching can take very long for some expressions.
   */
  private static final class DurationCheckingCharSequence implements CharSequence
  {
    private final String m_sValue;
    private final IPLExpressionContext m_aCtx;
    private int m_nReads;

    DurationCheckingCharSequence (@NonNull final String sValue, @NonNull final IPLExpressionContext aCtx)
    {
      m_sValue = sValue;
      m_aCtx = aCtx;
    }

    public int length ()
    {
      return m_sValue.length ();
    }

    public char charAt (final int nIndex)
    {
      if ((++m_nReads & 0xfff) == 0)
        m_aCtx.checkDuration ();
      return m_sValue.charAt (nIndex);
    }

    public CharSequence subSequence (final int nStart, final int nEnd)
    {
      return m_sValue.subSequence (nStart, nEnd);
    }

    @Override
    public String toString ()
    {
      return m_sValue;
    }
  }

  /**
   * The length of a replacement after the references to groups are expanded, like
   * {@link Matcher#appendReplacement(StringBuilder, String)} does: <code>$n</code>,
   * <code>${name}</code> and <code>\\x</code>. Invalid references are counted as text;
   * <code>appendReplacement</code> rejects them afterwards.
   */
  private static long _getReplacementLength (@NonNull final Matcher aMatcher, @NonNull final String sReplacement)
  {
    long ret = 0;
    final int nLen = sReplacement.length ();
    int i = 0;
    while (i < nLen)
    {
      final char c = sReplacement.charAt (i);
      if (c == '\\' && i + 1 < nLen)
      {
        ret++;
        i += 2;
      }
      else
        if (c == '$' && i + 1 < nLen)
        {
          final char cNext = sReplacement.charAt (i + 1);
          if (cNext == '{')
          {
            final int nEnd = sReplacement.indexOf ('}', i + 2);
            if (nEnd < 0)
              return ret + nLen - i;
            try
            {
              final String sGroup = aMatcher.group (sReplacement.substring (i + 2, nEnd));
              ret += sGroup == null ? 0 : sGroup.length ();
            }
            catch (final IllegalArgumentException ex)
            {
              // Unknown group name - rejected by appendReplacement
              return ret + nLen - i;
            }
            i = nEnd + 1;
          }
          else
            if (cNext >= '0' && cNext <= '9')
            {
              // The longest group number that exists, like Matcher does
              int nGroup = cNext - '0';
              int j = i + 2;
              while (j < nLen && sReplacement.charAt (j) >= '0' && sReplacement.charAt (j) <= '9')
              {
                final int nNew = nGroup * 10 + (sReplacement.charAt (j) - '0');
                if (nNew > aMatcher.groupCount ())
                  break;
                nGroup = nNew;
                j++;
              }
              if (nGroup > aMatcher.groupCount ())
                return ret + nLen - i;
              final String sGroup = aMatcher.group (nGroup);
              ret += sGroup == null ? 0 : sGroup.length ();
              i = j;
            }
            else
            {
              ret++;
              i++;
            }
        }
        else
        {
          ret++;
          i++;
        }
    }
    return ret;
  }

  @NonNull
  private static PLScriptException _getRegexTooComplex (@NonNull final String sFunction, @NonNull final StackOverflowError ex)
  {
    return new PLScriptException ("Function '" + sFunction + "': the value is too long for the regular expression", ex);
  }

  private static Pattern _getRegex (@NonNull final String sFunction, @NonNull final String sRegex)
  {
    try
    {
      return Pattern.compile (sRegex);
    }
    catch (final PatternSyntaxException ex)
    {
      throw new PLScriptException ("Function '" + sFunction + "': invalid regular expression '" + sRegex + "'", ex);
    }
  }

  @NonNull
  private static String _pad (@NonNull final IPLExpressionContext aCtx,
                              @NonNull final List <Object> aArgs,
                              final boolean bLeft)
  {
    final String sName = bLeft ? "padLeft" : "padRight";
    _checkArgCount (sName, aArgs, 2, 3);
    final String sValue = PLScriptValues.getAsString (aArgs.get (0));
    final int nLength = _getAsInt (aArgs.get (1));
    final String sPad = aArgs.size () > 2 ? PLScriptValues.getAsString (aArgs.get (2)) : " ";
    if (sPad.length () != 1)
      throw new PLScriptException ("Function '" + sName + "' requires a single padding character");
    if (sValue.length () >= nLength)
      return sValue;
    PLScriptValues.checkStringLength (aCtx, nLength);
    final String sPadding = sPad.repeat (nLength - sValue.length ());
    return bLeft ? sPadding + sValue : sValue + sPadding;
  }

  /**
   * Get the minimum or maximum of the arguments, or of the elements of a single list argument.
   * <code>null</code> values are ignored.
   */
  @Nullable
  private static Object _getMinMax (@NonNull final List <Object> aArgs, final boolean bMin)
  {
    final List <Object> aValues = aArgs.size () == 1 && PLScriptValues.isList (aArgs.get (0)) ? PLScriptValues.getAsList (aArgs.get (0))
                                                                                             : aArgs;
    BigDecimal ret = null;
    for (final Object aValue : aValues)
      if (aValue != null)
      {
        final BigDecimal aBD = PLScriptValues.getAsBigDecimal (aValue);
        if (ret == null || (bMin ? aBD.compareTo (ret) < 0 : aBD.compareTo (ret) > 0))
          ret = aBD;
      }
    return ret;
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
      final String ret = PLScriptValues.getAsString (a.get (0));
      PLScriptValues.checkStringLength (c, ret.length ());
      return ret;
    });
    register ("upper", (c, a) -> {
      _checkArgCount ("upper", a, 1, 1);
      return PLScriptValues.getAsString (a.get (0)).toUpperCase (Locale.ROOT);
    });
    register ("lower", (c, a) -> {
      _checkArgCount ("lower", a, 1, 1);
      return PLScriptValues.getAsString (a.get (0)).toLowerCase (Locale.ROOT);
    });
    register ("capitalize", (c, a) -> {
      _checkArgCount ("capitalize", a, 1, 1);
      final String sValue = PLScriptValues.getAsString (a.get (0));
      return sValue.isEmpty () ? sValue : sValue.substring (0, 1).toUpperCase (Locale.ROOT) + sValue.substring (1);
    });
    register ("substring", (c, a) -> {
      _checkArgCount ("substring", a, 2, 3);
      final String sValue = PLScriptValues.getAsString (a.get (0));
      final int nStart = _getStringIndex (a.get (1), sValue.length ());
      final int nEnd = a.size () > 2 && a.get (2) != null ? _getStringIndex (a.get (2), sValue.length ()) : sValue.length ();
      return nStart >= nEnd ? "" : sValue.substring (nStart, nEnd);
    });
    register ("indexOf", (c, a) -> {
      _checkArgCount ("indexOf", a, 2, 2);
      return BigDecimal.valueOf (PLScriptValues.getAsString (a.get (0)).indexOf (PLScriptValues.getAsString (a.get (1))));
    });
    register ("lastIndexOf", (c, a) -> {
      _checkArgCount ("lastIndexOf", a, 2, 2);
      return BigDecimal.valueOf (PLScriptValues.getAsString (a.get (0))
                                               .lastIndexOf (PLScriptValues.getAsString (a.get (1))));
    });
    register ("startsWith", (c, a) -> {
      _checkArgCount ("startsWith", a, 2, 2);
      return Boolean.valueOf (PLScriptValues.getAsString (a.get (0)).startsWith (PLScriptValues.getAsString (a.get (1))));
    });
    register ("endsWith", (c, a) -> {
      _checkArgCount ("endsWith", a, 2, 2);
      return Boolean.valueOf (PLScriptValues.getAsString (a.get (0)).endsWith (PLScriptValues.getAsString (a.get (1))));
    });
    register ("replace", (c, a) -> {
      _checkArgCount ("replace", a, 3, 3);
      final String sSearch = PLScriptValues.getAsString (a.get (1));
      if (sSearch.isEmpty ())
        throw new PLScriptException ("Function 'replace' requires a non-empty search text");
      final String sValue = PLScriptValues.getAsString (a.get (0));
      final String sReplacement = PLScriptValues.getAsString (a.get (2));
      if (sReplacement.length () > sSearch.length ())
      {
        // Check the length of the result before it is created
        long nCount = 0;
        for (int nIndex = sValue.indexOf (sSearch); nIndex >= 0; nIndex = sValue.indexOf (sSearch, nIndex + sSearch.length ()))
          nCount++;
        PLScriptValues.checkStringLength (c, sValue.length () + nCount * (sReplacement.length () - sSearch.length ()));
      }
      return sValue.replace (sSearch, sReplacement);
    });
    register ("replaceRegex", (c, a) -> {
      _checkArgCount ("replaceRegex", a, 3, 3);
      final Pattern aPattern = _getRegex ("replaceRegex", PLScriptValues.getAsString (a.get (1)));
      final String sReplacement = PLScriptValues.getAsString (a.get (2));
      try
      {
        final Matcher aMatcher = aPattern.matcher (new DurationCheckingCharSequence (PLScriptValues.getAsString (a.get (0)), c));
        final StringBuilder aSB = new StringBuilder ();
        int nLastEnd = 0;
        while (aMatcher.find ())
        {
          // Check the exact length before the groups are expanded
          PLScriptValues.checkStringLength (c,
                                            (long) aSB.length () +
                                               (aMatcher.start () - nLastEnd) +
                                               _getReplacementLength (aMatcher, sReplacement));
          aMatcher.appendReplacement (aSB, sReplacement);
          nLastEnd = aMatcher.end ();
        }
        aMatcher.appendTail (aSB);
        PLScriptValues.checkStringLength (c, aSB.length ());
        return aSB.toString ();
      }
      catch (final StackOverflowError ex)
      {
        throw _getRegexTooComplex ("replaceRegex", ex);
      }
      catch (final IllegalArgumentException | IndexOutOfBoundsException ex)
      {
        throw new PLScriptException ("Function 'replaceRegex': invalid replacement '" +
                                     PLScriptValues.getAsString (a.get (2)) +
                                     "'",
                                     ex);
      }
    });
    register ("matches", (c, a) -> {
      _checkArgCount ("matches", a, 2, 2);
      final Pattern aPattern = _getRegex ("matches", PLScriptValues.getAsString (a.get (1)));
      try
      {
        return Boolean.valueOf (aPattern.matcher (new DurationCheckingCharSequence (PLScriptValues.getAsString (a.get (0)), c))
                                        .matches ());
      }
      catch (final StackOverflowError ex)
      {
        throw _getRegexTooComplex ("matches", ex);
      }
    });
    register ("split", (c, a) -> {
      _checkArgCount ("split", a, 2, 2);
      final String sValue = PLScriptValues.getAsString (a.get (0));
      final String sSep = PLScriptValues.getAsString (a.get (1));
      if (sSep.isEmpty ())
        throw new PLScriptException ("Function 'split' requires a non-empty separator");
      final ICommonsList <Object> ret = new CommonsArrayList <> ();
      if (!sValue.isEmpty ())
      {
        int nStart = 0;
        int nIndex;
        while ((nIndex = sValue.indexOf (sSep, nStart)) >= 0)
        {
          PLScriptValues.checkListSize (c, ret.size () + 1L);
          ret.add (sValue.substring (nStart, nIndex));
          nStart = nIndex + sSep.length ();
          if ((ret.size () & 0xfff) == 0)
            c.checkDuration ();
        }
        PLScriptValues.checkListSize (c, ret.size () + 1L);
        ret.add (sValue.substring (nStart));
      }
      return ret;
    });
    register ("padLeft", (c, a) -> _pad (c, a, true));
    register ("padRight", (c, a) -> _pad (c, a, false));
    register ("truncate", (c, a) -> {
      _checkArgCount ("truncate", a, 2, 3);
      final String sValue = PLScriptValues.getAsString (a.get (0));
      final int nMax = _getAsInt (a.get (1));
      final String sSuffix = a.size () > 2 ? PLScriptValues.getAsString (a.get (2)) : "…";
      if (nMax < sSuffix.length ())
        throw new PLScriptException ("Function 'truncate' requires a maximum length >= the length of the suffix");
      if (sValue.length () <= nMax)
        return sValue;
      return sValue.substring (0, nMax - sSuffix.length ()) + sSuffix;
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
      PLScriptValues.checkStringLength (c, (long) sValue.length () * nCount);
      // Returns immediately for an empty string
      return sValue.repeat (nCount);
    });
    register ("concat", (c, a) -> {
      final StringBuilder aSB = new StringBuilder ();
      for (final Object aValue : a)
      {
        final String sValue = PLScriptValues.getAsString (aValue);
        PLScriptValues.checkStringLength (c, (long) aSB.length () + sValue.length ());
        aSB.append (sValue);
      }
      return aSB.toString ();
    });
    register ("join", (c, a) -> {
      _checkArgCount ("join", a, 2, 2);
      final String sSep = PLScriptValues.getAsString (a.get (1));
      final StringBuilder aSB = new StringBuilder ();
      boolean bFirst = true;
      for (final Object aValue : PLScriptValues.getAsList (a.get (0)))
      {
        final String sValue = PLScriptValues.getAsString (aValue);
        final String sPrefix = bFirst ? "" : sSep;
        PLScriptValues.checkStringLength (c, (long) aSB.length () + sPrefix.length () + sValue.length ());
        aSB.append (sPrefix).append (sValue);
        bFirst = false;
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
    register ("flatten", (c, a) -> {
      _checkArgCount ("flatten", a, 1, 1);
      final ICommonsList <Object> ret = new CommonsArrayList <> ();
      for (final Object aElement : PLScriptValues.getAsList (a.get (0)))
        if (PLScriptValues.isList (aElement))
        {
          final ICommonsList <Object> aList = PLScriptValues.getAsList (aElement);
          PLScriptValues.checkListSize (c, (long) ret.size () + aList.size ());
          ret.addAll (aList);
        }
        else
          if (aElement != null)
          {
            PLScriptValues.checkListSize (c, ret.size () + 1L);
            ret.add (aElement);
          }
      return ret;
    });
    register ("keys", (c, a) -> {
      _checkArgCount ("keys", a, 1, 1);
      final Object aValue = a.get (0);
      if (aValue == null)
        return new CommonsArrayList <> ();
      if (aValue instanceof final Map <?, ?> aMap)
      {
        PLScriptValues.checkListSize (c, aMap.size ());
        return new CommonsArrayList <Object> (aMap.keySet ());
      }
      throw new PLScriptException ("Function 'keys' requires a map");
    });
    register ("entries", (c, a) -> {
      _checkArgCount ("entries", a, 1, 1);
      final Object aValue = a.get (0);
      if (aValue == null)
        return new CommonsArrayList <> ();
      if (aValue instanceof final Map <?, ?> aMap)
      {
        PLScriptValues.checkListSize (c, aMap.size ());
        return PLScriptValues.getMapEntries (aMap);
      }
      throw new PLScriptException ("Function 'entries' requires a map");
    });
    register ("range", (c, a) -> {
      _checkArgCount ("range", a, 2, 2);
      final int nFrom = _getAsInt (a.get (0));
      final int nTo = _getAsInt (a.get (1));
      PLScriptValues.checkListSize (c, (long) nTo - nFrom);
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
      _checkArgCount ("round", a, 1, 3);
      if (a.get (0) == null)
        return null;
      final int nScale = a.size () > 1 && a.get (1) != null ? _getAsInt (a.get (1)) : 0;
      if (Math.abs ((long) nScale) > PLScriptValues.MAX_NUMBER_DIGITS)
        throw new PLScriptException ("The scale must be between -" +
                                     PLScriptValues.MAX_NUMBER_DIGITS +
                                     " and " +
                                     PLScriptValues.MAX_NUMBER_DIGITS);
      return PLScriptValues.getAsBigDecimal (a.get (0)).setScale (nScale, getRoundingMode (_getOptString (a, 2)));
    });
    register ("roundTo", (c, a) -> {
      _checkArgCount ("roundTo", a, 2, 3);
      if (a.get (0) == null)
        return null;
      final BigDecimal aIncrement = PLScriptValues.getAsBigDecimal (a.get (1));
      if (aIncrement.signum () <= 0)
        throw new PLScriptException ("Function 'roundTo' requires an increment > 0");
      // Round the number of increments, and keep the scale of the increment
      final BigDecimal aCount = PLScriptValues.getAsBigDecimal (a.get (0))
                                              .divide (aIncrement, PLScriptValues.MATH_CONTEXT)
                                              .setScale (0, getRoundingMode (_getOptString (a, 2)));
      return aCount.multiply (aIncrement).setScale (Math.max (aIncrement.scale (), 0), RoundingMode.UNNECESSARY);
    });
    register ("floor", (c, a) -> {
      _checkArgCount ("floor", a, 1, 2);
      if (a.get (0) == null)
        return null;
      final int nScale = a.size () > 1 && a.get (1) != null ? _getAsInt (a.get (1)) : 0;
      if (Math.abs ((long) nScale) > PLScriptValues.MAX_NUMBER_DIGITS)
        throw new PLScriptException ("The scale must be between -" +
                                     PLScriptValues.MAX_NUMBER_DIGITS +
                                     " and " +
                                     PLScriptValues.MAX_NUMBER_DIGITS);
      return PLScriptValues.getAsBigDecimal (a.get (0)).setScale (nScale, RoundingMode.FLOOR);
    });
    register ("ceil", (c, a) -> {
      _checkArgCount ("ceil", a, 1, 2);
      if (a.get (0) == null)
        return null;
      final int nScale = a.size () > 1 && a.get (1) != null ? _getAsInt (a.get (1)) : 0;
      if (Math.abs ((long) nScale) > PLScriptValues.MAX_NUMBER_DIGITS)
        throw new PLScriptException ("The scale must be between -" +
                                     PLScriptValues.MAX_NUMBER_DIGITS +
                                     " and " +
                                     PLScriptValues.MAX_NUMBER_DIGITS);
      return PLScriptValues.getAsBigDecimal (a.get (0)).setScale (nScale, RoundingMode.CEILING);
    });
    register ("abs", (c, a) -> {
      _checkArgCount ("abs", a, 1, 1);
      return a.get (0) == null ? null : PLScriptValues.getAsBigDecimal (a.get (0)).abs ();
    });
    register ("min", (c, a) -> {
      if (a.isEmpty ())
        throw new PLScriptException ("Function 'min' expects at least 1 argument");
      return _getMinMax (a, true);
    });
    register ("max", (c, a) -> {
      if (a.isEmpty ())
        throw new PLScriptException ("Function 'max' expects at least 1 argument");
      return _getMinMax (a, false);
    });
    register ("pow", (c, a) -> {
      _checkArgCount ("pow", a, 2, 2);
      if (a.get (0) == null)
        return null;
      final int nExponent = _getAsInt (a.get (1));
      if (nExponent < -999 || nExponent > 999)
        throw new PLScriptException ("Function 'pow' requires an exponent between -999 and 999");
      return PLScriptValues.getAsBigDecimal (a.get (0)).pow (nExponent, PLScriptValues.MATH_CONTEXT);
    });
    register ("sqrt", (c, a) -> {
      _checkArgCount ("sqrt", a, 1, 1);
      if (a.get (0) == null)
        return null;
      final BigDecimal aValue = PLScriptValues.getAsBigDecimal (a.get (0));
      if (aValue.signum () < 0)
        throw new PLScriptException ("Function 'sqrt' requires a number >= 0");
      return aValue.sqrt (PLScriptValues.MATH_CONTEXT).stripTrailingZeros ();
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
      // A pattern can require any number of digits
      if (aFormat.getMinimumIntegerDigits () > PLScriptValues.MAX_NUMBER_DIGITS ||
          aFormat.getMinimumFractionDigits () > PLScriptValues.MAX_NUMBER_DIGITS)
        throw new PLScriptException ("The number pattern '" +
                                     sPattern.substring (0, Math.min (sPattern.length (), 40)) +
                                     "' requires more than " +
                                     PLScriptValues.MAX_NUMBER_DIGITS +
                                     " digits");
      aFormat.setRoundingMode (RoundingMode.HALF_UP);
      final String ret = aFormat.format (PLScriptValues.getAsBigDecimal (a.get (0)));
      PLScriptValues.checkStringLength (c, ret.length ());
      return ret;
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
        if (nDigits < 0 || nDigits > PLScriptValues.MAX_NUMBER_DIGITS)
          throw new PLScriptException ("Function 'formatPercent' requires a number of fraction digits between 0 and " +
                                       PLScriptValues.MAX_NUMBER_DIGITS);
        aFormat.setMinimumFractionDigits (nDigits);
        aFormat.setMaximumFractionDigits (nDigits);
      }
      aFormat.setRoundingMode (RoundingMode.HALF_UP);
      final String ret = aFormat.format (PLScriptValues.getAsBigDecimal (a.get (0)));
      PLScriptValues.checkStringLength (c, ret.length ());
      return ret;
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
    register ("escapeMarkup", (c, a) -> {
      _checkArgCount ("escapeMarkup", a, 1, 1);
      final String sValue = PLScriptValues.getAsString (a.get (0));
      PLScriptValues.checkStringLength (c, PLRawMarkup.getEscapedMarkupLength (sValue));
      return PLRawMarkup.escapeMarkup (sValue);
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
    if (m_aBuiltInNames.contains (sName))
      throw new IllegalArgumentException ("The built-in function '" + sName + "' cannot be replaced");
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
    ret.m_aBuiltInNames.addAll (m_aBuiltInNames);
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
    // From now on the built-in functions cannot be replaced
    ret.m_aBuiltInNames.addAll (ret.m_aFunctions.keySet ());
    return ret;
  }

  /**
   * @param sName
   *        The function name. May be <code>null</code>.
   * @return <code>true</code> if a built-in function has this name.
   */
  public static boolean isBuiltInFunction (@Nullable final String sName)
  {
    return sName != null && BuiltInNamesHolder.NAMES.contains (sName);
  }
}
