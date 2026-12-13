# ph-pdf-layout script language (PLScript)

Status: draft 1, prototype in module `ph-pdf-layout-script` (since v8.4.6).

PLScript is an XML based language for describing documents on top of ph-pdf-layout. A script is a
*template*: it is combined with structured input data (values, lists and maps, nested to any depth)
and evaluated into a `PageLayoutPDF`, which is then rendered with the normal ph-pdf-layout API.

```
script (XML) ──parse──▶ PLScript ──evaluate (data)──▶ PageLayoutPDF ──renderTo──▶ PDF
```

Design goals:

* **Declarative layout.** Every layout element maps 1:1 onto a ph-pdf-layout class (`PLText`,
  `PLTable`, `PLHBox`, ...). Nothing is drawn that the Java API cannot draw.
* **Data driven.** Loops, conditions, variables and macros turn nested input data into elements.
  Lists in lists are handled by nested `<for-each>` and by recursive macros.
* **Context independent control flow.** `<for-each>`, `<if>`, `<choose>`, `<let>` and `<call>` work
  in every content position, so they can produce table rows, table cells, hbox columns, list items or
  page set elements alike.
* **CSS-like styling.** Named styles, and inheritance of the text properties (font, size, colour,
  ...) from the enclosing elements.
* **XML first.** XML keeps parsing trivial (ph-commons microdom) and makes XSD validation and editor
  support possible. The element model is independent of XML, so a more compact syntax can be added
  later as a second front end.

## 1. A first example

```xml
<?xml version="1.0" encoding="UTF-8"?>
<document xmlns="urn:com:helger:pdflayout:script:1.0" version="1.0" title="Invoice #{invoice.number}" font-size="10">
  <style id="h1" font-weight="bold" font-size="18" color="#003366" margin-bottom="8" />
  <style id="th" font-weight="bold" fill-color="#e0e0e0" padding="3" />
  <style id="td" padding="3" />

  <pageset size="A4" margin="20mm">
    <footer>
      <text text-align="right" replace-placeholders="true" font-size="8">Page ${total-page-number} of ${total-page-count}</text>
    </footer>

    <text style="h1">Invoice #{invoice.number}</text>

    <table widths="* 60 80" header-rows="1" grid="full" grid-style="0.5 #808080">
      <row>
        <cell style="th">Item</cell>
        <cell style="th" text-align="right">Qty</cell>
        <cell style="th" text-align="right">Amount</cell>
      </row>
      <for-each var="line" in="invoice.lines" status="s">
        <row fill-color="#{s.index % 2 eq 1 ? '#f4f4f4' : null}">
          <cell style="td">#{line.name}</cell>
          <cell style="td" text-align="right">#{line.qty}</cell>
          <cell style="td" text-align="right">#{formatNumber(line.amount, '#,##0.00')}</cell>
        </row>
      </for-each>
    </table>
  </pageset>
</document>
```

```java
final PLScript aScript = PLScript.read (new ClassPathResource ("invoice.xml"));
final PageLayoutPDF aPDF = new PLScriptInterpreter ().createLayout (aScript, Map.of ("invoice", aInvoiceData));
aPDF.renderTo (new File ("invoice.pdf"));
```

## 2. Lexical rules

* Namespace: `urn:com:helger:pdflayout:script:1.0`. All elements must be in this namespace. The
  number in the namespace is the major version: it changes only for incompatible changes of the
  language.
* Version: the required attribute `version` of `<document>` declares the version of the language
  the script is written for, currently `1.0` (`PLScript.CURRENT_VERSION`). A fix that changes the
  output of existing scripts only applies to scripts that declare the version introducing it, so
  existing scripts keep their output. An unknown version is an error. The value is a literal, not
  an expression.
* XML Schema: `schemas/ph-pdf-layout-script-1.0.xsd` in the jar (`CPLScriptXSD.getXSD_1_0 ()`),
  for editor support. It checks the element structure and the attribute names; all attribute values
  are strings, as they may contain templates. `for-each`, `if` and `choose` are declared per content
  position, so e.g. a `for-each` in a `<table>` may only contain rows. Only the content of `<macro>`
  and `<call>` is checked "lax", because it depends on the position where it is used. Scripts are
  not validated against the schema when they are parsed; the evaluation checks more than the schema
  can express. `schemas/ph-pdf-layout-script-1.0.rnc` describes the same structure in RELAX NG
  compact syntax for reading; it is informative and not used by the library.
* All element and attribute names are lower case, words separated by `-`.
* Unknown elements and unknown attributes on an element are errors (typo protection). Attributes
  that come from a style are not checked, because a style can be shared by different element types.
* Error messages contain the path of the failing element, e.g.
  `/document/pageset[1]/table[2]/for-each[1]/row[1]`.

## 3. Values and data model

Script values have the following types:

| Type | Java representation (input) | Notes |
|------|-----------------------------|-------|
| null | `null` | renders as empty string |
| boolean | `Boolean` | |
| number | any `Number` | computed as `BigDecimal` |
| string | any `CharSequence` | |
| list | `List`, any `Iterable`, Java arrays | index access `x[0]` |
| map | `Map` with string keys | member access `x.key` or `x['key']` |
| date | `LocalDate` | ISO string form `2026-03-05` |
| time | `LocalTime` | ISO string form `08:30` |
| date time | `LocalDateTime`, `ZonedDateTime`, `OffsetDateTime` | `Instant`, `java.util.Date` and `Calendar` are converted to `ZonedDateTime` in the zone of the interpreter's clock |

Other Java objects are passed through unchanged and are displayed via `toString ()`. Input data is
given as a `Map <String, ?>`: each entry becomes a global variable.

