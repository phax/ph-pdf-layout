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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.junit.Test;

import com.helger.collection.commons.CommonsHashMap;
import com.helger.collection.commons.ICommonsMap;
import com.helger.pdflayout.script.PLScriptException;

/**
 * Test class for {@link PLExpressionParser}, {@link PLTemplate} and the built-in functions.
 *
 * @author Philip Helger
 */
public final class PLExpressionParserTest
{
  /** 2026-12-13 10:15:30 in Vienna */
  private static final Clock CLOCK = Clock.fixed (Instant.parse ("2026-12-13T09:15:30Z"), ZoneId.of ("Europe/Vienna"));

  private static final class Ctx implements IPLExpressionContext
  {
    private final ICommonsMap <String, Object> m_aVars = new CommonsHashMap <> ();
    private final PLScriptFunctionRegistry m_aFunctions = PLScriptFunctionRegistry.createWithBuiltIns ();
    private Locale m_aLocale = Locale.ROOT;

    public boolean isVariableDefined (@NonNull final String sName)
    {
      return m_aVars.containsKey (sName);
    }

    public Object getVariable (@NonNull final String sName)
    {
      if (!m_aVars.containsKey (sName))
        throw new PLScriptException ("Undefined variable '" + sName + "'");
      return m_aVars.get (sName);
    }

    public IPLScriptFunction getFunction (@NonNull final String sName)
    {
      return m_aFunctions.getFunction (sName);
    }

    @NonNull
    public Locale getLocale ()
    {
      return m_aLocale;
    }

    @NonNull
    public Clock getClock ()
    {
      return CLOCK;
    }
  }

  @NonNull
  private static Ctx _ctx ()
  {
    final Ctx ret = new Ctx ();
    ret.m_aVars.put ("order",
                     Map.of ("number",
                             "A-17",
                             "lines",
                             List.of (Map.of ("name", "Apple", "qty", Integer.valueOf (3), "price", new BigDecimal ("1.20")),
                                      Map.of ("name", "Pear", "qty", Integer.valueOf (2), "price", Double.valueOf (0.5)),
                                      Map.of ("name", "Plum", "qty", Integer.valueOf (1), "tags", List.of ("x", "y"))),
                             "nested",
                             List.of (List.of (Integer.valueOf (1), Integer.valueOf (2)), List.of (Integer.valueOf (3)))));
    ret.m_aVars.put ("nothing", null);
    ret.m_aVars.put ("n", Integer.valueOf (7));
    return ret;
  }

  @Nullable
  private static Object _eval (@NonNull final String sExpr)
  {
    return PLExpressionParser.parse (sExpr).evaluate (_ctx ());
  }

  @NonNull
  private static String _evalStr (@NonNull final String sExpr)
  {
    return PLScriptValues.getAsString (_eval (sExpr));
  }

  @Test
  public void testLiteralsAndArithmetic ()
  {
    assertEquals ("7", _evalStr ("1 + 2 * 3"));
    assertEquals ("9", _evalStr ("(1 + 2) * 3"));
    assertEquals ("-4", _evalStr ("-(n - 3)"));
    assertEquals ("1", _evalStr ("n % 3"));
    assertEquals ("0.3", _evalStr ("0.1 + 0.2"));
    assertEquals ("3.5", _evalStr ("7 / 2"));
    assertEquals ("ab7", _evalStr ("'a' + \"b\" + n"));
    assertEquals ("it's", _evalStr ("'it\\'s'"));
    assertNull (_eval ("null"));
  }

  @Test
  public void testComparisonAndLogic ()
  {
    assertEquals (Boolean.TRUE, _eval ("n gt 5 and n lt 10"));
    assertEquals (Boolean.TRUE, _eval ("n == 7.0"));
    assertEquals (Boolean.TRUE, _eval ("n != '8'"));
    assertEquals (Boolean.FALSE, _eval ("not (n >= 7)"));
    assertEquals (Boolean.TRUE, _eval ("nothing == null || unknownFunctionNotCalled()"));
    assertEquals (Boolean.FALSE, _eval ("false && unknownFunctionNotCalled()"));
    assertEquals ("big", _evalStr ("n > 5 ? 'big' : 'small'"));
    assertEquals ("b", _evalStr ("n eq 1 ? 'a' : n eq 7 ? 'b' : 'c'"));
  }

