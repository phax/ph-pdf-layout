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

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.BitSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.IntFunction;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.base.io.nonblocking.NonBlockingByteArrayInputStream;
import com.helger.base.io.streamprovider.ByteArrayInputStreamProvider;
import com.helger.base.wrapper.Wrapper;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsHashMap;
import com.helger.collection.commons.CommonsHashSet;
import com.helger.collection.commons.CommonsLinkedHashMap;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsMap;
import com.helger.collection.commons.ICommonsOrderedMap;
import com.helger.collection.commons.ICommonsSet;
import com.helger.io.resource.IReadableResource;
import com.helger.pdflayout.PageLayoutPDF;
import com.helger.pdflayout.base.AbstractPLBlockElement;
import com.helger.pdflayout.base.AbstractPLElement;
import com.helger.pdflayout.base.AbstractPLRenderableObject;
import com.helger.pdflayout.base.IPLElement;
import com.helger.pdflayout.base.IPLRenderableObject;
import com.helger.pdflayout.base.PLColor;
import com.helger.pdflayout.base.PLPageSet;
import com.helger.pdflayout.element.box.PLBox;
import com.helger.pdflayout.element.hbox.PLHBox;
import com.helger.pdflayout.element.image.AbstractPLImage;
import com.helger.pdflayout.element.image.EPLImageType;
import com.helger.pdflayout.element.image.PLImage;
import com.helger.pdflayout.element.image.PLStreamImage;
import com.helger.pdflayout.element.link.PLAnchor;
import com.helger.pdflayout.element.link.PLExternalLink;
import com.helger.pdflayout.element.link.PLInternalLink;
import com.helger.pdflayout.element.list.BulletPointCreatorConstant;
import com.helger.pdflayout.element.list.BulletPointCreatorNumeric;
import com.helger.pdflayout.element.list.BulletPointCreatorSymbol;
import com.helger.pdflayout.element.list.IBulletPointCreator;
import com.helger.pdflayout.element.list.PLBulletPointList;
import com.helger.pdflayout.element.special.PLPageBreak;
import com.helger.pdflayout.element.special.PLSpacerX;
import com.helger.pdflayout.element.special.PLSpacerXY;
import com.helger.pdflayout.element.special.PLSpacerY;
import com.helger.pdflayout.element.table.EPLTableGridType;
import com.helger.pdflayout.element.table.PLTable;
import com.helger.pdflayout.element.table.PLTableCell;
import com.helger.pdflayout.element.table.PLTableRow;
import com.helger.pdflayout.element.text.PLText;
import com.helger.pdflayout.element.vbox.PLVBox;
import com.helger.pdflayout.render.IPreRenderContextCustomizer;
import com.helger.pdflayout.render.PLOutlineBuilder;
import com.helger.pdflayout.richtext.element.PLRichText;
import com.helger.pdflayout.richtext.element.PLRichTextBlocks;
import com.helger.pdflayout.richtext.run.PLFontFamily;
import com.helger.pdflayout.richtext.run.PLRichTextRun;
import com.helger.pdflayout.richtext.run.PLRichTextRunBuilder;
import com.helger.pdflayout.script.expr.PLRawMarkup;
import com.helger.pdflayout.script.expr.PLScriptFunctionRegistry;
import com.helger.pdflayout.script.expr.PLScriptValues;
import com.helger.pdflayout.script.expr.PLTemplate;
import com.helger.pdflayout.spec.AbstractRectSpec;
import com.helger.pdflayout.spec.BorderSpec;
import com.helger.pdflayout.spec.BorderStyleSpec;
import com.helger.pdflayout.spec.EHorzAlignment;
import com.helger.pdflayout.spec.EVertAlignment;
import com.helger.pdflayout.spec.HeightSpec;
import com.helger.pdflayout.spec.MarginSpec;
import com.helger.pdflayout.spec.PaddingSpec;
import com.helger.pdflayout.spec.WidthSpec;
import com.helger.pdflayout.tagging.EPLStructureRole;
import com.helger.pdflayout.watermark.EPLWatermarkPosition;
import com.helger.pdflayout.watermark.PLTextWatermark;
import com.helger.xml.microdom.IMicroAttribute;
import com.helger.xml.microdom.IMicroElement;
import com.helger.xml.microdom.IMicroNode;

/**
 * Evaluates one script with one set of input data into a {@link PageLayoutPDF}. A new instance is
 * used for every evaluation.
 *
 * @author Philip Helger
 */
@NotThreadSafe
final class PLScriptEvaluator
{
  /** Maximum nesting depth of macro calls */
  static final int MAX_MACRO_DEPTH = 64;
  /**
   * The maximum nesting depth of the evaluation, including the content of macros. Deeper nesting is
   * rejected, as the layout could exhaust the stack.
   */
  static final int MAX_EVALUATION_DEPTH = 200;

  /** The font family used if no font of a <code>&lt;font-family&gt;</code> declaration is available */
  static final String FALLBACK_FONT_FAMILY = PLScriptTextProps.DEFAULT_FONT_FAMILY;
  private static final Logger LOGGER = LoggerFactory.getLogger (PLScriptEvaluator.class);
  private static final Pattern WHITESPACE = Pattern.compile ("\\s+");
  /** The allowed characters of a placeholder name */
  private static final Pattern PLACEHOLDER_NAME = Pattern.compile ("[A-Za-z0-9_.-]+");
  /** Marks the start of a placeholder in plain text: a Unicode noncharacter */
  private static final char PLACEHOLDER_START = '\uFDD0';
  /** Marks the end of a placeholder in plain text: a Unicode noncharacter */
  private static final char PLACEHOLDER_END = '\uFDD1';
  /** A line marker of PLRichTextBlocks (an escaped marker is plain text) */
  private static final Pattern BLOCK_MARKER = Pattern.compile ("^ *(--|-\\+|-#|-!)");
  private static final Pattern HORZ_WHITESPACE = Pattern.compile ("[ \\t\\x0B\\f]+");
  private static final Pattern LINE_BREAK = Pattern.compile ("\\r\\n?");

  /** Row attributes that are passed to all cells of a table row as defaults */
  private static final ICommonsList <String> CELL_DEFAULT_ATTRS = new CommonsArrayList <> ("fill-color",
                                                                                           "border",
                                                                                           "border-top",
                                                                                           "border-right",
                                                                                           "border-bottom",
                                                                                           "border-left",
                                                                                           "padding",
                                                                                           "padding-top",
                                                                                           "padding-right",
                                                                                           "padding-bottom",
                                                                                           "padding-left",
                                                                                           "margin",
                                                                                           "margin-top",
                                                                                           "margin-right",
                                                                                           "margin-bottom",
                                                                                           "margin-left",
                                                                                           "h-align",
                                                                                           "v-align");

  /**
   * Receives the non-control elements of one content position.
   */
  @FunctionalInterface
  private interface IContentSink
  {
    void accept (@NonNull IMicroElement aElement, @NonNull PLScriptScope aScope, @NonNull PLScriptTextProps aProps);
  }

  private final PLScript m_aScript;
  private final PLScriptInterpreter m_aInterpreter;
  private PLScriptScope m_aGlobalScope;
  private int m_nMacroDepth;
  private int m_nFunctionDepth;
  private int m_nEvaluationDepth;
  private int m_nElementCount;
  /** The start (System.nanoTime) of the outermost running script function call */
  private long m_nFunctionCallStart;
  /** The duration of all finished outermost script function calls in nanoseconds */
  private long m_nFunctionTotalNanos;
  /** The content height of the page set that is evaluated, for keep-together */
  private float m_fPageContentHeight;
  /** The font families declared in the script */
  private final ICommonsMap <String, PLFontFamily> m_aScriptFontFamilies = new CommonsHashMap <> ();

  PLScriptEvaluator (@NonNull final PLScript aScript, @NonNull final PLScriptInterpreter aInterpreter)
  {
    m_aScript = aScript;
    m_aInterpreter = aInterpreter;
  }

  @NonNull
  private PLScriptAttributes _attrs (@NonNull final IMicroElement aElement,
                                     @NonNull final PLScriptScope aScope,
                                     @Nullable final Map <String, Object> aDefaults)
  {
    return new PLScriptAttributes (m_aScript, aElement, aScope, aDefaults);
  }

  /**
   * @return The font family declared in the script or registered in the interpreter, or
   *         <code>null</code>.
   */
  @Nullable
  private PLFontFamily _getFontFamily (@Nullable final String sName)
  {
    final PLFontFamily ret = m_aScriptFontFamilies.get (sName);
    return ret != null ? ret : m_aInterpreter.getFontFamily (sName);
  }

  /**
   * Resolve the <code>&lt;font-family&gt;</code> declarations in document order: the first
   * available candidate is used - a known font family (also declared before) or the name of a font
   * on the class path. If none is available, {@link #FALLBACK_FONT_FAMILY} is used, like in CSS.
   */
  private void _resolveFontFamilies ()
  {
    for (final PLScript.FontFamilyDecl aDecl : m_aScript.getAllFontFamilies ())
    {
      PLFontFamily aFamily = null;
      for (final String sCandidate : aDecl.getAllCandidates ())
      {
        aFamily = _getFontFamily (sCandidate);
        if (aFamily == null)
          aFamily = m_aInterpreter.getFontResourceFamily (sCandidate, aDecl.isHheaLineHeight ());
        if (aFamily != null)
          break;
      }
      if (aFamily == null)
      {
        LOGGER.warn ("None of the fonts " +
                     aDecl.getAllCandidates () +
                     " of the font family '" +
                     aDecl.getID () +
                     "' is available - using '" +
                     FALLBACK_FONT_FAMILY +
                     "' instead");
        aFamily = m_aInterpreter.getFontFamily (FALLBACK_FONT_FAMILY);
      }
      m_aScriptFontFamilies.put (aDecl.getID (), aFamily);
    }
  }

  @NonNull
  private PLScriptTextProps _derive (@NonNull final PLScriptTextProps aProps, @NonNull final PLScriptAttributes aAttrs)
  {
    return aProps.getDerived (aAttrs, this::_getFontFamily);
  }

  private static void _checkControlAttrs (@NonNull final IMicroElement aElement, @NonNull final String... aAllowed)
  {
    for (final IMicroAttribute aAttr : PLScriptXML.getAllAttributes (aElement))
    {
      final String sName = aAttr.getAttributeName ();
      if (aAttr.hasNamespaceURI () || sName.startsWith ("xmlns"))
        continue;
      boolean bFound = false;
      for (final String sAllowed : aAllowed)
        if (sAllowed.equals (sName))
        {
          bFound = true;
          break;
        }
      if (!bFound)
        throw new PLScriptException ("Unknown attribute '" +
                                     sName +
                                     "' on element <" +
                                     PLScriptXML.getLocalName (aElement) +
                                     ">");
    }
  }

  @NonNull
  private static String _getRequiredAttr (@NonNull final IMicroElement aElement, @NonNull final String sName)
  {
    final String ret = aElement.getAttributeValue (sName);
    if (ret == null || ret.trim ().isEmpty ())
      throw new PLScriptException ("The attribute '" + sName + "' is required");
    return ret.trim ();
  }

  @Nullable
  private Object _evalExpressionAttr (@NonNull final IMicroElement aElement,
                                      @NonNull final String sName,
                                      @NonNull final PLScriptScope aScope)
  {
    final String sSource = _getRequiredAttr (aElement, sName);
    try
    {
      return m_aScript.getExpression (sSource).evaluate (aScope);
    }
    catch (final PLScriptException ex)
    {
      throw new PLScriptException ("Attribute '" + sName + "': " + ex.getDetailMessage (), ex);
    }
  }

  /**
   * Get the structure role of tagged PDF by its name, e.g. <code>H1</code> or
   * <code>BlockQuote</code> (case insensitive).
   */
  @NonNull
  private static EPLStructureRole _getStructureRole (@NonNull final String sRole)
  {
    final String sTrimmed = sRole.trim ();
    for (final EPLStructureRole e : EPLStructureRole.values ())
      if (e.getID ().equalsIgnoreCase (sTrimmed))
        return e;
    throw new PLScriptException ("Attribute 'role': unknown structure role '" + sRole + "'");
  }

  private static <T extends AbstractPLRenderableObject <T>> void _applyRenderableAttrs (@NonNull final T aObj,
                                                                                         @NonNull final PLScriptAttributes aAttrs)
  {
    final String sID = aAttrs.getString ("id");
    if (sID != null)
      aObj.setID (sID);
    final String sAnchor = aAttrs.getString ("anchor");
    if (sAnchor != null)
      aObj.setAnchorName (sAnchor);
    final String sAltText = aAttrs.getString ("alt-text");
    if (sAltText != null)
      aObj.setAlternateText (sAltText);
    final String sRole = aAttrs.getString ("role");
    if (sRole != null)
      aObj.setStructureRole (_getStructureRole (sRole));
  }

