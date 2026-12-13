# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Build & Test Commands

```bash
# Build everything (compile + test + package)
mvn clean verify -pl ph-pdf-layout

# Compile only (no tests)
mvn compile -pl ph-pdf-layout

# Run all tests
mvn test -pl ph-pdf-layout

# Run a single test class
mvn test -pl ph-pdf-layout -Dtest=PLTextTest

# Run a single test method
mvn test -pl ph-pdf-layout -Dtest=PLTextTest#testBasic
```

## Architecture

Java library for creating fluid page layouts with Apache PDFBox 3.x. Uses a CSS-like box model (margin/border/padding) to abstract low-level PDF primitives. Java 17+.

### Document Model

`PageLayoutPDF` (document) -> `PLPageSet` (page group with shared size/margins) -> elements

Elements flow top-down within a page set and automatically split across pages when needed. `setVertSplittable(false)` keeps an element together, unless it does not fit onto an empty page: then `PLPageSet` calls `splitElementVert(w, h, true)` (forced mode), which ignores the flag. In forced mode a VBox only forces the first content row; later rows still move whole to the next part.

### Two-Phase Rendering

1. **Preparation phase**: `PLPageSet.prepareAllPages()` calculates sizes and splits elements across pages via `PreparationContext`/`PreparationContextGlobal`
2. **Rendering phase**: `PLPageSet.renderAllPages()` writes to PDFBox via `PageRenderContext`

Negative intermediate sizes (e.g. `-2.0` for height) are legitimate during preparation when elements with padding/border exceed available space. The commented-out `ValueEnforcer` checks in `SizeSpec` and `PreparationContext` are intentionally disabled.

### Placeholders

Page placeholders (`EPLPlaceholder`, e.g. the page count, and custom ones) are parts of a text since v8.5.0, never `${...}` inside the text (that is plain text; `setReplacePlaceholder` is a deprecated no-op). `PLText.addPlaceholder` stores a placeholder as a Unicode noncharacter (U+FDD0 + index, max 32 different per text) in the text; `LoadedFont.getFitToWidth` measures it with the width of its estimation, so the markers survive line wrapping and splitting, and `beforeRender` replaces them with the values of the page. In rich text a placeholder is a run (`PLRichTextRun.createPlaceholder`, markup `{placeholder:name}`), laid out as one unbreakable segment; for rendering its value is merged with the neighbouring runs of the same style, so the output is the same as for plain text. The script language creates them only from `<placeholder id>` elements.

### Element Hierarchy

- **Block elements** (`AbstractPLBlockElement`): `PLText`, `PLBox`, `PLVBox`, `PLHBox`, `PLTable`, `PLBulletPointList`, `PLImage`
- **Inline elements** (`AbstractPLInlineElement`): `PLExternalLink` (wraps another element as a clickable link)
- **Special**: `PLPageBreak`, `PLSpacerX`, `PLSpacerY`, `PLSpacerXY`

All elements extend `AbstractPLRenderableObject` -> `AbstractPLElement` -> `AbstractPLObject`.

### Font System

`PreloadFont` -> `LoadedFont` (per-document). Fonts are registered in `PreloadFontManager`, lazily loaded into PDFBox `PDFont` instances per document. Standard 14 PDF fonts available via `PreloadFont.REGULAR`, `.BOLD`, etc. Custom fonts via `PreloadFontManager.getOrAddEmbeddingPreloadFont(IFontResource)`. A character that a font does not have is drawn as the fallback code point of the `PreloadFont`, and `PageLayoutPDF.setMissingCodePointCallback` reports it once per font and code point.

### XML Serialization

Spec classes (`FontSpec`, `BorderSpec`, `MarginSpec`, etc.) have micro-type converters in `config/xml/` for XML round-tripping via ph-commons microdom. Registration happens in `PDFMicroTypeConverterRegistry`.

### Script Language (module `ph-pdf-layout-script`)