  @Test
  public void testNavigation ()
  {
    assertEquals ("A-17", _evalStr ("order.number"));
    assertEquals ("Pear", _evalStr ("order.lines[1].name"));
    assertEquals ("y", _evalStr ("order.lines[2].tags[1]"));
    assertEquals ("3", _evalStr ("order.nested[1][0]"));
    assertEquals ("A-17", _evalStr ("order['number']"));
    // Null safe
    assertNull (_eval ("order.missing.deeper"));
    assertNull (_eval ("nothing.x"));
    assertNull (_eval ("order.lines[99]"));
    // Literals
    assertEquals ("[1, [2, 3]]", _evalStr ("[1, [2, 3]]"));
    assertEquals ("2", _evalStr ("{'a': 1, b: {c: 2}}.b.c"));
  }

  @Test
  public void testFunctions ()
  {
    assertEquals ("3", _evalStr ("size(order.lines)"));
    assertEquals ("4", _evalStr ("size('abcd')"));
    assertEquals (Boolean.TRUE, _eval ("empty(nothing)"));
    assertEquals (Boolean.FALSE, _eval ("empty(order.lines)"));
    assertEquals ("x", _evalStr ("default(nothing, 'x')"));
    assertEquals ("Apple, Pear, Plum", _evalStr ("join([order.lines[0].name, order.lines[1].name, order.lines[2].name], ', ')"));
    assertEquals ("6", _evalStr ("sum(order.lines, 'qty')"));
    assertEquals ("1.70", _evalStr ("sum(order.lines, 'price')"));
    assertEquals ("[0, 1, 2]", _evalStr ("range(0, 3)"));
    assertEquals ("1,234.57", _evalStr ("formatNumber(1234.567, '#,##0.00')"));
    assertEquals ("1.234,57", _evalStr ("formatNumber(1234.567, '#,##0.00', 'de-DE')"));
    assertEquals ("2.35", _evalStr ("round(2.345, 2)"));
    assertEquals ("ABC", _evalStr ("upper('abc')"));
    assertEquals (Boolean.TRUE, _eval ("contains(order.lines[2].tags, 'y')"));
    assertEquals (Boolean.TRUE, _eval ("contains(order, 'number')"));
    assertEquals ("aa", _evalStr ("alpha(26)"));
    assertEquals ("3", _evalStr ("size(keys(order))"));
  }

  @Test
  public void testListComprehension ()
  {
    assertEquals ("[Apple, Pear, Plum]", _evalStr ("[l.name for l in order.lines]"));
    assertEquals ("[Apple]", _evalStr ("[l.name for l in order.lines if l.qty gt 2]"));
    assertEquals ("[[Apple, 3], [Pear, 2]]", _evalStr ("[[l.name, l.qty] for l in order.lines if l.price ne null]"));
    assertEquals ("[2, 4, 6]", _evalStr ("[x * 2 for x in range(1, 4)]"));
    assertEquals ("[]", _evalStr ("[x for x in nothing]"));
    // The loop variable shadows a variable of the same name
    assertEquals ("[1, 2]", _evalStr ("[n for n in [1, 2]]"));
    assertEquals ("7", _evalStr ("n"));
    // Nested
    assertEquals ("[[1, 2], [2, 4]]", _evalStr ("[[x * y for y in [1, 2]] for x in [1, 2]]"));
    // Flatten and escape
    assertEquals ("[1, 2, 3, x]", _evalStr ("flatten([[1, 2], [], 3, null, ['x']])"));
    assertEquals ("[Apple, Pear, Plum]", _evalStr ("flatten([[l.name for x in [1]] for l in order.lines])"));
    assertEquals ("a\\*b\\_c", _evalStr ("escapeMarkup('a*b_c')"));
    // List concatenation
    assertEquals ("[a, 1, 2]", _evalStr ("['a'] + [x for x in [1, 2]]"));
    assertEquals ("[1][2]", _evalStr ("'[1]' + [2]"));

    for (final String sExpr : new String [] { "[x for]", "[x for 1 in y]", "[x for x of y]", "[x for in in y]", "[x for x in [1] if]" })
      try
      {
        PLExpressionParser.parse (sExpr);
        fail ("Expected a syntax error for: " + sExpr);
      }
      catch (final PLScriptException ex)
      {
        // expected
      }
  }

