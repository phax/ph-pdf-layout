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

import java.lang.reflect.Array;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.Immutable;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsLinkedHashMap;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsOrderedMap;
import com.helger.pdflayout.script.PLScriptException;

/**
 * Value semantics of the script language: type tests, conversions, truthiness, comparison and
 * navigation.
 *
 * @author Philip Helger
 */
@Immutable
public final class PLScriptValues
{
  /** The precision of all calculations with decimal numbers */
  public static final MathContext MATH_CONTEXT = MathContext.DECIMAL64;
  /**
   * The maximum number of digits of a number and the maximum absolute value of its exponent. Larger
   * numbers are rejected, as operations on them can take very long.
   */
  public static final int MAX_NUMBER_DIGITS = 1000;
  /**
   * The maximum length of the string of a list or map. The configured maximum string length is
   * checked where the string is used, e.g. in templates and in <code>str()</code>; this fixed
   * maximum prevents the exponential growth of lists that contain the same list several times.
   */
  public static final int MAX_SERIALIZED_LENGTH = IPLExpressionContext.DEFAULT_MAX_STRING_LENGTH;

  private PLScriptValues ()
  {}

  public static boolean isNumber (@Nullable final Object aValue)
  {
    return aValue instanceof Number;
  }

  public static boolean isList (@Nullable final Object aValue)
  {
    return aValue instanceof Iterable <?> && !(aValue instanceof Map <?, ?>) ||
           aValue != null && aValue.getClass ().isArray ();
  }

  public static boolean isMap (@Nullable final Object aValue)
  {
    return aValue instanceof Map <?, ?>;
  }

  @NonNull
  private static String _getShortened (@NonNull final String sValue)
  {
    return sValue.length () <= 40 ? sValue : sValue.substring (0, 40) + "...";
  }

  /**
   * Check that a number is not too large: at most {@link #MAX_NUMBER_DIGITS} digits and an
   * exponent of at most {@link #MAX_NUMBER_DIGITS}.
   *
   * @param aValue
   *        The number to check. May not be <code>null</code>.
   * @return The number. Never <code>null</code>.
   * @throws PLScriptException
   *         if the number is too large
   */
  @NonNull
  public static BigDecimal checkNumber (@NonNull final BigDecimal aValue)
  {
    if (Math.abs ((long) aValue.scale ()) > MAX_NUMBER_DIGITS || aValue.precision () > MAX_NUMBER_DIGITS)
      throw new PLScriptException ("The number '" +
                                   _getShortened (aValue.toString ()) +
                                   "' has more than " +
                                   MAX_NUMBER_DIGITS +
                                   " digits or an exponent beyond " +
                                   MAX_NUMBER_DIGITS);
    return aValue;
  }

  /**
   * Check the length of a string before it is created.
   *
   * @param aCtx
   *        The context with the maximum length. May not be <code>null</code>.
   * @param nLength
   *        The length of the string to create.
   * @throws PLScriptException
   *         if the string would be longer than the maximum
   */
  public static void checkStringLength (@NonNull final IPLExpressionContext aCtx, final long nLength)
  {
    if (nLength > aCtx.getMaxStringLength ())
      throw new PLScriptException ("The result would be longer than the maximum string length of " +
                                   aCtx.getMaxStringLength () +
                                   " characters");
  }

  /**
   * Check the size of a list before it is created.
   *
   * @param aCtx
   *        The context with the maximum size. May not be <code>null</code>.
   * @param nSize
   *        The size of the list to create.
   * @throws PLScriptException
   *         if the list would be larger than the maximum
   */
  public static void checkListSize (@NonNull final IPLExpressionContext aCtx, final long nSize)
  {
    if (nSize > aCtx.getMaxListSize ())
      throw new PLScriptException ("The result would have more than the maximum of " +
                                   aCtx.getMaxListSize () +
                                   " list elements");
  }

