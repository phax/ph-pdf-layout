# ph-pdf-layout

<!-- ph-badge-start -->
[![Sonatype Central](https://maven-badges.sml.io/sonatype-central/com.helger/ph-pdf-layout-parent-pom/badge.svg)](https://maven-badges.sml.io/sonatype-central/com.helger/ph-pdf-layout-parent-pom/)
[![javadoc](https://javadoc.io/badge2/com.helger/ph-pdf-layout/javadoc.svg)](https://javadoc.io/doc/com.helger/ph-pdf-layout)

> If this project saved you some time or made your day a little easier, a star would mean a lot — it helps others find it too.
<!-- ph-badge-end -->

Java library for creating fluid page layouts with Apache PDFBox 3.x.

Please check the [examples files](https://github.com/phax/ph-pdf-layout/tree/master/example-files) to see what kind of PDFs may be created.
Please see the [unit tests](https://github.com/phax/ph-pdf-layout/tree/master/ph-pdf-layout/src/test/java/com/helger/pdflayout/element) on how to create and use the different elements.

System requirements:
* At least Java 17 - newer versions should work as well
* GitHub actions test with all LTS version (currently 17, 21 and 24)

The basic elements provided are:
* `PageLayoutPDF` - the entry class, having a list of page sets
* `PLPageSet` - a set of pages that share the same size and orientation and contain a set of elements. The assignments to pages happens dynamically.
* *PL elements* - basic or complex layout elements ("PL" is short for "PDF Layout")
  * Basic (inline) elements are
     * plain text in class `PLText` (Unicode of course)
       * For custom Open Source fonts to be used see the https://github.com/phax/ph-fonts project
       * Note: the available characters heavily depend on the used font. So if you get a "?" character, try loading a different font
     * and image in classes `PLImage` and `PLStreamImage` (whatever ImageIO can load).
  * Basic (block) element is box (class `PLBox`)
  * Layout elements are
    * horizontal box or h-box in class `PLHBox` - like a row of a table
    * vertical box or v-box in class `PLVBox` - like a column of a table
    * spacer-x in class `PLSpacerX` - a horizontal spacer - just in case you need explicit distance to a certain element
    * spacer-y in class `PLSpacerY` - a vertical spacer - just in case you need explicit distance to a certain element
    * page break in class `PLPageBreak` - an explicit page break that starts a new page
  * The most complex element is a table, which consists of a number of "h-boxes" (rows) which itself consist of a number of "v-boxes" (columns) plus comes with repeating headlines etc.
    * See classes `PLTable`, `PLTableRow` and `PLTableCell` for details
  * Elements can have the following properties - if you know CSS you should be familiar with it:
    * "min-size" - the minimum element size
    * "max-size" - the maximum element size
    * "margin" - a transparent outer border (outside of the border)
    * "border" - a visible border with different styles (between padding and margin) 
    * "padding" - a transparent inner border (inside of the border)
    * "fill-color" - the background or fill color of an element

A set of example files as created from the unit test can be found in folder [example-files](https://github.com/phax/ph-pdf-layout/tree/master/example-files).
  The source code for these examples is https://github.com/phax/ph-pdf-layout/tree/master/ph-pdf-layout/src/test/java/com/helger/pdflayout

# PDF/A

Since v8.4.0 the PDF/A level of a document can be chosen with `PageLayoutPDF.setPdfALevel (EPdfALevel)`.
The types are in the package `com.helger.pdflayout.pdfa`.

| `EPdfALevel` | Level | Tagged PDF | Associated files |
|---|---|---|---|
| `PDF_A_2B` | PDF/A-2b | no | not allowed |
| `PDF_A_2U` | PDF/A-2u | no | not allowed |
| `PDF_A_3B` | PDF/A-3b | no | allowed |
| `PDF_A_3U` | PDF/A-3u | no | allowed |
| `PDF_A_3A` | PDF/A-3a | yes, created automatically | allowed |

All fonts used for drawing text must be embedded, so the standard 14 fonts like `PreloadFont.REGULAR` cannot be used.
For Open Source fonts see the https://github.com/phax/ph-fonts project.

```java
final PreloadFont aFont = PreloadFont.createEmbedding (EFontResourceRoboto.ROBOTO_NORMAL.getFontResource ());

final PLPageSet aPS = new PLPageSet (PDRectangle.A4).setMargin (50);
aPS.addElement (new PLText ("Hello PDF/A", new FontSpec (aFont, 10)));

new PageLayoutPDF ().setDocumentTitle ("My document")
                    .setDocumentLanguage ("en-GB")
                    .setPdfALevel (EPdfALevel.PDF_A_3B)
                    .addPageSet (aPS)
                    .renderTo (new File ("pdfa.pdf"));
```

The XMP metadata with the PDF/A identification and the sRGB output intent are added automatically.
The document language defaults to `en-US`.

Rendering fails with a `PDFCreationException` if
* a font used for drawing text is not embedded
* a PDF/A-2 document has associated files

Rendering does not check the conformance of the result, so it is recommended to validate the created PDFs, for example with [veraPDF](https://verapdf.org/).
Things to watch out for:
* CMYK colours are not conformant, because the output intent is sRGB.
  This affects `PLCMYKColor` and the `{color_cmyk:C,M,Y,K}` markup of `ph-pdf-layout-richtext`.
* Custom XMP properties added with `setMetadataCustomizer` are not conformant without a PDF/A extension schema description.
  Use `addXmpExtensionSchema` instead (see below).

Note: `setCreatePDF_A (true)` is the API from before v8.4.0 and still declares PDF/A-3a.
It does not check the fonts and only creates an empty structure tree, unless `setCreateTaggedPdf (true)` is used as well.

## Tagged PDF and PDF/UA

`PDF_A_3A` creates the logical structure of the document from the structure roles of the elements.
Each element type has a default role, e.g. `P` for text and `Figure` for images.
Headings need an explicit role and images should have an alternate text:

```java
aPS.addElement (new PLText ("Chapter 1", aFontSpec).setStructureRole (EPLStructureRole.H1));
aPS.addElement (new PLImage (aImage).setAlternateText ("The company logo"));
```

Every PDF/A level can be combined with PDF/UA-1 using `setCreatePdfUA (true)`, which also creates a tagged PDF.
PDF/UA requires a document title and embedded fonts - rendering fails otherwise.
Whether the alternate texts and the reading order are meaningful has to be checked by a human.

## Associated files

PDF/A-3 allows embedding arbitrary files, for example the XML source of an invoice.
The file name must be unique within the document.

```java
aPageLayout.addAssociatedFile (new PdfAssociatedFile (aXmlBytes,
                                                      "invoice.xml",
                                                      "text/xml",
                                                      "The invoice as XML",
                                                      EPdfAFRelationship.SOURCE));
```

## XMP extension schemas

`PdfAXmpExtensionSchema` adds custom XMP text properties together with the description (`pdfaExtension:schemas`) that PDF/A requires for them:

```java
aPageLayout.addXmpExtensionSchema (new PdfAXmpExtensionSchema ("urn:example:invoice:1p0#",
                                                               "inv",
                                                               "Invoice metadata").addTextProperty ("DocumentType",
                                                                                                    "The type of the document",
                                                                                                    "INVOICE"));
```

# Rich text (markup) — module `ph-pdf-layout-richtext`

The optional sibling module **`ph-pdf-layout-richtext`** adds **multi-style runs inside a single paragraph** — i.e. a single text element can carry mixed bold/italic, per-segment colors, in-line hyperlinks, anchors, underlines, strikethrough, inline code, sub/superscript and background highlights.
The base `PLText` is single-style by design; rich text fills that gap.

## Huge credit where it's due

The grammar shape (`__underline__`, `{color:#rrggbb}`, `{_}sub{_}`, `{^}sup{^}`, `{link:style[uri]}`, `{anchor:name}`, the `--`/`-+`/`-#`/`-!` indentation prefixes, the backslash-escape rules, and the parameterised forms like `__{0.25:1.5}__` and `{_:0.5|0.2}sub{_}`), **the regex catalog**, **the multi-pass split-by-marker parsing strategy**, and **the open/close annotation toggle model** are a port of **Ralf Stuckert's [pdfbox-layout](https://github.com/ralfstuckert/pdfbox-layout)** (MIT license).
Bold and italic were re-spelled to the Markdown / CommonMark form (`**bold**`, `*italic*` / `_italic_`) in v8.3.1, and CommonMark line-break semantics were adopted at the same time — see the changelog.

If you find this module useful, please go give Ralf's project a star — none of this would exist without his original work.
The migration to ph-pdf-layout exists only because Ralf's library is pinned to PDFBox 1.x/2.x and ph-pdf-layout has already done the PDFBox 3.x work plus the broader element/layout/render lifecycle.

## What's supported

Markup syntax (Markdown / CommonMark style for bold, italic and line breaks; the rest follows Ralf Stuckert's grammar):

| Markup | Effect |
|---|---|
| `**bold**` | toggles bold (CommonMark) |
| `*italic*` or `_italic_` | toggles italic (CommonMark; either form works) |
| `***bold-italic***` | combined bold + italic |
| `__text__` | underlines `text`. **Differs from CommonMark**, which uses `__` as an alternate bold marker — here `__` is reserved for underline because there is no standard Markdown for it. |
| `__{0.25:1.5}text__` | underline with custom baseline offset and line weight |
| `~~text~~` | strikethrough (GitHub Flavored Markdown). A single `~` stays plain text |
| `` `code` `` | switches to the monospace font (Courier by default; bold and italic pick the matching monospace variant). Markers inside the span are still interpreted, so escape them with a backslash |
| `{_}sub{_}` | subscript (default 0.61× font, +0.15 baseline shift) |
| `{^}sup{^}` | superscript (default 0.61× font, −0.4 baseline shift) |
| `{_:0.5|0.2}foo{_}` | subscript with explicit fontScale and baselineOffset |
| `{color:#rrggbb}` | switches the current colour to RGB (set, not toggle — reset with `{color:#000000}`) |
| `{color_cmyk:C,M,Y,K}` | switches the current colour to CMYK (percent values 0..100, floats OK — e.g. `{color_cmyk:75,15,0,20}`). The RGB marker is unchanged. Originally requested at [ralfstuckert/pdfbox-layout#94](https://github.com/ralfstuckert/pdfbox-layout/issues/94). |
| `{bg:#rrggbb}…{bg}` | fills a background rectangle behind the wrapped run (default `tight` extent — per-segment box that follows sub/superscript shifts) |
| `{bg:tight:#rrggbb}…{bg}` | background with explicit `tight` extent — same as the default |
| `{bg:line:#rrggbb}…{bg}` | background with `line` extent — uses the line's full slot so the highlight stays a single uniform rectangle across mixed sizes / sub-superscript, and is contiguous across wrapped lines |
| `{link[uri]}…{link}` | wraps the inner text in an external hyperlink (default underline-decorated); `uri` must not contain `{` or `}`, and its scheme must be allowed by `AbstractPLExternalLink.getAllowedURISchemes()` (default http, https, mailto, tel, ftp, ftps) |
| `{link:none[uri]}…{link}` | hyperlink with no visual decoration |
| `{link[#name]}…{link}` | internal link jumping to a named anchor declared elsewhere |
| `{placeholder:name}` | a placeholder like `{placeholder:total-page-count}`, replaced with its value on each page (since v8.5.0) |
| `{anchor:name}…{anchor}` | declares a named destination targetable by `#name` link URIs |
| `\*`, `\**`, `\_`, `\__`, `\{`, `\}`, `\\` | backslash-escape any marker; `\{` and `\}` always give the literal brace |
| bare `\n` / `\r\n` | CommonMark **soft break** — rendered as a single space; word-wrap decides line breaks |
| `  \n` (two-or-more trailing spaces) | CommonMark **hard line break** |
| `\<newline>` (backslash immediately before the line ending) | CommonMark **hard line break** |
| `-+ item`, `-#  item`, `-- item`, `-!` (line-start) | bullet item, numbered item, plain indent, end-indent block |
| `\-+ text` (line-start) | an escaped prefix: the line is plain text `-+ text` (`PLRichTextBlocks.escapeLineMarkers`) |

## How to use it

Add the Maven dependency:

```xml
<dependency>
  <groupId>com.helger</groupId>
  <artifactId>ph-pdf-layout-richtext</artifactId>
  <version>x.y.z</version>
</dependency>
```

Then build a rich-text element from a markup string:

```java
final PLFontFamily aFontFamily = new PLFontFamily (PreloadFont.TIMES,
                                                   PreloadFont.TIMES_BOLD,
                                                   PreloadFont.TIMES_ITALIC,
                                                   PreloadFont.TIMES_BOLD_ITALIC);

final PLRichText aRichText = PLRichText.createFromMarkup (
    "Hello **world**, this is *important* and __underlined__. " +
        "Visit {link[https://example.com]}example.com{link} or " +
        "jump to {link[#summary]}the summary{link}.",
    aFontFamily, 11f, PLColor.BLACK);

aRichText.setHorzAlign (EHorzAlignment.JUSTIFY);

final PLPageSet aPS = new PLPageSet (PDRectangle.A4).setMargin (40, 60, 40, 60);
aPS.addElement (aRichText);

new PageLayoutPDF ().addPageSet (aPS).renderTo (new File ("rich.pdf"));
```

For block-level documents that mix prose paragraphs with bullet/numbered lists, use the higher-level helper:

```java
final ICommonsList <IPLElement> aBlocks = PLRichTextBlocks.parseMarkup (
    "Some intro text.\n" +
    "-+ first bullet\n" +
    "-+ second bullet\n" +
    " -+ nested bullet\n" +
    "-!\n" +
    "Closing paragraph.",
    aFontFamily, 11f, PLColor.BLACK);

for (final IPLElement aBlock : aBlocks)
  aPS.addElement (aBlock);
```

If you prefer a programmatic API over markup, construct runs directly:

```java
final FontSpec aRegular = new FontSpec (PreloadFont.TIMES,      11, PLColor.BLACK);
final FontSpec aBold    = new FontSpec (PreloadFont.TIMES_BOLD, 11, PLColor.BLACK);

final ICommonsList <PLRichTextRun> aRuns = new CommonsArrayList <> ();
aRuns.add (new PLRichTextRun ("Hello ", aRegular));
aRuns.add (new PLRichTextRun ("world",  aBold));
aRuns.add (new PLRichTextRun ("!",      aRegular));
aPS.addElement (new PLRichText (aRuns));
```

The rendered example PDFs are in [example-files/richtext](https://github.com/phax/ph-pdf-layout/tree/master/example-files/richtext); the source-side test code that produced them is at [ph-pdf-layout-richtext/src/test](https://github.com/phax/ph-pdf-layout/tree/master/ph-pdf-layout-richtext/src/test/java/com/helger/pdflayout/richtext).

# Scripting language — module `ph-pdf-layout-script`

The optional sibling module **`ph-pdf-layout-script`** (prototype) describes documents in XML. A script is a template that is evaluated with structured input data into a `PageLayoutPDF`:

```xml
<document xmlns="urn:com:helger:pdflayout:script:1.0" version="1.0" font-size="10">
  <pageset size="A4" margin="20mm">
    <text font-size="18" font-weight="bold">Invoice #{invoice.number}</text>
    <table widths="* 25%" header-rows="1" grid="full">
      <row><cell>Item</cell><cell text-align="right">Amount</cell></row>
      <for-each var="line" in="invoice.lines">
        <row><cell>#{line.name}</cell><cell text-align="right">#{formatNumber(line.amount, '#,##0.00')}</cell></row>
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

The language specification is in [docs/script-language.md](docs/script-language.md).

# Similar libraries

Similar libraries for PDF rendering, but totally unrelated to this project:

* https://github.com/ralfstuckert/pdfbox-layout - text-heavy layout library for PDFBox 1.x/2.x; MIT license. **The optional `ph-pdf-layout-richtext` module is a port of Ralf's markup engine to ph-pdf-layout and PDFBox 3.x — see the rich-text section above for the full credit.**
* https://github.com/TIBCOSoftware/jasperreports - the "big one" - large scale, complex, heavy-weight, declarative approach; LGPL license
* https://github.com/LibrePDF/OpenPDF/ - an iText 4.x clone; no PDFBox; LGPL / MPL license
* https://github.com/dhorions/boxable - a library to create tables based on PDFBox; Apache 2.0 license

# Maven usage

Add the following to your pom.xml to use this artifact, replacing `x.y.z` with the real version number:

```xml
<dependency>
  <groupId>com.helger</groupId>
  <artifactId>ph-pdf-layout4</artifactId>
  <version>x.y.z</version>
</dependency>
```

Between v4.0.0 and v5.2.2 the `artifactId` was called `ph-pdf-layout4`

# Migration to v8.5.0

Placeholders like the page number are no longer written as `${...}` into a text. `${...}` in a text is now always plain text, so a page footer that used `setReplacePlaceholder (true)` shows e.g. `${total-page-count}` instead of the page count until it is migrated. `setReplacePlaceholder` still compiles (it is deprecated), but does nothing.

**`PLText`**: add the placeholders as parts of the text:

```java
// Before
new PLText ("Page " + EPLPlaceholder.TOTAL_PAGE_NUMBER.getVariable () + " of " + EPLPlaceholder.TOTAL_PAGE_COUNT.getVariable (), aFont)
  .setReplacePlaceholder (true);
// Since v8.5.0
new PLText ("Page ", aFont).addPlaceholder (EPLPlaceholder.TOTAL_PAGE_NUMBER)
                           .addText (" of ")
                           .addPlaceholder (EPLPlaceholder.TOTAL_PAGE_COUNT);
```

**`PLRichText`**: use the markup token `{placeholder:name}` (or `PLRichTextRun.createPlaceholder`):

```java
// Before
PLRichText.createFromMarkup ("Page $\\{total-page-number\\}", aFamily, 10, PLColor.BLACK).setReplacePlaceholder (true);
// Since v8.5.0
PLRichText.createFromMarkup ("Page {placeholder:total-page-number}", aFamily, 10, PLColor.BLACK);
```

**Custom placeholders**: the value is still added under `${name}`, e.g. with `PagePreRenderContext.addPlaceholder ("${pages-1}", ...)`. The text refers to it by the name only: `addPlaceholder ("pages-1")` or `{placeholder:pages-1}`.

Why: placeholders in the text had to be searched in every text, so a value from outside (e.g. an invoice) that contained `${total-page-count}` was replaced as well, and texts that were split over pages lost their placeholders. As parts of the text, placeholders are always exactly where they were added.

# News and Noteworthy

v8.5.0 - 2026-12-13
* Requires at least ph-commons 12.9.2
* If a `PLTable` without header rows is split over pages, the first row on the next page gets the top border of the first table row, if it has no top border itself.
  So far the continued table had no top border when a grid like `EPLTableGridType.FULL` was applied.
  See [#30](https://github.com/phax/ph-pdf-layout/issues/30)
* An element that does not fit onto an empty page is now split, even if it or its content is not vertically splittable (`setVertSplittable(false)`).
  So far this failed with "The value of 'StartTop' must be >= 0!", e.g. for a table row with a very long text.
  See [#43](https://github.com/phax/ph-pdf-layout/issues/43)
* Added `IPLSplittableObject.splitElementVert(float, float, boolean)` for the forced splitting.
  The default implementation ignores the forced mode
* Added the public constants `PLConfig.BUILD_VERSION` and `PLConfig.BUILD_TIMESTAMP`.
  The constant `PLConfig.PROJECT_VERSION` is deprecated for removal
* `PLConfig` now reads the version via `BuildVersionInfo` from ph-commons
* `ph-pdf-layout-richtext`: `PLRichText` now draws its fill colour and border.
  So far they were ignored, while the space for border and padding was reserved
* Added `PLTable.addAndReturnRow` with a factory for the row, e.g. for a subclass of `PLTableRow`
* Added `AbstractPLExternalLink.checkURIScheme` with the URI scheme check of `setURI`
* `ph-pdf-layout-richtext`: a backslash before a line prefix of `PLRichTextBlocks` (e.g. `\-+`) makes the line plain text; added `PLRichTextBlocks.escapeLineMarkers` for untrusted text
* **Placeholders are now parts of a text** instead of `${...}` inside the text.
  This is a breaking change, see [Migration to v8.5.0](#migration-to-v850).
  `PLText` got `addText`, `addPlaceholder (EPLPlaceholder)` and `addPlaceholder (String)` (custom placeholders); `ph-pdf-layout-richtext` got `PLRichTextRun.createPlaceholder` and the markup token `{placeholder:name}`.
  Placeholders are always replaced, also in texts that are split over pages (so far the following pages showed the width estimate, e.g. `XX`), and text can never become a placeholder.
  `setReplacePlaceholder` of `PLText` and `PLRichText` is deprecated and does nothing; `${...}` in a text is plain text
* Added `LoadedFont.getFitToWidth` with special code points that are measured with the width of a replacement text
* `ph-pdf-layout-richtext`: the targets of hyperlinks (`{link[...]}`, `PLHyperlinkAnnotation`) must use a URI scheme of `AbstractPLExternalLink.getAllowedURISchemes()`, like `PLExternalLink`.
  So far any target was written to the PDF, including `javascript:`, `file:` and relative URIs.
  Internal anchors (`#name`) are not affected
* New optional module `ph-pdf-layout-script` (prototype): an XML based scripting language that combines layout templates with structured input data (values, lists and maps, nested to any depth) and evaluates them into a `PageLayoutPDF`.
  It offers loops, conditions, variables, recursive macros, named styles, inherited text properties, watermarks and locale based formatting of numbers, currencies, percentages, dates and times.
  An XML Schema for editors is included.
  See [docs/script-language.md](docs/script-language.md)

v8.4.5 - 2026-11-27
* The test library `pdfcompare` is no longer a compile dependency of `ph-pdf-layout`, so it is no longer pulled into projects using it
* The debug messages "Not rendering the box/inline box/link ..." are only logged if `PLDebugLog.isDebugRender()` is enabled.
  So far they were logged at INFO level for every empty split fragment, for example for each cell of a table row that is split over a page break
* Performance: splitting a long `PLText` over pages no longer cleans the line endings of the remaining text again for each page
* Performance: `HeightSpec.auto()` returns a shared instance, and splitting a `PLVBox` or `PLTable` pre-sizes the lists of the remaining rows
* Performance: a code point of a subset font is only added to the subset once, and not for every occurrence
* Performance: the output of `PDPageContentStreamExt` is buffered
* Performance: `LoadedFont` caches the encoding and width of code points below 256 in arrays instead of maps
* Performance: preparing a `PLText` only searches for placeholders if the text contains `${`

v8.4.4 - 2026-11-14
* Requires at least ph-commons 12.6.0
* Added new submodule `ph-pdf-layout-bom` with a Bill of Materials for all ph-pdf-layout artifacts

v8.4.3 - 2026-11-03
* Added `PLRichText.setReplacePlaceholder`: the placeholders of `EPLPlaceholder`, such as `${total-page-number}`, are replaced in the runs of a rich text, for example in a page footer.
  A placeholder must be within one run; in markup the braces are escaped: `$\{total-page-number\}`.

v8.4.2 - 2026-11-03
* Added `IPLMissingCodePointCallback` and `PageLayoutPDF.setMissingCodePointCallback`: called once per font and code point for a character that a font cannot show, which is drawn as the fallback code point of the font.
  New overloads of the constructors of `LoadedFont` and `PreparationContextGlobal`.
* Richtext markup: an escaped marker stays escaped.
  So far the first factory with a curly brace removed the backslash, so `\{color:#112233}` was a marker for a later factory, which also meant that text could not be escaped safely, and each of these factories took one more backslash from `\\\{`.
  The backslash of a curly brace is now removed once, after all factories, and `\}` gives a literal `}`
* Richtext markup: an escaped backslash in front of a marker is no longer lost: `a\\**b**` shows `a\` and a bold `b`.
  So far the marker took the backslash with it.

v8.4.1 - 2026-11-01
* Richtext markup: the hard break pattern needed quadratic time for a long run of spaces that is not followed by a line ending.
  It is linear now, and matches the same text
* Richtext markup: a hard break after an odd number of backslashes works, e.g. `\\\` before the line ending is an escaped backslash and the marker.
  So far only a single backslash was recognised.
  New `IPLMarkupCharacterFactory.getTextEnd`
* Richtext markup: the link pattern needed quadratic time for many unclosed `{link[`.
  It is linear now; the target of a link can no longer contain `{` or `}`, which a URL has to percent-encode anyway
* PDF/A: added `EPdfALevel.getFromIDCaseInsensitiveOrNull (String)`

v8.4.0 - 2026-10-28
* PDF/A: the PDF/A level can now be chosen with `PageLayoutPDF.setPdfALevel (EPdfALevel)`: PDF/A-2b, -2u, -3b, -3u and -3a.
  The new PDF/A types are in the package `com.helger.pdflayout.pdfa`.
  `setCreatePDF_A (true)` still declares PDF/A-3a as before.
  * With `setPdfALevel` rendering fails with a clear `PDFCreationException` if a font that is used for drawing text is not embedded (e.g. the standard 14 fonts like `PreloadFont.REGULAR`), because PDF/A requires all fonts to be embedded.
    `setCreatePDF_A` does not check this, for compatibility.
  * The levels B and U no longer get the empty structure tree and the "marked" flag that only make sense for a tagged PDF (level A).
* PDF/A: link annotations now carry the "print" flag, which PDF/A requires (veraPDF rule 6.3.2-1).
  Before, every PDF/A with a link was not conformant.
* PDF/A: fixed the viewer preferences - the document catalogue referenced a page dictionary as its viewer preferences.
* Added associated (embedded) files: `PageLayoutPDF.addAssociatedFile (PdfAssociatedFile)` embeds a file with its MIME type and `AFRelationship` (`EPdfAFRelationship`) and references it from the `/AF` array of the document catalogue, as PDF/A-3 requires.
  PDF/A-2 does not allow arbitrary embedded files - rendering fails then.
* Added XMP extension schemas: `PageLayoutPDF.addXmpExtensionSchema (PdfAXmpExtensionSchema)` adds custom XMP text properties together with the PDF/A extension schema description (`pdfaExtension:schemas`) that PDF/A requires for them.
* Added tagged PDF (package `com.helger.pdflayout.tagging`): `PageLayoutPDF.setCreateTaggedPdf (true)` creates the logical structure of the document, and `setPdfALevel (EPdfALevel.PDF_A_3A)` does so automatically.
  * Every element has a structure role (`setStructureRole (EPLStructureRole)`), with a default per element type: text and rich text `P`, image `Figure`, table `Table` / `TR` / `TD`, cells of header rows `TH` (with scope column), bullet list `L` / `LI` / `Lbl` / `LBody`, link `Link`.
    Boxes only group and create no structure element.
    Set e.g. `EPLStructureRole.H1` on a heading and an alternate text on images with `setAlternateText`.
  * Text and images are tagged content of the innermost structure element; everything else (fills, borders, lines), page headers and footers, repeated table header rows and elements marked with `setArtifact (true)` are artifacts.
    The fragments of a split element continue the same structure element.
  * Link annotations are part of the structure (also inside artifacts) and get the link target as alternate description.
  * The tests check PDF/A-3a and PDF/UA-1 with veraPDF.
* Added PDF/UA-1 (ISO 14289-1): `PageLayoutPDF.setCreatePdfUA (true)` creates a tagged PDF with XMP metadata that contains the PDF/UA identification (`pdfuaid:part` 1), the title and the language.
  It can be combined with every PDF/A level; together with PDF/A the PDF/UA identification schema is described as PDF/A extension schema.
  PDF/UA requires a document title and embedded fonts - rendering fails otherwise.
  veraPDF reports no failure for the test documents; the human checks of PDF/UA (meaningful alternate texts, reading order) remain the job of the author.
  * Untagged output does not change.
* Added text watermarks: `PageLayoutPDF.addWatermark (PLTextWatermark)` draws a text behind the content of every page - centred and rotated, or at the top, bottom or bottom right edge (`EPLWatermarkPosition`), optionally with transparency.
  It is marked as artifact in a tagged PDF.
* The tests check the PDF/A output with veraPDF (test scope only).

v8.3.6 - 2026-10-26
* Fixed splitting of a `PLVBox` (and so of a `PLTable`) whose rows are all not vertically splittable, for example a table in which every row was set to `setVertSplittable (false)`.
  The VBox was treated as a whole that cannot be split, so a table that is higher than a page ran over the end of the page and rendering failed with `The value of 'StartTop' must be >= 0!`.
  The rows are now distributed between the pages without cutting a row in two, and the header rows are repeated as usual.
  A VBox with a single content row and no splittable element is still not split.

v8.3.5 - 2026-10-18
* `ph-pdf-layout-richtext`: fixed `PLRichText` in a splittable table row — a single line text always reported "fits completely" when asked to split, even if less than one line of height was left.
  Rows containing rich text then could not be split at the page end and the whole table was moved to the next page, leaving the previous page partly empty.
  A single line is now treated like any other line count (`PLText` already behaved that way).
* `ph-pdf-layout-richtext`: added **inline code markup** `` `code` `` (CommonMark style, single backtick).
  The text between two backticks uses the monospace font; bold and italic select the bold / italic monospace variant.
  `` \` `` escapes the marker and a run of several backticks is plain text.
  * Internally: new `IPLMarkupToken.CodeToggle`, new `PLMarkupCharacters.CODE` factory (part of `PLMarkupParser.DEFAULT_FACTORIES`), and a second font family in `PLRichTextRunBuilder` (`PLFontFamily.monospace ()` by default, settable through the new four-argument constructor).
* `ph-pdf-layout-richtext`: added **strikethrough markup** `~~text~~` (GitHub Flavored Markdown style).
  A single `~` is plain text, `\~~` escapes the marker, and the marker combines with bold / italic / colour / underline / sub-superscript / background.
  * Internally: new `PLStrikethroughAnnotation` (an `IPLRichTextAnnotation`, default position 0.3 of the font size above the baseline), new `PLMarkupCharacters.STRIKETHROUGH` factory (part of `PLMarkupParser.DEFAULT_FACTORIES`) and `PLRichTextRun.getStrikethrough ()`.
    `PLRichText` strokes underline and strikethrough through one shared helper.

v8.3.4 - 2026-09-30
* Fixed `PDPageContentStreamExt.setStrokingColor (PDColor)` using the size of the non-stroking colour space stack to update the stroking colour space stack

v8.3.3 - 2026-07-23
* Fixed `PLText` with `EHorzAlignment.BLOCK` (and `JUSTIFY`) not stretching the wrapped lines to the full available width — several BLOCK aligned texts (e.g. paragraphs created in a loop) ended up with different widths because each one was only justified to the width of its own widest line.
  See [#69](https://github.com/phax/ph-pdf-layout/issues/69) - thx @istvangaal

v8.3.2 - 2026-06-07
* `ph-pdf-layout-richtext`: added inline **background-color markup** — `{bg:#rrggbb}…{bg}` fills a rectangle behind the wrapped run.
  Two vertical-extent modes selected by an optional qualifier:
  * `{bg:#rrggbb}` / `{bg:tight:#rrggbb}` — **tight** (default): per-segment box sized to the segment's own font, anchored on its (possibly sub/superscript-shifted) baseline; the highlight follows the visible glyphs.
  * `{bg:line:#rrggbb}` — **line-height**: box sized to the line's full slot using the unshifted baseline, so the highlight stays a single uniform rectangle across sub/superscript and is contiguous across wrapped lines.
  * Backgrounds are painted *before* the glyphs and the existing post-text decorations (underline, hyperlink, anchor); they compose with bold / italic / colour / underline / sub-superscript inside the span.
  * Internally: new `PLBackgroundAnnotation` (an `IPLRichTextAnnotation`) plus `EPLBackgroundExtent` enum (`TIGHT`, `LINE_HEIGHT`); new `BackgroundFactory` in `PLMarkupCharacters`; pre-text fill pass added in `PLRichText`'s render loop.
* Added the missing MIT license from the original pdfbox-layout in the richtext module

v8.3.1 - 2026-05-30
* **`ph-pdf-layout-richtext` markup syntax is now Markdown / CommonMark style** — breaking change vs v8.3.0:
  * Bold is `**bold**` (was `*bold*`).
  * Italic is `*italic*` or `_italic_` — both Markdown forms are accepted (was `_italic_` only).
  * `***foo***` toggles bold and italic together.
  * `__underline__` is unchanged, but **differs from CommonMark**: CommonMark uses `__` as alternate bold; here `__` stays reserved for underline because there is no standard Markdown for underline.
  * Line breaks now follow CommonMark inline semantics: a bare `\n` / `\r\n` is a **soft break** (rendered as a single space and word-wrapped).
    A **hard line break** requires either two-or-more trailing spaces before the line ending, or a backslash immediately before the line ending.
  * Backslash escape now applies to the new markers too: `\*`, `\**`, `\_`, `\__`.
  * Internally: new `IPLMarkupToken.SoftBreak`; new `HARD_BREAK` factory; new `ITALIC_UNDERSCORE` factory in `PLMarkupCharacters`; `BOLD` regex gained a `(?!\*)` lookahead so it cooperates with italic in `***…***`.
    All affected unit tests and pixel-diff baselines have been updated; the rendered output of the existing markup tests is byte-identical to v8.3.0 once the new escape-demo line is taken into account.

v8.3.0 - 2026-05-29
* New optional module `ph-pdf-layout-richtext` providing multi-style runs in a single paragraph, plus inline links, anchors, underline, sub/superscript and a Markdown-style markup parser.
  **Markup grammar, regex catalog and split algorithm are a port of [Ralf Stuckert's pdfbox-layout](https://github.com/ralfstuckert/pdfbox-layout) (MIT) — see the "Rich text" section above for full credit.
  ** Includes a new `PLRichText` block-level element and a `PLRichTextBlocks` helper for paragraph/bullet/numbered-list block sequences.

v8.2.0 - 2026-05-28
* Added split-fragment tracking on `IPLObject`: `getOriginalID()`, `isSplitFragment()` and `isFirstFragment()`.
  When an element is split across pages (e.g. a long `PLVBox`, `PLText` or `PLTable`), the resulting fragments still carry the unsplit ancestor's ID via `getOriginalID()`, and `isFirstFragment()` identifies the top-most slice.
  This is the foundation for upcoming table-of-contents and bookmark support, where callers need to know on which page a user-facing element first appeared.
* Added per-element render callback: new `IPLRenderListener`, settable via `PLPageSet.setRenderListener(...)`, fires after every element renders (including nested children) with the full `PageRenderContext`.
* `PageRenderContext` now exposes page indices (`getPageSetIndex`, `getPageSetPageIndex`, `getTotalPageIndex` and their counts), matching the names already used by `PagePreRenderContext`.
* New `PLRenderedElementCollector` helper consumes the listener and produces an ordered map from each element's original ID to its first-appearance page and coordinates - the natural input for building a TOC or PDF outline.
* Added `PLOutlineBuilder` for generating PDF outlines (bookmarks).
  Declare a nested entry tree of `(title, elementID)` pairs, register the builder as both render listener and document customizer, and the resulting PDF opens with a clickable bookmark tree pointing at the rendered positions.
  Supports grouping nodes without destinations and tolerates missing element references.
* Added named-anchor support: new `IPLHasAnchorName` interface on every renderable element exposes `setAnchorName(String)`.
  When set, the rendering pipeline registers a PDF named destination at the element's top-left, addressable via URL fragments (`mypdf.pdf#section1`), bookmarks, or internal links.
  Duplicate anchor names are logged as a warning and the first registration wins.
* New `PLAnchor` element - a zero-size marker for inserting an anchor at an arbitrary position in the document flow.
* Added internal-link support: new `PLInternalLink` wraps another element and creates a clickable PDF link annotation that jumps to a named anchor via `PDActionGoTo` + `PDNamedDestination`.
  Forward references work because resolution happens at PDF read time.
  Extracted common link-annotation logic (rectangle, border, color) from `AbstractPLExternalLink` into a shared `AbstractPLLinkBase`; external-link behaviour is preserved byte-for-byte.

v8.1.2 - 2026-05-16
* Security: dropped `Serializable` from `PreloadFont` (and its inner `EncodedCodePoint`) to remove a CWE-502 deserialization gadget surface.
  Note: the `instanceof IFontResource` guard previously present in `readObject` ran only after the foreign class had already been instantiated.
* Security: `AbstractPLExternalLink.setURI(String)` now validates the URI scheme against an allowlist
  (`http`, `https`, `mailto`, `tel`, `ftp`, `ftps` by default).
  Dangerous schemes such as `javascript:`, `file:`, `data:`, `vbscript:` are rejected with `IllegalArgumentException`.
  The active set can be replaced via `setAllowedURISchemes(ICommonsSet)`; supplying an empty set restores the previous unfiltered behavior
* `LoadedFont` is now `@ThreadSafe`: the previously misleading `@Immutable` label has been replaced and the per-codepoint caches are 
  guarded by a `SimpleReadWriteLock` with a fast/slow path pattern.
* `PLStreamImage` now caps the number of bytes read from the input stream (defaults to 64 MiB).
  Override globally via `PLStreamImage.setDefaultMaxImageSize(int)` or per instance via `setMaxImageSize(int)`.
  Reading aborts with `IOException` once the cap is exceeded.
* Documentation: clarified the trust boundary of `IPDDocumentCustomizer` and `IXMPMetadataCustomizer` - both grant full mutation access to
  the document/metadata and must only be supplied from trusted code.

v8.1.1 - 2026-05-16
* Updated to PDFBox 3.0.7
* Removed OSGI bundling
* Fixed thread-safety issue with preload Standard 14 fonts.
  See [#65](https://github.com/phax/ph-pdf-layout/issues/65) - thx @andreasa-winenet

v8.1.0 - 2025-11-16
* Updated to PDFBox 3.0.6
* Updated to ph-commons 12.1.0
* Using JSpecify annotations

v8.0.0 - 2025-08-24
* Requires Java 17 as the minimum version
* Updated to ph-commons 12.0.0

v7.4.2 - 2025-07-08
* Added methods `PageLayoutPDFD.setCustom(Leading|Trailing|Total)PageCount` to allow for page count customization.
  See [#58](https://github.com/phax/ph-pdf-layout/issues/58) - thx @xxs3315

v7.4.1 - 2025-06-24
* Added support for rounded edges on `PLBox` and `PLText`.
  See [#48](https://github.com/phax/ph-pdf-layout/issues/48) - thx @marco-de-angelis

v7.4.0 - 2025-06-17
* Added `ELineJoinStyle` and `ELineCapStyle` enums
* Fixed a possible improper table split if only the head lines would fit on the first page on splitting.
  See [#49](https://github.com/phax/ph-pdf-layout/issues/49) - thx @jeremykwiatkowski
    * This required some heavy reworking of the splitting APIs which required a minor version update
* The data type of the PDF creation date and time metadata was changed to `ZonedDateTime`

v7.3.7 - 2025-05-06
* Updated to PDFBox 3.0.5
* Added a new method `PreloadFont.setUseFontLineHeightFromHHEA()` to use the line height from the font instead of the default bounding box.
  This is especially helpful for the "Noto" and "Kurinto" fonts, which have a very large bounding box.
  Fixes [#46](https://github.com/phax/ph-pdf-layout/issues/46) - thx @mrrao 

v7.3.6 - 2025-03-31
* Updated to PDFBox 3.0.4
* Made PDF/A property "document language" customizable in `PageLayoutPDF`
* Added new interface `IXMPMetadataCustomizer` to be able to customize the `XMPMetadata`.
  See [pr #44](https://github.com/phax/ph-pdf-layout/pull/44) - thx @stmuecke

v7.3.5 - 2024-10-09
* Updated to PDFBox 3.0.3
* Updated tests to ph-fonts 5.0.3
* Added a setter of `PLFontSpec` into `AbstractPLText`

v7.3.4 - 2024-05-30
* Fixed an issue with `BLOCK` horizontal alignment in case of a page break.
  See [issue #36](https://github.com/phax/ph-pdf-layout/issues/36)

v7.3.3 - 2024-05-29
* Updated to PDFBox 3.0.2
* Added new horizontal alignment type `BLOCK` as a mixture of `LEFT` and `JUSTIFY`.
  See [issue #36](https://github.com/phax/ph-pdf-layout/issues/36) - thx @istvangaal

v7.3.2 - 2024-03-27
* Updated to ph-commons 11.1.5
* Created Java 21 compatibility
* Extracted a parent POM and prepared a submodule structure
* Using https://github.com/red6/pdfcompare to test created PDFs against the stored ones.
  See [issue #35](https://github.com/phax/ph-pdf-layout/issues/35) - thx @Lolf1010

v7.3.1 - 2024-01-24
* Updated to PDFBox 3.0.1
* Added support for clipping content of block elements via `.setClipContent(boolean)`.
  See [issue #34](https://github.com/phax/ph-pdf-layout/issues/34) - thx @terrason

v7.3.0 - 2023-10-30
* Completely removed usage of `java.awt.Color`.
  Backwards incompatible change.
  This finalizes [issue #32](https://github.com/phax/ph-pdf-layout/issues/32).

v7.2.0 - 2023-10-30
* Added new class `PLColor` and deprecated all methods using `java.awt.Color`.
  Backwards incompatible change.
  See [issue #32](https://github.com/phax/ph-pdf-layout/issues/32) - thx @AndroidDeveloperLB

v7.1.0 - 2023-08-20
* Updated to PDFBox 3.0.0

v7.0.1 - 2023-07-31
* Updated to PDFBox 2.0.29
* Updated to ph-commons 11.1.0
* Improved API to create an empty cell.
  See [issue #29](https://github.com/phax/ph-pdf-layout/issues/29) - thx @fheldt

v7.0.0 - 2022-09-14
* Using Java 11 as the baseline
* Updated to ph-commons 11

v6.0.3 - 2022-08-17
* Added support for PDF/A creation in `PageLayoutPDF` - thx @robertholfeld for publishing this in his branch

v6.0.2 - 2022-05-25
* Extended `PDPageContentStreamWithCache` API.
  See [issue #23](https://github.com/phax/ph-pdf-layout/issues/23) - thx @schneidh

v6.0.1 - 2022-05-07
* Updated to jbig2-imageio 3.0.4
* Updated to PDFBox 2.0.26
* Added support for creating external links via new class `PLExternalLink`.
  See [issue #14](https://github.com/phax/ph-pdf-layout/issues/14) - thx @rgarg-atheer and @martin19

v6.0.0 - 2022-01-05
* Changed artifactId from `ph-pdf-layout4` to `ph-pdf-layout`
* Changed Java namespaces `com.helger.pdflayout4.*` to `com.helger.pdflayout.*`

v5.2.2 - 2021-12-29
* Updated to PDFBox 2.0.25
* Extended `IPLHasMargin` with `(set|add)Margin(X|Y)` to set or add to vertical or horizontal margin at once
* Extended `IPLHasPadding` with `(set|add)Padding(X|Y)` to set or add to vertical or horizontal padding at once

v5.2.1 - 2021-03-22
* Updated to PDFBox 2.0.23

v5.2.0 - 2021-03-21
* Updated to ph-commons 10
* Updated to PDFBox 2.0.22
* Add syntactic sugar method `PLTableCell.createEmptyCell()`

v5.1.2 - 2020-06-15
* Updated to PDFBox 2.0.20
* Allow different page content height if the first page header and footer have different heights.
  See [issue #14](https://github.com/phax/ph-pdf-layout/issues/14).

v5.1.1 - 2020-05-29
* Updated to ph-fonts 4.1.0 (changed Maven groupId)

v5.1.0 - 2020-03-29
* Updated to PDFBox 2.0.19
* Updated to jbig2-imageio 3.0.3
* Fixed line spacing on page break (see [issue #10](https://github.com/phax/ph-pdf-layout/issues/10))
* Allow table columns with different `WidthSpec` types, as long as colspan is `1`.
* Added another generic parameter to `IPLSplittableObject`
* Made `PageLayoutPDF` API more chainable
* New class `PLBulletPointList` can be used to create regular bullet point lists (see [issue #9](https://github.com/phax/ph-pdf-layout/issues/9))
* Updated to ph-commons 9.4.0

v5.0.9 - 2019-04-29
* Updated to PDFBox 2.0.15 (security update)

v5.0.8 - 2018-11-22
* Updated to PDFBox 2.0.12
* Updated to ph-commons 9.2.0

v5.0.7 - 2018-07-10
* Updated to PDFBox 2.0.11

v5.0.6 - 2018-06-21
* Updated to org.apache.pdfbox:jbig2-imageio for JPEG handling
* Fixed OSGI ServiceProvider configuration
* Updated to ph-commons 9.1.2

v5.0.5 - 2018-04-16
* Something went wrong when publishing to Maven Central - next try

v5.0.4 - 2018-04-16
* Do not justify the last line of multiline text

v5.0.3 - 2018-04-16
* Added `ph-collection` dependency for issue #4
* Updated to PDFBox 2.0.9
* Added possibility to justify text

v5.0.2 - 2018-02-21
* Added possibility to use special page header and footer on the first page of a PLPageSet

v5.0.1 - 2018-02-12
* Added image type support (issue #3)
* Updated to BouncyCastle 1.59
* Added new table grid types

v5.0.0 - 2017-11-09
* Updated to PDFBox 2.0.8
* Updated to ph-commons 9.0.0
* Updated to BouncyCastle 1.58

v4.0.1 - 2017-05-16
* Updated to PDFBox 2.0.6
* Slight API extensions

v4.0.0 - 2017-02-22
* No change compared to 4.0.0 Beta 5

v4.0.0 Beta 5 - 2017-01-19
* Improved XML serialization slightly
* Fixed an NPE with PLBox without a contained element

v4.0.0 Beta 4 - 2017-01-10
* Block elements use full width now by default
* Improved placeholder handling in text preparation

v4.0.0 Beta 3 - 2017-01-10
* Binds to ph-commons 8.6.x
* Fixed a height problem with vertical split HBoxes
* Simplified class hierarchy for table rows
* Made font fallback code point more flexible
* Changed font rendering to use descent from font instead of heuristics
* Fixed different border color rendering
* Made debug rendering customizable
* Added support for line spacing in PLText

v4.0.0 Beta 2 - 2017-01-03
* The Maven artifact name was changed to 'ph-pdf-layout4' so that it can be used side-by-side with version 3.
* The global package name was changed from `com.helger.pdflayout` to `com.helger.pdflayout4` so that both 3.x and 4.x can run side-by-side
* This is major rewrite to be closer to the CSS box model
* VBox and HBox have no more layout information assigned to them
* Added a new element "Box" that allows for easy alignment etc.
* Separation between renderable objects, block element (box) and inline elements (text and image)
* New class design for tables, so that each table cell is automatically represented by a box, each table row is a separate object
* Added a simple grid system for tables to build the default grids easily
* Added new "auto" width/height for columns/rows
* Updated to PDFBox 2.0.4

v3.5.3 - 2017-11-07
* Binds to ph-commons 9.0.0
* Updated to PDFBox 2.0.8
* Updated to BouncyCastle 1.58

v3.5.2 - 2017-01-10
* Binds to ph-commons 8.6.x
* Updated to PDFBox 2.0.4

v3.5.1 - 2016-10-07
* Fixed a rendering flaw with borders

v3.5.0 - 2016-09-21
* Changed internal class hierarchy to prepare for future changes
* Changed package assignments for better grouping

v3.0.3 - 2016-09-19
* Updated to PDFBox 2.0.3
* Performance improvement by using optimized writer
* Included optional MicroTypeConverters

v3.0.2 - 2016-09-06
* API extensions for the classes in the "spec" package

v3.0.1 - never released because of issues with the release script :(   

v3.0.0 - 2016-08-21
* Requires JDK 8
* Still on PDFBox 2.0.0 because of problems with 2.0.1 and 2.0.2

Note: Versions starting with 2.1.0 uses PDFBox 2.x, previous versions (up to and including 2.0.0) use PDFBox 1.8.x.

Note: version 4.0.0 has troubles building with JDK 1.8.0_92 - updating to 1.8.0_112 or later should work.

---

My personal [Coding Styleguide](https://github.com/phax/meta/blob/master/CodingStyleguide.md) |
It is appreciated if you star the GitHub project if you like it.
