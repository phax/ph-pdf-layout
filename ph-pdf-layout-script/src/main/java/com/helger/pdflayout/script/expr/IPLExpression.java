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
import org.jspecify.annotations.Nullable;

/**
 * A parsed expression of the script language.
 *
 * @author Philip Helger
 */
@FunctionalInterface
public interface IPLExpression
{
  /**
   * Evaluate the expression.
   *
   * @param aCtx
   *        The context providing variables and functions. May not be <code>null</code>.
   * @return The value of the expression. May be <code>null</code>.
   * @throws com.helger.pdflayout.script.PLScriptException
   *         on evaluation errors
   */
  @Nullable
  Object evaluate (@NonNull IPLExpressionContext aCtx);
}