Lists and maps nest without limit: a list of maps whose values are lists of maps etc. Expressions
navigate them (`order.lines[0].taxes[1].rate`), `<for-each>` iterates them, and recursive macros
render structures of unknown depth (see section 9).

## 4. Expressions and templates

### 4.1 Templates

Every attribute value and every text content is a *template*. `#{expr}` inside a template is
replaced by the value of the expression. `##{` produces a literal `#{`.

* If a template consists of exactly one `#{expr}` and nothing else, its value is the raw value of
  the expression (it keeps its type, so lists and maps can be passed to macros).
* Otherwise the parts are converted to strings and concatenated. `null` becomes the empty string.

`#{}` was chosen because `${...}` is already used by ph-pdf-layout page placeholders
(`${total-page-number}`), and `{...}` is used by the rich text markup (`{color:#ff0000}`). Both
pass through templates unchanged.

An attribute whose value evaluates to `null` or to an empty string counts as *not set*. This
allows conditional attributes like `fill-color="#{odd ? '#f4f4f4' : null}"`.

*Expression attributes* (`test`, `in`, `value`, `default`) contain an expression directly; the
`#{...}` wrapper is optional there: `test="empty(x)"` and `test="#{empty(x)}"` are the same.

### 4.2 Expression syntax

```
expr      := or ( '?' expr ':' expr )?
or        := and ( ( 'or' | '||' ) and )*
and       := not ( ( 'and' | '&&' ) not )*
not       := ( 'not' | '!' ) not | compare
compare   := additive ( op additive )?        op: == != < <= > >= eq ne lt le gt ge
additive  := multiply ( ( '+' | '-' ) multiply )*
multiply  := unary ( ( '*' | '/' | '%' ) unary )*
unary     := '-' unary | postfix
postfix   := primary ( '.' name | '[' expr ']' )*
primary   := number | string | 'true' | 'false' | 'null'
           | name                                 variable
           | name '(' ( expr ( ',' expr )* )? ')'  function call
           | '(' expr ')'
           | '[' ( expr ( ',' expr )* )? ']'      list literal
           | '[' expr 'for' name 'in' expr ( 'if' expr )? ']'   list comprehension
           | '{' ( key ':' expr ( ',' key ':' expr )* )? '}'   map literal, key = name or string
```

* Strings use single or double quotes; `\'`, `\"`, `\\`, `\n` and `\t` are the escapes.
* The word operators `eq ne lt le gt ge and or not` exist because `<` and `&` must be escaped in
  XML attributes.
* `+` adds when both operands are numbers, concatenates two lists, and otherwise concatenates
  strings.
* A list comprehension creates a list from another list (or the entries of a map):
  `[l.name for l in invoice.lines if l.amount gt 0]`. The loop variable is only visible inside the
  brackets and shadows a variable of the same name. `for`, `in` and `if` are keywords.
* `==`: two numbers compare numerically, otherwise the string forms are compared; `null` only
  equals `null`.
* `<`, `>` etc.: numbers compare numerically, two values of the same comparable type (e.g. two
  dates) by their natural order, everything else by the string forms.
* Truthiness: `null`, `false`, `0`, `""`, empty list and empty map are false, all else is true.
* Navigation is null safe: `a.b.c` is `null` if `a` or `a.b` is `null`. A missing map key is
  `null`. A list index out of range is `null`. An *undefined variable* is an error.
* Arithmetic uses `BigDecimal` with `MathContext.DECIMAL64`. Use `formatNumber` for display.

### 4.3 Built-in functions

| Function | Result |
|----------|--------|
| `size(x)` | length of a string, size of a list or map, 0 for null |
| `empty(x)` | true for null, `""`, empty list or map |
| `default(x, y)` | `x` unless it is null or `""`, else `y` |
| `str(x)` | string form |
| `upper(s)`, `lower(s)`, `trim(s)`, `capitalize(s)` | string operations (`capitalize` makes the first character upper case) |
| `concat(a, b, ...)` | string concatenation |
| `repeat(s, n)` | `s` repeated `n` times |
| `substring(s, start)`, `substring(s, start, end)` | part of `s` from `start` (inclusive) to `end` (exclusive); negative values count from the end, values outside of `s` are limited to it |
| `indexOf(s, x)`, `lastIndexOf(s, x)` | position of the first or last occurrence of `x`, `-1` if not contained |
| `startsWith(s, x)`, `endsWith(s, x)` | true if `s` starts or ends with `x` |
| `replace(s, x, y)` | replaces all occurrences of the text `x` with `y` |
| `replaceRegex(s, regex, y)` | replaces all matches of a Java regular expression; `y` may refer to groups as `$1` |
| `matches(s, regex)` | true if the whole of `s` matches the Java regular expression |
| `split(s, sep)` | list of the parts of `s` separated by the text `sep`; an empty string gives an empty list |
| `padLeft(s, n)`, `padLeft(s, n, c)`, `padRight(...)` | `s` filled up to `n` characters with `c` (default space), e.g. `padLeft(42, 5, '0')` gives `00042` |
| `truncate(s, n)`, `truncate(s, n, suffix)` | `s` shortened to at most `n` characters including the suffix (default `…`) |
| `join(list, sep)` | joins the string forms |
| `contains(x, y)` | list contains element, map contains key, string contains substring |
| `flatten(list)` | the elements of the lists in `list` in one list; other elements are kept, null is left out |
| `keys(map)` | list of keys |
| `entries(map)` | list of `{key, value}` maps |
| `range(from, to)` | list of integers from `from` (inclusive) to `to` (exclusive) |
| `sum(list)`, `sum(list, 'field')` | sum of the numbers, or of one field of a list of maps |
| `round(x)`, `round(x, scale)`, `round(x, scale, mode)` | `x` rounded to `scale` decimals (default 0) |
| `roundTo(x, increment)`, `roundTo(x, increment, mode)` | `x` rounded to a multiple of `increment`, e.g. `roundTo(12.37, 0.05)` gives `12.35` (cash rounding) |
| `floor(x)`, `floor(x, scale)`, `ceil(x)`, `ceil(x, scale)` | rounded down or up (towards negative or positive infinity) |
| `abs(x)` | absolute value |
| `min(a, b, ...)`, `max(a, b, ...)`, `min(list)`, `max(list)` | smallest or largest number; null values are ignored, null if there is none |
| `pow(x, n)` | `x` to the power of the integer `n` (-999 to 999) |
| `sqrt(x)` | square root |
| `alpha(n)` | 0-based index as letters: `a` ... `z`, `aa`, ... |
| `raw(s)` | marks a string as rich text markup, so it is not escaped (see `<richtext>`) |
| `placeholder(name)` | a page placeholder like `${total-page-count}` that is not escaped, so it is replaced in texts with `replace-placeholders="true"` (see `<placeholder>`) |
| `escapeMarkup(s)` | escapes the markup characters of `s`, to build markup from values: `raw('**' + escapeMarkup(name) + '**')` |