  private static float @Nullable [] _getRect (@NonNull final PLScriptAttributes aAttrs,
                                              @NonNull final String sPrefix,
                                              @Nullable final AbstractRectSpec aCurrent)
  {
    final float [] aAll = aAttrs.getRect (sPrefix);
    final Float aTop = aAttrs.getLength (sPrefix + "-top");
    final Float aRight = aAttrs.getLength (sPrefix + "-right");
    final Float aBottom = aAttrs.getLength (sPrefix + "-bottom");
    final Float aLeft = aAttrs.getLength (sPrefix + "-left");
    if (aAll == null && aTop == null && aRight == null && aBottom == null && aLeft == null)
      return null;

    final float [] ret;
    if (aAll != null)
      ret = aAll;
    else
      if (aCurrent != null)
        ret = new float [] { aCurrent.getTop (), aCurrent.getRight (), aCurrent.getBottom (), aCurrent.getLeft () };
      else
        ret = new float [4];
    if (aTop != null)
      ret[0] = aTop.floatValue ();
    if (aRight != null)
      ret[1] = aRight.floatValue ();
    if (aBottom != null)
      ret[2] = aBottom.floatValue ();
    if (aLeft != null)
      ret[3] = aLeft.floatValue ();
    return ret;
  }

  @Nullable
  private static BorderSpec _getBorder (@NonNull final PLScriptAttributes aAttrs, @Nullable final BorderSpec aCurrent)
  {
    final BorderStyleSpec [] aAll = aAttrs.getBorderStyle ("border");
    final BorderStyleSpec [] aTop = aAttrs.getBorderStyle ("border-top");
    final BorderStyleSpec [] aRight = aAttrs.getBorderStyle ("border-right");
    final BorderStyleSpec [] aBottom = aAttrs.getBorderStyle ("border-bottom");
    final BorderStyleSpec [] aLeft = aAttrs.getBorderStyle ("border-left");
    if (aAll == null && aTop == null && aRight == null && aBottom == null && aLeft == null)
      return null;

    BorderStyleSpec t = null;
    BorderStyleSpec r = null;
    BorderStyleSpec b = null;
    BorderStyleSpec l = null;
    if (aAll != null)
    {
      t = r = b = l = aAll[0];
    }
    else
      if (aCurrent != null)
      {
        t = aCurrent.getTop ();
        r = aCurrent.getRight ();
        b = aCurrent.getBottom ();
        l = aCurrent.getLeft ();
      }
    if (aTop != null)
      t = aTop[0];
    if (aRight != null)
      r = aRight[0];
    if (aBottom != null)
      b = aBottom[0];
    if (aLeft != null)
      l = aLeft[0];
    return new BorderSpec (t, r, b, l);
  }

  private static <T extends AbstractPLElement <T>> void _applyElementAttrs (@NonNull final T aElement,
                                                                            @NonNull final PLScriptAttributes aAttrs)
  {
    final float [] aMargin = _getRect (aAttrs, "margin", aElement.getMargin ());
    if (aMargin != null)
      aElement.setMargin (new MarginSpec (aMargin[0], aMargin[1], aMargin[2], aMargin[3]));
    final float [] aPadding = _getRect (aAttrs, "padding", aElement.getPadding ());
    if (aPadding != null)
      aElement.setPadding (new PaddingSpec (aPadding[0], aPadding[1], aPadding[2], aPadding[3]));
    final BorderSpec aBorder = _getBorder (aAttrs, aElement.getBorder ());
    if (aBorder != null)
      aElement.setBorder (aBorder);
    final PLColor aFillColor = aAttrs.getColor ("fill-color");
    if (aFillColor != null)
      aElement.setFillColor (aFillColor);
    final Float aMinWidth = aAttrs.getLength ("min-width");
    if (aMinWidth != null)
      aElement.setMinWidth (aMinWidth.floatValue ());
    final Float aMinHeight = aAttrs.getLength ("min-height");
    if (aMinHeight != null)
      aElement.setMinHeight (aMinHeight.floatValue ());
    final Float aMaxWidth = aAttrs.getLength ("max-width");
    if (aMaxWidth != null)
      aElement.setMaxWidth (aMaxWidth.floatValue ());
    final Float aMaxHeight = aAttrs.getLength ("max-height");
    if (aMaxHeight != null)
      aElement.setMaxHeight (aMaxHeight.floatValue ());
    _applyRenderableAttrs (aElement, aAttrs);
  }

  private static <T extends AbstractPLBlockElement <T>> void _applyBlockAttrs (@NonNull final T aElement,
                                                                               @NonNull final PLScriptAttributes aAttrs)
  {
    final EHorzAlignment eHorzAlign = aAttrs.getHorzAlignment ("h-align");
    if (eHorzAlign != null)
      aElement.setHorzAlign (eHorzAlign);
    final EVertAlignment eVertAlign = aAttrs.getVertAlignment ("v-align");
    if (eVertAlign != null)
      aElement.setVertAlign (eVertAlign);
    final Boolean aFullWidth = aAttrs.getBoolean ("full-width");
    if (aFullWidth != null)
      aElement.setFullWidth (aFullWidth.booleanValue ());
    final Boolean aClip = aAttrs.getBoolean ("clip");
    if (aClip != null)
      aElement.setClipContent (aClip.booleanValue ());
    _applyElementAttrs (aElement, aAttrs);
  }

  /**
   * Escape a value so that the rich text markup parser shows it literally.
   *
   * @param sValue
   *        The value to escape. May not be <code>null</code>.
   * @return The escaped value. Never <code>null</code>.
   */
  @NonNull
  static String escapeMarkup (@NonNull final String sValue)
  {
    return PLRawMarkup.escapeMarkup (sValue);
  }


  private static boolean _isTrimmable (@NonNull final CharSequence aText,
                                       @NonNull final BitSet aFromValue,
                                       final int nIndex)
  {
    return aText.charAt (nIndex) <= ' ' && !aFromValue.get (nIndex);
  }

  /**
   * Append a part of a text. If the part and the text before it form a strike through marker
   * (<code>~</code> + <code>~</code>) across the boundary, and at least one side comes from a value
   * of an expression, the boundary is escaped, so that values never create markup together with
   * their neighbours.
   *
   * @param aSB
   *        The text so far.
   * @param aEscapable
   *        The characters of the text that come from values that are escaped. Updated.
   * @param sPart
   *        The part to append.
   * @param bPartEscapable
   *        <code>true</code> if the part is a value that is escaped.
   * @param bStrikeThrough
   *        <code>true</code> to protect strike through markers (rich text markup).
   * @param aOtherBits
   *        Other character flags that must be kept in sync when a character is inserted.
   */
  private static void _appendPart (@NonNull final StringBuilder aSB,
                                   @NonNull final BitSet aEscapable,
                                   @NonNull final String sPart,
                                   final boolean bPartEscapable,
                                   final boolean bStrikeThrough,
                                   @NonNull final BitSet aOtherBits)
  {
    if (!sPart.isEmpty () && aSB.length () > 0)
    {
      final int nLast = aSB.length () - 1;
      if (bPartEscapable || aEscapable.get (nLast))
      {
        final char cLast = aSB.charAt (nLast);
        final char cFirst = sPart.charAt (0);
        if (bStrikeThrough &&
            cLast == '~' &&
            cFirst == '~' &&
            !(nLast >= 2 && aSB.charAt (nLast - 2) == '\\' && aSB.charAt (nLast - 1) == '~'))
        {
          // "\~~" is shown as "~~"
          aSB.insert (nLast, '\\');
          aEscapable.set (nLast + 1, aEscapable.get (nLast));
          aOtherBits.set (nLast + 1, aOtherBits.get (nLast));
        }
      }
    }
    final int nStart = aSB.length ();
    aSB.append (sPart);
    if (bPartEscapable)
      aEscapable.set (nStart, aSB.length ());
  }

  /**
   * Get the normalised text content of a <code>&lt;text&gt;</code> or
   * <code>&lt;richtext&gt;</code> element (or the text shortcut of an item element). Only the
   * literal parts are normalised: whitespace in values of expressions is kept. A
   * <code>&lt;placeholder id&gt;</code> becomes the markup token <code>{placeholder:id}</code> in
   * rich text, and is marked with {@link #PLACEHOLDER_START} and {@link #PLACEHOLDER_END} in plain
   * text (see {@link #_createPlainText(String, PLScriptTextProps, Float)}).
   */
  @NonNull
  private String _getTextContent (@NonNull final IMicroElement aElement,
                                  @NonNull final PLScriptScope aScope,
                                  final boolean bRichText)
  {
    final StringBuilder aSB = new StringBuilder ();
    // The characters that come from values of expressions
    final BitSet aFromValue = new BitSet ();
    // The characters that come from escaped values (not raw())
    final BitSet aEscapable = new BitSet ();
    for (final IMicroNode aNode : PLScriptXML.getAllChildren (aElement))
    {
      final String sText = PLScriptXML.getTextValue (aNode);
      if (sText != null)
      {
        final PLTemplate aTemplate = m_aScript.getTemplate (sText);
        for (final PLTemplate.Part aPart : aTemplate.getAllParts ())
          if (aPart.isLiteral ())
          {
            final String sLiteral;
            if (bRichText)
              sLiteral = HORZ_WHITESPACE.matcher (LINE_BREAK.matcher (_getWithoutPlaceholderMarks (aPart.getLiteral ()))
                                                             .replaceAll ("\n"))
                                        .replaceAll (" ");
            else
              sLiteral = WHITESPACE.matcher (_getWithoutPlaceholderMarks (aPart.getLiteral ())).replaceAll (" ");
            _appendPart (aSB, aEscapable, sLiteral, false, bRichText, aFromValue);
          }
          else
          {
            final Object aValue;
            try
            {
              aValue = aPart.getExpression ().evaluate (aScope);
            }
            catch (final PLScriptException ex)
            {
              throw new PLScriptException ("Text content: " + ex.getDetailMessage (), ex);
            }
            final String sPart;
            final boolean bEscapable;
            if (aValue instanceof final PLRawMarkup aRaw)
            {
              sPart = _getWithoutPlaceholderMarks (aRaw.getMarkup ());
              bEscapable = false;
            }
            else
            {
              final String sValue = _getWithoutPlaceholderMarks (PLScriptValues.getAsString (aValue));
              sPart = bRichText ? escapeMarkup (sValue) : sValue;
              bEscapable = true;
            }
            // The whole text is limited, not only each value
            PLScriptValues.checkStringLength (aScope, (long) aSB.length () + sPart.length ());
            _appendPart (aSB, aEscapable, sPart, bEscapable, bRichText, aFromValue);
            // The value is the end of the text; an inserted escape character is before it
            aFromValue.set (aSB.length () - sPart.length (), aSB.length ());
          }
      }
      else
        if (aNode instanceof final IMicroElement aChild)
        {
          PLScriptXML.checkNamespace (aChild);
          final String sChildName = PLScriptXML.getLocalName (aChild);
          if ("br".equals (sChildName))
          {
            _checkControlAttrs (aChild);
            aSB.append (bRichText ? "\\\n" : "\n");
          }
          else
            if (PLScript.ELEMENT_PLACEHOLDER.equals (sChildName))
            {
              _checkControlAttrs (aChild, "id");
              final String sID = _getRequiredAttr (aChild, "id");
              if (!PLACEHOLDER_NAME.matcher (sID).matches ())
                throw new PLScriptException ("Invalid placeholder id '" + sID + "'");
              final int nStart = aSB.length ();
              aSB.append (bRichText ? "{placeholder:" + sID + "}" : PLACEHOLDER_START + sID + PLACEHOLDER_END);
              // Never trimmed
              aFromValue.set (nStart, aSB.length ());
            }
            else
              throw new PLScriptException ("Only text, <br/> and <placeholder/> are allowed in <" +
                                           PLScriptXML.getLocalName (aElement) +
                                           ">, but found <" +
                                           sChildName +
                                           ">");
        }
    }

    // Trim the whole text, and then each line - but only the literal whitespace
    int nStart = 0;
    int nEnd = aSB.length ();
    while (nStart < nEnd && _isTrimmable (aSB, aFromValue, nStart))
      nStart++;
    while (nEnd > nStart && _isTrimmable (aSB, aFromValue, nEnd - 1))
      nEnd--;

    final StringBuilder ret = new StringBuilder (nEnd - nStart);
    int nLineStart = nStart;
    for (int i = nStart; i <= nEnd; ++i)
      if (i == nEnd || aSB.charAt (i) == '\n')
      {
        int nLS = nLineStart;
        int nLE = i;
        while (nLS < nLE && _isTrimmable (aSB, aFromValue, nLS))
          nLS++;
        while (nLE > nLS && _isTrimmable (aSB, aFromValue, nLE - 1))
          nLE--;
        ret.append (aSB, nLS, nLE);
        if (i < nEnd)
          ret.append ('\n');
        nLineStart = i + 1;
      }
    return ret.toString ();
  }

  /**
   * ph-pdf-layout aligns the lines of a text only relative to the widest line of that text. To
   * place a centred or right aligned text within the available width, it is wrapped in a full width
   * box with the same horizontal alignment - unless <code>align-to="text"</code> is used.
   */
  @NonNull
  private static IPLRenderableObject <?> _alignInline (@NonNull final IPLRenderableObject <?> aText,
                                                       @NonNull final PLScriptTextProps aProps)
  {
    final EHorzAlignment eTextAlign = aProps.getTextAlign ();
    if (aProps.isAlignToAvailableWidth () && (eTextAlign == EHorzAlignment.CENTER || eTextAlign == EHorzAlignment.RIGHT))
      return new PLBox (aText).setHorzAlign (eTextAlign).setFullWidth (true);
    return aText;
  }

