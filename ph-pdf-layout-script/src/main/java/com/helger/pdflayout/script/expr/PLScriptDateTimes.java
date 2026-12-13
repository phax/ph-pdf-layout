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

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.FormatStyle;
import java.time.temporal.Temporal;
import java.time.temporal.TemporalAccessor;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.Immutable;
import com.helger.pdflayout.script.PLScriptException;

/**
 * Date and time handling of the script language. Supported values are {@link LocalDate},
 * {@link LocalTime}, {@link LocalDateTime}, {@link ZonedDateTime} and {@link OffsetDateTime}.
 * {@link Instant}, {@link Date} and {@link Calendar} are converted to {@link ZonedDateTime}, and
 * strings in ISO 8601 format are parsed.
 *
 * @author Philip Helger
 */
@Immutable
public final class PLScriptDateTimes
{
  /**
   * The kind of value to format.
   */
  public enum EKind
  {
    DATE,
    TIME,
    DATE_TIME
  }

  private PLScriptDateTimes ()
  {}

  /**
   * @param aValue
   *        The value to check. May be <code>null</code>.
   * @return <code>true</code> if the value is a date, time or date time object (not a string).
   */
  public static boolean isDateTimeObject (@Nullable final Object aValue)
  {
    return aValue instanceof LocalDate ||
           aValue instanceof LocalTime ||
           aValue instanceof LocalDateTime ||
           aValue instanceof ZonedDateTime ||
           aValue instanceof OffsetDateTime ||
           aValue instanceof Instant ||
           aValue instanceof Date ||
           aValue instanceof Calendar;
  }

  @NonNull
  private static Temporal _parse (@NonNull final String sValue)
  {
    final String s = sValue.trim ();
    try
    {
      if (s.indexOf ('T') < 0)
      {
        if (s.indexOf (':') >= 0)
          return LocalTime.parse (s);
        return LocalDate.parse (s);
      }
      try
      {
        return ZonedDateTime.parse (s);
      }
      catch (final DateTimeParseException ex)
      {
        return LocalDateTime.parse (s);
      }
    }
    catch (final DateTimeParseException ex)
    {
      throw new PLScriptException ("The string '" + sValue + "' is not an ISO 8601 date, time or date time");
    }
  }

  /**
   * Convert a value to a temporal object.
   *
   * @param aValue
   *        The value. May be <code>null</code>.
   * @param aZoneID
   *        The zone used for {@link Instant}, {@link Date} and {@link Calendar}. May not be
   *        <code>null</code>.
   * @return <code>null</code> if the value is <code>null</code>.
   * @throws PLScriptException
   *         if the value is not a date or time
   */
  @Nullable
  public static Temporal getAsTemporal (@Nullable final Object aValue, @NonNull final ZoneId aZoneID)
  {
    if (aValue == null)
      return null;
    if (aValue instanceof final LocalDate aLD)
      return aLD;
    if (aValue instanceof final LocalTime aLT)
      return aLT;
    if (aValue instanceof final LocalDateTime aLDT)
      return aLDT;
    if (aValue instanceof final ZonedDateTime aZDT)
      return aZDT;
    if (aValue instanceof final OffsetDateTime aODT)
      return aODT;
    if (aValue instanceof final Instant aInstant)
      return ZonedDateTime.ofInstant (aInstant, aZoneID);
    if (aValue instanceof final Date aDate)
    {
      // Don't use Date.toInstant because java.sql.Date does not support it
      return ZonedDateTime.ofInstant (Instant.ofEpochMilli (aDate.getTime ()), aZoneID);
    }
    if (aValue instanceof final Calendar aCal)
      return ZonedDateTime.ofInstant (Instant.ofEpochMilli (aCal.getTimeInMillis ()), aCal.getTimeZone ().toZoneId ());
    if (aValue instanceof final CharSequence aCS)
      return _parse (aCS.toString ());
    throw new PLScriptException ("The value '" + PLScriptValues.getAsString (aValue) + "' is not a date or time");
  }

  @NonNull
  private static Temporal _getRequired (@Nullable final Object aValue, @NonNull final ZoneId aZoneID)
  {
    final Temporal ret = getAsTemporal (aValue, aZoneID);
    if (ret == null)
      throw new PLScriptException ("A date or time is required but the value is null");
    return ret;
  }

  /**
   * @param aValue
   *        The value. May be <code>null</code>.
   * @param aZoneID
   *        Zone for conversions. May not be <code>null</code>.
   * @return The date part of the value, or <code>null</code> if the value is <code>null</code>.
   */
  @Nullable
  public static LocalDate getAsDate (@Nullable final Object aValue, @NonNull final ZoneId aZoneID)
  {
    if (aValue == null)
      return null;
    final Temporal aTemporal = _getRequired (aValue, aZoneID);
    if (aTemporal instanceof final LocalDate aLD)
      return aLD;
    if (aTemporal instanceof final LocalDateTime aLDT)
      return aLDT.toLocalDate ();
    if (aTemporal instanceof final ZonedDateTime aZDT)
      return aZDT.toLocalDate ();
    if (aTemporal instanceof final OffsetDateTime aODT)
      return aODT.toLocalDate ();
    throw new PLScriptException ("The time '" + aTemporal + "' has no date");
  }

