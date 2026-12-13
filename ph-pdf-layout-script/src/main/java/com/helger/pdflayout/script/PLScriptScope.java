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

import java.time.Clock;
import java.time.Duration;
import java.util.Locale;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.collection.commons.CommonsHashMap;
import com.helger.collection.commons.ICommonsMap;
import com.helger.pdflayout.script.expr.IPLExpressionContext;
import com.helger.pdflayout.script.expr.IPLScriptFunction;
import com.helger.pdflayout.script.expr.PLScriptFunctionRegistry;
import com.helger.xml.microdom.IMicroElement;

/**
 * A variable scope. Scopes are chained: lookups that fail locally continue in the parent scope.
 * A macro scope additionally carries the content of the calling <code>&lt;call&gt;</code> element
 * for <code>&lt;slot/&gt;</code>.
 *
 * @author Philip Helger
 */
@NotThreadSafe
final class PLScriptScope implements IPLExpressionContext
{
  /**
   * Settings shared by all scopes of one evaluation.
   */
  private static final class Environment
  {
    private final PLScriptFunctionRegistry m_aFunctions;
    private final ICommonsMap <String, IPLScriptFunction> m_aScriptFunctions = new CommonsHashMap <> ();
    private final Clock m_aClock;
    private Locale m_aLocale;
    private final int m_nMaxStringLength;
    private final int m_nMaxListSize;
    private final Duration m_aMaxDuration;
    private final long m_nStartNanos = System.nanoTime ();

    Environment (@NonNull final PLScriptFunctionRegistry aFunctions,
                 @NonNull final Locale aLocale,
                 @NonNull final Clock aClock,
                 final int nMaxStringLength,
                 final int nMaxListSize,
                 @NonNull final Duration aMaxDuration)
    {
      m_aFunctions = aFunctions;
      m_aLocale = aLocale;
      m_aClock = aClock;
      m_nMaxStringLength = nMaxStringLength;
      m_nMaxListSize = nMaxListSize;
      m_aMaxDuration = aMaxDuration;
    }
  }

  private final PLScriptScope m_aParent;
  private final Environment m_aEnv;
  private final ICommonsMap <String, Object> m_aVariables = new CommonsHashMap <> ();
  private IMicroElement m_aSlotElement;
  private PLScriptScope m_aSlotScope;

  private PLScriptScope (@Nullable final PLScriptScope aParent, @NonNull final Environment aEnv)
  {
    m_aParent = aParent;
    m_aEnv = aEnv;
  }

  @NonNull
  static PLScriptScope createRoot (@NonNull final PLScriptFunctionRegistry aFunctions,
                                   @NonNull final Locale aLocale,
                                   @NonNull final Clock aClock,
                                   final int nMaxStringLength,
                                   final int nMaxListSize,
                                   @NonNull final Duration aMaxDuration)
  {
    return new PLScriptScope (null,
                              new Environment (aFunctions, aLocale, aClock, nMaxStringLength, nMaxListSize, aMaxDuration));
  }

  @NonNull
  PLScriptScope createChild ()
  {
    return new PLScriptScope (this, m_aEnv);
  }

  /**
   * Change the default locale of the whole evaluation.
   *
   * @param aLocale
   *        The new locale. May not be <code>null</code>.
   */
  void setLocale (@NonNull final Locale aLocale)
  {
    m_aEnv.m_aLocale = aLocale;
  }

  /**
   * Define a function of the script for the whole evaluation.
   *
   * @param sName
   *        The function name. May not be <code>null</code>.
   * @param aFunction
   *        The function. May not be <code>null</code>.
   */
  void defineFunction (@NonNull final String sName, @NonNull final IPLScriptFunction aFunction)
  {
    m_aEnv.m_aScriptFunctions.put (sName, aFunction);
  }

  void define (@NonNull final String sName, @Nullable final Object aValue)
  {
    m_aVariables.put (sName, aValue);
  }

  void setSlot (@NonNull final IMicroElement aSlotElement, @NonNull final PLScriptScope aSlotScope)
  {
    m_aSlotElement = aSlotElement;
    m_aSlotScope = aSlotScope;
  }

  /**
   * @return The nearest scope in the chain that carries slot content, or <code>null</code>.
   */
  @Nullable
  PLScriptScope getSlotOwner ()
  {
    PLScriptScope aCur = this;
    while (aCur != null && aCur.m_aSlotElement == null)
      aCur = aCur.m_aParent;
    return aCur;
  }

  @Nullable
  IMicroElement getSlotElement ()
  {
    return m_aSlotElement;
  }

  @Nullable
  PLScriptScope getSlotScope ()
  {
    return m_aSlotScope;
  }

  public boolean isVariableDefined (@NonNull final String sName)
  {
    PLScriptScope aCur = this;
    while (aCur != null)
    {
      if (aCur.m_aVariables.containsKey (sName))
        return true;
      aCur = aCur.m_aParent;
    }
    return false;
  }

  @Nullable
  public Object getVariable (@NonNull final String sName)
  {
    PLScriptScope aCur = this;
    while (aCur != null)
    {
      if (aCur.m_aVariables.containsKey (sName))
        return aCur.m_aVariables.get (sName);
      aCur = aCur.m_aParent;
    }
    throw new PLScriptException ("Undefined variable '" + sName + "'");
  }

  @Nullable
  public IPLScriptFunction getFunction (@NonNull final String sName)
  {
    final IPLScriptFunction ret = m_aEnv.m_aScriptFunctions.get (sName);
    return ret != null ? ret : m_aEnv.m_aFunctions.getFunction (sName);
  }

  @NonNull
  public Locale getLocale ()
  {
    return m_aEnv.m_aLocale;
  }

  @NonNull
  public Clock getClock ()
  {
    return m_aEnv.m_aClock;
  }

  public int getMaxStringLength ()
  {
    return m_aEnv.m_nMaxStringLength;
  }

  public int getMaxListSize ()
  {
    return m_aEnv.m_nMaxListSize;
  }

  public void checkDuration ()
  {
    if (System.nanoTime () - m_aEnv.m_nStartNanos > m_aEnv.m_aMaxDuration.toNanos ())
      throw new PLScriptException ("Maximum evaluation duration of " + m_aEnv.m_aMaxDuration.toMillis () + " ms exceeded");
  }
}