  /**
   * Remove the characters that mark placeholders internally from a text that does not come from a
   * <code>&lt;placeholder&gt;</code> element.
   */
  @NonNull
  private static String _getWithoutPlaceholderMarks (@NonNull final String sText)
  {
    if (sText.indexOf (PLACEHOLDER_START) < 0 && sText.indexOf (PLACEHOLDER_END) < 0)
      return sText;
    return sText.replace (PLACEHOLDER_START, '\uFFFD').replace (PLACEHOLDER_END, '\uFFFD');
  }

  /**
   * Create a text. The placeholders in it are marked with {@link #PLACEHOLDER_START} and
   * {@link #PLACEHOLDER_END}, see {@link #_getTextContent(IMicroElement, PLScriptScope, boolean)}.
   */
  @NonNull
  private static PLText _createPlainText (@NonNull final String sText,
                                          @NonNull final PLScriptTextProps aProps,
                                          @Nullable final Float aKeepTogether)
  {
    int nStart = sText.indexOf (PLACEHOLDER_START);
    final String sFirst = nStart < 0 ? sText : sText.substring (0, nStart);
    final PLText ret = aKeepTogether != null ? new PLScriptKeepTogether.Text (sFirst,
                                                                               aProps.getFontSpec (),
                                                                               aKeepTogether.floatValue ())
                                             : new PLText (sFirst, aProps.getFontSpec ());
    while (nStart >= 0)
    {
      final int nEnd = sText.indexOf (PLACEHOLDER_END, nStart);
      ret.addPlaceholder (sText.substring (nStart + 1, nEnd));
      nStart = sText.indexOf (PLACEHOLDER_START, nEnd);
      ret.addText (nStart < 0 ? sText.substring (nEnd + 1) : sText.substring (nEnd + 1, nStart));
    }
    return ret.setLineSpacing (aProps.getLineSpacing ()).setHorzAlign (aProps.getTextAlign ());
  }

  @NonNull
  private static PLText _createPlainText (@NonNull final String sText, @NonNull final PLScriptTextProps aProps)
  {
    return _createPlainText (sText, aProps, null);
  }

  /**
   * Get the maximum height up to which an element is kept together: the attribute
   * <code>keep-together</code> is a percentage of the content height of the page set or a length.
   *
   * @return <code>null</code> if the attribute is not present.
   */
  @Nullable
  private Float _getKeepTogether (@NonNull final PLScriptAttributes aAttrs)
  {
    final String sValue = aAttrs.getString ("keep-together");
    if (sValue == null)
      return null;
    if (aAttrs.getString ("splittable") != null)
      throw new PLScriptException ("The attributes 'keep-together' and 'splittable' cannot be combined");
    final String sTrimmed = sValue.trim ();
    try
    {
      if (sTrimmed.endsWith ("%"))
      {
        final float fPercent = Float.parseFloat (sTrimmed.substring (0, sTrimmed.length () - 1).trim ());
        if (fPercent <= 0)
          throw new PLScriptException ("Attribute 'keep-together': the percentage must be > 0");
        return Float.valueOf (m_fPageContentHeight * fPercent / 100f);
      }
      return Float.valueOf (PLScriptValueParser.parseLength (sTrimmed));
    }
    catch (final NumberFormatException ex)
    {
      throw new PLScriptException ("Attribute 'keep-together': invalid value '" + sValue + "'");
    }
    catch (final PLScriptException ex)
    {
      if (ex.getDetailMessage ().startsWith ("Attribute 'keep-together'"))
        throw ex;
      throw new PLScriptException ("Attribute 'keep-together': " + ex.getDetailMessage (), ex);
    }
  }

  @NonNull
  private static IPLRenderableObject <?> _createSimpleText (@NonNull final String sText,
                                                            @NonNull final PLScriptTextProps aProps)
  {
    return _alignInline (_createPlainText (sText, aProps), aProps);
  }

  private void _evalChildren (@NonNull final IMicroElement aParent,
                              @NonNull final PLScriptScope aScope,
                              @NonNull final PLScriptTextProps aProps,
                              @NonNull final IContentSink aSink,
                              final boolean bParamsAllowed)
  {
    if (m_nEvaluationDepth >= MAX_EVALUATION_DEPTH)
      throw PLScriptException.createForElement ("The evaluation is nested too deeply (more than " +
                                                MAX_EVALUATION_DEPTH +
                                                " levels, including macros)",
                                                PLScriptXML.getPath (aParent),
                                                null);
    m_nEvaluationDepth++;
    try
    {
      _evalChildrenUnchecked (aParent, aScope, aProps, aSink, bParamsAllowed);
    }
    finally
    {
      m_nEvaluationDepth--;
    }
  }

  private void _evalChildrenUnchecked (@NonNull final IMicroElement aParent,
                                       @NonNull final PLScriptScope aScope,
                                       @NonNull final PLScriptTextProps aProps,
                                       @NonNull final IContentSink aSink,
                                       final boolean bParamsAllowed)
  {
    for (final IMicroNode aNode : PLScriptXML.getAllChildren (aParent))
    {
      if (aNode instanceof final IMicroElement aElement)
      {
        try
        {
          aScope.checkDuration ();
          PLScriptXML.checkNamespace (aElement);
          final String sName = PLScriptXML.getLocalName (aElement);
          switch (sName)
          {
            case "let":
              _checkControlAttrs (aElement, "name", "value");
              aScope.define (_getRequiredAttr (aElement, "name"), _evalExpressionAttr (aElement, "value", aScope));
              break;
            case "for-each":
              _evalForEach (aElement, aScope, aProps, aSink);
              break;
            case "if":
              _checkControlAttrs (aElement, "test");
              if (PLScriptValues.isTrue (_evalExpressionAttr (aElement, "test", aScope)))
                _evalContent (aElement, aScope, aProps, aSink);
              break;
            case "choose":
              _evalChoose (aElement, aScope, aProps, aSink);
              break;
            case "call":
              _evalCall (aElement, aScope, aProps, aSink);
              break;
            case "slot":
              _evalSlot (aElement, aScope, aProps, aSink);
              break;
            case PLScript.ELEMENT_PARAM:
              if (!bParamsAllowed)
                throw new PLScriptException ("<param> is only allowed directly inside <macro> or <document>");
              break;
            default:
              if (++m_nElementCount > m_aInterpreter.getMaxElementCount ())
                throw new PLScriptException ("Maximum number of " + m_aInterpreter.getMaxElementCount () + " elements exceeded");
              aSink.accept (aElement, aScope, aProps);
              break;
          }
        }
        catch (final PLScriptException ex)
        {
          if (ex.hasElementPath ())
            throw ex;
          throw ex.getWithElementPath (PLScriptXML.getPath (aElement));
        }
        catch (final RuntimeException ex)
        {
          throw PLScriptException.createForElement (ex.getClass ().getSimpleName () + ": " + ex.getMessage (),
                                                    PLScriptXML.getPath (aElement),
                                                    ex);
        }
      }
      else
      {
        final String sText = PLScriptXML.getTextValue (aNode);
        if (sText != null && !sText.trim ().isEmpty ())
          throw PLScriptException.createForElement ("Text is not allowed in <" +
                                                    PLScriptXML.getLocalName (aParent) +
                                                    "> - use <text>: '" +
                                                    sText.trim () +
                                                    "'",
                                                    PLScriptXML.getPath (aParent),
                                                    null);
      }
    }
  }

  /**
   * Evaluate the children of an element in a new child scope, so that <code>&lt;let&gt;</code>
   * only affects the following siblings.
   */
  private void _evalContent (@NonNull final IMicroElement aParent,
                             @NonNull final PLScriptScope aScope,
                             @NonNull final PLScriptTextProps aProps,
                             @NonNull final IContentSink aSink)
  {
    _evalChildren (aParent, aScope.createChild (), aProps, aSink, false);
  }

  private void _evalForEach (@NonNull final IMicroElement aElement,
                             @NonNull final PLScriptScope aScope,
                             @NonNull final PLScriptTextProps aProps,
                             @NonNull final IContentSink aSink)
  {
    _checkControlAttrs (aElement, "var", "in", "index", "status");
    final String sVar = _getRequiredAttr (aElement, "var");
    final String sIndex = aElement.getAttributeValue ("index");
    final String sStatus = aElement.getAttributeValue ("status");
    final ICommonsList <Object> aValues;
    try
    {
      aValues = PLScriptValues.getIterationValues (_evalExpressionAttr (aElement, "in", aScope));
    }
    catch (final PLScriptException ex)
    {
      throw new PLScriptException ("<for-each>: " + ex.getDetailMessage (), ex);
    }

    final int nCount = aValues.size ();
    for (int i = 0; i < nCount; ++i)
    {
      final PLScriptScope aLoopScope = aScope.createChild ();
      aLoopScope.define (sVar, aValues.get (i));
      if (sIndex != null)
        aLoopScope.define (sIndex.trim (), BigDecimal.valueOf (i));
      if (sStatus != null)
      {
        final ICommonsOrderedMap <String, Object> aStatus = new CommonsLinkedHashMap <> ();
        aStatus.put ("index", BigDecimal.valueOf (i));
        aStatus.put ("number", BigDecimal.valueOf (i + 1L));
        aStatus.put ("count", BigDecimal.valueOf (nCount));
        aStatus.put ("first", Boolean.valueOf (i == 0));
        aStatus.put ("last", Boolean.valueOf (i == nCount - 1));
        aLoopScope.define (sStatus.trim (), aStatus);
      }
      _evalChildren (aElement, aLoopScope, aProps, aSink, false);
    }
  }

  private void _evalChoose (@NonNull final IMicroElement aElement,
                            @NonNull final PLScriptScope aScope,
                            @NonNull final PLScriptTextProps aProps,
                            @NonNull final IContentSink aSink)
  {
    _checkControlAttrs (aElement);
    if (PLScriptXML.hasNonWhitespaceText (aElement))
      throw new PLScriptException ("Text is not allowed in <choose>");

    boolean bOtherwiseSeen = false;
    for (final IMicroElement aChild : aElement.getAllChildElements ())
    {
      PLScriptXML.checkNamespace (aChild);
      final String sName = PLScriptXML.getLocalName (aChild);
      if ("when".equals (sName))
      {
        if (bOtherwiseSeen)
          throw new PLScriptException ("<when> must precede <otherwise>");
        _checkControlAttrs (aChild, "test");
        final boolean bMatch;
        try
        {
          bMatch = PLScriptValues.isTrue (_evalExpressionAttr (aChild, "test", aScope));
        }
        catch (final PLScriptException ex)
        {
          throw ex.getWithElementPath (PLScriptXML.getPath (aChild));
        }
        if (bMatch)
        {
          _evalContent (aChild, aScope, aProps, aSink);
          return;
        }
      }
      else
        if ("otherwise".equals (sName))
        {
          if (bOtherwiseSeen)
            throw new PLScriptException ("Only one <otherwise> is allowed");
          bOtherwiseSeen = true;
          _checkControlAttrs (aChild);
          _evalContent (aChild, aScope, aProps, aSink);
          return;
        }
        else
          throw new PLScriptException ("Only <when> and <otherwise> are allowed in <choose>, but found <" + sName + ">");
    }
  }

  private void _evalCall (@NonNull final IMicroElement aElement,
                          @NonNull final PLScriptScope aScope,
                          @NonNull final PLScriptTextProps aProps,
                          @NonNull final IContentSink aSink)
  {
    final String sMacroName = _getRequiredAttr (aElement, "macro");
    final PLScript.Macro aMacro = m_aScript.getMacro (sMacroName);
    if (aMacro == null)
      throw new PLScriptException ("Unknown macro '" + sMacroName + "'");
    if (m_nMacroDepth >= MAX_MACRO_DEPTH)
      throw new PLScriptException ("Maximum macro nesting depth of " + MAX_MACRO_DEPTH + " exceeded");

    // Macros only see the global variables and their parameters
    final PLScriptScope aMacroScope = m_aGlobalScope.createChild ();
    final ICommonsOrderedMap <String, PLScript.MacroParam> aParams = aMacro.getParams ();
    // The names of the arguments of the call - a global variable with the same name is no argument
    final ICommonsSet <String> aSupplied = new CommonsHashSet <> ();
    for (final IMicroAttribute aAttr : PLScriptXML.getAllAttributes (aElement))
    {
      final String sName = aAttr.getAttributeName ();
      if (aAttr.hasNamespaceURI () || sName.startsWith ("xmlns") || "macro".equals (sName))
        continue;
      if (!aParams.containsKey (sName))
        throw new PLScriptException ("The macro '" + sMacroName + "' has no parameter '" + sName + "'");
      try
      {
        aMacroScope.define (sName, m_aScript.getTemplate (aAttr.getAttributeValue ()).evaluate (aScope));
        aSupplied.add (sName);
      }
      catch (final PLScriptException ex)
      {
        throw new PLScriptException ("Argument '" + sName + "': " + ex.getDetailMessage (), ex);
      }
    }
    for (final PLScript.MacroParam aParam : aParams.values ())
      if (!aSupplied.contains (aParam.getName ()))
      {
        if (aParam.getDefault () != null)
        {
          try
          {
            aMacroScope.define (aParam.getName (), m_aScript.getExpression (aParam.getDefault ()).evaluate (aMacroScope));
          }
          catch (final PLScriptException ex)
          {
            throw new PLScriptException ("Default of parameter '" + aParam.getName () + "': " + ex.getDetailMessage (),
                                         ex);
          }
        }
        else
          if (aParam.isRequired ())
            throw new PLScriptException ("The macro '" + sMacroName + "' requires the argument '" + aParam.getName () + "'");
          else
            aMacroScope.define (aParam.getName (), null);
      }
    aMacroScope.setSlot (aElement, aScope);

    m_nMacroDepth++;
    try
    {
      _evalChildren (aMacro.getElement (), aMacroScope.createChild (), aProps, aSink, true);
    }
    finally
    {
      m_nMacroDepth--;
    }
  }

