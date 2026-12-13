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

import org.jspecify.annotations.NonNull;

import com.helger.base.enforce.ValueEnforcer;

/**
 * A string that contains rich text markup and must not be escaped when it is inserted into the
 * content of a <code>&lt;richtext&gt;</code> element. Created by the script function
 * <code>raw(s)</code>.
 *
 * @author Philip Helger
 */
public final class PLRawMarkup
{
  private final String m_sMarkup;

  public PLRawMarkup (@NonNull final String sMarkup)
  {
    ValueEnforcer.notNull (sMarkup, "Markup");
    m_sMarkup = sMarkup;
  }

  @NonNull
  public String getMarkup ()
  {
    return m_sMarkup;
  }

  @Override
  public String toString ()
  {
    return m_sMarkup;
  }

  /**
   * @param sValue
   *        The value. May not be <code>null</code>.
   * @return The length of {@link #escapeMarkup(String)} of the value, without creating it.
   */
  public static long getEscapedMarkupLength (@NonNull final String sValue)
  {
    long ret = 0;
    final int nLen = sValue.length ();
    for (int i = 0; i < nLen; ++i)
    {
      final char c = sValue.charAt (i);
      switch (c)
      {
        case '\\':
        case '*':
        case '_':
        case '`':
        case '{':
        case '}':
          ret += 2;
          break;
        case '~':
          if (i + 1 < nLen && sValue.charAt (i + 1) == '~')
          {
            ret += 3;
            i++;
          }
          else
            ret++;
          break;
        default:
          ret++;
      }
    }
    return ret;
  }

  /**
   * Escape a value so that the rich text markup parser shows it literally.
   *
   * @param sValue
   *        The value to escape. May not be <code>null</code>.
   * @return The escaped value. Never <code>null</code>.
   */
  @NonNull
  public static String escapeMarkup (@NonNull final String sValue)
  {
    final StringBuilder aSB = new StringBuilder (sValue.length () + 8);
    final int nLen = sValue.length ();
    for (int i = 0; i < nLen; ++i)
    {
      final char c = sValue.charAt (i);
      switch (c)
      {
        case '\\':
        case '*':
        case '_':
        case '`':
        case '{':
        case '}':
          aSB.append ('\\').append (c);
          break;
        case '~':
          // The strike through marker is "~~" and its escape is "\~~"
          if (i + 1 < nLen && sValue.charAt (i + 1) == '~')
          {
            aSB.append ("\\~~");
            i++;
          }
          else
            aSB.append (c);
          break;
        default:
          aSB.append (c);
      }
    }
    return aSB.toString ();
  }
}
