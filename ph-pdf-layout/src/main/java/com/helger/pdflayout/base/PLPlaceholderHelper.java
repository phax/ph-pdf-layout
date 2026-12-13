/*
 * Copyright (C) 2014-2026 Philip Helger (www.helger.com)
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
package com.helger.pdflayout.base;

import java.util.Map;
import java.util.Map.Entry;

import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.Immutable;
import com.helger.base.string.StringReplace;

/**
 * Replacement of placeholders like <code>${total-page-number}</code> in texts. A placeholder can be
 * escaped as <code>$${</code>: the escaped text is shown as <code>${</code> and is never replaced.
 * Use {@link #escape(String)} for untrusted text, e.g. values of an invoice that are shown in a
 * text with replaced placeholders.
 *
 * @author Philip Helger
 * @since 8.4.6
 */
@Immutable
public final class PLPlaceholderHelper
{
  /** The start of every placeholder */
  public static final String PLACEHOLDER_START = "${";
  /** The escaped start of a placeholder */
  public static final String ESCAPED_PLACEHOLDER_START = "$${";

  private PLPlaceholderHelper ()
  {}

  /**
   * Escape all placeholders in a text, so that they are shown as they are and never replaced.
   *
   * @param sText
   *        The text to escape. May be <code>null</code>.
   * @return The escaped text, <code>null</code> if the input is <code>null</code>.
   */
  @Nullable
  public static String escape (@Nullable final String sText)
  {
    if (sText == null || sText.indexOf (PLACEHOLDER_START) < 0)
      return sText;
    return StringReplace.replaceAll (sText, PLACEHOLDER_START, ESCAPED_PLACEHOLDER_START);
  }

  /**
   * Replace the placeholders in a text in one pass from left to right: an escaped
   * <code>$${</code> becomes <code>${</code>, and a <code>${name}</code> with a value in the map
   * is replaced by the value. Inserted values are not searched again, so a value can never insert
   * another placeholder. For compatibility, keys that do not start with <code>${</code> are
   * replaced afterwards like with {@link StringReplace#replaceMultiple(String, Map)}.
   *
   * @param sText
   *        The text. May be <code>null</code>.
   * @param aPlaceholders
   *        The placeholders and their values, e.g. <code>${total-page-number}</code> to
   *        <code>3</code>. May be <code>null</code>.
   * @return The text with the placeholders replaced. <code>null</code> if the input is
   *         <code>null</code>.
   */
  @Nullable
  public static String replace (@Nullable final String sText, @Nullable final Map <String, String> aPlaceholders)
  {
    if (sText == null)
      return null;

    String ret = sText;
    if (sText.indexOf (PLACEHOLDER_START) >= 0)
    {
      final int nLen = sText.length ();
      final StringBuilder aSB = new StringBuilder (nLen);
      int nIndex = 0;
      while (nIndex < nLen)
      {
        if (sText.startsWith (ESCAPED_PLACEHOLDER_START, nIndex))
        {
          aSB.append (PLACEHOLDER_START);
          nIndex += ESCAPED_PLACEHOLDER_START.length ();
          continue;
        }
        if (aPlaceholders != null && sText.startsWith (PLACEHOLDER_START, nIndex))
        {
          final int nEnd = sText.indexOf ('}', nIndex + PLACEHOLDER_START.length ());
          if (nEnd >= 0)
          {
            final String sValue = aPlaceholders.get (sText.substring (nIndex, nEnd + 1));
            if (sValue != null)
            {
              aSB.append (sValue);
              nIndex = nEnd + 1;
              continue;
            }
          }
        }
        aSB.append (sText.charAt (nIndex));
        nIndex++;
      }
      ret = aSB.toString ();
    }

    if (aPlaceholders != null)
      for (final Entry <String, String> aEntry : aPlaceholders.entrySet ())
        if (!aEntry.getKey ().startsWith (PLACEHOLDER_START))
          ret = StringReplace.replaceAll (ret, aEntry.getKey (), aEntry.getValue ());
    return ret;
  }
}