  private void _evalSlot (@NonNull final IMicroElement aElement,
                          @NonNull final PLScriptScope aScope,
                          @NonNull final PLScriptTextProps aProps,
                          @NonNull final IContentSink aSink)
  {
    _checkControlAttrs (aElement);
    final PLScriptScope aOwner = aScope.getSlotOwner ();
    if (aOwner == null)
      throw new PLScriptException ("<slot/> is only allowed inside a macro");
    _evalContent (aOwner.getSlotElement (), aOwner.getSlotScope (), aProps, aSink);
  }

  /**
   * Evaluate the content of an element that holds exactly one item: either text (a shortcut for
   * <code>&lt;text&gt;</code>) or elements (stacked in a vbox if there are several).
   *
   * @return The item or <code>null</code> if there is no content.
   */
  @Nullable
  private IPLRenderableObject <?> _evalItem (@NonNull final IMicroElement aElement,
                                             @NonNull final PLScriptScope aScope,
                                             @NonNull final PLScriptTextProps aProps)
  {
    // A <placeholder> is part of the text
    final boolean bHasPlaceholder = aElement.containsAnyChildElement (x -> PLScript.ELEMENT_PLACEHOLDER.equals (PLScriptXML.getLocalName (x)));
    final boolean bHasText = bHasPlaceholder || PLScriptXML.hasNonWhitespaceText (aElement);
    final boolean bHasElements = aElement.containsAnyChildElement (x -> !PLScript.ELEMENT_PLACEHOLDER.equals (PLScriptXML.getLocalName (x)));
    if (bHasText && bHasElements)
      throw new PLScriptException ("Text and elements cannot be mixed in <" +
                                   PLScriptXML.getLocalName (aElement) +
                                   "> - wrap the text in <text>");
    if (bHasText)
      return _createSimpleText (_getTextContent (aElement, aScope, false), aProps);

    final ICommonsList <IPLRenderableObject <?>> aItems = _evalRenderables (aElement, aScope, aProps);
    if (aItems.isEmpty ())
      return null;
    if (aItems.size () == 1)
      return aItems.getFirstOrNull ();
    return new PLVBox (aItems).setFullWidth (true);
  }

  @NonNull
  private ICommonsList <IPLRenderableObject <?>> _evalRenderables (@NonNull final IMicroElement aParent,
                                                                   @NonNull final PLScriptScope aScope,
                                                                   @NonNull final PLScriptTextProps aProps)
  {
    final ICommonsList <IPLRenderableObject <?>> ret = new CommonsArrayList <> ();
    _evalContent (aParent, aScope, aProps, (e, s, p) -> ret.add (_createRenderable (e, s, p)));
    return ret;
  }

  @NonNull
  private IPLRenderableObject <?> _createText (@NonNull final IMicroElement aElement,
                                               @NonNull final PLScriptScope aScope,
                                               @NonNull final PLScriptTextProps aParentProps)
  {
    final PLScriptAttributes aAttrs = _attrs (aElement, aScope, null);
    final PLScriptTextProps aProps = _derive (aParentProps, aAttrs);
    final PLText ret = _createPlainText (_getTextContent (aElement, aScope, false),
                                         aProps,
                                         _getKeepTogether (aAttrs));
    final Integer aMaxRows = aAttrs.getInt ("max-rows");
    if (aMaxRows != null)
      ret.setMaxRows (aMaxRows.intValue ());
    final Boolean aSplittable = aAttrs.getBoolean ("splittable");
    if (aSplittable != null)
      ret.setVertSplittable (aSplittable.booleanValue ());
    final Float aBorderRadius = aAttrs.getLength ("border-radius");
    if (aBorderRadius != null)
      ret.setBorderRadius (aBorderRadius.floatValue ());
    _applyElementAttrs (ret, aAttrs);
    aAttrs.checkAllOwnAttributesUsed ();
    return _alignInline (ret, aProps);
  }

  @NonNull
  private IPLRenderableObject <?> _createRichText (@NonNull final IMicroElement aElement,
                                                   @NonNull final PLScriptScope aScope,
                                                   @NonNull final PLScriptTextProps aParentProps)
  {
    final PLScriptAttributes aAttrs = _attrs (aElement, aScope, null);
    final PLScriptTextProps aProps = _derive (aParentProps, aAttrs);
    final ICommonsList <PLRichTextRun> aRuns = new PLRichTextRunBuilder (aProps.getRichTextFontFamily (),
                                                                         aProps.getFontSize (),
                                                                         aProps.getColor ()).buildFromMarkup (_getTextContent (aElement,
                                                                                                                              aScope,
                                                                                                                              true));
    final Float aKeepTogether = _getKeepTogether (aAttrs);
    final PLRichText ret = (aKeepTogether != null ? new PLScriptKeepTogether.RichText (aRuns, aKeepTogether.floatValue ())
                                                  : new PLRichText (aRuns)).setLineSpacing (aProps.getLineSpacing ())
                                                                           .setHorzAlign (aProps.getTextAlign ());
    final Boolean aSplittable = aAttrs.getBoolean ("splittable");
    if (aSplittable != null)
      ret.setVertSplittable (aSplittable.booleanValue ());
    _applyElementAttrs (ret, aAttrs);
    aAttrs.checkAllOwnAttributesUsed ();
    return _alignInline (ret, aProps);
  }

  private static boolean _isLiteralSpace (@NonNull final CharSequence aText,
                                          @NonNull final BitSet aFromValue,
                                          final int nIndex)
  {
    final char c = aText.charAt (nIndex);
    return (c == ' ' || c == '\t') && !aFromValue.get (nIndex);
  }

  /**
   * The number of blocks that {@link PLRichTextBlocks#parseMarkup(String, PLFontFamily, float, PLColor)}
   * creates: one per list or indent marker (not for the reset marker), and one per paragraph of other
   * lines.
   */
  private static int _getBlockCount (@NonNull final String sMarkup)
  {
    int ret = 0;
    boolean bParagraph = false;
    for (final String sLine : sMarkup.split ("\n", -1))
    {
      final Matcher aMatcher = BLOCK_MARKER.matcher (sLine);
      if (aMatcher.find ())
      {
        if (bParagraph)
          ret++;
        bParagraph = false;
        if (!"-!".equals (aMatcher.group (1)))
          ret++;
      }
      else
        if (!sLine.isEmpty ())
          bParagraph = true;
    }
    if (bParagraph)
      ret++;
    return ret;
  }

  private static boolean _isBlockMarker (final char c1, final char c2)
  {
    return c1 == '-' && (c2 == '-' || c2 == '+' || c2 == '#' || c2 == '!');
  }

  /**
   * Escape the line markers of <code>&lt;richtext-blocks&gt;</code> that are created by values of
   * expressions, also across the boundary of a value and the text before or after it (e.g.
   * <code>#{a}#{b}</code> with "-" and "!x"). A marker at the start of a line (after spaces) gets a
   * backslash if one of its two characters comes from an escaped value; markers of the script and of
   * <code>raw()</code> stay active.
   */
  private static void _protectBlockMarkers (@NonNull final StringBuilder aSB,
                                            @NonNull final BitSet aFromValue,
                                            @NonNull final BitSet aEscapable)
  {
    final int nLen = aSB.length ();
    final StringBuilder aOut = new StringBuilder (nLen + 8);
    final BitSet aOutFromValue = new BitSet ();
    boolean bLineStart = true;
    int i = 0;
    while (i < nLen)
    {
      if (bLineStart)
      {
        while (i < nLen && aSB.charAt (i) == ' ')
        {
          aOutFromValue.set (aOut.length (), aFromValue.get (i));
          aOut.append (' ');
          i++;
        }
        if (i + 1 < nLen &&
            _isBlockMarker (aSB.charAt (i), aSB.charAt (i + 1)) &&
            (aEscapable.get (i) || aEscapable.get (i + 1)))
        {
          aOutFromValue.set (aOut.length (), aFromValue.get (i));
          aOut.append ('\\');
        }
        bLineStart = false;
        continue;
      }
      final char c = aSB.charAt (i);
      aOutFromValue.set (aOut.length (), aFromValue.get (i));
      aOut.append (c);
      if (c == '\n')
        bLineStart = true;
      i++;
    }
    aSB.setLength (0);
    aSB.append (aOut);
    aFromValue.clear ();
    aFromValue.or (aOutFromValue);
  }

  /**
   * Get the markup of a <code>&lt;richtext-blocks&gt;</code> element. Line breaks are kept, as
   * the blocks are line based. The common indentation of the literal lines is removed, so that the
   * relative indentation (one space per nesting level) remains. Within a line, literal whitespace
   * is collapsed. Values of expressions are escaped (unless <code>raw</code>) and keep their
   * whitespace.
   */
  @NonNull
  private String _getBlocksMarkup (@NonNull final IMicroElement aElement, @NonNull final PLScriptScope aScope)
  {
    final StringBuilder aSB = new StringBuilder ();
    final BitSet aFromValue = new BitSet ();
    final BitSet aEscapable = new BitSet ();
    for (final IMicroNode aNode : PLScriptXML.getAllChildren (aElement))
    {
      final String sText = PLScriptXML.getTextValue (aNode);
      if (sText != null)
      {
        for (final PLTemplate.Part aPart : m_aScript.getTemplate (sText).getAllParts ())
          if (aPart.isLiteral ())
            _appendPart (aSB, aEscapable, LINE_BREAK.matcher (aPart.getLiteral ()).replaceAll ("\n"), false, true, aFromValue);
          else
          {
            final Object aValue;
            try
            {
              aValue = aPart.getExpression ().evaluate (aScope);
            }
            catch (final PLScriptException ex)
            {
              throw new PLScriptException ("Text content: " + ex.getDetailMessage (), ex);
            }
            final boolean bRaw = aValue instanceof PLRawMarkup;
            final String sPart = aValue instanceof final PLRawMarkup aRaw ? aRaw.getMarkup ()
                                                                         : escapeMarkup (PLScriptValues.getAsString (aValue));
            // The whole text is limited, not only each value
            PLScriptValues.checkStringLength (aScope, (long) aSB.length () + sPart.length ());
            _appendPart (aSB, aEscapable, sPart, !bRaw, true, aFromValue);
            // The value is the end of the text; an inserted escape character is before it
            aFromValue.set (aSB.length () - sPart.length (), aSB.length ());
          }
      }
      else
        if (aNode instanceof final IMicroElement aChild)
        {
          PLScriptXML.checkNamespace (aChild);
          if (!"br".equals (PLScriptXML.getLocalName (aChild)))
            throw new PLScriptException ("Only text and <br/> are allowed in <" +
                                         PLScriptXML.getLocalName (aElement) +
                                         ">, but found <" +
                                         PLScriptXML.getLocalName (aChild) +
                                         ">");
          _checkControlAttrs (aChild);
          aSB.append ('\n');
        }
    }

    // Values never create line markers
    _protectBlockMarkers (aSB, aFromValue, aEscapable);

    // Split into lines: leading literal spaces, and the rest with collapsed literal whitespace
    final ICommonsList <String> aRests = new CommonsArrayList <> ();
    final ICommonsList <Integer> aIndents = new CommonsArrayList <> ();
    int nMinIndent = Integer.MAX_VALUE;
    int nLineStart = 0;
    final int nLen = aSB.length ();
    for (int i = 0; i <= nLen; ++i)
      if (i == nLen || (aSB.charAt (i) == '\n' && !aFromValue.get (i)))
      {
        int nPos = nLineStart;
        while (nPos < i && _isLiteralSpace (aSB, aFromValue, nPos))
          nPos++;
        final int nIndent = nPos - nLineStart;
        final StringBuilder aRest = new StringBuilder ();
        boolean bPendingSpace = false;
        for (; nPos < i; ++nPos)
          if (_isLiteralSpace (aSB, aFromValue, nPos))
            bPendingSpace = true;
          else
          {
            if (bPendingSpace)
              aRest.append (' ');
            bPendingSpace = false;
            aRest.append (aSB.charAt (nPos));
          }
        aRests.add (aRest.toString ());
        aIndents.add (Integer.valueOf (nIndent));
        if (aRest.length () > 0)
          nMinIndent = Math.min (nMinIndent, nIndent);
        nLineStart = i + 1;
      }

    // Remove the common indentation and the leading and trailing empty lines
    int nFirst = 0;
    int nLast = aRests.size () - 1;
    while (nFirst <= nLast && aRests.get (nFirst).isEmpty ())
      nFirst++;
    while (nLast >= nFirst && aRests.get (nLast).isEmpty ())
      nLast--;
    final StringBuilder ret = new StringBuilder ();
    for (int i = nFirst; i <= nLast; ++i)
    {
      if (i > nFirst)
        ret.append ('\n');
      final String sRest = aRests.get (i);
      if (!sRest.isEmpty ())
        ret.append (" ".repeat (aIndents.get (i).intValue () - nMinIndent)).append (sRest);
    }
    return ret.toString ();
  }