The rounding `mode` is one of `half-up` (the default), `half-down`, `half-even` (banker's
rounding), `up` (away from zero), `down` (towards zero), `ceiling` and `floor`, like
`java.math.RoundingMode` (case insensitive, `-` or `_`). The functions for numbers return null if
the number is null. All calculations use `BigDecimal` with a precision of 16 digits.

```
#{round(net * rate / 100, 2, 'half-even')}
#{formatNumber(roundTo(total, 0.05), '#,##0.00')}
```

### 4.4 Locale based formatting

All formatting functions use the *document locale* unless a locale is passed as the last argument
(a BCP 47 language tag like `'de-AT'` or `'en-US'`). The document locale is the `locale` attribute
of `<document>`; without it the default locale of the interpreter is used
(`PLScriptInterpreter.setDefaultLocale`, default `Locale.ROOT`). Rounding is always half up.

| Function | Result |
|----------|--------|
| `formatNumber(x)` | the locale's standard number format, e.g. `1.234,567` for `de-DE` |
| `formatNumber(x, pattern)`, `formatNumber(x, pattern, locale)` | `java.text.DecimalFormat` pattern with the locale's symbols, e.g. `'#,##0.00'` |
| `formatCurrency(x, code)`, `formatCurrency(x, code, locale)` | currency format for the ISO 4217 code, with the currency's number of decimals, e.g. `1.234,50 €` |
| `formatPercent(x)`, `formatPercent(x, digits)`, `formatPercent(x, digits, locale)` | percentage, `0.125` becomes `13 %` (`de-DE`) or with 1 digit `12.5%` (`en-US`) |
| `locale()` | the document locale as language tag |

Passing `null` as pattern uses the locale's standard format: `formatNumber(x, null, 'en-US')`.

### 4.5 Dates and times

Dates and times come from the input data (see section 3), from ISO 8601 strings, or from these
functions. Wherever a date or time is expected, an ISO string is accepted as well
(`'2026-03-05'`, `'08:30'`, `'2026-03-05T08:30'`, `'2026-03-05T08:30+01:00[Europe/Vienna]'`).

| Function | Result |
|----------|--------|
| `now()` | current date time (`ZonedDateTime`) from the interpreter's clock |
| `today()` | current date (`LocalDate`) from the interpreter's clock |
| `date(x)`, `date(year, month, day)` | the date part of a value, or a new date |
| `time(x)`, `time(hour, minute)`, `time(hour, minute, second)` | the time part of a value, or a new time |
| `dateTime(x)`, `dateTime(date, time)` | a date time; a date becomes the start of the day |
| `formatDate(x)`, `formatDate(x, styleOrPattern)`, `formatDate(x, styleOrPattern, locale)` | the date part, formatted |
| `formatTime(x, ...)` | the time part, formatted (same arguments) |
| `formatDateTime(x, ...)` | date and time, formatted (same arguments) |
| `plusYears`, `plusMonths`, `plusWeeks`, `plusDays`, `plusHours`, `plusMinutes`, `plusSeconds` `(x, n)` | `x` moved by `n` units; `n` may be negative |
| `daysBetween(a, b)` | number of days from `a` to `b` |
| `year`, `month`, `day`, `dayOfWeek` (1 = Monday), `dayOfYear`, `hour`, `minute`, `second` `(x)` | a field as number |

`styleOrPattern` is either a style (`short`, `medium`, `long`, `full`; default `medium`) that is
localised for the locale, or a `java.time.format.DateTimeFormatter` pattern like
`'dd.MM.yyyy HH:mm'` or `'MMMM yyyy'` (month names are localised as well). Examples for `de-DE`
and the date 2026-03-05: `short` gives `05.03.26`, `medium` `05.03.2026`, `long` `5. März 2026`,
`full` `Donnerstag, 5. März 2026`.

Local date times are put into the zone of the interpreter's clock for formatting, so that the
styles `long` and `full` and zone patterns (`z`, `Z`) work. A `LocalTime` has no zone and therefore
cannot be formatted with `long` or `full`. Set a fixed clock with `PLScriptInterpreter.setClock`
for reproducible output, e.g. in tests.

The exact output of the localised styles comes from the CLDR data of the JDK and can differ
slightly between JDK versions; use patterns where the exact output matters.

Additional functions can be registered from Java via
`PLScriptInterpreter.registerFunction (String, IPLScriptFunction)`.

## 5. Units and value syntax