  @Test
  public void testStringFunctions ()
  {
    assertEquals ("Hello", _evalStr ("capitalize('hello')"));
    assertEquals ("", _evalStr ("capitalize('')"));
    assertEquals ("llo", _evalStr ("substring('hello', 2)"));
    assertEquals ("el", _evalStr ("substring('hello', 1, 3)"));
    assertEquals ("lo", _evalStr ("substring('hello', -2)"));
    assertEquals ("hello", _evalStr ("substring('hello', -99, 99)"));
    assertEquals ("", _evalStr ("substring('hello', 3, 1)"));
    assertEquals ("2", _evalStr ("indexOf('hello', 'l')"));
    assertEquals ("3", _evalStr ("lastIndexOf('hello', 'l')"));
    assertEquals ("-1", _evalStr ("indexOf('hello', 'x')"));
    assertEquals (Boolean.TRUE, _eval ("startsWith(order.number, 'A-')"));
    assertEquals (Boolean.FALSE, _eval ("endsWith(order.number, 'A')"));
    assertEquals ("a-b-c", _evalStr ("replace('a.b.c', '.', '-')"));
    assertEquals ("A-#-#", _evalStr ("replaceRegex('A-17-4', '[0-9]+', '#')"));
    assertEquals ("17/A", _evalStr ("replaceRegex(order.number, '([A-Z])-([0-9]+)', '$2/$1')"));
    assertEquals (Boolean.TRUE, _eval ("matches(order.number, '[A-Z]-[0-9]+')"));
    assertEquals (Boolean.FALSE, _eval ("matches(order.number, '[0-9]+')"));
    assertEquals ("[a, , b]", _evalStr ("split('a;;b', ';')"));
    assertEquals ("[]", _evalStr ("split('', ';')"));
    assertEquals ("[1, 2]", _evalStr ("split('1, 2', ', ')"));
    assertEquals ("00042", _evalStr ("padLeft(42, 5, '0')"));
    assertEquals ("ab  ", _evalStr ("padRight('ab', 4)"));
    assertEquals ("toolong", _evalStr ("padLeft('toolong', 3)"));
    assertEquals ("Hello…", _evalStr ("truncate('Hello world', 6)"));
    assertEquals ("He...", _evalStr ("truncate('Hello world', 5, '...')"));
    assertEquals ("Hello", _evalStr ("truncate('Hello', 5)"));

    for (final String sExpr : new String [] { "replace('a', '', 'b')",
                                              "replaceRegex('a', '(', 'b')",
                                              "replaceRegex('a', 'a', '$9')",
                                              "matches('a', '[')",
                                              "split('a', '')",
                                              "padLeft('a', 3, 'xy')",
                                              "truncate('abc', 0, '...')" })
      try
      {
        _eval (sExpr);
        fail ("Expected an error for: " + sExpr);
      }
      catch (final PLScriptException ex)
      {
        // expected
      }
  }

  @Test
  public void testMathFunctions ()
  {
    // Rounding modes: important for invoices
    assertEquals ("2.35", _evalStr ("round(2.345, 2)"));
    assertEquals ("2.34", _evalStr ("round(2.345, 2, 'half-even')"));
    assertEquals ("2.36", _evalStr ("round(2.355, 2, 'HALF_EVEN')"));
    assertEquals ("2.34", _evalStr ("round(2.345, 2, 'half-down')"));
    assertEquals ("2.35", _evalStr ("round(2.341, 2, 'up')"));
    assertEquals ("2.34", _evalStr ("round(2.349, 2, 'down')"));
    assertEquals ("-2.34", _evalStr ("round(-2.349, 2, 'ceiling')"));
    assertEquals ("-2.35", _evalStr ("round(-2.341, 2, 'floor')"));
    assertEquals ("3", _evalStr ("round(2.5)"));
    assertEquals ("2", _evalStr ("round(2.5, null, 'half-even')"));
    assertNull (_eval ("round(nothing, 2)"));
    // Cash rounding
    assertEquals ("12.35", _evalStr ("roundTo(12.37, 0.05)"));
    assertEquals ("12.40", _evalStr ("roundTo(12.375, 0.05)"));
    assertEquals ("12.35", _evalStr ("roundTo(12.375, 0.05, 'down')"));
    assertEquals ("1250", _evalStr ("roundTo(1234, 50)"));
    assertNull (_eval ("roundTo(nothing, 0.05)"));

    assertEquals ("2", _evalStr ("floor(2.9)"));
    assertEquals ("-3", _evalStr ("floor(-2.1)"));
    assertEquals ("2.4", _evalStr ("floor(2.49, 1)"));
    assertEquals ("3", _evalStr ("ceil(2.1)"));
    assertEquals ("2.5", _evalStr ("ceil(2.41, 1)"));
    assertEquals ("7", _evalStr ("abs(-7)"));
    assertEquals ("1.5", _evalStr ("min(3, 1.5, n)"));
    assertEquals ("7", _evalStr ("max(3, 1.5, n, nothing)"));
    assertEquals ("1", _evalStr ("min([3, 1, 2])"));
    assertNull (_eval ("max([])"));
    assertEquals ("1024", _evalStr ("pow(2, 10)"));
    assertEquals ("0.25", _evalStr ("pow(2, -2)"));
    assertEquals ("1.5", _evalStr ("sqrt(2.25)"));

    for (final String sExpr : new String [] { "round(1, 2, 'sometimes')",
                                              "round(1, 2, 'unnecessary')",
                                              "roundTo(1, 0)",
                                              "sqrt(-1)",
                                              "pow(2, 1000)",
                                              "min()" })
      try
      {
        _eval (sExpr);
        fail ("Expected an error for: " + sExpr);
      }
      catch (final PLScriptException ex)
      {
        // expected
      }
  }