  @NonNull
  private PLVBox _createRichTextBlocks (@NonNull final IMicroElement aElement,
                                        @NonNull final PLScriptScope aScope,
                                        @NonNull final PLScriptTextProps aParentProps)
  {
    final PLScriptAttributes aAttrs = _attrs (aElement, aScope, null);
    final PLScriptTextProps aProps = _derive (aParentProps, aAttrs);
    final PLVBox ret = new PLVBox ().setFullWidth (true);
    final String sMarkup = _getBlocksMarkup (aElement, aScope);
    // Each block is an element: check the number before the blocks are created
    final int nBlockCount = _getBlockCount (sMarkup);
    if ((long) m_nElementCount + nBlockCount > m_aInterpreter.getMaxElementCount ())
      throw new PLScriptException ("Maximum number of " + m_aInterpreter.getMaxElementCount () + " elements exceeded");
    m_nElementCount += nBlockCount;
    for (final IPLElement <?> aBlock : PLRichTextBlocks.parseMarkup (sMarkup,
                                                                      aProps.getRichTextFontFamily (),
                                                                      aProps.getFontSize (),
                                                                      aProps.getColor ()))
      if (aBlock instanceof final PLRichText aRichText)
      {
        // The text properties like for <richtext>
        aRichText.setLineSpacing (aProps.getLineSpacing ()).setHorzAlign (aProps.getTextAlign ());
        ret.addRow (_alignInline (aRichText, aProps));
      }
      else
        ret.addRow (aBlock);
    final Boolean aSplittable = aAttrs.getBoolean ("splittable");
    if (aSplittable != null)
      ret.setVertSplittable (aSplittable.booleanValue ());
    _applyRenderableAttrs (ret, aAttrs);
    aAttrs.checkAllOwnAttributesUsed ();
    return ret;
  }

  @NonNull
  private PLBox _createBox (@NonNull final IMicroElement aElement,
                            @NonNull final PLScriptScope aScope,
                            @NonNull final PLScriptTextProps aParentProps)
  {
    final PLScriptAttributes aAttrs = _attrs (aElement, aScope, null);
    final PLScriptTextProps aProps = _derive (aParentProps, aAttrs);
    final IPLRenderableObject <?> aContent = _evalItem (aElement, aScope, aProps);
    final Float aKeepTogether = _getKeepTogether (aAttrs);
    final PLBox ret = aKeepTogether != null ? new PLScriptKeepTogether.Box (aContent, aKeepTogether.floatValue ())
                                            : new PLBox (aContent);
    final Boolean aSplittable = aAttrs.getBoolean ("splittable");
    if (aSplittable != null)
      ret.setVertSplittable (aSplittable.booleanValue ());
    final Float aBorderRadius = aAttrs.getLength ("border-radius");
    if (aBorderRadius != null)
      ret.setBorderRadius (aBorderRadius.floatValue ());
    _applyBlockAttrs (ret, aAttrs);
    aAttrs.checkAllOwnAttributesUsed ();
    return ret;
  }

  @NonNull
  private PLVBox _createVBox (@NonNull final IMicroElement aElement,
                              @NonNull final PLScriptScope aScope,
                              @NonNull final PLScriptTextProps aParentProps)
  {
    final PLScriptAttributes aAttrs = _attrs (aElement, aScope, null);
    final PLScriptTextProps aProps = _derive (aParentProps, aAttrs);
    final Float aKeepTogether = _getKeepTogether (aAttrs);
    final PLVBox ret = aKeepTogether != null ? new PLScriptKeepTogether.VBox (aKeepTogether.floatValue ()) : new PLVBox ();
    _evalContent (aElement, aScope, aProps, (e, s, p) -> {
      if ("row".equals (PLScriptXML.getLocalName (e)))
      {
        final PLScriptAttributes aRowAttrs = _attrs (e, s, null);
        final PLScriptTextProps aRowProps = _derive (p, aRowAttrs);
        final HeightSpec aHeight = aRowAttrs.getHeightSpec ("height");
        aRowAttrs.checkAllOwnAttributesUsed ();
        final IPLRenderableObject <?> aItem = _evalItem (e, s, aRowProps);
        // An empty row is omitted
        if (aItem != null)
        {
          if (aHeight != null)
            ret.addRow (aItem, aHeight);
          else
            ret.addRow (aItem);
        }
      }
      else
        ret.addRow (_createRenderable (e, s, p));
    });
    final Integer aHeaderRows = aAttrs.getInt ("header-rows");
    if (aHeaderRows != null)
      ret.setHeaderRowCount (aHeaderRows.intValue ());
    final Boolean aSplittable = aAttrs.getBoolean ("splittable");
    if (aSplittable != null)
      ret.setVertSplittable (aSplittable.booleanValue ());
    final Boolean aFullWidth = aAttrs.getBoolean ("full-width");
    if (aFullWidth != null)
      ret.setFullWidth (aFullWidth.booleanValue ());
    _applyRenderableAttrs (ret, aAttrs);
    aAttrs.checkAllOwnAttributesUsed ();
    return ret;
  }

  @NonNull
  private PLHBox _createHBox (@NonNull final IMicroElement aElement,
                              @NonNull final PLScriptScope aScope,
                              @NonNull final PLScriptTextProps aParentProps)
  {
    final PLScriptAttributes aAttrs = _attrs (aElement, aScope, null);
    final PLScriptTextProps aProps = _derive (aParentProps, aAttrs);
    final Float aKeepTogether = _getKeepTogether (aAttrs);
    final PLHBox ret = aKeepTogether != null ? new PLScriptKeepTogether.HBox (aKeepTogether.floatValue ()) : new PLHBox ();
    _evalContent (aElement, aScope, aProps, (e, s, p) -> {
      if ("col".equals (PLScriptXML.getLocalName (e)))
      {
        final PLScriptAttributes aColAttrs = _attrs (e, s, null);
        final PLScriptTextProps aColProps = _derive (p, aColAttrs);
        final WidthSpec aWidth = aColAttrs.getWidthSpec ("width");
        aColAttrs.checkAllOwnAttributesUsed ();
        final IPLRenderableObject <?> aItem = _evalItem (e, s, aColProps);
        // An empty column is a horizontal gap
        ret.addColumn (aItem != null ? aItem : new PLSpacerX (), aWidth != null ? aWidth : WidthSpec.star ());
      }
      else
        ret.addColumn (_createRenderable (e, s, p), WidthSpec.star ());
    });
    final Boolean aSplittable = aAttrs.getBoolean ("splittable");
    if (aSplittable != null)
      ret.setVertSplittable (aSplittable.booleanValue ());
    _applyRenderableAttrs (ret, aAttrs);
    aAttrs.checkAllOwnAttributesUsed ();
    return ret;
  }

  @NonNull
  private PLTableCell _createTableCell (@NonNull final IMicroElement aElement,
                                        @NonNull final PLScriptScope aScope,
                                        @NonNull final PLScriptTextProps aParentProps,
                                        @NonNull final Map <String, Object> aCellDefaults)
  {
    final PLScriptAttributes aAttrs = _attrs (aElement, aScope, aCellDefaults);
    final PLScriptTextProps aProps = _derive (aParentProps, aAttrs);
    final Integer aColSpan = aAttrs.getInt ("colspan");
    if (aColSpan != null && aColSpan.intValue () < 1)
      throw new PLScriptException ("The colspan must be >= 1");
    final PLTableCell ret = new PLTableCell (_evalItem (aElement, aScope, aProps),
                                             aColSpan != null ? aColSpan.intValue () : 1);
    _applyBlockAttrs (ret, aAttrs);
    aAttrs.checkAllOwnAttributesUsed ();
    return ret;
  }

  private void _createTableRow (@NonNull final PLTable aTable,
                                @NonNull final IMicroElement aElement,
                                @NonNull final PLScriptScope aScope,
                                @NonNull final PLScriptTextProps aParentProps)
  {
    final PLScriptAttributes aAttrs = _attrs (aElement, aScope, null);
    final PLScriptTextProps aProps = _derive (aParentProps, aAttrs);
    final HeightSpec aHeight = aAttrs.getHeightSpec ("height");
    final Boolean aSplittable = aAttrs.getBoolean ("splittable");
    final Float aKeepTogether = _getKeepTogether (aAttrs);
    final ICommonsOrderedMap <String, Object> aCellDefaults = aAttrs.getEvaluatedValues (CELL_DEFAULT_ATTRS);
    aAttrs.checkAllOwnAttributesUsed ();

    final ICommonsList <PLTableCell> aCells = new CommonsArrayList <> ();
    _evalContent (aElement, aScope, aProps, (e, s, p) -> {
      if (!"cell".equals (PLScriptXML.getLocalName (e)))
        throw new PLScriptException ("Only <cell> is allowed in a table <row>, but found <" +
                                     PLScriptXML.getLocalName (e) +
                                     ">");
      aCells.add (_createTableCell (e, s, p, aCellDefaults));
    });
    final Supplier <PLTableRow> aRowFactory = aKeepTogether != null ? () -> new PLScriptKeepTogether.TableRow (aKeepTogether.floatValue ())
                                                                    : PLTableRow::new;
    final PLTableRow aRow = aHeight != null ? aTable.addAndReturnRow (aCells, aHeight, aRowFactory)
                                            : aTable.addAndReturnRow (aCells, aRowFactory);
    if (aSplittable != null)
      aRow.setVertSplittable (aSplittable.booleanValue ());
  }

  /**
   * Parse the grid range "first-row last-row first-column last-column". All values are inclusive
   * and 0-based; negative values count from the end (-1 is the last row or column).
   */
  private static int @NonNull [] _getGridRange (@NonNull final String sValue, final int nRows, final int nCols)
  {
    final String [] aParts = sValue.trim ().split ("\\s+");
    if (aParts.length != 4)
      throw new PLScriptException ("Attribute 'grid-range': four numbers are required, but found '" + sValue + "'");
    final int [] ret = new int [4];
    for (int i = 0; i < 4; ++i)
    {
      final int nCount = i < 2 ? nRows : nCols;
      int nValue;
      try
      {
        nValue = Integer.parseInt (aParts[i]);
      }
      catch (final NumberFormatException ex)
      {
        throw new PLScriptException ("Attribute 'grid-range': '" + aParts[i] + "' is no integer");
      }
      if (nValue < 0)
        nValue += nCount;
      if (nValue < 0 || nValue >= nCount)
        throw new PLScriptException ("Attribute 'grid-range': the " +
                                     (i < 2 ? "row" : "column") +
                                     " index " +
                                     aParts[i] +
                                     " is out of range for " +
                                     nCount +
                                     (i < 2 ? " rows" : " columns"));
      ret[i] = nValue;
    }
    if (ret[0] > ret[1] || ret[2] > ret[3])
      throw new PLScriptException ("Attribute 'grid-range': the first index must not be greater than the last index in '" +
                                   sValue +
                                   "'");
    return ret;
  }

  @NonNull
  private PLTable _createTable (@NonNull final IMicroElement aElement,
                                @NonNull final PLScriptScope aScope,
                                @NonNull final PLScriptTextProps aParentProps)
  {
    final PLScriptAttributes aAttrs = _attrs (aElement, aScope, null);
    final PLScriptTextProps aProps = _derive (aParentProps, aAttrs);
    final String sWidths = aAttrs.getRequiredString ("widths");
    final ICommonsList <WidthSpec> aWidths;
    try
    {
      aWidths = PLScriptValueParser.parseWidthSpecs (sWidths);
    }
    catch (final PLScriptException ex)
    {
      throw new PLScriptException ("Attribute 'widths': " + ex.getDetailMessage (), ex);
    }
    final PLTable ret = new PLTable (aWidths);
    _evalContent (aElement, aScope, aProps, (e, s, p) -> {
      if (!"row".equals (PLScriptXML.getLocalName (e)))
        throw new PLScriptException ("Only <row> is allowed in <table>, but found <" + PLScriptXML.getLocalName (e) + ">");
      _createTableRow (ret, e, s, p);
    });

    final Integer aHeaderRows = aAttrs.getInt ("header-rows");
    if (aHeaderRows != null)
      ret.setHeaderRowCount (aHeaderRows.intValue ());
    final Boolean aSplittable = aAttrs.getBoolean ("splittable");
    if (aSplittable != null)
      ret.setVertSplittable (aSplittable.booleanValue ());
    final float [] aMargin = _getRect (aAttrs, "margin", ret.getMargin ());
    if (aMargin != null)
      ret.setMargin (new MarginSpec (aMargin[0], aMargin[1], aMargin[2], aMargin[3]));

    final String sGrid = aAttrs.getString ("grid");
    final BorderStyleSpec [] aGridStyle = aAttrs.getBorderStyle ("grid-style");
    final String sGridRange = aAttrs.getString ("grid-range");
    if (sGrid != null)
    {
      final EPLTableGridType eGrid = EPLTableGridType.getFromIDOrNull (sGrid.trim ());
      if (eGrid == null)
        throw new PLScriptException ("Attribute 'grid': unknown grid type '" + sGrid + "'");
      final BorderStyleSpec aBSS = aGridStyle != null && aGridStyle[0] != null ? aGridStyle[0] : new BorderStyleSpec ();
      if (ret.getRowCount () > 0)
      {
        if (sGridRange != null)
        {
          final int [] aRange = _getGridRange (sGridRange, ret.getRowCount (), ret.getColumnCount ());
          eGrid.applyGridToTable (ret, aRange[0], aRange[1], aRange[2], aRange[3], aBSS);
        }
        else
          eGrid.applyGridToTable (ret, aBSS);
      }
    }
    else
      if (aGridStyle != null || sGridRange != null)
        throw new PLScriptException ("The attributes 'grid-style' and 'grid-range' require the attribute 'grid'");
    _applyRenderableAttrs (ret, aAttrs);
    aAttrs.checkAllOwnAttributesUsed ();
    return ret;
  }

