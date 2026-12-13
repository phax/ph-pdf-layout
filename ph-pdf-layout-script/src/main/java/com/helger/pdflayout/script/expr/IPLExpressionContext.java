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

import java.time.Clock;
import java.util.Locale;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * The context in which expressions are evaluated.
 *
 * @author Philip Helger
 */
public interface IPLExpressionContext
{
  /** The default maximum length of a string created by an expression */
  int DEFAULT_MAX_STRING_LENGTH = 10_000_000;
  /** The default maximum size of a list created by an expression */
  int DEFAULT_MAX_LIST_SIZE = 1_000_000;

  /**
   * @param sName
   *        Variable name. May not be <code>null</code>.
   * @return <code>true</code> if a variable with this name is defined, even if its value is
   *         <code>null</code>.
   */
  boolean isVariableDefined (@NonNull String sName);

  /**
   * @param sName
   *        Variable name. May not be <code>null</code>.
   * @return The value of the variable. May be <code>null</code>.
   * @throws com.helger.pdflayout.script.PLScriptException
   *         if the variable is not defined
   */
  @Nullable
  Object getVariable (@NonNull String sName);

  /**
   * @param sName
   *        Function name. May not be <code>null</code>.
   * @return The function with the provided name or <code>null</code> if there is none.
   */
  @Nullable
  IPLScriptFunction getFunction (@NonNull String sName);

  /**
   * @return The locale for formatting numbers, dates and times, if a function call does not provide
   *         one. Never <code>null</code>.
   */
  @NonNull
  Locale getLocale ();

  /**
   * @return The clock for <code>now()</code> and <code>today()</code>. Its zone is used for
   *         conversions that need a time zone. Never <code>null</code>.
   */
  @NonNull
  Clock getClock ();

  /**
   * @return The maximum length of a string created by an expression or function.
   */
  default int getMaxStringLength ()
  {
    return DEFAULT_MAX_STRING_LENGTH;
  }

  /**
   * @return The maximum size of a list created by an expression or function.
   */
  default int getMaxListSize ()
  {
    return DEFAULT_MAX_LIST_SIZE;
  }

  /**
   * Check that the maximum duration of the evaluation is not exceeded. Called by long running
   * operations.
   *
   * @throws com.helger.pdflayout.script.PLScriptException
   *         if the maximum duration is exceeded
   */
  default void checkDuration ()
  {}
}