| Kind | Syntax | Examples |
|------|--------|----------|
| length | number with optional unit `pt` (default), `mm`, `cm`, `in` | `10`, `12.5pt`, `20mm`, `1in` |
| rectangle (margin, padding) | 1 to 4 lengths, CSS order top right bottom left | `10`, `10 20`, `5 10 5 10` |
| width / height spec | `auto`, `*`, `50%` or a length | `widths="* 60 25%"` |
| colour | `#rrggbb`, `rgb(r, g, b)` or a name (`black`, `white`, `gray`, `light-gray`, `dark-gray`, `red`, `pink`, `orange`, `yellow`, `green`, `magenta`, `cyan`, `blue`) | `#003366` |
| border style | `width [colour] [dash d1 d2 ...]`, or `none` | `0.5 #808080`, `1 red dash 3 2` |
| boolean | `true` / `false` | |

ph-pdf-layout distributes `*` columns evenly; weighted stars (`2*`) do not exist in the library and
are rejected. Use percentages for weighted columns.

## 6. Document structure

```
document
├── param*                 parameters with defaults
├── function*              functions that return values
├── style*                 named styles
├── macro*                 reusable fragments
├── font-family*           fonts from the class path, with fallbacks
├── let*                   global variables
├── watermark*             drawn on every page of the document
├── outline?               PDF bookmarks
└── pageset+               (also produced by for-each/if/call)
    ├── placeholder*       custom page placeholders
    ├── header | first-page-header | footer | first-page-footer
    └── content elements
```

### `<document>`

| Attribute | Meaning |
|-----------|---------|
| `version` | required: the version of the language, currently `1.0` (see section 2) |
| `locale` | locale for formatting numbers, dates and times (BCP 47 tag, e.g. `de-AT`); evaluated first |
| `title`, `author`, `creator`, `subject`, `keywords`, `language` | document metadata |
| `compress` | compress the PDF (boolean) |
| `tagged` | create a tagged PDF (boolean) |
| `leading-page-count`, `trailing-page-count` | number of pages that are prepended or appended to the PDF later; the total page placeholders take them into account |
| `total-page-count` | a fixed value for the total page count; cannot be combined with the two attributes above |
| text properties | defaults for the whole document (section 7) |

### `<param>`

A parameter of the script: a value with this name in the data is used, otherwise the default. If
both are maps, they are merged: the provided entries replace the default entries, so that e.g. a
theme or a set of labels can be changed partially. Without `default` the parameter is required,
unless `required="false"` (then it is null). The defaults are evaluated in document order, before
the attributes of `<document>`, so `locale="#{language}"` works.

```xml
<param name="language" default="'en'" />
<param name="theme" default="{accent: '#245c64', muted: '#667085'}" />
<param name="labels" default="{issueDate: 'Invoice issue date', due: 'Amount due'}" />
...
<style id="accent" color="#{theme.accent}" />
<text style="accent">#{labels.issueDate}</text>
```

```java
aInterpreter.createLayout (aScript, Map.of ("invoice", aInvoice, "theme", Map.of ("accent", "#003366")));
```

### `<font-family>`

Declares a font family that can be used in `font-family` attributes, similar to a CSS font stack:

```xml
<font-family id="body" fonts="'Open Sans', Roboto, helvetica" />
<font-family id="cjk" fonts="Noto Sans SC, body" hhea-line-height="true" />
```

| Attribute | Meaning |
|-----------|---------|
| `id` | the name used in `font-family` attributes (required); overrides a family of the same name registered in the interpreter |
| `fonts` | comma separated candidates, optionally quoted (required) |
| `hhea-line-height` | use the line height of the font's HHEA table (boolean, default `false`); recommended for Noto and Kurinto fonts |

The first available candidate is used. A candidate is either the name of a known font family (the
standard families, families registered in the interpreter, and families declared before) or the
name of a font on the class path, as provided by the `ph-fonts-*` libraries (e.g. `Open Sans`,
`Roboto`, `Lato 2`, `Noto Sans SC`, case insensitive). For such a font, the regular, bold, italic
and bold italic variants are chosen by style and weight; a missing variant is replaced by the
closest existing one. If no candidate is available, `helvetica` is used and a warning is logged,
so a script also works when a font library is missing. The fonts are loaded once per interpreter.
`<font-family>` is only allowed directly in `<document>` and does not evaluate expressions.

### `<watermark>`

A text watermark, drawn behind the content of every page of the document (`PLTextWatermark`,
added with `PageLayoutPDF.addWatermark`). ph-pdf-layout has no watermarks per page set. Several
watermarks are drawn in document order; `<for-each>` and `<if>` can produce them from data.

| Attribute | Meaning | Default |
|-----------|---------|---------|
| `text` | the watermark text (required) | |
| `font-family`, `font-weight`, `font-style` | the font; inherited from the document like for text | `helvetica`, normal |
| `font-size` | size in points; *not* inherited | `72` |
| `color` | colour; *not* inherited | `#cccccc` |
| `opacity` | `0` to `1` | `1` |
| `rotation` | degrees, counter clockwise | `45` |
| `position` | `center`, `top`, `bottom`, `bottom-right` | `center` |
| `edge-distance` | distance to the page edge for the non centred positions (length) | `10` |

```xml
<watermark text="DRAFT" font-weight="bold" opacity="0.3" />
<if test="not invoice.paid">
  <watermark text="UNPAID" font-size="14" color="red" position="top" />
</if>
```

### `<outline>`

The document outline (PDF bookmarks, `PLOutlineBuilder`). At most one `<outline>` is allowed. It
contains `<entry>` elements, which can be nested and produced by control elements:

| Attribute | Meaning |
|-----------|---------|
| `expanded` (`<outline>`) | whether the entries are initially expanded (boolean, default `true`) |
| `title` (`<entry>`) | the title of the bookmark (required) |
| `target` (`<entry>`) | the `id` of the element the bookmark jumps to; without it the entry only groups its children |

```xml
<outline>
  <for-each var="ch" in="chapters">
    <entry title="#{ch.title}" target="ch-#{ch.number}" />
  </for-each>
</outline>
...
<text id="ch-#{ch.number}" font-weight="bold">#{ch.title}</text>
```

### `<pageset>`

| Attribute | Meaning |
|-----------|---------|
| `size` | `A0`-`A6`, `letter`, `legal`, `tabloid` (default `A4`) |
| `orientation` | `portrait` (default) or `landscape` |
| `width`, `height` | custom page size (lengths), instead of `size` |
| `margin`, `margin-top`, ..., `padding`, `padding-top`, ... | page margin and padding |
| `border`, `border-top`, ... | page border |
| `fill-color` | page background |
| text properties | defaults for this page set |

Children: `<header>`, `<footer>`, `<first-page-header>`, `<first-page-footer>` (each contains
content; several elements are stacked in a vbox), followed by content elements. A
`first-page-*` element switches on the "different first page" mode; an empty one means "no header
(or footer) on the first page".

`<placeholder name value>` defines a custom placeholder for this page set: `${name}` is replaced by
`value` in all texts with `replace-placeholders="true"`, like the built-in `${total-page-count}`
etc. The name consists of letters, digits, `.`, `_` and `-`.

Only placeholders written in the script are replaced: values of expressions (`#{...}`) are escaped,
so `${total-page-count}` in the data is shown as it is (see section 11). To create a placeholder in
an expression, use `placeholder(name)`, e.g. `#{placeholder ('total-page-count')}`; like `raw()`
it must be the whole value of the expression. `$${` in the script shows `${` without replacing it.

```xml
<pageset>
  <placeholder name="customer" value="#{customer.name}" />
  <footer><text replace-placeholders="true">${customer} - page ${total-page-number}</text></footer>
  ...
</pageset>
```

## 7. Styling

### 7.1 Text properties (inherited)

These attributes may be set on any element, including `<document>`, `<pageset>`, containers and
`<style>`. They are inherited by all descendants, like CSS:

| Attribute | Values | Default |
|-----------|--------|---------|
| `font-family` | `helvetica`, `times`, `courier`, `symbol`, `zapf-dingbats`, a family declared with `<font-family>` or a family registered from Java | `helvetica` |
| `font-weight` | `normal`, `bold` | `normal` |
| `font-style` | `normal`, `italic` | `normal` |
| `font-size` | number (points) | `10` |
| `color` | colour | `black` |
| `line-spacing` | factor | `1` |
| `text-align` | `left`, `center`, `right`, `justify`, `block` | `left` |
| `align-to` | `available`, `text` (see *Text alignment* in section 8) | `available` |

### 7.2 Named styles

```xml
<style id="base" font-family="times" font-size="11" />
<style id="note" extends="base" font-style="italic" color="gray" padding="4" border="0.5 gray" />
<text style="note emphasis">...</text>
```

* A style is a named set of attributes; any attribute is allowed.
* `extends` names one parent style. Cycles are errors, and so are chains of more than 100 styles.
* `style` on an element names one or more styles, separated by spaces; later styles win, the
  element's own attributes win over all styles.
* Style values are templates and are evaluated where the style is used.

### 7.3 Box attributes (not inherited)

Available on elements derived from `AbstractPLElement` (`text`, `richtext`, `box`, `cell`, `image`,
`link`, `internal-link`):

`margin`, `margin-top|right|bottom|left`, `padding`, `padding-top|right|bottom|left`, `border`,
`border-top|right|bottom|left`, `fill-color`, `min-width`, `min-height`, `max-width`, `max-height`.

Block elements (`box`, `cell`) additionally have `h-align` (`left|center|right`), `v-align`
(`top|middle|bottom`), `full-width` and `clip`.

All renderable elements accept `id`, `anchor` (target name for internal links), `alt-text` and
`role` (tagged PDF). `role` is the structure type of the element, e.g. `H1`, `H2`, `P`, `Div`,
`BlockQuote`, `Table`, `Figure` (the names of `EPLStructureRole`, case insensitive).

`keep-together` (on `text`, `richtext`, `box`, `vbox`, `hbox` and table `row`) keeps an element on
one page as long as it is not higher than the value: a percentage of the content height of the
page set (e.g. `90%`) or a length. A higher element is split, so that a long block does not leave
most of a page empty. It cannot be combined with `splittable`.

## 8. Content elements

| Element | ph-pdf-layout | Specific attributes | Content |
|---------|---------------|---------------------|---------|
| `<text>` | `PLText` | `max-rows`, `splittable`, `replace-placeholders`, `border-radius` | text, `<br/>` |
| `<richtext>` | `PLRichText` | `splittable`, `replace-placeholders` | rich text markup, `<br/>` |
| `<richtext-blocks>` | `PLRichTextBlocks` in a `PLVBox` | `splittable` | rich text markup with line based indent and list markers |
| `<box>` | `PLBox` | `splittable`, `border-radius` | one item (several are stacked in a vbox) or text |
| `<vbox>` | `PLVBox` | `header-rows`, `splittable`, `full-width` | `<row height>` or content elements |
| `<hbox>` | `PLHBox` | `splittable` | `<col width>` (default `*`) or content elements |
| `<table>` | `PLTable` | `widths` (required), `header-rows`, `splittable`, `grid`, `grid-style`, `grid-range`, `margin*` | `<row>` |
| `<row>` (table) | `PLTableRow` | `height`, `splittable`, `fill-color`, `border`, `padding`, `margin` (applied to all cells) | `<cell>` |
| `<cell>` | `PLTableCell` | `colspan` | one item or text |
| `<list>` | `PLBulletPointList` | `type`, `marker`, `marker-width`, `splittable` | `<item>` |
| `<item>` | list item | `marker` | one item or text |
| `<image>` | `PLImage`, `PLStreamImage` | `src`, `width`, `height`, `fit`, `encoding` | - |
| `<link>` | `PLExternalLink` | `href` | one item or text |
| `<internal-link>` | `PLInternalLink` | `target` | one item or text |
| `<anchor>` | `PLAnchor` | `name` | - |
| `<spacer>` | `PLSpacerX/Y/XY` | `width`, `height` | - |
| `<page-break>` | `PLPageBreak` | `force` | - (only directly in a page set) |