XML templates plus input data (`Map`/`List` values) evaluated into a `PageLayoutPDF`. The specification is `docs/script-language.md` - keep it in sync with the code. `PLScript` parses (microdom; `ph-xml` must be declared explicitly because it is optional in `ph-pdf-layout`), `PLScriptInterpreter` holds fonts/functions/resource resolver, the package-private `PLScriptEvaluator` walks the XML: control flow (`let`, `for-each`, `if`, `choose`, `call`, `slot`) is handled once in `_evalChildren`; script `<function>`s are registered per evaluation in the scope environment (before the built-ins) and run by `_callFunction`, the leaf elements of each content position go to an `IContentSink`. Expressions (`#{...}`) live in the `expr` sub-package. The XML Schema `src/main/resources/schemas/ph-pdf-layout-script-1.0.xsd` (editor support only, not used by `PLScript.parse`) must be extended with every new element or attribute; `PLScriptXSDTest` validates all scripts in `src/test/resources/scripts` against it. The XSD declares `for-each`/`if`/`choose` once per content position (groups `<Position>Elements`), so a new content element goes into the groups `PageSetElements`, `ContentElements`, `VBoxElements` and `HBoxElements`. The informative RELAX NG version `ph-pdf-layout-script-1.0.rnc` next to it must be kept in sync by hand; check it with Jing (`java -jar jing.jar -c <rnc> <scripts>`), it is not part of the build. The limits against untrusted scripts and data (durations, sizes, nesting depths, restricted default resource resolver) are listed in section 11 of the spec and tested in `PLScriptSecurityTest`. `keep-together` uses the classes of `PLScriptKeepTogether` (unsplittable up to a maximum height, set in `onPrepare`). `<font-family>` declarations are resolved per evaluation in `PLScriptEvaluator` (first available candidate; fonts on the class path are found by `PLScriptFontResolver` via the ph-fonts `FontResourceManager` and cached per interpreter; nothing available means `helvetica`). `PLScript*ReferenceTest` classes recreate the reference PDFs of `example-files/` with the scripts in `src/test/resources/scripts/reference/` and pixel-compare them via `PLScriptTestComparer`. All references are covered except `plpageset/watermark.pdf`, which needs a document customizer (`test1.pdf` uses the pre-render context customizer of the interpreter). When a core reference PDF changes, the matching script test must still pass. `PLScriptEn16931ReferenceTest` recreates the PDFs of the minimal and the full (maximum) EN 16931:2026 example invoice (`example-files/en16931/`) with `scripts/reference/en16931.xml`; the column widths come from the Java function `en16931ColumnWidths`, registered in the test. The reference PDFs were created by phlox running on the same ph-pdf-layout version: if the core rendering changes, regenerate them with phlox built against the snapshot (`-Dph-pdf-layout.version=...`). Test it with `mvn test -pl ph-pdf-layout-script -am -Dtest='PLScript*Test,PLExpressionParserTest' -Dsurefire.failIfNoSpecifiedTests=false`.

### PDFBox Extensions

`org.apache.pdfbox.pdmodel.font.PDFontHelper` and `PDDocumentHelper` are package-private extensions placed in the PDFBox package namespace to access internal APIs.

## Test Patterns

- **Framework**: JUnit 4 with `PLDebugTestRule` (manages debug state per test)
- **PDF comparison**: `PDFTestComparer.renderAndCompare(layout, targetFile)` renders a layout and compares pixel-by-pixel against reference files in `example-files/`
- **Generated PDFs**: Written to `ph-pdf-layout/pdf/` during test runs
- **Performance**: `supplementary/benchmark/MainLayoutBenchmark` (test sources) times complete documents per scenario; arguments `[scenario] [rounds] [scale]`. Run it with `-Dorg.slf4j.simpleLogger.log.com.helger.pdflayout.debug=warn` and profile with JFR
- **When layout changes**: Tests fail because output differs from reference. Visually verify the new PDF in `pdf/`, then overwrite the corresponding `example-files/` baseline

## Key Conventions

- Class prefix `PL` for all public layout classes
- Fluent API: all setters return `this` for chaining
- `@Nullable`/`@NonNull` from `org.jspecify.annotations`
- ph-commons collection types (`ICommonsList`, `CommonsArrayList`) for return types; standard Java types for parameters
- Debug logging controlled via `PLDebugLog` and `PLDebugRender` (static flags, off by default)
