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

import java.util.List;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

/**
 * A function that can be called from script expressions.
 *
 * @author Philip Helger
 */
@FunctionalInterface
public interface IPLScriptFunction
{
  /**
   * Apply the function.
   *
   * @param aCtx
   *        The evaluation context, e.g. for the locale and the clock. Never <code>null</code>.
   * @param aArgs
   *        The evaluated arguments. Never <code>null</code> but may contain <code>null</code>
   *        values.
   * @return The function result. May be <code>null</code>.
   * @throws com.helger.pdflayout.script.PLScriptException
   *         for invalid arguments
   */
  @Nullable
  Object apply (@NonNull IPLExpressionContext aCtx, @NonNull List <Object> aArgs);
}
