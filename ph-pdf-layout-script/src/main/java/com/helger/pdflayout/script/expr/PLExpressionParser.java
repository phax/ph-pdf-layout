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

import java.math.BigDecimal;
import java.math.MathContext;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsLinkedHashMap;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsOrderedMap;
import com.helger.pdflayout.script.PLScriptException;

/**
 * Recursive descent parser for script expressions. See the language specification for the
 * grammar. Use {@link #parse(String)}.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public final class PLExpressionParser
{
  private enum ETokenType
  {
    NUMBER,
    STRING,
    NAME,
    SYMBOL,
    END
  }

  private static final class Token
  {
    private final ETokenType m_eType;
    private final String m_sText;
    private final int m_nPos;

    Token (@NonNull final ETokenType eType, @NonNull final String sText, final int nPos)
    {
      m_eType = eType;
      m_sText = sText;
      m_nPos = nPos;
    }

    boolean isSymbol (@NonNull final String sSymbol)
    {
      return m_eType == ETokenType.SYMBOL && m_sText.equals (sSymbol);
    }

    boolean isName (@NonNull final String sName)
    {
      return m_eType == ETokenType.NAME && m_sText.equals (sName);
    }
  }

  private static final class Literal implements IPLExpression
  {
    private final Object m_aValue;

    Literal (@Nullable final Object aValue)
    {
      m_aValue = aValue;
    }

    public Object evaluate (@NonNull final IPLExpressionContext aCtx)
    {
      return m_aValue;
    }
  }

  private static final class Variable implements IPLExpression
  {
    private final String m_sName;

    Variable (@NonNull final String sName)
    {
      m_sName = sName;
    }

    public Object evaluate (@NonNull final IPLExpressionContext aCtx)
    {
      return aCtx.getVariable (m_sName);
    }
  }

  private static final class Member implements IPLExpression
  {
    private final IPLExpression m_aBase;
    private final String m_sName;

    Member (@NonNull final IPLExpression aBase, @NonNull final String sName)
    {
      m_aBase = aBase;
      m_sName = sName;
    }

    public Object evaluate (@NonNull final IPLExpressionContext aCtx)
    {
      return PLScriptValues.getMember (m_aBase.evaluate (aCtx), m_sName);
    }
  }

  private static final class Index implements IPLExpression
  {
    private final IPLExpression m_aBase;
    private final IPLExpression m_aIndex;

    Index (@NonNull final IPLExpression aBase, @NonNull final IPLExpression aIndex)
    {
      m_aBase = aBase;
      m_aIndex = aIndex;
    }

    public Object evaluate (@NonNull final IPLExpressionContext aCtx)
    {
      return PLScriptValues.getIndexed (m_aBase.evaluate (aCtx), m_aIndex.evaluate (aCtx));
    }
  }

  private static final class Call implements IPLExpression
  {
    private final String m_sName;
    private final ICommonsList <IPLExpression> m_aArgs;

    Call (@NonNull final String sName, @NonNull final ICommonsList <IPLExpression> aArgs)
    {
      m_sName = sName;
      m_aArgs = aArgs;
    }

    public Object evaluate (@NonNull final IPLExpressionContext aCtx)
    {
      final IPLScriptFunction aFunction = aCtx.getFunction (m_sName);
      if (aFunction == null)
        throw new PLScriptException ("Unknown function '" + m_sName + "'");
      final ICommonsList <Object> aValues = new CommonsArrayList <> (m_aArgs.size ());
      for (final IPLExpression aArg : m_aArgs)
        aValues.add (aArg.evaluate (aCtx));
      return aFunction.apply (aCtx, aValues);
    }
  }

  private static final class ListLiteral implements IPLExpression
  {
    private final ICommonsList <IPLExpression> m_aElements;

    ListLiteral (@NonNull final ICommonsList <IPLExpression> aElements)
    {
      m_aElements = aElements;
    }

    public Object evaluate (@NonNull final IPLExpressionContext aCtx)
    {
      final ICommonsList <Object> ret = new CommonsArrayList <> (m_aElements.size ());
      for (final IPLExpression aElement : m_aElements)
        ret.add (aElement.evaluate (aCtx));
      return ret;
    }
  }

  private static final class MapLiteral implements IPLExpression
  {
    private final ICommonsOrderedMap <String, IPLExpression> m_aEntries;

    MapLiteral (@NonNull final ICommonsOrderedMap <String, IPLExpression> aEntries)
    {
      m_aEntries = aEntries;
    }

    public Object evaluate (@NonNull final IPLExpressionContext aCtx)
    {
      final ICommonsOrderedMap <String, Object> ret = new CommonsLinkedHashMap <> ();
      m_aEntries.forEach ( (k, v) -> ret.put (k, v.evaluate (aCtx)));
      return ret;
    }
  }

  private static final class Negate implements IPLExpression
  {
    private final IPLExpression m_aOperand;

    Negate (@NonNull final IPLExpression aOperand)
    {
      m_aOperand = aOperand;
    }

    public Object evaluate (@NonNull final IPLExpressionContext aCtx)
    {
      return PLScriptValues.getAsBigDecimal (m_aOperand.evaluate (aCtx)).negate ();
    }
  }

  private static final class Not implements IPLExpression
  {
    private final IPLExpression m_aOperand;

    Not (@NonNull final IPLExpression aOperand)
    {
      m_aOperand = aOperand;
    }

    public Object evaluate (@NonNull final IPLExpressionContext aCtx)
    {
      return Boolean.valueOf (!PLScriptValues.isTrue (m_aOperand.evaluate (aCtx)));
    }
  }

  private static final class AndOr implements IPLExpression
  {
    private final boolean m_bAnd;
    private final IPLExpression m_aLeft;
    private final IPLExpression m_aRight;

    AndOr (final boolean bAnd, @NonNull final IPLExpression aLeft, @NonNull final IPLExpression aRight)
    {
      m_bAnd = bAnd;
      m_aLeft = aLeft;
      m_aRight = aRight;
    }

    public Object evaluate (@NonNull final IPLExpressionContext aCtx)
    {
      final boolean bLeft = PLScriptValues.isTrue (m_aLeft.evaluate (aCtx));
      if (m_bAnd ? !bLeft : bLeft)
        return Boolean.valueOf (bLeft);
      return Boolean.valueOf (PLScriptValues.isTrue (m_aRight.evaluate (aCtx)));
    }
  }

  private static final class Binary implements IPLExpression
  {
    private final String m_sOperator;
    private final IPLExpression m_aLeft;
    private final IPLExpression m_aRight;

    Binary (@NonNull final String sOperator, @NonNull final IPLExpression aLeft, @NonNull final IPLExpression aRight)
    {
      m_sOperator = sOperator;
      m_aLeft = aLeft;
      m_aRight = aRight;
    }

    public Object evaluate (@NonNull final IPLExpressionContext aCtx)
    {
      final Object aLeft = m_aLeft.evaluate (aCtx);
      final Object aRight = m_aRight.evaluate (aCtx);
      switch (m_sOperator)
      {
        case "+":
          if (PLScriptValues.isNumber (aLeft) && PLScriptValues.isNumber (aRight))
            return PLScriptValues.getAsBigDecimal (aLeft).add (PLScriptValues.getAsBigDecimal (aRight));
          return PLScriptValues.getAsString (aLeft) + PLScriptValues.getAsString (aRight);
        case "-":
          return PLScriptValues.getAsBigDecimal (aLeft).subtract (PLScriptValues.getAsBigDecimal (aRight));
        case "*":
          return PLScriptValues.getAsBigDecimal (aLeft).multiply (PLScriptValues.getAsBigDecimal (aRight));
        case "/":
        {
          final BigDecimal aDivisor = PLScriptValues.getAsBigDecimal (aRight);
          if (aDivisor.signum () == 0)
            throw new PLScriptException ("Division by zero");
          return PLScriptValues.getAsBigDecimal (aLeft).divide (aDivisor, MathContext.DECIMAL64);
        }
        case "%":
        {
          final BigDecimal aDivisor = PLScriptValues.getAsBigDecimal (aRight);
          if (aDivisor.signum () == 0)
            throw new PLScriptException ("Division by zero");
          return PLScriptValues.getAsBigDecimal (aLeft).remainder (aDivisor, MathContext.DECIMAL64);
        }
        case "==":
          return Boolean.valueOf (PLScriptValues.isEqual (aLeft, aRight));
        case "!=":
          return Boolean.valueOf (!PLScriptValues.isEqual (aLeft, aRight));
        case "<":
          return Boolean.valueOf (PLScriptValues.compare (aLeft, aRight) < 0);
        case "<=":
          return Boolean.valueOf (PLScriptValues.compare (aLeft, aRight) <= 0);
        case ">":
          return Boolean.valueOf (PLScriptValues.compare (aLeft, aRight) > 0);
        case ">=":
          return Boolean.valueOf (PLScriptValues.compare (aLeft, aRight) >= 0);
        default:
          throw new IllegalStateException ("Unsupported operator '" + m_sOperator + "'");
      }
    }
  }

  private static final class Conditional implements IPLExpression
  {
    private final IPLExpression m_aCondition;
    private final IPLExpression m_aThen;
    private final IPLExpression m_aElse;

    Conditional (@NonNull final IPLExpression aCondition,
                 @NonNull final IPLExpression aThen,
                 @NonNull final IPLExpression aElse)
    {
      m_aCondition = aCondition;
      m_aThen = aThen;
      m_aElse = aElse;
    }

    public Object evaluate (@NonNull final IPLExpressionContext aCtx)
    {
      return PLScriptValues.isTrue (m_aCondition.evaluate (aCtx)) ? m_aThen.evaluate (aCtx) : m_aElse.evaluate (aCtx);
    }
  }

  private static final String [] SYMBOLS = { "==", "!=", "<=", ">=", "&&", "||", "<", ">", "+", "-", "*", "/", "%", "!",
                                             "?", ":", ".", ",", "(", ")", "[", "]", "{", "}" };

  private final String m_sExpression;
  private final ICommonsList <Token> m_aTokens;
  private int m_nTokenIndex;

  private PLExpressionParser (@NonNull final String sExpression)
  {
    m_sExpression = sExpression;
    m_aTokens = _tokenize (sExpression);
  }

  @NonNull
  private PLScriptException _error (@NonNull final String sMessage, final int nPos)
  {
    return new PLScriptException ("Error in expression '" + m_sExpression + "' at position " + nPos + ": " + sMessage);
  }

  private static boolean _isNameStart (final char c)
  {
    return c == '_' || c >= 'a' && c <= 'z' || c >= 'A' && c <= 'Z';
  }

  private static boolean _isNamePart (final char c)
  {
    return _isNameStart (c) || c >= '0' && c <= '9';
  }

  private static boolean _isDigit (final char c)
  {
    return c >= '0' && c <= '9';
  }

  private int _readString (@NonNull final String s, final int nStart, @NonNull final StringBuilder aSB)
  {
    final char cQuote = s.charAt (nStart);
    int i = nStart + 1;
    while (i < s.length ())
    {
      final char c = s.charAt (i);
      if (c == cQuote)
        return i + 1;
      if (c == '\\')
      {
        if (i + 1 >= s.length ())
          break;
        final char cNext = s.charAt (i + 1);
        switch (cNext)
        {
          case 'n':
            aSB.append ('\n');
            break;
          case 't':
            aSB.append ('\t');
            break;
          case '\\':
          case '\'':
          case '"':
            aSB.append (cNext);
            break;
          default:
            throw _error ("Invalid escape sequence '\\" + cNext + "'", i);
        }
        i += 2;
      }
      else
      {
        aSB.append (c);
        i++;
      }
    }
    throw _error ("Unterminated string literal", nStart);
  }

  @NonNull
  private ICommonsList <Token> _tokenize (@NonNull final String s)
  {
    final ICommonsList <Token> ret = new CommonsArrayList <> ();
    int i = 0;
    final int nLen = s.length ();
    outer: while (i < nLen)
    {
      final char c = s.charAt (i);
      if (Character.isWhitespace (c))
      {
        i++;
        continue;
      }
      if (_isDigit (c))
      {
        final int nStart = i;
        while (i < nLen && _isDigit (s.charAt (i)))
          i++;
        if (i + 1 < nLen && s.charAt (i) == '.' && _isDigit (s.charAt (i + 1)))
        {
          i++;
          while (i < nLen && _isDigit (s.charAt (i)))
            i++;
        }
        ret.add (new Token (ETokenType.NUMBER, s.substring (nStart, i), nStart));
        continue;
      }
      if (_isNameStart (c))
      {
        final int nStart = i;
        while (i < nLen && _isNamePart (s.charAt (i)))
          i++;
        ret.add (new Token (ETokenType.NAME, s.substring (nStart, i), nStart));
        continue;
      }
      if (c == '\'' || c == '"')
      {
        final StringBuilder aSB = new StringBuilder ();
        final int nEnd = _readString (s, i, aSB);
        ret.add (new Token (ETokenType.STRING, aSB.toString (), i));
        i = nEnd;
        continue;
      }
      for (final String sSymbol : SYMBOLS)
        if (s.startsWith (sSymbol, i))
        {
          ret.add (new Token (ETokenType.SYMBOL, sSymbol, i));
          i += sSymbol.length ();
          continue outer;
        }
      throw _error ("Unexpected character '" + c + "'", i);
    }
    ret.add (new Token (ETokenType.END, "", nLen));
    return ret;
  }

  @NonNull
  private Token _peek ()
  {
    return m_aTokens.get (m_nTokenIndex);
  }

  @NonNull
  private Token _next ()
  {
    final Token ret = m_aTokens.get (m_nTokenIndex);
    if (ret.m_eType != ETokenType.END)
      m_nTokenIndex++;
    return ret;
  }

  private void _expectSymbol (@NonNull final String sSymbol)
  {
    final Token aToken = _next ();
    if (!aToken.isSymbol (sSymbol))
      throw _error ("Expected '" + sSymbol + "' but found '" + aToken.m_sText + "'", aToken.m_nPos);
  }

  @NonNull
  private ICommonsList <IPLExpression> _parseExpressionList (@NonNull final String sClosingSymbol)
  {
    final ICommonsList <IPLExpression> ret = new CommonsArrayList <> ();
    if (_peek ().isSymbol (sClosingSymbol))
    {
      _next ();
      return ret;
    }
    while (true)
    {
      ret.add (_parseExpression ());
      final Token aToken = _next ();
      if (aToken.isSymbol (sClosingSymbol))
        return ret;
      if (!aToken.isSymbol (","))
        throw _error ("Expected ',' or '" + sClosingSymbol + "' but found '" + aToken.m_sText + "'", aToken.m_nPos);
    }
  }

  @NonNull
  private IPLExpression _parseMapLiteral ()
  {
    final ICommonsOrderedMap <String, IPLExpression> aEntries = new CommonsLinkedHashMap <> ();
    if (_peek ().isSymbol ("}"))
    {
      _next ();
      return new MapLiteral (aEntries);
    }
    while (true)
    {
      final Token aKey = _next ();
      if (aKey.m_eType != ETokenType.NAME && aKey.m_eType != ETokenType.STRING)
        throw _error ("Expected a map key but found '" + aKey.m_sText + "'", aKey.m_nPos);
      _expectSymbol (":");
      aEntries.put (aKey.m_sText, _parseExpression ());
      final Token aToken = _next ();
      if (aToken.isSymbol ("}"))
        return new MapLiteral (aEntries);
      if (!aToken.isSymbol (","))
        throw _error ("Expected ',' or '}' but found '" + aToken.m_sText + "'", aToken.m_nPos);
    }
  }

  @NonNull
  private IPLExpression _parsePrimary ()
  {
    final Token aToken = _next ();
    switch (aToken.m_eType)
    {
      case NUMBER:
        return new Literal (new BigDecimal (aToken.m_sText));
      case STRING:
        return new Literal (aToken.m_sText);
      case NAME:
        switch (aToken.m_sText)
        {
          case "true":
            return new Literal (Boolean.TRUE);
          case "false":
            return new Literal (Boolean.FALSE);
          case "null":
            return new Literal (null);
          case "and":
          case "or":
          case "not":
          case "eq":
          case "ne":
          case "lt":
          case "le":
          case "gt":
          case "ge":
            throw _error ("The keyword '" + aToken.m_sText + "' cannot be used as a name", aToken.m_nPos);
          default:
            if (_peek ().isSymbol ("("))
            {
              _next ();
              return new Call (aToken.m_sText, _parseExpressionList (")"));
            }
            return new Variable (aToken.m_sText);
        }
      case SYMBOL:
        if (aToken.isSymbol ("("))
        {
          final IPLExpression ret = _parseExpression ();
          _expectSymbol (")");
          return ret;
        }
        if (aToken.isSymbol ("["))
          return new ListLiteral (_parseExpressionList ("]"));
        if (aToken.isSymbol ("{"))
          return _parseMapLiteral ();
        throw _error ("Unexpected '" + aToken.m_sText + "'", aToken.m_nPos);
      default:
        throw _error ("Unexpected end of expression", aToken.m_nPos);
    }
  }

  @NonNull
  private IPLExpression _parsePostfix ()
  {
    IPLExpression ret = _parsePrimary ();
    while (true)
    {
      final Token aToken = _peek ();
      if (aToken.isSymbol ("."))
      {
        _next ();
        final Token aName = _next ();
        if (aName.m_eType != ETokenType.NAME)
          throw _error ("Expected a member name after '.'", aName.m_nPos);
        ret = new Member (ret, aName.m_sText);
      }
      else
        if (aToken.isSymbol ("["))
        {
          _next ();
          final IPLExpression aIndex = _parseExpression ();
          _expectSymbol ("]");
          ret = new Index (ret, aIndex);
        }
        else
          return ret;
    }
  }

  @NonNull
  private IPLExpression _parseUnary ()
  {
    if (_peek ().isSymbol ("-"))
    {
      _next ();
      return new Negate (_parseUnary ());
    }
    return _parsePostfix ();
  }

  @NonNull
  private IPLExpression _parseMultiplicative ()
  {
    IPLExpression ret = _parseUnary ();
    while (true)
    {
      final Token aToken = _peek ();
      if (aToken.isSymbol ("*") || aToken.isSymbol ("/") || aToken.isSymbol ("%"))
      {
        _next ();
        ret = new Binary (aToken.m_sText, ret, _parseUnary ());
      }
      else
        return ret;
    }
  }

  @NonNull
  private IPLExpression _parseAdditive ()
  {
    IPLExpression ret = _parseMultiplicative ();
    while (true)
    {
      final Token aToken = _peek ();
      if (aToken.isSymbol ("+") || aToken.isSymbol ("-"))
      {
        _next ();
        ret = new Binary (aToken.m_sText, ret, _parseMultiplicative ());
      }
      else
        return ret;
    }
  }

  @Nullable
  private static String _getComparisonOperator (@NonNull final Token aToken)
  {
    if (aToken.m_eType == ETokenType.SYMBOL)
      switch (aToken.m_sText)
      {
        case "==":
        case "!=":
        case "<":
        case "<=":
        case ">":
        case ">=":
          return aToken.m_sText;
        default:
          return null;
      }
    if (aToken.m_eType == ETokenType.NAME)
      switch (aToken.m_sText)
      {
        case "eq":
          return "==";
        case "ne":
          return "!=";
        case "lt":
          return "<";
        case "le":
          return "<=";
        case "gt":
          return ">";
        case "ge":
          return ">=";
        default:
          return null;
      }
    return null;
  }

  @NonNull
  private IPLExpression _parseComparison ()
  {
    final IPLExpression aLeft = _parseAdditive ();
    final String sOperator = _getComparisonOperator (_peek ());
    if (sOperator == null)
      return aLeft;
    _next ();
    return new Binary (sOperator, aLeft, _parseAdditive ());
  }

  @NonNull
  private IPLExpression _parseNot ()
  {
    final Token aToken = _peek ();
    if (aToken.isSymbol ("!") || aToken.isName ("not"))
    {
      _next ();
      return new Not (_parseNot ());
    }
    return _parseComparison ();
  }

  @NonNull
  private IPLExpression _parseAnd ()
  {
    IPLExpression ret = _parseNot ();
    while (_peek ().isSymbol ("&&") || _peek ().isName ("and"))
    {
      _next ();
      ret = new AndOr (true, ret, _parseNot ());
    }
    return ret;
  }

  @NonNull
  private IPLExpression _parseOr ()
  {
    IPLExpression ret = _parseAnd ();
    while (_peek ().isSymbol ("||") || _peek ().isName ("or"))
    {
      _next ();
      ret = new AndOr (false, ret, _parseAnd ());
    }
    return ret;
  }

  @NonNull
  private IPLExpression _parseExpression ()
  {
    final IPLExpression aCondition = _parseOr ();
    if (!_peek ().isSymbol ("?"))
      return aCondition;
    _next ();
    final IPLExpression aThen = _parseExpression ();
    _expectSymbol (":");
    final IPLExpression aElse = _parseExpression ();
    return new Conditional (aCondition, aThen, aElse);
  }

  @NonNull
  private IPLExpression _parseComplete ()
  {
    final IPLExpression ret = _parseExpression ();
    final Token aToken = _peek ();
    if (aToken.m_eType != ETokenType.END)
      throw _error ("Unexpected '" + aToken.m_sText + "'", aToken.m_nPos);
    return ret;
  }

  /**
   * Parse an expression.
   *
   * @param sExpression
   *        The expression source. May not be <code>null</code>.
   * @return The parsed expression. Never <code>null</code>.
   * @throws PLScriptException
   *         on syntax errors
   */
  @NonNull
  public static IPLExpression parse (@NonNull final String sExpression)
  {
    ValueEnforcer.notNull (sExpression, "Expression");
    if (sExpression.trim ().isEmpty ())
      throw new PLScriptException ("The expression is empty");
    return new PLExpressionParser (sExpression)._parseComplete ();
  }
}
