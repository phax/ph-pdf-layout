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

import com.helger.annotation.concurrent.Immutable;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.pdflayout.script.PLScriptException;

/**
 * A parsed template: literal text with embedded <code>#{expression}</code> parts. <code>##{</code>
 * is the escape for a literal <code>#{</code>.
 *
 * @author Philip Helger
 */
@Immutable
public final class PLTemplate
{
  /**
   * One part of a template: either a literal text or an expression.
   *
   * @author Philip Helger
   */
  @Immutable
  public static final class Part
  {
    private final String m_sLiteral;
    private final IPLExpression m_aExpression;

    private Part (@Nullable final String sLiteral, @Nullable final IPLExpression aExpression)
    {
      m_sLiteral = sLiteral;
      m_aExpression = aExpression;
    }

    public boolean isLiteral ()
    {
      return m_sLiteral != null;
    }

    /**
     * @return The literal text. Only non-<code>null</code> if {@link #isLiteral()} is
     *         <code>true</code>.
     */
    @Nullable
    public String getLiteral ()
    {
      return m_sLiteral;
    }

    /**
     * @return The expression. Only non-<code>null</code> if {@link #isLiteral()} is
     *         <code>false</code>.
     */
    @Nullable
    public IPLExpression getExpression ()
    {
      return m_aExpression;
    }
  }

  private final String m_sSource;
  private final ICommonsList <Part> m_aParts;

  private PLTemplate (@NonNull final String sSource, @NonNull final ICommonsList <Part> aParts)
  {
    m_sSource = sSource;
    m_aParts = aParts;
  }

  @NonNull
  public String getSource ()
  {
    return m_sSource;
  }

  @NonNull
  @ReturnsMutableCopy
  public ICommonsList <Part> getAllParts ()
  {
    return m_aParts.getClone ();
  }

  /**
   * @return <code>true</code> if the template contains no expression.
   */
  public boolean isLiteralOnly ()
  {
    return m_aParts.containsNone (x -> !x.isLiteral ());
  }

  /**
   * @return <code>true</code> if the template consists of exactly one expression and nothing else.
   */
  public boolean isSingleExpression ()
  {
    return m_aParts.size () == 1 && !m_aParts.getFirstOrNull ().isLiteral ();
  }

  /**
   * Evaluate the template. If it is a single expression, the raw value is returned, otherwise all
   * parts are concatenated as strings.
   *
   * @param aCtx
   *        Evaluation context. May not be <code>null</code>.
   * @return The value. May be <code>null</code>.
   */
  @Nullable
  public Object evaluate (@NonNull final IPLExpressionContext aCtx)
  {
    if (isSingleExpression ())
      return m_aParts.getFirstOrNull ().getExpression ().evaluate (aCtx);

    final StringBuilder aSB = new StringBuilder ();
    for (final Part aPart : m_aParts)
      if (aPart.isLiteral ())
      {
        // Literal text is limited by the script itself
        aSB.append (aPart.getLiteral ());
      }
      else
      {
        final String sValue = PLScriptValues.getAsString (aPart.getExpression ().evaluate (aCtx));
        PLScriptValues.checkStringLength (aCtx, (long) aSB.length () + sValue.length ());
        aSB.append (sValue);
      }
    return aSB.toString ();
  }

  /**
   * Find the closing brace of an expression starting at the provided index, skipping string
   * literals and nested braces.
   */
  private static int _findExpressionEnd (@NonNull final String s, final int nStart)
  {
    int nDepth = 0;
    int i = nStart;
    while (i < s.length ())
    {
      final char c = s.charAt (i);
      if (c == '\'' || c == '"')
      {
        // Skip string literal
        i++;
        while (i < s.length () && s.charAt (i) != c)
        {
          if (s.charAt (i) == '\\')
            i++;
          i++;
        }
      }
      else
        if (c == '{')
          nDepth++;
        else
          if (c == '}')
          {
            if (nDepth == 0)
              return i;
            nDepth--;
          }
      i++;
    }
    return -1;
  }

  /**
   * Parse a template.
   *
   * @param sSource
   *        The template source. May not be <code>null</code>.
   * @return The parsed template. Never <code>null</code>.
   * @throws PLScriptException
   *         on syntax errors
   */
  @NonNull
  public static PLTemplate parse (@NonNull final String sSource)
  {
    ValueEnforcer.notNull (sSource, "Source");

    final ICommonsList <Part> aParts = new CommonsArrayList <> ();
    final StringBuilder aLiteral = new StringBuilder ();
    int i = 0;
    while (i < sSource.length ())
    {
      if (sSource.startsWith ("##{", i))
      {
        aLiteral.append ("#{");
        i += 3;
      }
      else
        if (sSource.startsWith ("#{", i))
        {
          final int nEnd = _findExpressionEnd (sSource, i + 2);
          if (nEnd < 0)
            throw new PLScriptException ("Unterminated expression in template '" + sSource + "'");
          if (aLiteral.length () > 0)
          {
            aParts.add (new Part (aLiteral.toString (), null));
            aLiteral.setLength (0);
          }
          aParts.add (new Part (null, PLExpressionParser.parse (sSource.substring (i + 2, nEnd))));
          i = nEnd + 1;
        }
        else
        {
          aLiteral.append (sSource.charAt (i));
          i++;
        }
    }
    if (aLiteral.length () > 0)
      aParts.add (new Part (aLiteral.toString (), null));
    return new PLTemplate (sSource, aParts);
  }
}
