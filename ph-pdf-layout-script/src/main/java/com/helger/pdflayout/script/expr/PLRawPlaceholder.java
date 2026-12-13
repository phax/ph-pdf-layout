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

import java.util.regex.Pattern;

import org.jspecify.annotations.NonNull;

import com.helger.base.enforce.ValueEnforcer;
import com.helger.pdflayout.script.PLScriptException;

/**
 * A placeholder like <code>${total-page-count}</code> that is inserted into a text with
 * <code>replace-placeholders="true"</code> without being escaped, so that it is replaced when the
 * page is rendered. All other values of expressions are escaped. Created by the script function
 * <code>placeholder(name)</code>.
 *
 * @author Philip Helger
 */
public final class PLRawPlaceholder
{
  /** The allowed characters of a placeholder name */
  public static final Pattern NAME_PATTERN = Pattern.compile ("[A-Za-z0-9_.-]+");

  private final String m_sName;

  /**
   * @param sName
   *        The name of the placeholder without <code>${</code> and <code>}</code>, e.g.
   *        <code>total-page-count</code>. May not be <code>null</code>.
   * @throws PLScriptException
   *         if the name contains invalid characters
   */
  public PLRawPlaceholder (@NonNull final String sName)
  {
    ValueEnforcer.notNull (sName, "Name");
    if (!NAME_PATTERN.matcher (sName).matches ())
      throw new PLScriptException ("Invalid placeholder name '" + sName + "'");
    m_sName = sName;
  }

  @NonNull
  public String getName ()
  {
    return m_sName;
  }

  /**
   * @return The placeholder as it is written in a text, e.g. <code>${total-page-count}</code>.
   *         Never <code>null</code>.
   */
  @NonNull
  public String getPlaceholder ()
  {
    return "${" + m_sName + "}";
  }

  @Override
  public String toString ()
  {
    return getPlaceholder ();
  }
}