  /**
   * Convert a value to a {@link BigDecimal}.
   *
   * @param aValue
   *        The value to convert. Must be a number or a string containing a number.
   * @return The number. Never <code>null</code>.
   * @throws PLScriptException
   *         if the value is not a number
   */
  @NonNull
  public static BigDecimal getAsBigDecimal (@Nullable final Object aValue)
  {
    if (aValue instanceof final BigDecimal aBD)
      return checkNumber (aBD);
    if (aValue instanceof final BigInteger aBI)
      return checkNumber (new BigDecimal (aBI));
    if (aValue instanceof final Double aDouble)
      return _fromDouble (aDouble.doubleValue ());
    if (aValue instanceof final Float aFloat)
      return _fromDouble (aFloat.doubleValue ());
    if (aValue instanceof final Number aNumber)
      return BigDecimal.valueOf (aNumber.longValue ());
    if (aValue instanceof final CharSequence aCS)
    {
      final String sValue = aCS.toString ().trim ();
      final BigDecimal aBD;
      try
      {
        aBD = new BigDecimal (sValue);
      }
      catch (final NumberFormatException ex)
      {
        throw new PLScriptException ("The string '" + _getShortened (sValue) + "' is not a number");
      }
      return checkNumber (aBD);
    }
    throw new PLScriptException ("The value '" + getAsString (aValue) + "' is not a number");
  }

  @NonNull
  private static BigDecimal _fromDouble (final double dValue)
  {
    if (Double.isNaN (dValue) || Double.isInfinite (dValue))
      throw new PLScriptException ("The number " + dValue + " cannot be used in a script");
    return BigDecimal.valueOf (dValue);
  }

  /**
   * Get the display string of a value. <code>null</code> becomes the empty string.
   *
   * @param aValue
   *        The value. May be <code>null</code>.
   * @return The string representation. Never <code>null</code>.
   */
  @NonNull
  public static String getAsString (@Nullable final Object aValue)
  {
    if (aValue == null)
      return "";
    if (aValue instanceof final String sValue)
      return sValue;
    if (aValue instanceof final BigDecimal aBD)
      return checkNumber (aBD).toPlainString ();
    if (aValue instanceof final BigInteger aBI)
      return checkNumber (new BigDecimal (aBI)).toPlainString ();
    if (aValue instanceof Double || aValue instanceof Float)
      return getAsBigDecimal (aValue).stripTrailingZeros ().toPlainString ();
    if (isList (aValue) || aValue instanceof Map <?, ?>)
    {
      final StringBuilder aSB = new StringBuilder ();
      _appendRecursive (aSB, aValue);
      return aSB.toString ();
    }
    return aValue.toString ();
  }

  private static void _checkSerializedLength (@NonNull final StringBuilder aSB)
  {
    if (aSB.length () > MAX_SERIALIZED_LENGTH)
      throw new PLScriptException ("The string of the value would be longer than " +
                                   MAX_SERIALIZED_LENGTH +
                                   " characters");
  }

  /**
   * Append the string of a value. Lists and maps are converted recursively, so the length is
   * checked while appending: lists that contain the same list several times can grow
   * exponentially.
   */
  private static void _appendRecursive (@NonNull final StringBuilder aSB, @Nullable final Object aValue)
  {
    if (isList (aValue))
    {
      aSB.append ('[');
      boolean bFirst = true;
      for (final Object aElement : getAsList (aValue))
      {
        if (!bFirst)
          aSB.append (", ");
        _appendRecursive (aSB, aElement);
        _checkSerializedLength (aSB);
        bFirst = false;
      }
      aSB.append (']');
    }
    else
      if (aValue instanceof final Map <?, ?> aMap)
      {
        // The same format as java.util.AbstractMap
        aSB.append ('{');
        boolean bFirst = true;
        for (final Map.Entry <?, ?> aEntry : aMap.entrySet ())
        {
          if (!bFirst)
            aSB.append (", ");
          _appendRecursive (aSB, aEntry.getKey ());
          aSB.append ('=');
          _appendRecursive (aSB, aEntry.getValue ());
          _checkSerializedLength (aSB);
          bFirst = false;
        }
        aSB.append ('}');
      }
      else
        aSB.append (getAsString (aValue));
    _checkSerializedLength (aSB);
  }