  @Test
  public void testErrors ()
  {
    for (final String sExpr : new String [] { "1 +", "(1", "'abc", "a.", "1 2", "and", "#", "f(1,", "[1 2]" })
      try
      {
        PLExpressionParser.parse (sExpr);
        fail ("Expected a syntax error for: " + sExpr);
      }
      catch (final PLScriptException ex)
      {
        assertTrue (ex.getMessage (), ex.getMessage ().contains ("expression"));
      }

    for (final String sExpr : new String [] { "undefinedVar", "noSuchFunction()", "1 / 0", "n.x", "'a' - 1", "size(1, 2)" })
      try
      {
        _eval (sExpr);
        fail ("Expected an evaluation error for: " + sExpr);
      }
      catch (final PLScriptException ex)
      {
        // expected
      }
  }

  @Test
  public void testTemplate ()
  {
    final Ctx aCtx = _ctx ();
    assertEquals ("Order A-17 has 3 lines", PLTemplate.parse ("Order #{order.number} has #{size(order.lines)} lines").evaluate (aCtx));
    // Single expression keeps the type
    final Object aList = PLTemplate.parse ("#{order.lines}").evaluate (aCtx);
    assertTrue (aList instanceof List <?>);
    assertTrue (PLTemplate.parse ("#{order.lines}").isSingleExpression ());
    assertFalse (PLTemplate.parse (" #{order.lines}").isSingleExpression ());
    // Escape and braces inside expressions
    assertEquals ("literal #{x}", PLTemplate.parse ("literal ##{x}").evaluate (aCtx));
    assertEquals ("v=1}", PLTemplate.parse ("v=#{ {'a': '1}'}.a }").evaluate (aCtx));
    // Page placeholders and rich text markup pass through
    assertEquals ("${total-page-count} {color:#ff0000}", PLTemplate.parse ("${total-page-count} {color:#ff0000}").evaluate (aCtx));
    assertTrue (PLTemplate.parse ("no expressions").isLiteralOnly ());
  }

  @NonNull
  private static String _evalStr (@NonNull final String sExpr, @NonNull final Locale aLocale)
  {
    final Ctx aCtx = _ctx ();
    aCtx.m_aLocale = aLocale;
    aCtx.m_aVars.put ("d", LocalDate.of (2026, 3, 5));
    aCtx.m_aVars.put ("zdt", ZonedDateTime.of (2026, 3, 5, 14, 7, 9, 0, ZoneId.of ("Europe/Vienna")));
    aCtx.m_aVars.put ("instant", Instant.parse ("2026-03-05T13:07:09Z"));
    return PLScriptValues.getAsString (PLExpressionParser.parse (sExpr).evaluate (aCtx));
  }

  @Test
  public void testLocaleNumberFormatting ()
  {
    final Locale aDE = Locale.GERMANY;
    // Default locale of the context
    assertEquals ("1.234,57", _evalStr ("formatNumber(1234.567, '#,##0.00')", aDE));
    assertEquals ("1,234.57", _evalStr ("formatNumber(1234.567, '#,##0.00')", Locale.US));
    // Explicit locale wins
    assertEquals ("1,234.57", _evalStr ("formatNumber(1234.567, '#,##0.00', 'en-US')", aDE));
    // Locale default number format
    assertEquals ("1.234,567", _evalStr ("formatNumber(1234.567)", aDE));
    assertEquals ("1,234.567", _evalStr ("formatNumber(1234.567, null, 'en-US')", aDE));
    // Currency and percent
    assertEquals ("$1,234.50", _evalStr ("formatCurrency(1234.5, 'USD')", Locale.US));
    assertEquals ("1.234,50 €", _evalStr ("formatCurrency(1234.5, 'EUR')", aDE).replace ('\u00a0', ' '));
    assertEquals ("¥1,235", _evalStr ("formatCurrency(1234.5, 'JPY', 'en-US')", aDE));
    assertEquals ("12.5%", _evalStr ("formatPercent(0.125, 1)", Locale.US));
    assertEquals ("13 %", _evalStr ("formatPercent(0.125)", aDE).replace ('\u00a0', ' '));
    assertEquals ("de-DE", _evalStr ("locale()", aDE));
  }