  /**
   * @param aValue
   *        The value. May be <code>null</code>.
   * @param aZoneID
   *        Zone for conversions. May not be <code>null</code>.
   * @return The time part of the value, or <code>null</code> if the value is <code>null</code>.
   */
  @Nullable
  public static LocalTime getAsTime (@Nullable final Object aValue, @NonNull final ZoneId aZoneID)
  {
    if (aValue == null)
      return null;
    final Temporal aTemporal = _getRequired (aValue, aZoneID);
    if (aTemporal instanceof final LocalTime aLT)
      return aLT;
    if (aTemporal instanceof final LocalDateTime aLDT)
      return aLDT.toLocalTime ();
    if (aTemporal instanceof final ZonedDateTime aZDT)
      return aZDT.toLocalTime ();
    if (aTemporal instanceof final OffsetDateTime aODT)
      return aODT.toLocalTime ();
    throw new PLScriptException ("The date '" + aTemporal + "' has no time");
  }

  /**
   * @param aValue
   *        The value. May be <code>null</code>.
   * @param aZoneID
   *        Zone for conversions. May not be <code>null</code>.
   * @return A date time ({@link LocalDateTime}, {@link ZonedDateTime} or {@link OffsetDateTime}). A
   *         date is converted to the start of the day. <code>null</code> if the value is
   *         <code>null</code>.
   */
  @Nullable
  public static Temporal getAsDateTime (@Nullable final Object aValue, @NonNull final ZoneId aZoneID)
  {
    if (aValue == null)
      return null;
    final Temporal aTemporal = _getRequired (aValue, aZoneID);
    if (aTemporal instanceof final LocalDate aLD)
      return aLD.atStartOfDay ();
    if (aTemporal instanceof LocalTime)
      throw new PLScriptException ("The time '" + aTemporal + "' has no date");
    return aTemporal;
  }

  @Nullable
  private static FormatStyle _getFormatStyle (@NonNull final String sStyle)
  {
    switch (sStyle)
    {
      case "short":
        return FormatStyle.SHORT;
      case "medium":
        return FormatStyle.MEDIUM;
      case "long":
        return FormatStyle.LONG;
      case "full":
        return FormatStyle.FULL;
      default:
        return null;
    }
  }

  /**
   * Format a date, time or date time.
   *
   * @param eKind
   *        What to format. May not be <code>null</code>.
   * @param aValue
   *        The value to format. <code>null</code> results in the empty string.
   * @param sPatternOrStyle
   *        Either a style (<code>short</code>, <code>medium</code>, <code>long</code>,
   *        <code>full</code>) or a {@link DateTimeFormatter} pattern. <code>null</code> means
   *        <code>medium</code>.
   * @param aLocale
   *        The locale to use. May not be <code>null</code>.
   * @param aZoneID
   *        Zone for conversions. Local date times are put into this zone, so that the styles
   *        <code>long</code> and <code>full</code> and zone patterns work. May not be
   *        <code>null</code>.
   * @return The formatted string. Never <code>null</code>.
   */
  @NonNull
  public static String format (@NonNull final EKind eKind,
                               @Nullable final Object aValue,
                               @Nullable final String sPatternOrStyle,
                               @NonNull final Locale aLocale,
                               @NonNull final ZoneId aZoneID)
  {
    if (aValue == null)
      return "";

    final String sPS = sPatternOrStyle == null || sPatternOrStyle.trim ().isEmpty () ? "medium" : sPatternOrStyle;
    final FormatStyle eStyle = _getFormatStyle (sPS.trim ());
    final DateTimeFormatter aFormatter;
    try
    {
      if (eStyle != null)
      {
        switch (eKind)
        {
          case DATE:
            aFormatter = DateTimeFormatter.ofLocalizedDate (eStyle);
            break;
          case TIME:
            aFormatter = DateTimeFormatter.ofLocalizedTime (eStyle);
            break;
          default:
            aFormatter = DateTimeFormatter.ofLocalizedDateTime (eStyle);
            break;
        }
      }
      else
        aFormatter = DateTimeFormatter.ofPattern (sPS);
    }
    catch (final IllegalArgumentException ex)
    {
      throw new PLScriptException ("Invalid date/time pattern '" + sPS + "'", ex);
    }

    final TemporalAccessor aFormatValue;
    switch (eKind)
    {
      case DATE:
        aFormatValue = getAsDate (aValue, aZoneID);
        break;
      case TIME:
      {
        final Temporal aTemporal = _getRequired (aValue, aZoneID);
        // Keep the zone of a zoned value for zone patterns
        if (aTemporal instanceof LocalTime || aTemporal instanceof LocalDate)
          aFormatValue = getAsTime (aValue, aZoneID);
        else
        {
          // Like for date-times: a local date-time gets the zone of the clock
          final Temporal aDateTime = getAsDateTime (aValue, aZoneID);
          aFormatValue = aDateTime instanceof final LocalDateTime aLDT ? aLDT.atZone (aZoneID) : aDateTime;
        }
        break;
      }
      default:
      {
        final Temporal aTemporal = getAsDateTime (aValue, aZoneID);
        aFormatValue = aTemporal instanceof final LocalDateTime aLDT ? aLDT.atZone (aZoneID) : aTemporal;
        break;
      }
    }

    try
    {
      return aFormatter.withLocale (aLocale).format (aFormatValue);
    }
    catch (final DateTimeException ex)
    {
      throw new PLScriptException ("Cannot format '" +
                                   PLScriptValues.getAsString (aValue) +
                                   "' with '" +
                                   sPS +
                                   "': " +
                                   ex.getMessage (),
                                   ex);
    }
  }
}