  /**
   * Convert a list-like value to a list.
   *
   * @param aValue
   *        The value. <code>null</code> gives an empty list.
   * @return A new list. Never <code>null</code>.
   * @throws PLScriptException
   *         if the value is not a list
   */
  @NonNull
  public static ICommonsList <Object> getAsList (@Nullable final Object aValue)
  {
    final ICommonsList <Object> ret = new CommonsArrayList <> ();
    if (aValue == null)
      return ret;
    if (aValue instanceof final Collection <?> aCollection)
      ret.addAll (aCollection);
    else
      if (aValue instanceof final Iterable <?> aIterable && !(aValue instanceof Map <?, ?>))
      {
        for (final Object aElement : aIterable)
          ret.add (aElement);
      }
      else
        if (aValue.getClass ().isArray ())
        {
          final int nLength = Array.getLength (aValue);
          for (int i = 0; i < nLength; ++i)
            ret.add (Array.get (aValue, i));
        }
        else
          throw new PLScriptException ("The value '" + getAsString (aValue) + "' is not a list");
    return ret;
  }

  /**
   * Get the list of entries of a map, each entry as a map with the keys <code>key</code> and
   * <code>value</code>.
   *
   * @param aMap
   *        The map. May not be <code>null</code>.
   * @return A new list. Never <code>null</code>.
   */
  @NonNull
  public static ICommonsList <Object> getMapEntries (@NonNull final Map <?, ?> aMap)
  {
    final ICommonsList <Object> ret = new CommonsArrayList <> ();
    for (final Map.Entry <?, ?> aEntry : aMap.entrySet ())
    {
      final ICommonsOrderedMap <String, Object> aEntryMap = new CommonsLinkedHashMap <> ();
      aEntryMap.put ("key", aEntry.getKey ());
      aEntryMap.put ("value", aEntry.getValue ());
      ret.add (aEntryMap);
    }
    return ret;
  }

  /**
   * Get the values a <code>for-each</code> iterates: the elements of a list, the entries of a map
   * or nothing for <code>null</code>.
   *
   * @param aValue
   *        The value to iterate. May be <code>null</code>.
   * @return A new list. Never <code>null</code>.
   */
  @NonNull
  public static ICommonsList <Object> getIterationValues (@Nullable final Object aValue)
  {
    if (aValue instanceof final Map <?, ?> aMap)
      return getMapEntries (aMap);
    return getAsList (aValue);
  }

  /**
   * @param aValue
   *        The value. May be <code>null</code>.
   * @return The truthiness of the value: <code>null</code>, <code>false</code>, <code>0</code>,
   *         the empty string and empty lists and maps are <code>false</code>.
   */
  public static boolean isTrue (@Nullable final Object aValue)
  {
    if (aValue == null)
      return false;
    if (aValue instanceof final Boolean aBoolean)
      return aBoolean.booleanValue ();
    if (aValue instanceof Number)
      return getAsBigDecimal (aValue).signum () != 0;
    if (aValue instanceof final CharSequence aCS)
      return aCS.length () > 0;
    if (aValue instanceof final Map <?, ?> aMap)
      return !aMap.isEmpty ();
    if (isList (aValue))
      return getAsList (aValue).isNotEmpty ();
    return true;
  }

  /**
   * @param aValue
   *        The value. May be <code>null</code>.
   * @return <code>true</code> for <code>null</code>, the empty string and empty lists and maps.
   */
  public static boolean isEmpty (@Nullable final Object aValue)
  {
    if (aValue == null)
      return true;
    if (aValue instanceof final CharSequence aCS)
      return aCS.length () == 0;
    if (aValue instanceof final Map <?, ?> aMap)
      return aMap.isEmpty ();
    if (isList (aValue))
      return getAsList (aValue).isEmpty ();
    return false;
  }