  @NonNull
  private PLBulletPointList _createList (@NonNull final IMicroElement aElement,
                                         @NonNull final PLScriptScope aScope,
                                         @NonNull final PLScriptTextProps aParentProps)
  {
    final PLScriptAttributes aAttrs = _attrs (aElement, aScope, null);
    final PLScriptTextProps aProps = _derive (aParentProps, aAttrs);
    final String sType = aAttrs.getString ("type");
    final int nType = sType == null ? 0 : aAttrs.getChoice ("type",
                                                            sType,
                                                            "bullet",
                                                            "decimal",
                                                            "lower-alpha",
                                                            "upper-alpha",
                                                            "text",
                                                            "circle");
    final boolean bSymbol = nType == 0 || nType == 5;
    final String sMarker = aAttrs.getString ("marker");
    if (nType == 4 && sMarker == null)
      throw new PLScriptException ("The list type 'text' requires the attribute 'marker'");
    if (nType != 4 && sMarker != null)
      throw new PLScriptException ("The attribute 'marker' requires the list type 'text'");

    // The markers of the items, null for items without an own marker
    final ICommonsList <String> aItemMarkers = new CommonsArrayList <> ();
    final IntFunction <String> aFormatter;
    switch (nType)
    {
      case 1:
        aFormatter = n -> Integer.toString (n + 1) + ".";
        break;
      case 2:
        aFormatter = n -> PLScriptFunctionRegistry.getAlphaIndex (n) + ".";
        break;
      case 3:
        aFormatter = n -> PLScriptFunctionRegistry.getAlphaIndex (n).toUpperCase (Locale.ROOT) + ".";
        break;
      case 4:
        aFormatter = n -> sMarker;
        break;
      default:
        aFormatter = null;
        break;
    }

    final ICommonsList <IPLRenderableObject <?>> aItems = new CommonsArrayList <> ();
    _evalContent (aElement, aScope, aProps, (e, s, p) -> {
      if (!"item".equals (PLScriptXML.getLocalName (e)))
        throw new PLScriptException ("Only <item> is allowed in <list>, but found <" + PLScriptXML.getLocalName (e) + ">");
      final PLScriptAttributes aItemAttrs = _attrs (e, s, null);
      final PLScriptTextProps aItemProps = _derive (p, aItemAttrs);
      final String sItemMarker = aItemAttrs.getString ("marker");
      if (sItemMarker != null && bSymbol)
        throw new PLScriptException ("The attribute 'marker' of an <item> is not allowed in a list of the type '" +
                                     (nType == 0 ? "bullet" : "circle") +
                                     "'");
      aItemMarkers.add (sItemMarker);
      aItemAttrs.checkAllOwnAttributesUsed ();
      final IPLRenderableObject <?> aItem = _evalItem (e, s, aItemProps);
      aItems.add (aItem != null ? aItem : new PLSpacerX ());
    });

    final Boolean aRichMarker = aAttrs.getBoolean ("rich-marker");
    final boolean bRichMarker = aRichMarker != null && aRichMarker.booleanValue ();
    if (bRichMarker && bSymbol)
      throw new PLScriptException ("The attribute 'rich-marker' is not allowed in a list of the type '" +
                                   (nType == 0 ? "bullet" : "circle") +
                                   "'");
    final IBulletPointCreator aCreator;
    if (bRichMarker)
    {
      // The markers are rich text like the items, so that both have the same baseline
      final PLFontFamily aMarkerFamily = aProps.getRichTextFontFamily ();
      aCreator = n -> {
        final String sItemMarker = aItemMarkers.getAtIndex (n);
        return PLRichText.createFromMarkup (escapeMarkup (sItemMarker != null ? sItemMarker : aFormatter.apply (n)),
                                            aMarkerFamily,
                                            aProps.getFontSize (),
                                            aProps.getColor ());
      };
    }
    else
      if (nType == 0)
        aCreator = BulletPointCreatorSymbol.createFilledDot (aProps.getFontSize ());
      else
        if (nType == 5)
          aCreator = BulletPointCreatorSymbol.createEmptyDot (aProps.getFontSize ());
        else
          if (aItemMarkers.containsAny (Objects::nonNull))
          {
            // At least one item has its own marker
            aCreator = new BulletPointCreatorNumeric (n -> {
              final String sItemMarker = aItemMarkers.getAtIndex (n);
              return sItemMarker != null ? sItemMarker : aFormatter.apply (n);
            }, aProps.getFontSpec ());
          }
          else
            if (nType == 4)
              aCreator = new BulletPointCreatorConstant (sMarker, aProps.getFontSpec ());
            else
              aCreator = new BulletPointCreatorNumeric (aFormatter, aProps.getFontSpec ());
    final WidthSpec aMarkerWidth = aAttrs.getWidthSpec ("marker-width");
    final PLBulletPointList ret = new PLBulletPointList (aMarkerWidth != null ? aMarkerWidth : WidthSpec.abs (15),
                                                         aCreator);
    for (final IPLRenderableObject <?> aItem : aItems)
      ret.addBulletPoint (aItem);
    final Boolean aSplittable = aAttrs.getBoolean ("splittable");
    if (aSplittable != null)
      ret.setVertSplittable (aSplittable.booleanValue ());
    _applyRenderableAttrs (ret, aAttrs);
    aAttrs.checkAllOwnAttributesUsed ();
    return ret;
  }

  private static boolean _isJpeg (final byte @NonNull [] aBytes)
  {
    return aBytes.length > 3 && (aBytes[0] & 0xff) == 0xff && (aBytes[1] & 0xff) == 0xd8 && (aBytes[2] & 0xff) == 0xff;
  }

  @NonNull
  private static <T extends AbstractPLImage <T>> T _finishImage (@NonNull final T aImage,
                                                                @NonNull final PLScriptAttributes aAttrs)
  {
    _applyElementAttrs (aImage, aAttrs);
    aAttrs.checkAllOwnAttributesUsed ();
    return aImage;
  }

  /**
   * Decode an image. The size is checked before the pixels are decoded.
   *
   * @param aBytes
   *        The bytes of the image file.
   * @param sResourceError
   *        The message for all errors of a resolved image, <code>null</code> for data URLs.
   * @param sSrcDisplay
   *        The source of the image for messages.
   */
  @NonNull
  private BufferedImage _readImage (final byte @NonNull [] aBytes,
                                    @Nullable final String sResourceError,
                                    @NonNull final String sSrcDisplay)
  {
    try (final ImageInputStream aIIS = ImageIO.createImageInputStream (new NonBlockingByteArrayInputStream (aBytes)))
    {
      final Iterator <ImageReader> aReaders = aIIS == null ? null : ImageIO.getImageReaders (aIIS);
      if (aReaders == null || !aReaders.hasNext ())
        throw new PLScriptException (sResourceError != null ? sResourceError
                                                            : "The image format of '" + sSrcDisplay + "' is not supported");
      final ImageReader aReader = aReaders.next ();
      try
      {
        aReader.setInput (aIIS, true, true);
        final long nPixels = (long) aReader.getWidth (0) * aReader.getHeight (0);
        if (nPixels > m_aInterpreter.getMaxImagePixels ())
          throw new PLScriptException ("The image '" +
                                       sSrcDisplay +
                                       "' has " +
                                       nPixels +
                                       " pixels, more than the maximum of " +
                                       m_aInterpreter.getMaxImagePixels ());
        return aReader.read (0);
      }
      finally
      {
        aReader.dispose ();
      }
    }
    catch (final IOException | RuntimeException ex)
    {
      if (ex instanceof final PLScriptException aPLEx)
        throw aPLEx;
      throw new PLScriptException (sResourceError != null ? sResourceError : "Failed to read the image '" + sSrcDisplay + "'",
                                   ex);
    }
  }

  @NonNull
  private AbstractPLImage <?> _createImage (@NonNull final IMicroElement aElement,
                                           @NonNull final PLScriptScope aScope,
                                           @NonNull final PLScriptTextProps aParentProps)
  {
    final PLScriptAttributes aAttrs = _attrs (aElement, aScope, null);
    _derive (aParentProps, aAttrs);
    final String sSrc = aAttrs.getRequiredString ("src");
    final byte [] aBytes;
    final boolean bDataURL = PLScriptDataURL.isDataURL (sSrc);
    final String sSrcDisplay = bDataURL ? PLScriptDataURL.getShortened (sSrc) : sSrc;
    final long nMaxSize = m_aInterpreter.getMaxResourceSize ();
    // The same message for all problems of resolved images, so that it does not reveal whether a
    // file exists
    final String sResourceError = "The image '" + sSrc + "' was not found or is no supported image";
    if (bDataURL)
    {
      // The image is contained in the script or the data. Check the size before decoding.
      if (PLScriptDataURL.getMaxDecodedLength (sSrc) > nMaxSize)
        throw new PLScriptException ("The image '" + sSrcDisplay + "' is larger than the maximum of " + nMaxSize + " bytes");
      aBytes = PLScriptDataURL.getDecodedContent (sSrc);
      if (aBytes.length > nMaxSize)
        throw new PLScriptException ("The image '" + sSrcDisplay + "' is larger than the maximum of " + nMaxSize + " bytes");
    }
    else
    {
      final IReadableResource aRes = m_aInterpreter.getResourceResolver ().getResource (sSrc);
      if (aRes == null || !aRes.exists ())
        throw new PLScriptException (sResourceError);
      try (final InputStream aIS = aRes.getInputStream ())
      {
        if (aIS == null)
          throw new PLScriptException (sResourceError);
        // Read at most one byte more than allowed
        aBytes = aIS.readNBytes ((int) Math.min (nMaxSize + 1, Integer.MAX_VALUE - 8));
      }
      catch (final IOException ex)
      {
        throw new PLScriptException (sResourceError, ex);
      }
      if (aBytes.length > nMaxSize)
        throw new PLScriptException ("The image '" + sSrc + "' is larger than the maximum of " + nMaxSize + " bytes");
    }
    final BufferedImage aImage = _readImage (aBytes, bDataURL ? null : sResourceError, sSrcDisplay);

    final boolean bJpeg = _isJpeg (aBytes);
    final String sEncoding = aAttrs.getString ("encoding");
    final int nEncoding = sEncoding == null ? bJpeg ? 0 : 2 : aAttrs.getChoice ("encoding",
                                                                                sEncoding,
                                                                                "original",
                                                                                "jpeg",
                                                                                "lossless");
    if (nEncoding == 0 && !bJpeg)
      throw new PLScriptException ("The encoding 'original' is only supported for JPEG images, but '" +
                                   sSrcDisplay +
                                   "' is no JPEG image");

    final Float aWidth = aAttrs.getLength ("width");
    final Float aHeight = aAttrs.getLength ("height");
    final String sFit = aAttrs.getString ("fit");
    // 0 = fill, 1 = contain, 2 = scale-down
    final int nFit = sFit == null ? 0 : aAttrs.getChoice ("fit", sFit, "fill", "contain", "scale-down");
    if (nFit != 0 && (aWidth == null || aHeight == null))
      throw new PLScriptException ("The attribute 'fit=\"" + sFit + "\"' requires both 'width' and 'height'");
    final float fWidth;
    final float fHeight;
    if (aWidth != null && aHeight != null)
    {
      if (nFit == 0)
      {
        fWidth = aWidth.floatValue ();
        fHeight = aHeight.floatValue ();
      }
      else
      {
        // Keep the aspect ratio and fit into the box
        float fScale = Math.min (aWidth.floatValue () / aImage.getWidth (), aHeight.floatValue () / aImage.getHeight ());
        if (nFit == 2)
          fScale = Math.min (fScale, 1f);
        fWidth = aImage.getWidth () * fScale;
        fHeight = aImage.getHeight () * fScale;
      }
    }
    else
      if (aWidth != null)
      {
        fWidth = aWidth.floatValue ();
        fHeight = fWidth * aImage.getHeight () / aImage.getWidth ();
      }
      else
        if (aHeight != null)
        {
          fHeight = aHeight.floatValue ();
          fWidth = fHeight * aImage.getWidth () / aImage.getHeight ();
        }
        else
        {
          fWidth = aImage.getWidth ();
          fHeight = aImage.getHeight ();
        }

    if (nEncoding == 0)
    {
      // Embed the JPEG bytes as they are
      return _finishImage (new PLStreamImage (new ByteArrayInputStreamProvider (aBytes), fWidth, fHeight).setImageType (EPLImageType.JPEG),
                           aAttrs);
    }
    return _finishImage (new PLImage (aImage, fWidth, fHeight).setImageType (nEncoding == 1 ? EPLImageType.JPEG
                                                                                             : EPLImageType.LOSSLESS),
                         aAttrs);
  }