Notes:

* **Text normalisation.** In `<text>`, whitespace (including line breaks) in the literal parts of
  the content is collapsed to single spaces and each line is trimmed, like HTML. `<br/>` produces a
  line break. Values of expressions are inserted unchanged: their line breaks, leading and trailing
  spaces are kept, so indented lines of data stay indented.
* **Text alignment.** ph-pdf-layout aligns the lines of a text only relative to the widest line
  of that text. With the default `align-to="available"`, a text with `text-align` `center` or
  `right` is therefore wrapped in a full width `PLBox` with the same `h-align`, so that it is placed
  within the available width (page, cell, column, ...). With `align-to="text"` the text is created
  exactly like with the Java API (`PLText.setHorzAlign` only), which is needed to reproduce existing
  layouts. `justify` and `block` are always handled by the text itself. `align-to` is inherited, so
  it can be set once on `<document>` or `<pageset>`.
* **Rich text.** `<richtext>` content uses the markup of `ph-pdf-layout-richtext` (`**bold**`,
  `*italic*`, `__underline__`, `~~strike~~`, `{color:#ff0000}`, `{link[https://...]}...{link}`,
  ...). Values of expressions are *escaped*, so data can never inject markup; wrap a value in
  `raw(...)` to insert markup on purpose. `<br/>` produces a hard line break. The font family,
  size and colour come from the text properties. `font-weight` and `font-style` select the base
  variant of the font family, and the bold and italic markup is relative to it: in a
  `font-weight="bold"` rich text, `*x*` is bold italic.
* **Rich text blocks.** `<richtext-blocks>` uses the line prefixes of `PLRichTextBlocks`: `--`
  indents, `-+` is a bullet item, `-#` a numbered item and `-!` ends the indentation; every
  leading space before the prefix is one more level. Each line of the content is one markup line
  (`<br/>` also starts a new line). The common indentation of the lines is removed, so the XML can
  be indented normally while the relative indentation remains. Values are escaped like in
  `<richtext>` and keep their whitespace; a value that starts a line never creates a prefix (it is
  escaped with a backslash, e.g. `\-+`, which shows the prefix as text). `raw()` values are not
  escaped. The blocks are stacked in a full width `PLVBox`.
* **Item content.** Elements that hold exactly one item (`box`, `cell`, `item`, `col`, `row` of a
  vbox, `link`, `header`, ...) accept either elements or plain text. Plain text is a shortcut for
  `<text>` with the inherited text properties. Several elements are stacked in a `PLVBox`.
  Mixing text and elements is an error: wrap the text in `<text>`.
* **Empty items.** A vbox `<row>` without content is omitted, a `<col>` without content is a
  horizontal gap of the column width, and an empty `<cell>` or `<item>` stays empty.
* **Lists.** `type` is `bullet` (default, a filled dot), `circle` (an empty dot), `decimal` (`1.`),
  `lower-alpha` (`a.`), `upper-alpha` (`A.`) or `text` (the `marker` attribute of the list is used
  for every item). The size of the dots is the font size of the list. In all types except `bullet`
  and `circle`, an `<item>` may have its own `marker`, which replaces the marker of the type for this
  item, e.g. `<item marker="[#{s.number}.)">`. With `rich-marker="true"` the markers are rich text
  in the font of the list instead of a `PLText`, so that they share the baseline with rich text
  items (not for `bullet` and `circle`). `marker-width` defaults to `15`. Nested lists are simply
  `<list>` inside `<item>`.
* **Column spans.** ph-pdf-layout only supports `colspan` greater than 1 if all columns of the
  table use the same width type (all `*`, all percentages or all absolute).
* **Table grid.** `grid` is one of the `EPLTableGridType` IDs: `none`, `full`, `full_no_border`,
  `outer`, `horz_all`, `horz_outer_border`, `horz_no_border`, `vert_all`, `vert_outer_border`,
  `vert_no_border`. It is applied after all rows exist. `grid-range` limits the grid to the cells
  `"first-row last-row first-column last-column"` (0-based, inclusive); negative values count from
  the end, so `grid-range="1 -2 1 -2"` leaves out the outermost rows and columns.
* **Images.** `src` is either a data URL (RFC 2397, e.g. `data:image/png;base64,iVBORw0...`; Base64
  content may contain whitespace, other content is percent decoded) or is resolved by the
  interpreter's resource resolver: `classpath:` prefix for the class path, otherwise a file
  relative to the configured base directory. The default resolver rejects absolute paths, `..`
  and paths that leave the base directory (see section 11). A data URL can come from the input data, e.g.
  `src="#{customer.logo}"`. If only one of `width`
  and `height` is given, the aspect ratio is kept; without both, the image's pixel size is used.
  With both, `fit` defines how the image fills the size: `fill` (default) stretches it to exactly
  `width` x `height`, `contain` scales it to the largest size within `width` x `height` that keeps
  the aspect ratio, and `scale-down` does the same but never enlarges it beyond its pixel size.
  With `contain` and `scale-down` the image takes only its scaled size; to reserve the whole area,
  e.g. for a logo frame, put it in a `<box>` with `width` and `min-height`.
  `encoding` defines how the image is embedded: `original` embeds the bytes of a JPEG file
  unchanged (`PLStreamImage`), `jpeg` decodes the image and encodes it again as JPEG, `lossless`
  embeds it without loss (keeps transparency). The default is `original` for JPEG files and
  `lossless` for all other formats.

