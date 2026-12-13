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

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * The single exception type for all errors in parsing and evaluating a script. If the error can be
 * attributed to an element of the script, the path of that element is part of the message.
 *
 * @author Philip Helger
 */
public class PLScriptException extends RuntimeException
{
  private final String m_sDetailMessage;
  private final String m_sElementPath;

  private PLScriptException (@NonNull final String sDetailMessage,
                             @Nullable final String sElementPath,
                             @Nullable final Throwable aCause)
  {
    super (sElementPath == null ? sDetailMessage : sDetailMessage + " [at " + sElementPath + "]", aCause);
    m_sDetailMessage = sDetailMessage;
    m_sElementPath = sElementPath;
  }

  public PLScriptException (@NonNull final String sDetailMessage)
  {
    this (sDetailMessage, null, null);
  }

  public PLScriptException (@NonNull final String sDetailMessage, @Nullable final Throwable aCause)
  {
    this (sDetailMessage, null, aCause);
  }

  /**
   * @return The error message without the element path. Never <code>null</code>.
   */
  @NonNull
  public final String getDetailMessage ()
  {
    return m_sDetailMessage;
  }

  /**
   * @return The path of the script element where the error occurred, e.g.
   *         <code>/document/pageset[1]/table[1]</code>. May be <code>null</code> if unknown.
   */
  @Nullable
  public final String getElementPath ()
  {
    return m_sElementPath;
  }

  public final boolean hasElementPath ()
  {
    return m_sElementPath != null;
  }

  /**
   * Create a copy of this exception with the provided element path.
   *
   * @param sElementPath
   *        The element path to use. May not be <code>null</code>.
   * @return A new exception, with this exception's cause.
   */
  @NonNull
  public PLScriptException getWithElementPath (@NonNull final String sElementPath)
  {
    final PLScriptException ret = new PLScriptException (m_sDetailMessage, sElementPath, getCause ());
    ret.setStackTrace (getStackTrace ());
    return ret;
  }

  /**
   * Create a new exception for an element.
   *
   * @param sDetailMessage
   *        The message. May not be <code>null</code>.
   * @param sElementPath
   *        The element path. May not be <code>null</code>.
   * @param aCause
   *        Optional cause. May be <code>null</code>.
   * @return The new exception. Never <code>null</code>.
   */
  @NonNull
  public static PLScriptException createForElement (@NonNull final String sDetailMessage,
                                                    @NonNull final String sElementPath,
                                                    @Nullable final Throwable aCause)
  {
    return new PLScriptException (sDetailMessage, sElementPath, aCause);
  }
}