  @NonNull
  private PLExternalLink _createLink (@NonNull final IMicroElement aElement,
                                      @NonNull final PLScriptScope aScope,
                                      @NonNull final PLScriptTextProps aParentProps)
  {
    final PLScriptAttributes aAttrs = _attrs (aElement, aScope, null);
    final PLScriptTextProps aProps = _derive (aParentProps, aAttrs);
    final String sHref = aAttrs.getRequiredString ("href");
    final IPLRenderableObject <?> aItem = _evalItem (aElement, aScope, aProps);
    if (aItem == null)
      throw new PLScriptException ("A <link> requires content");
    final PLExternalLink ret = new PLExternalLink (aItem).setURI (sHref);
    _applyElementAttrs (ret, aAttrs);
    aAttrs.checkAllOwnAttributesUsed ();
    return ret;
  }

  @NonNull
  private PLInternalLink _createInternalLink (@NonNull final IMicroElement aElement,
                                              @NonNull final PLScriptScope aScope,
                                              @NonNull final PLScriptTextProps aParentProps)
  {
    final PLScriptAttributes aAttrs = _attrs (aElement, aScope, null);
    final PLScriptTextProps aProps = _derive (aParentProps, aAttrs);
    final String sTarget = aAttrs.getRequiredString ("target");
    final IPLRenderableObject <?> aItem = _evalItem (aElement, aScope, aProps);
    if (aItem == null)
      throw new PLScriptException ("An <internal-link> requires content");
    final PLInternalLink ret = new PLInternalLink (aItem).setTargetAnchorName (sTarget);
    _applyElementAttrs (ret, aAttrs);
    aAttrs.checkAllOwnAttributesUsed ();
    return ret;
  }

  @NonNull
  private PLAnchor _createAnchor (@NonNull final IMicroElement aElement,
                                  @NonNull final PLScriptScope aScope,
                                  @NonNull final PLScriptTextProps aParentProps)
  {
    final PLScriptAttributes aAttrs = _attrs (aElement, aScope, null);
    _derive (aParentProps, aAttrs);
    final PLAnchor ret = new PLAnchor (aAttrs.getRequiredString ("name"));
    final String sID = aAttrs.getString ("id");
    if (sID != null)
      ret.setID (sID);
    aAttrs.checkAllOwnAttributesUsed ();
    return ret;
  }

  @NonNull
  private IPLRenderableObject <?> _createSpacer (@NonNull final IMicroElement aElement,
                                                 @NonNull final PLScriptScope aScope,
                                                 @NonNull final PLScriptTextProps aParentProps)
  {
    final PLScriptAttributes aAttrs = _attrs (aElement, aScope, null);
    _derive (aParentProps, aAttrs);
    final Float aWidth = aAttrs.getLength ("width");
    final Float aHeight = aAttrs.getLength ("height");
    aAttrs.checkAllOwnAttributesUsed ();
    if (aWidth != null && aHeight != null)
      return new PLSpacerXY (aWidth.floatValue (), aHeight.floatValue ());
    if (aWidth != null)
      return new PLSpacerX (aWidth.floatValue ());
    if (aHeight != null)
      return new PLSpacerY (aHeight.floatValue ());
    throw new PLScriptException ("A <spacer> requires the attribute 'width' or 'height'");
  }

  @NonNull
  private IPLRenderableObject <?> _createRenderable (@NonNull final IMicroElement aElement,
                                                     @NonNull final PLScriptScope aScope,
                                                     @NonNull final PLScriptTextProps aProps)
  {
    final String sName = PLScriptXML.getLocalName (aElement);
    switch (sName)
    {
      case "text":
        return _createText (aElement, aScope, aProps);
      case "richtext":
        return _createRichText (aElement, aScope, aProps);
      case "richtext-blocks":
        return _createRichTextBlocks (aElement, aScope, aProps);
      case "box":
        return _createBox (aElement, aScope, aProps);
      case "vbox":
        return _createVBox (aElement, aScope, aProps);
      case "hbox":
        return _createHBox (aElement, aScope, aProps);
      case "table":
        return _createTable (aElement, aScope, aProps);
      case "list":
        return _createList (aElement, aScope, aProps);
      case "image":
        return _createImage (aElement, aScope, aProps);
      case "link":
        return _createLink (aElement, aScope, aProps);
      case "internal-link":
        return _createInternalLink (aElement, aScope, aProps);
      case "anchor":
        return _createAnchor (aElement, aScope, aProps);
      case "spacer":
        return _createSpacer (aElement, aScope, aProps);
      case "page-break":
        throw new PLScriptException ("<page-break> is only allowed directly in a <pageset>");
      default:
        throw new PLScriptException ("Unknown or misplaced element <" + sName + ">");
    }
  }

  @NonNull
  private PLPageSet _createPageSet (@NonNull final IMicroElement aElement,
                                    @NonNull final PLScriptScope aScope,
                                    @NonNull final PLScriptTextProps aParentProps)
  {
    final PLScriptAttributes aAttrs = _attrs (aElement, aScope, null);
    final PLScriptTextProps aProps = _derive (aParentProps, aAttrs);

    final Float aWidth = aAttrs.getLength ("width");
    final Float aHeight = aAttrs.getLength ("height");
    final String sSize = aAttrs.getString ("size");
    final String sOrientation = aAttrs.getString ("orientation");
    final PLPageSet ret;
    if (aWidth != null || aHeight != null)
    {
      if (aWidth == null || aHeight == null)
        throw new PLScriptException ("A custom page size requires both 'width' and 'height'");
      if (sSize != null || sOrientation != null)
        throw new PLScriptException ("'width' and 'height' cannot be combined with 'size' or 'orientation'");
      ret = new PLPageSet (aWidth.floatValue (), aHeight.floatValue ());
    }
    else
    {
      final PDRectangle aRect;
      try
      {
        aRect = sSize != null ? PLScriptValueParser.parsePageSize (sSize) : PDRectangle.A4;
      }
      catch (final PLScriptException ex)
      {
        throw new PLScriptException ("Attribute 'size': " + ex.getDetailMessage (), ex);
      }
      final boolean bLandscape = sOrientation != null &&
                                 aAttrs.getChoice ("orientation", sOrientation, "portrait", "landscape") == 1;
      ret = bLandscape ? new PLPageSet (aRect.getHeight (), aRect.getWidth ()) : new PLPageSet (aRect);
    }

    final float [] aMargin = _getRect (aAttrs, "margin", null);
    if (aMargin != null)
      ret.setMargin (new MarginSpec (aMargin[0], aMargin[1], aMargin[2], aMargin[3]));
    final float [] aPadding = _getRect (aAttrs, "padding", null);
    if (aPadding != null)
      ret.setPadding (new PaddingSpec (aPadding[0], aPadding[1], aPadding[2], aPadding[3]));
    final BorderSpec aBorder = _getBorder (aAttrs, null);
    if (aBorder != null)
      ret.setBorder (aBorder);
    final PLColor aFillColor = aAttrs.getColor ("fill-color");
    if (aFillColor != null)
      ret.setFillColor (aFillColor);
    aAttrs.checkAllOwnAttributesUsed ();
    m_fPageContentHeight = ret.getPageHeight () -
                           ret.getMargin ().getYSum () -
                           ret.getPadding ().getYSum () -
                           ret.getBorder ().getYSumWidth ();

    // The custom placeholders of this page set, in the order of definition
    final ICommonsOrderedMap <String, String> aPlaceholders = new CommonsLinkedHashMap <> ();
    _evalContent (aElement, aScope, aProps, (e, s, p) -> {
      final String sName = PLScriptXML.getLocalName (e);
      switch (sName)
      {
        case "header":
        case "footer":
        case "first-page-header":
        case "first-page-footer":
        {
          final PLScriptAttributes aItemAttrs = _attrs (e, s, null);
          final PLScriptTextProps aItemProps = _derive (p, aItemAttrs);
          aItemAttrs.checkAllOwnAttributesUsed ();
          final IPLRenderableObject <?> aItem = _evalItem (e, s, aItemProps);
          switch (sName)
          {
            case "header":
              if (aItem != null)
                ret.setPageHeader (aItem);
              break;
            case "footer":
              if (aItem != null)
                ret.setPageFooter (aItem);
              break;
            case "first-page-header":
              // An empty element means: no header on the first page
              ret.setDifferentFirstPageHeader (true);
              ret.setFirstPageHeader (aItem);
              break;
            default:
              // An empty element means: no footer on the first page
              ret.setDifferentFirstPageFooter (true);
              ret.setFirstPageFooter (aItem);
              break;
          }
          break;
        }
        case PLScript.ELEMENT_PLACEHOLDER_VALUE:
        {
          final PLScriptAttributes aPHAttrs = _attrs (e, s, null);
          final String sPHName = aPHAttrs.getRequiredString ("name").trim ();
          if (!PLACEHOLDER_NAME.matcher (sPHName).matches ())
            throw new PLScriptException ("Invalid placeholder name '" + sPHName + "'");
          final String sPHValue = aPHAttrs.getString ("value");
          aPHAttrs.checkAllOwnAttributesUsed ();
          aPlaceholders.put ("${" + sPHName + "}", sPHValue != null ? sPHValue : "");
          break;
        }
        case "page-break":
        {
          final PLScriptAttributes aBreakAttrs = _attrs (e, s, null);
          final Boolean aForce = aBreakAttrs.getBoolean ("force");
          aBreakAttrs.checkAllOwnAttributesUsed ();
          ret.addElement (new PLPageBreak (aForce != null && aForce.booleanValue ()));
          break;
        }
        default:
          ret.addElement (_createRenderable (e, s, p));
          break;
      }
    });
    // The script placeholders first, so that the customizer of the interpreter can use them
    final IPreRenderContextCustomizer aCustomizer = m_aInterpreter.getPreRenderContextCustomizer ();
    if (aPlaceholders.isNotEmpty () || aCustomizer != null)
      ret.setPreRenderContextCustomizer (aCtx -> {
        aPlaceholders.forEach (aCtx::addPlaceholder);
        if (aCustomizer != null)
          aCustomizer.customizePreRenderContext (aCtx);
      });
    return ret;
  }

  @NonNull
  private PLTextWatermark _createWatermark (@NonNull final IMicroElement aElement,
                                            @NonNull final PLScriptScope aScope,
                                            @NonNull final PLScriptTextProps aParentProps)
  {
    final PLScriptAttributes aAttrs = _attrs (aElement, aScope, null);
    // Only the font itself is inherited - size and colour have watermark specific defaults
    final PLScriptTextProps aProps = _derive (aParentProps, aAttrs);
    final PLTextWatermark ret = new PLTextWatermark (aAttrs.getRequiredString ("text"), aProps.getPreloadFont ());
    final Float aFontSize = aAttrs.getLength (PLScriptTextProps.ATTR_FONT_SIZE);
    if (aFontSize != null)
      ret.setFontSize (aFontSize.floatValue ());
    final PLColor aColor = aAttrs.getColor (PLScriptTextProps.ATTR_COLOR);
    if (aColor != null)
      ret.setColor (aColor);
    final Float aOpacity = aAttrs.getFloat ("opacity");
    if (aOpacity != null)
    {
      if (aOpacity.floatValue () < 0 || aOpacity.floatValue () > 1)
        throw new PLScriptException ("Attribute 'opacity': the value must be between 0 and 1");
      ret.setOpacity (aOpacity.floatValue ());
    }
    final Float aRotation = aAttrs.getFloat ("rotation");
    if (aRotation != null)
      ret.setRotation (aRotation.floatValue ());
    final String sPosition = aAttrs.getString ("position");
    if (sPosition != null)
    {
      final EPLWatermarkPosition [] aPositions = { EPLWatermarkPosition.CENTER,
                                                   EPLWatermarkPosition.TOP,
                                                   EPLWatermarkPosition.BOTTOM,
                                                   EPLWatermarkPosition.BOTTOM_RIGHT };
      ret.setPosition (aPositions[aAttrs.getChoice ("position", sPosition, "center", "top", "bottom", "bottom-right")]);
    }
    final Float aEdgeDistance = aAttrs.getLength ("edge-distance");
    if (aEdgeDistance != null)
      ret.setEdgeDistance (aEdgeDistance.floatValue ());
    aAttrs.checkAllOwnAttributesUsed ();
    return ret;
  }