## 9. Control flow

Control elements are allowed in every content position, including inside `<table>` (to produce
rows), `<row>` (cells), `<hbox>` (columns), `<list>` (items) and `<document>` (page sets).

### `<let name value>`

Defines a variable for the following siblings and their descendants. Variables are immutable; a
`<let>` with the name of an outer variable shadows it.

```xml
<let name="total" value="sum(invoice.lines, 'amount')" />
```

### `<for-each var in index status>`

Repeats the content for each element of a list. A map is iterated as a list of `{key, value}`
entries; `null` gives no iteration.

* `var` (required): name of the element variable.
* `index` (optional): name of a variable holding the 0-based index.
* `status` (optional): name of a variable holding a map with `index`, `number` (1-based), `count`,
  `first` and `last`.

Lists in lists:

```xml
<for-each var="group" in="groups">
  <text style="h2">#{group.name}</text>
  <list>
    <for-each var="entry" in="group.entries">
      <item>#{entry}</item>
    </for-each>
  </list>
</for-each>
```

### `<if test>` and `<choose>`

```xml
<if test="not empty(order.notes)"><text>#{order.notes}</text></if>

<choose>
  <when test="order.status eq 'paid'"><text color="green">Paid</text></when>
  <when test="order.status eq 'open'"><text color="red">Open</text></when>
  <otherwise><text>Unknown</text></otherwise>
</choose>
```

### `<macro>`, `<param>`, `<call>` and `<slot>`

A macro is a named, parameterised fragment, defined as a child of `<document>`. It produces content
for whatever context it is called in (elements, table rows, list items, ...).

```xml
<macro name="tree">
  <param name="nodes" />
  <param name="level" default="0" />
  <list type="#{level % 2 eq 0 ? 'bullet' : 'lower-alpha'}">
    <for-each var="n" in="nodes">
      <item>
        <text>#{n.label}</text>
        <if test="not empty(n.children)">
          <call macro="tree" nodes="#{n.children}" level="#{level + 1}" />
        </if>
      </item>
    </for-each>
  </list>
</macro>

<call macro="tree" nodes="#{chapters}" />
```

* `<param name default required>`: `required` defaults to `true` when there is no `default`.
* Arguments are the attributes of `<call>` (except `macro`); they are templates, so
  `nodes="#{chapters}"` passes the list itself.
* Unknown or missing arguments are errors.
* The macro body sees only the global variables and its parameters (lexical scope), not the
  variables at the call site. The text properties are inherited from the call site.
* `<slot/>` in the macro body is replaced by the child elements of `<call>`, evaluated in the
  scope of the caller.
* Recursion is allowed up to a depth of 64.

### `<function>`

Functions are the counterpart of macros for values: a macro creates elements, a function returns a
value and is called in expressions like a built-in function. A function contains `<param>`
elements, then `<let>` elements for local variables (evaluated in order), and a final `<return>`
with the expression of the result. Conditions are written with `?:`.

```xml
<function name="displayAmount">
  <param name="amount" />
  <param name="symbol" default="invoice.currencySymbol" />
  <return value="symbol + '&#160;' + formatNumber (amount, '#,##0.00')" />
</function>

<!-- Only http, https and mailto links become links, other values are shown as text -->
<function name="safeLink">
  <param name="url" />
  <param name="text" default="url" />
  <let name="safe" value="matches (url, '(?i)(https?://|mailto:)[^\\[\\]{}\\s]+')" />
  <return value="safe ? '{link[' + url + ']}' + escapeMarkup (text) + '{link}' : escapeMarkup (text)" />
</function>
...
<richtext>Total: #{displayAmount (invoice.total)} - #{raw (safeLink (invoice.url))}</richtext>
```

* `<function>` is only allowed directly in `<document>`. The arguments are positional; a missing
  argument gets the default of its parameter (which may use the parameters before it), a missing
  required argument is an error, and so are too many arguments.
* Like a macro, a function only sees the global variables and its parameters. Functions may call
  other functions and themselves; the nesting depth is limited to 64.
* A function may not have the name of a built-in function (an error when parsing) or of a function
  registered from Java (an error when evaluating).
* The duration of the functions is limited: 5 seconds per call (including the functions it calls)
  and 60 seconds for all calls of one evaluation. Both can be configured on the interpreter
  (`setMaxFunctionDuration`, `setMaxTotalFunctionDuration`); exceeding them ends the evaluation
  with an error. Functions registered from Java are not limited.

## 10. Java API

| Class | Purpose |
|-------|---------|
| `PLScript` | a parsed script; `PLScript.read (IReadableResource)`, `PLScript.parse (String)`, `PLScript.parse (IMicroDocument)` |
| `PLScriptInterpreter` | configuration (fonts, functions, resource resolver, default locale, clock, pre-render context customizer, limits, see section 11) and `createLayout (PLScript, Map <String, ?>)` |
| `IPLScriptFunction` | custom function: `Object apply (IPLExpressionContext aCtx, List <Object> aArgs)`; the context provides the locale and the clock. Registered with `registerFunction`; built-in functions cannot be replaced |
| `IPLScriptResourceResolver` | resolves `<image src>`; `createDefault (File)` (restricted, the default of the interpreter) and `createUnrestricted (File)` |
| `PLScriptException` | all script errors, with the element path |
| `CPLScriptXSD` | the XML Schema of the script language for editors |