  /**
   * Script equality: two numbers are compared numerically, <code>null</code> only equals
   * <code>null</code>, everything else is compared by string representation.
   *
   * @param aLeft
   *        Left value. May be <code>null</code>.
   * @param aRight
   *        Right value. May be <code>null</code>.
   * @return <code>true</code> if equal
   */
  public static boolean isEqual (@Nullable final Object aLeft, @Nullable final Object aRight)
  {
    if (aLeft == null || aRight == null)
      return aLeft == aRight;
    if (isNumber (aLeft) && isNumber (aRight))
      return getAsBigDecimal (aLeft).compareTo (getAsBigDecimal (aRight)) == 0;
    return getAsString (aLeft).equals (getAsString (aRight));
  }

  /**
   * Script ordering: two numbers are compared numerically, two comparable values of the same class
   * (e.g. dates) by their natural order, everything else by string representation.
   *
   * @param aLeft
   *        Left value. May not be <code>null</code>.
   * @param aRight
   *        Right value. May not be <code>null</code>.
   * @return The comparison result.
   * @throws PLScriptException
   *         if one of the values is <code>null</code>
   */
  public static int compare (@Nullable final Object aLeft, @Nullable final Object aRight)
  {
    if (aLeft == null || aRight == null)
      throw new PLScriptException ("Cannot compare null values");
    if (isNumber (aLeft) && isNumber (aRight))
      return getAsBigDecimal (aLeft).compareTo (getAsBigDecimal (aRight));
    if (aLeft instanceof Comparable <?> && aLeft.getClass ().equals (aRight.getClass ()))
    {
      // e.g. two LocalDate objects
      @SuppressWarnings ("unchecked")
      final Comparable <Object> aComparable = (Comparable <Object>) aLeft;
      return aComparable.compareTo (aRight);
    }
    return getAsString (aLeft).compareTo (getAsString (aRight));
  }

  /**
   * Null safe member access.
   *
   * @param aBase
   *        The base value. May be <code>null</code>.
   * @param sName
   *        The member name. May not be <code>null</code>.
   * @return <code>null</code> if the base is <code>null</code> or the key is missing.
   * @throws PLScriptException
   *         if the base is neither <code>null</code> nor a map
   */
  @Nullable
  public static Object getMember (@Nullable final Object aBase, @NonNull final String sName)
  {
    if (aBase == null)
      return null;
    if (aBase instanceof final Map <?, ?> aMap)
      return aMap.get (sName);
    throw new PLScriptException ("Cannot access member '" + sName + "' of the non-map value '" + getAsString (aBase) + "'");
  }

  /**
   * Null safe index access.
   *
   * @param aBase
   *        The base value, a list or a map. May be <code>null</code>.
   * @param aIndex
   *        The index (number for lists, key for maps). May be <code>null</code>.
   * @return <code>null</code> if the base is <code>null</code>, the index is out of range or the key
   *         is missing.
   */
  @Nullable
  public static Object getIndexed (@Nullable final Object aBase, @Nullable final Object aIndex)
  {
    if (aBase == null || aIndex == null)
      return null;
    if (aBase instanceof final Map <?, ?> aMap)
      return aMap.get (getAsString (aIndex));
    if (isList (aBase))
    {
      final int nIndex = getAsBigDecimal (aIndex).intValueExact ();
      if (aBase instanceof final List <?> aList)
        return nIndex >= 0 && nIndex < aList.size () ? aList.get (nIndex) : null;
      final ICommonsList <Object> aList = getAsList (aBase);
      return nIndex >= 0 && nIndex < aList.size () ? aList.get (nIndex) : null;
    }
    throw new PLScriptException ("Cannot use an index on the value '" + getAsString (aBase) + "'");
  }
}