  private void _addOutlineEntriesRecursive (@NonNull final IMicroElement aParent,
                                            @NonNull final PLScriptScope aScope,
                                            @NonNull final BiFunction <String, String, PLOutlineBuilder.Entry> aAdder)
  {
    _evalContent (aParent, aScope, m_aInterpreter.getDefaultTextProps (), (e, s, p) -> {
      if (!"entry".equals (PLScriptXML.getLocalName (e)))
        throw new PLScriptException ("Only <entry> is allowed in <" +
                                     PLScriptXML.getLocalName (aParent) +
                                     ">, but found <" +
                                     PLScriptXML.getLocalName (e) +
                                     ">");
      final PLScriptAttributes aAttrs = _attrs (e, s, null);
      final String sTitle = aAttrs.getRequiredString ("title");
      final String sTarget = aAttrs.getString ("target");
      aAttrs.checkAllOwnAttributesUsed ();
      final PLOutlineBuilder.Entry aEntry = aAdder.apply (sTitle, sTarget);
      _addOutlineEntriesRecursive (e, s, aEntry::addChild);
    });
  }

  @NonNull
  private PLOutlineBuilder _createOutline (@NonNull final IMicroElement aElement, @NonNull final PLScriptScope aScope)
  {
    final PLScriptAttributes aAttrs = _attrs (aElement, aScope, null);
    final Boolean aExpanded = aAttrs.getBoolean ("expanded");
    aAttrs.checkAllOwnAttributesUsed ();
    final PLOutlineBuilder ret = new PLOutlineBuilder ();
    if (aExpanded != null)
      ret.setInitiallyExpanded (aExpanded.booleanValue ());
    _addOutlineEntriesRecursive (aElement, aScope, ret::addEntry);
    return ret;
  }

  /**
   * Call a function of the script: the parameters are bound to the arguments, the local variables
   * are evaluated in order and the value of the return expression is the result. Like a macro, a
   * function only sees the global variables and its parameters.
   */
  /**
   * Check the maximum durations of script functions. In nested calls the outermost call is the
   * longest one, so it is enough to check it.
   */
  private void _checkFunctionDuration (@NonNull final String sName)
  {
    m_aGlobalScope.checkDuration ();
    final long nRunning = System.nanoTime () - m_nFunctionCallStart;
    final Duration aMax = m_aInterpreter.getMaxFunctionDuration ();
    if (nRunning > aMax.toNanos ())
      throw new PLScriptException ("Maximum function duration of " +
                                   aMax.toMillis () +
                                   " ms per call exceeded in '" +
                                   sName +
                                   "'");
    final Duration aMaxTotal = m_aInterpreter.getMaxTotalFunctionDuration ();
    if (m_nFunctionTotalNanos + nRunning > aMaxTotal.toNanos ())
      throw new PLScriptException ("Maximum function duration of " +
                                   aMaxTotal.toMillis () +
                                   " ms in total exceeded in '" +
                                   sName +
                                   "'");
  }

  @Nullable
  private Object _callFunction (final PLScript.@NonNull ScriptFunction aFunction, @NonNull final List <Object> aArgs)
  {
    final String sName = aFunction.getName ();
    if (m_nFunctionDepth >= MAX_MACRO_DEPTH)
      throw new PLScriptException ("Maximum function nesting depth of " + MAX_MACRO_DEPTH + " exceeded in '" + sName + "'");
    final ICommonsOrderedMap <String, PLScript.MacroParam> aParams = aFunction.getParams ();
    if (aArgs.size () > aParams.size ())
      throw new PLScriptException ("Function '" +
                                   sName +
                                   "' expects at most " +
                                   aParams.size () +
                                   " argument(s) but got " +
                                   aArgs.size ());
    if (m_nFunctionDepth == 0)
      m_nFunctionCallStart = System.nanoTime ();
    m_nFunctionDepth++;
    try
    {
      _checkFunctionDuration (sName);
      final PLScriptScope aScope = m_aGlobalScope.createChild ();
      int nIndex = 0;
      for (final PLScript.MacroParam aParam : aParams.values ())
      {
        if (nIndex < aArgs.size ())
          aScope.define (aParam.getName (), aArgs.get (nIndex));
        else
          if (aParam.getDefault () != null)
            aScope.define (aParam.getName (), m_aScript.getExpression (aParam.getDefault ()).evaluate (aScope));
          else
            if (aParam.isRequired ())
              throw new PLScriptException ("Function '" + sName + "' requires the argument '" + aParam.getName () + "'");
            else
              aScope.define (aParam.getName (), null);
        nIndex++;
      }
      for (final String [] aLet : aFunction.getLets ())
      {
        aScope.define (aLet[0], m_aScript.getExpression (aLet[1]).evaluate (aScope));
        _checkFunctionDuration (sName);
      }
      final Object ret = m_aScript.getExpression (aFunction.getReturn ()).evaluate (aScope);
      _checkFunctionDuration (sName);
      return ret;
    }
    catch (final PLScriptException ex)
    {
      if (ex.getDetailMessage ().startsWith ("Function '") || ex.getDetailMessage ().startsWith ("Maximum function"))
        throw ex;
      throw new PLScriptException ("Function '" + sName + "': " + ex.getDetailMessage (), ex);
    }
    finally
    {
      m_nFunctionDepth--;
      if (m_nFunctionDepth == 0)
        m_nFunctionTotalNanos += System.nanoTime () - m_nFunctionCallStart;
    }
  }

  /**
   * Make the functions of the script available in expressions. They may not replace a built-in
   * function or a function of the interpreter.
   */
  private void _defineFunctions ()
  {
    for (final PLScript.ScriptFunction aFunction : m_aScript.getAllFunctions ().values ())
    {
      // Built-in functions are already rejected when parsing
      if (m_aInterpreter.getFunctionRegistry ().getFunction (aFunction.getName ()) != null)
        throw PLScriptException.createForElement ("The function '" +
                                                  aFunction.getName () +
                                                  "' already exists as built-in function or function of the interpreter",
                                                  aFunction.getPath (),
                                                  null);
      m_aGlobalScope.defineFunction (aFunction.getName (), (c, a) -> _callFunction (aFunction, a));
    }
  }

  /**
   * Define the parameters of the document: a value of the data is used, merged with the default if
   * both are maps; otherwise the default.
   */
  private void _defineParams (@Nullable final Map <String, ?> aData)
  {
    for (final PLScript.MacroParam aParam : m_aScript.getAllParams ().values ())
    {
      final String sName = aParam.getName ();
      final String sDefault = aParam.getDefault ();
      try
      {
        Object aValue;
        if (aData != null && aData.containsKey (sName))
        {
          aValue = aData.get (sName);
          if (sDefault != null && aValue instanceof final Map <?, ?> aMap)
          {
            final Object aDefault = m_aScript.getExpression (sDefault).evaluate (m_aGlobalScope);
            if (aDefault instanceof final Map <?, ?> aDefaultMap)
            {
              // The provided entries replace the default entries
              final ICommonsOrderedMap <Object, Object> aMerged = new CommonsLinkedHashMap <> (aDefaultMap);
              aMerged.putAll (aMap);
              aValue = aMerged;
            }
          }
        }
        else
          if (sDefault != null)
            aValue = m_aScript.getExpression (sDefault).evaluate (m_aGlobalScope);
          else
            if (aParam.isRequired ())
              throw new PLScriptException ("The script requires the parameter '" + sName + "'");
            else
              aValue = null;
        m_aGlobalScope.define (sName, aValue);
      }
      catch (final PLScriptException ex)
      {
        throw ex.hasElementPath () ? ex
                                   : PLScriptException.createForElement ("Parameter '" + sName + "': " + ex.getDetailMessage (),
                                                                         "/document/param[@name='" + sName + "']",
                                                                         ex);
      }
    }
  }

  /**
   * Evaluate the script.
   *
   * @param aData
   *        The input data. Each entry is a global variable. May be <code>null</code>.
   * @return The created layout. Never <code>null</code>.
   */
  @NonNull
  PageLayoutPDF evaluate (@Nullable final Map <String, ?> aData)
  {
    m_aGlobalScope = PLScriptScope.createRoot (m_aInterpreter.getFunctionRegistry (),
                                               m_aInterpreter.getDefaultLocale (),
                                               m_aInterpreter.getClock (),
                                               m_aInterpreter.getMaxStringLength (),
                                               m_aInterpreter.getMaxListSize (),
                                               m_aInterpreter.getMaxEvaluationDuration ());
    if (aData != null)
      aData.forEach (m_aGlobalScope::define);
    _defineFunctions ();
    _defineParams (aData);
    _resolveFontFamilies ();

    final IMicroElement aRoot = m_aScript.getRootElement ();
    final PageLayoutPDF ret = new PageLayoutPDF ();
    final PLScriptTextProps aProps;
    try
    {
      final PLScriptAttributes aAttrs = _attrs (aRoot, m_aGlobalScope, null);
      // The locale first, as all other attributes may format values
      final String sLocale = aAttrs.getString ("locale");
      if (sLocale != null)
        m_aGlobalScope.setLocale (Locale.forLanguageTag (sLocale.trim ()));
      aProps = _derive (m_aInterpreter.getDefaultTextProps (), aAttrs);
      final String sTitle = aAttrs.getString ("title");
      if (sTitle != null)
        ret.setDocumentTitle (sTitle);
      final String sAuthor = aAttrs.getString ("author");
      if (sAuthor != null)
        ret.setDocumentAuthor (sAuthor);
      final String sCreator = aAttrs.getString ("creator");
      if (sCreator != null)
        ret.setDocumentCreator (sCreator);
      final String sSubject = aAttrs.getString ("subject");
      if (sSubject != null)
        ret.setDocumentSubject (sSubject);
      final String sKeywords = aAttrs.getString ("keywords");
      if (sKeywords != null)
        ret.setDocumentKeywords (sKeywords);
      final String sLanguage = aAttrs.getString ("language");
      if (sLanguage != null)
        ret.setDocumentLanguage (sLanguage);
      final Boolean aCompress = aAttrs.getBoolean ("compress");
      if (aCompress != null)
        ret.setCompressPDF (aCompress.booleanValue ());
      final Boolean aTagged = aAttrs.getBoolean ("tagged");
      // Already checked when parsing
      aAttrs.getString ("version");
      if (aTagged != null)
        ret.setCreateTaggedPdf (aTagged.booleanValue ());
      final Integer aLeadingPageCount = aAttrs.getInt ("leading-page-count");
      if (aLeadingPageCount != null)
        ret.setCustomLeadingPageCount (aLeadingPageCount.intValue ());
      final Integer aTrailingPageCount = aAttrs.getInt ("trailing-page-count");
      if (aTrailingPageCount != null)
        ret.setCustomTrailingPageCount (aTrailingPageCount.intValue ());
      final Integer aTotalPageCount = aAttrs.getInt ("total-page-count");
      if (aTotalPageCount != null)
      {
        if (aLeadingPageCount != null || aTrailingPageCount != null)
          throw new PLScriptException ("The attribute 'total-page-count' cannot be combined with 'leading-page-count' or 'trailing-page-count'");
        ret.setCustomTotalPageCount (aTotalPageCount.intValue ());
      }
      aAttrs.checkAllOwnAttributesUsed ();
    }
    catch (final PLScriptException ex)
    {
      throw ex.hasElementPath () ? ex : ex.getWithElementPath (PLScriptXML.getPath (aRoot));
    }

    // Document level variables are global, so that macros see them
    final Wrapper <PLOutlineBuilder> aOutline = new Wrapper <> ();
    _evalChildren (aRoot, m_aGlobalScope, aProps, (e, s, p) -> {
      final String sName = PLScriptXML.getLocalName (e);
      switch (sName)
      {
        case "pageset":
          ret.addPageSet (_createPageSet (e, s, p));
          break;
        case "watermark":
          ret.addWatermark (_createWatermark (e, s, p));
          break;
        case "outline":
          if (aOutline.isSet ())
            throw new PLScriptException ("Only one <outline> is allowed");
          aOutline.set (_createOutline (e, s));
          break;
        case PLScript.ELEMENT_STYLE:
        case PLScript.ELEMENT_MACRO:
        case PLScript.ELEMENT_FONT_FAMILY:
        case PLScript.ELEMENT_FUNCTION:
          if (e.getParent () != aRoot)
            throw new PLScriptException ("<" + sName + "> is only allowed directly in <document>");
          // Already handled when parsing
          break;
        default:
          throw new PLScriptException ("Only <pageset>, <watermark>, <outline>, <style>, <macro>, <function>, <font-family> and control elements are allowed in <document>, but found <" +
                                       sName +
                                       ">");
      }
    }, true);

    if (ret.getAllPageSets ().isEmpty ())
      throw PLScriptException.createForElement ("The document contains no <pageset>", PLScriptXML.getPath (aRoot), null);

    final PLOutlineBuilder aOutlineBuilder = aOutline.get ();
    if (aOutlineBuilder != null && aOutlineBuilder.hasEntries ())
    {
      // The builder records the positions of the referenced elements in all page sets
      for (final PLPageSet aPageSet : ret.getAllPageSets ())
        aPageSet.setRenderListener (aOutlineBuilder);
      ret.setDocumentCustomizer (aOutlineBuilder);
    }
    return ret;
  }
}