  @Test
  public void testDateTime ()
  {
    final Locale aDE = Locale.GERMANY;
    assertEquals ("2026-12-13", _evalStr ("today()", aDE));
    assertEquals ("10:15", _evalStr ("formatTime(now(), 'HH:mm')", aDE));
    assertEquals ("2026-03-05", _evalStr ("date('2026-03-05')", aDE));
    assertEquals ("2026-03-05", _evalStr ("date(2026, 3, 5)", aDE));
    assertEquals ("2026-03-05", _evalStr ("date(zdt)", aDE));
    assertEquals ("14:07:09", _evalStr ("time(zdt)", aDE));
    assertEquals ("08:30", _evalStr ("time(8, 30)", aDE));
    assertEquals ("2026-03-05T08:30", _evalStr ("dateTime(d, '08:30')", aDE));
    assertEquals ("2026-03-05T08:30", _evalStr ("dateTime('2026-03-05T08:30')", aDE));

    // Formatting with styles and patterns, locale dependent
    assertEquals ("05.03.2026", _evalStr ("formatDate(d)", aDE));
    assertEquals ("05.03.26", _evalStr ("formatDate(d, 'short')", aDE));
    assertEquals ("5. März 2026", _evalStr ("formatDate(d, 'long')", aDE));
    assertEquals ("Donnerstag, 5. März 2026", _evalStr ("formatDate(d, 'full')", aDE));
    assertEquals ("Thursday, March 5, 2026", _evalStr ("formatDate(d, 'full', 'en-US')", aDE));
    assertEquals ("März 2026", _evalStr ("formatDate('2026-03-05', 'MMMM yyyy')", aDE));
    assertEquals ("14:07", _evalStr ("formatTime(zdt, 'short')", aDE));
    assertEquals ("05.03.2026, 14:07:09", _evalStr ("formatDateTime(zdt)", aDE));
    assertEquals ("05.03.2026 14:07 MEZ", _evalStr ("formatDateTime(zdt, 'dd.MM.yyyy HH:mm z')", aDE));
    // Instants and local date times use the zone of the clock
    assertEquals ("14:07", _evalStr ("formatTime(instant, 'HH:mm')", aDE));
    assertEquals ("2026-03-05 08:30 +0100", _evalStr ("formatDateTime(dateTime(d, '08:30'), 'yyyy-MM-dd HH:mm Z')", aDE));
    assertEquals ("", _evalStr ("formatDate(null)", aDE));

    // Arithmetic, fields and comparison
    assertEquals ("2026-04-04", _evalStr ("plusDays(d, 30)", aDE));
    assertEquals ("2025-12-05", _evalStr ("plusMonths(d, -3)", aDE));
    assertEquals ("09:00", _evalStr ("plusMinutes(time(8, 30), 30)", aDE));
    assertEquals ("30", _evalStr ("daysBetween(d, plusDays(d, 30))", aDE));
    assertEquals ("2026/3/5/4", _evalStr ("year(d) + '/' + month(d) + '/' + day(d) + '/' + dayOfWeek(d)", aDE));
    assertEquals ("14", _evalStr ("hour(zdt)", aDE));
    assertEquals ("true", _evalStr ("d lt plusDays(d, 1)", aDE));
    assertEquals ("true", _evalStr ("d eq date('2026-03-05')", aDE));

    for (final String sExpr : new String [] { "date('05.03.2026')",
                                              "date(2026, 2, 30)",
                                              "formatDate(d, 'qqqqqqq')",
                                              "plusHours(d, 1)",
                                              "hour(d)",
                                              "formatCurrency(1, 'XXXX')" })
      try
      {
        _evalStr (sExpr, aDE);
        fail ("Expected an error for: " + sExpr);
      }
      catch (final PLScriptException ex)
      {
        // expected
      }
  }
}
