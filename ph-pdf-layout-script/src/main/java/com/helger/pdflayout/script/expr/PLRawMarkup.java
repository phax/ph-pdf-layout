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
}