Placeholders that are calculated from the page numbers are not evaluated by the script: the
script passes them through, and the rendering engine replaces them in texts with
`replace-placeholders="true"`. The values are added by a customizer that applies to all page sets
and is called after the `<placeholder>` values of the page set were added:

```java
aInterpreter.setPreRenderContextCustomizer (aCtx -> {
  final int nTotal = aCtx.getPlaceholderAsInt (EPLPlaceholder.TOTAL_PAGE_COUNT.getVariable (), -1);
  aCtx.addPlaceholder ("${pages-1}", nTotal - 1);
});
```

```xml
<footer><text replace-placeholders="true">Page ${total-page-number}, ${pages-1} more pages follow</text></footer>
```

Fonts on the class path can be declared in the script with `<font-family>`. Other fonts, e.g.
from files or with special settings, are registered as families from Java:

```java
new PLScriptInterpreter ().registerFontFamily ("open-sans", new PLFontFamily (aRegular, aBold, aItalic, aBoldItalic));
```

## 11. Security

Two cases are distinguished:

* **Trusted script, untrusted data**, e.g. an invoice template of the application filled with a
  received invoice. The data cannot run code: values are inserted as text (in rich text with
  escaped markup, see `raw()`), and expressions only read maps and lists, there is no access to
  Java objects or methods.
* **Untrusted script**, e.g. templates uploaded by users. A script can only use the built-in
  functions and the functions registered from Java, and cannot replace a built-in function.

In both cases the evaluation is limited, so that it cannot block a server or exhaust its memory.
Exceeding a limit ends the evaluation with a `PLScriptException`:

| Limit | Default | Configuration |
|-------|---------|---------------|
| Duration of one evaluation (`createLayout`, without rendering) | 60 seconds | `setMaxEvaluationDuration` |
| Duration of one call of a script `<function>` / of all calls | 5 / 60 seconds | `setMaxFunctionDuration`, `setMaxTotalFunctionDuration` |
| Length of a string created by an expression | 10,000,000 characters | `setMaxStringLength` |
| Size of a list created by an expression | 1,000,000 elements | `setMaxListSize` |
| Number of created elements (including the blocks of `<richtext-blocks>`) | 500,000 | `setMaxElementCount` |
| Size of an image file or data URL | 10 MB | `setMaxResourceSize` |
| Pixels of an image (checked before decoding) | 50,000,000 | `setMaxImagePixels` |
| Digits and exponent of a number | 1,000 | fixed (`PLScriptValues.MAX_NUMBER_DIGITS`) |
| Nesting depth of expressions | 100 | fixed (`PLExpressionParser.MAX_NESTING_DEPTH`) |
| Nesting depth of the XML elements | 100 | fixed (`PLScript.MAX_NESTING_DEPTH`) |
| Nesting depth of the evaluation, including macros | 200 | fixed |
| Nesting depth of macro and function calls | 64 | fixed |

Further rules:

* The XML may not contain a DOCTYPE, so there are no external entities and no entity expansion
  (when the script is read with `PLScript.parse (String)` or `PLScript.read`; a document passed
  to `PLScript.parse (IMicroDocument)` is the responsibility of the caller).
* The default resource resolver (`IPLScriptResourceResolver.createDefault`) only reads files below
  the base directory and class path resources without `..`. All errors of a resolved image have
  the same message, so that they do not reveal whether a file exists.
  `IPLScriptResourceResolver.createUnrestricted` reads any file and is meant for trusted scripts
  and data only.
* Regular expressions (`matches`, `replaceRegex`) check the evaluation duration while matching,
  and a value that is too long for the expression is an error.
* Links, in `<link href>` as well as `{link[...]}` in rich text markup, only use the schemes of
  `AbstractPLExternalLink.getAllowedURISchemes ()` (default: http, https, mailto, tel, ftp, ftps);
  other links are an error. Internal links (`#anchor`) are always allowed. To show an untrusted URL as text instead, check it in the script
  (see `safeLink` in section 9).
* Placeholders like `${total-page-count}` are only replaced if they are written in the script or
  created with `placeholder(name)`. In texts with `replace-placeholders="true"` the values of
  expressions are escaped (`${` becomes `$${`, which ph-pdf-layout shows as `${`; in rich text a
  `{` escaped as `\{` never starts a placeholder), so a placeholder in the data is shown as it is.
  The values of placeholders are not searched for further placeholders.

## 12. Implementation architecture

* **Parsing:** ph-commons microdom (`MicroReader`). `PLScript` collects the styles, macros and font
  family declarations and keeps the element tree.
* **Expressions:** a hand written recursive descent parser builds an expression tree
  (`IPLExpression`). Parsed templates are cached per source string, so loops do not re-parse.
* **Evaluation:** a tree walking interpreter. A *content sink* receives the leaf elements of one
  content position (pageset body, table rows, row cells, ...); control flow is handled once,
  independently of the sink. Text properties travel down as an immutable value object, variables
  in a chained scope.
* **Dependencies:** `ph-pdf-layout`, `ph-pdf-layout-richtext` and `ph-xml`. No new third party
  dependency. Java 17 is the baseline, like for the rest of ph-pdf-layout.

## 13. Not in the prototype / future work

* PDF/A, associated files.
* JSON input (via ph-json) in addition to Java maps and lists.
* Access to Java bean properties and records in expressions.
* A compact non-XML syntax as a second front end on the same element model.
