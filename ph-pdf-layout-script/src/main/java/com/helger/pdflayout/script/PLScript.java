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

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.ThreadSafe;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsHashMap;
import com.helger.collection.commons.CommonsLinkedHashMap;
import com.helger.collection.commons.CommonsLinkedHashSet;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsMap;
import com.helger.collection.commons.ICommonsOrderedMap;
import com.helger.collection.commons.ICommonsOrderedSet;
import com.helger.diagnostics.error.IError;
import com.helger.io.resource.IReadableResource;
import com.helger.pdflayout.script.expr.IPLExpression;
import com.helger.pdflayout.script.expr.PLExpressionParser;
import com.helger.pdflayout.script.expr.PLScriptFunctionRegistry;
import com.helger.pdflayout.script.expr.PLTemplate;
import com.helger.xml.microdom.IMicroAttribute;
import com.helger.xml.microdom.IMicroDocument;
import com.helger.xml.microdom.IMicroElement;
import com.helger.xml.microdom.serialize.MicroReader;
import com.helger.xml.sax.CollectingSAXErrorHandler;
import com.helger.xml.serialize.read.SAXReaderSettings;

/**
 * A parsed script. Create it with {@link #read(IReadableResource)}, {@link #parse(String)} or
 * {@link #parse(IMicroDocument)} and evaluate it with
 * {@link PLScriptInterpreter#createLayout(PLScript, Map)}. A script is immutable after parsing
 * and can be evaluated any number of times, also concurrently.
 *
 * @author Philip Helger
 */
@ThreadSafe
public final class PLScript
{
  /** The XML namespace URI of the script language */
  public static final String NAMESPACE_URI = "urn:com:helger:pdflayout:script:1.0";
  /** Version 1.0 of the script language */
  public static final String VERSION_1_0 = "1.0";
  /** The newest version of the script language that is supported */
  public static final String CURRENT_VERSION = VERSION_1_0;
  /**
   * All supported versions of the namespace {@link #NAMESPACE_URI}. A behaviour change that would
   * change the output of existing scripts is only applied to scripts that declare a newer version.
   */
  private static final ICommonsList <String> SUPPORTED_VERSIONS = new CommonsArrayList <> (VERSION_1_0);

  static final String ELEMENT_DOCUMENT = "document";
  static final String ELEMENT_STYLE = "style";
  static final String ELEMENT_MACRO = "macro";
  static final String ELEMENT_PARAM = "param";
  static final String ELEMENT_FONT_FAMILY = "font-family";
  static final String ELEMENT_FUNCTION = "function";
  /** A placeholder like the page number in a text */
  static final String ELEMENT_PLACEHOLDER = "placeholder";
  /** The value of a custom placeholder of a page set */
  static final String ELEMENT_PLACEHOLDER_VALUE = "placeholder-value";
  /**
   * The maximum nesting depth of the XML elements. Deeper scripts are rejected, as they could
   * exhaust the stack.
   */
  public static final int MAX_NESTING_DEPTH = 100;
  private static final Pattern FUNCTION_NAME = Pattern.compile ("[A-Za-z_][A-Za-z0-9_]*");

  /**
   * A parameter of a macro.
   *
   * @author Philip Helger
   */
  static final class MacroParam
  {
    private final String m_sName;
    private final String m_sDefault;
    private final boolean m_bRequired;

    MacroParam (@NonNull final String sName, @Nullable final String sDefault, final boolean bRequired)
    {
      m_sName = sName;
      m_sDefault = sDefault;
      m_bRequired = bRequired;
    }

    @NonNull
    String getName ()
    {
      return m_sName;
    }

    @Nullable
    String getDefault ()
    {
      return m_sDefault;
    }

    boolean isRequired ()
    {
      return m_bRequired;
    }
  }

  /**
   * A macro definition.
   *
   * @author Philip Helger
   */
  static final class Macro
  {
    private final IMicroElement m_aElement;
    private final ICommonsOrderedMap <String, MacroParam> m_aParams;

    Macro (@NonNull final IMicroElement aElement, @NonNull final ICommonsOrderedMap <String, MacroParam> aParams)
    {
      m_aElement = aElement;
      m_aParams = aParams;
    }

    @NonNull
    IMicroElement getElement ()
    {
      return m_aElement;
    }

    @NonNull
    ICommonsOrderedMap <String, MacroParam> getParams ()
    {
      return m_aParams;
    }
  }

  /**
   * A <code>&lt;function&gt;</code>: parameters, local variables and the expression of the result.
   */
  static final class ScriptFunction
  {
    private final String m_sName;
    private final ICommonsOrderedMap <String, MacroParam> m_aParams;
    private final ICommonsList <String []> m_aLets;
    private final String m_sReturn;
    private final String m_sPath;

    ScriptFunction (@NonNull final String sName,
                    @NonNull final ICommonsOrderedMap <String, MacroParam> aParams,
                    @NonNull final ICommonsList <String []> aLets,
                    @NonNull final String sReturn,
                    @NonNull final String sPath)
    {
      m_sName = sName;
      m_aParams = aParams;
      m_aLets = aLets;
      m_sReturn = sReturn;
      m_sPath = sPath;
    }

    @NonNull
    String getName ()
    {
      return m_sName;
    }

    @NonNull
    ICommonsOrderedMap <String, MacroParam> getParams ()
    {
      return m_aParams;
    }

    /**
     * @return The local variables in order, each as [name, expression].
     */
    @NonNull
    ICommonsList <String []> getLets ()
    {
      return m_aLets;
    }

    @NonNull
    String getReturn ()
    {
      return m_sReturn;
    }

    @NonNull
    String getPath ()
    {
      return m_sPath;
    }
  }

  /**
   * A <code>&lt;font-family&gt;</code> declaration: a list of candidate fonts, the first available
   * one is used.
   */
  static final class FontFamilyDecl
  {
    private final String m_sID;
    private final ICommonsList <String> m_aCandidates;
    private final boolean m_bHheaLineHeight;
    private final String m_sPath;

    FontFamilyDecl (@NonNull final String sID,
                    @NonNull final ICommonsList <String> aCandidates,
                    final boolean bHheaLineHeight,
                    @NonNull final String sPath)
    {
      m_sID = sID;
      m_aCandidates = aCandidates;
      m_bHheaLineHeight = bHheaLineHeight;
      m_sPath = sPath;
    }

    @NonNull
    String getID ()
    {
      return m_sID;
    }

    @NonNull
    ICommonsList <String> getAllCandidates ()
    {
      return m_aCandidates;
    }

    boolean isHheaLineHeight ()
    {
      return m_bHheaLineHeight;
    }

    @NonNull
    String getPath ()
    {
      return m_sPath;
    }
  }

  private final IMicroElement m_aRoot;
  private final ICommonsMap <String, ICommonsOrderedMap <String, String>> m_aStyles;
  private final ICommonsMap <String, Macro> m_aMacros;
  private final ICommonsList <FontFamilyDecl> m_aFontFamilies;
  private final ICommonsOrderedMap <String, MacroParam> m_aParams;
  private final ICommonsOrderedMap <String, ScriptFunction> m_aFunctions;
  private final String m_sVersion;
  private final Map <String, PLTemplate> m_aTemplateCache = new ConcurrentHashMap <> ();
  private final Map <String, IPLExpression> m_aExpressionCache = new ConcurrentHashMap <> ();

  private PLScript (@NonNull final IMicroElement aRoot,
                    @NonNull final ICommonsMap <String, ICommonsOrderedMap <String, String>> aStyles,
                    @NonNull final ICommonsMap <String, Macro> aMacros,
                    @NonNull final ICommonsList <FontFamilyDecl> aFontFamilies,
                    @NonNull final ICommonsOrderedMap <String, MacroParam> aParams,
                    @NonNull final ICommonsOrderedMap <String, ScriptFunction> aFunctions,
                    @NonNull final String sVersion)
  {
    m_aFunctions = aFunctions;
    m_sVersion = sVersion;
    m_aRoot = aRoot;
    m_aStyles = aStyles;
    m_aMacros = aMacros;
    m_aFontFamilies = aFontFamilies;
    m_aParams = aParams;
  }

  @NonNull
  IMicroElement getRootElement ()
  {
    return m_aRoot;
  }

  /**
   * @param sID
   *        Style ID.
   * @return The resolved attributes of the style (including the attributes of its parent styles) or
   *         <code>null</code> if there is no such style.
   */
  @Nullable
  ICommonsOrderedMap <String, String> getStyle (@NonNull final String sID)
  {
    return m_aStyles.get (sID);
  }

  @Nullable
  Macro getMacro (@NonNull final String sName)
  {
    return m_aMacros.get (sName);
  }

  /**
   * @return The version of the script language declared in the <code>version</code> attribute of
   *         <code>&lt;document&gt;</code>, e.g. {@link #VERSION_1_0}. Never <code>null</code>.
   */
  @NonNull
  public String getVersion ()
  {
    return m_sVersion;
  }

  /**
   * @return The functions of the script, in document order. Never <code>null</code>.
   */
  @NonNull
  ICommonsOrderedMap <String, ScriptFunction> getAllFunctions ()
  {
    return m_aFunctions;
  }

  /**
   * @return The parameters of the document, in document order. Never <code>null</code>.
   */
  @NonNull
  ICommonsOrderedMap <String, MacroParam> getAllParams ()
  {
    return m_aParams;
  }

  /**
   * @return The font family declarations in document order. Never <code>null</code>.
   */
  @NonNull
  ICommonsList <FontFamilyDecl> getAllFontFamilies ()
  {
    return m_aFontFamilies;
  }

  /**
   * Get a parsed template from the cache.
   *
   * @param sSource
   *        Template source. May not be <code>null</code>.
   * @return The parsed template. Never <code>null</code>.
   */
  @NonNull
  PLTemplate getTemplate (@NonNull final String sSource)
  {
    PLTemplate ret = m_aTemplateCache.get (sSource);
    if (ret == null)
    {
      ret = PLTemplate.parse (sSource);
      m_aTemplateCache.put (sSource, ret);
    }
    return ret;
  }

  /**
   * Get a parsed expression attribute value from the cache. The value is either a bare expression
   * or a single <code>#{...}</code>.
   *
   * @param sSource
   *        Expression source. May not be <code>null</code>.
   * @return The parsed expression. Never <code>null</code>.
   */
  @NonNull
  IPLExpression getExpression (@NonNull final String sSource)
  {
    IPLExpression ret = m_aExpressionCache.get (sSource);
    if (ret == null)
    {
      // Only a value that starts with "#{" is a template; a bare expression may contain "#{" in a
      // string literal
      if (sSource.trim ().startsWith ("#{"))
      {
        final PLTemplate aTemplate = getTemplate (sSource.trim ());
        if (!aTemplate.isSingleExpression ())
          throw new PLScriptException ("The expression '" +
                                       sSource +
                                       "' must either be a plain expression or a single #{...}");
        ret = aTemplate.getAllParts ().getFirstOrNull ().getExpression ();
      }
      else
        ret = PLExpressionParser.parse (sSource);
      m_aExpressionCache.put (sSource, ret);
    }
    return ret;
  }

  @NonNull
  private static ICommonsOrderedMap <String, String> _resolveStyleRecursive (@NonNull final String sID,
                                                                             @NonNull final ICommonsMap <String, IMicroElement> aStyleElements,
                                                                             @NonNull final ICommonsMap <String, ICommonsOrderedMap <String, String>> aResolved,
                                                                             @NonNull final ICommonsOrderedSet <String> aInProgress)
  {
    final ICommonsOrderedMap <String, String> aExisting = aResolved.get (sID);
    if (aExisting != null)
      return aExisting;

    final IMicroElement aStyleElement = aStyleElements.get (sID);
    if (aStyleElement == null)
      throw new PLScriptException ("Unknown style '" + sID + "'");
    if (!aInProgress.add (sID))
      throw new PLScriptException ("Cyclic style inheritance: " + String.join (" -> ", aInProgress) + " -> " + sID);
    if (aInProgress.size () > MAX_NESTING_DEPTH)
      throw new PLScriptException ("The style inheritance is nested too deeply (more than " +
                                   MAX_NESTING_DEPTH +
                                   " levels): " +
                                   sID);

    final ICommonsOrderedMap <String, String> ret = new CommonsLinkedHashMap <> ();
    final String sExtends = aStyleElement.getAttributeValue ("extends");
    if (sExtends != null)
      ret.putAll (_resolveStyleRecursive (sExtends.trim (), aStyleElements, aResolved, aInProgress));
    for (final IMicroAttribute aAttr : PLScriptXML.getAllAttributes (aStyleElement))
    {
      final String sName = aAttr.getAttributeName ();
      if (aAttr.hasNamespaceURI () || sName.startsWith ("xmlns") || "id".equals (sName) || "extends".equals (sName))
        continue;
      if (PLScriptAttributes.ATTR_STYLE.equals (sName))
        throw new PLScriptException ("A style may not use the 'style' attribute - use 'extends'");
      ret.put (sName, aAttr.getAttributeValue ());
    }
    aInProgress.remove (sID);
    aResolved.put (sID, ret);
    return ret;
  }

  @NonNull
  private static MacroParam _readParam (@NonNull final IMicroElement aParamElement)
  {
    final String sName = aParamElement.getAttributeValue ("name");
    if (sName == null || sName.trim ().isEmpty ())
      throw PLScriptException.createForElement ("<param> requires the attribute 'name'",
                                                PLScriptXML.getPath (aParamElement),
                                                null);
    final String sDefault = aParamElement.getAttributeValue ("default");
    final String sRequired = aParamElement.getAttributeValue ("required");
    final boolean bRequired = sRequired != null ? PLScriptValueParser.parseBoolean (sRequired) : sDefault == null;
    return new MacroParam (sName.trim (), sDefault, bRequired);
  }

  /**
   * Check the nesting depth of the elements without recursion.
   */
  private static void _checkNestingDepth (@NonNull final IMicroElement aRoot)
  {
    final Deque <IMicroElement> aElements = new ArrayDeque <> ();
    final Deque <Integer> aDepths = new ArrayDeque <> ();
    aElements.push (aRoot);
    aDepths.push (Integer.valueOf (1));
    while (!aElements.isEmpty ())
    {
      final IMicroElement aElement = aElements.pop ();
      final int nDepth = aDepths.pop ().intValue ();
      if (nDepth > MAX_NESTING_DEPTH)
        throw PLScriptException.createForElement ("The elements are nested too deeply (more than " +
                                                  MAX_NESTING_DEPTH +
                                                  " levels)",
                                                  PLScriptXML.getPath (aElement),
                                                  null);
      for (final IMicroElement aChild : aElement.getAllChildElements ())
      {
        aElements.push (aChild);
        aDepths.push (Integer.valueOf (nDepth + 1));
      }
    }
  }

  @NonNull
  private static ScriptFunction _readFunction (@NonNull final IMicroElement aElement)
  {
    final String sPath = PLScriptXML.getPath (aElement);
    final String sName = aElement.getAttributeValue ("name");
    if (sName == null || !FUNCTION_NAME.matcher (sName.trim ()).matches ())
      throw PLScriptException.createForElement ("<function> requires a valid 'name', but found '" + sName + "'", sPath, null);
    for (final IMicroAttribute aAttr : PLScriptXML.getAllAttributes (aElement))
      if (!aAttr.hasNamespaceURI () &&
          !aAttr.getAttributeName ().startsWith ("xmlns") &&
          !"name".equals (aAttr.getAttributeName ()))
        throw PLScriptException.createForElement ("Unknown attribute '" + aAttr.getAttributeName () + "' on element <function>",
                                                  sPath,
                                                  null);
    if (PLScriptFunctionRegistry.isBuiltInFunction (sName.trim ()))
      throw PLScriptException.createForElement ("The built-in function '" + sName.trim () + "' cannot be replaced", sPath, null);
    if (PLScriptXML.hasNonWhitespaceText (aElement))
      throw PLScriptException.createForElement ("Text is not allowed in <function>", sPath, null);

    final ICommonsOrderedMap <String, MacroParam> aParams = new CommonsLinkedHashMap <> ();
    final ICommonsList <String []> aLets = new CommonsArrayList <> ();
    String sReturn = null;
    for (final IMicroElement aChild : aElement.getAllChildElements ())
    {
      PLScriptXML.checkNamespace (aChild);
      final String sChildPath = PLScriptXML.getPath (aChild);
      if (sReturn != null)
        throw PLScriptException.createForElement ("<return> must be the last element of <function>", sChildPath, null);
      switch (PLScriptXML.getLocalName (aChild))
      {
        case ELEMENT_PARAM:
        {
          if (aLets.isNotEmpty ())
            throw PLScriptException.createForElement ("<param> elements must precede the <let> elements", sChildPath, null);
          final MacroParam aParam = _readParam (aChild);
          if (aParams.containsKey (aParam.getName ()))
            throw PLScriptException.createForElement ("Duplicate parameter '" + aParam.getName () + "'", sChildPath, null);
          aParams.put (aParam.getName (), aParam);
          break;
        }
        case "let":
        {
          final String sLetName = aChild.getAttributeValue ("name");
          final String sValue = aChild.getAttributeValue ("value");
          if (sLetName == null || sLetName.trim ().isEmpty () || sValue == null)
            throw PLScriptException.createForElement ("<let> requires the attributes 'name' and 'value'", sChildPath, null);
          aLets.add (new String [] { sLetName.trim (), sValue });
          break;
        }
        case "return":
          sReturn = aChild.getAttributeValue ("value");
          if (sReturn == null || sReturn.trim ().isEmpty ())
            throw PLScriptException.createForElement ("<return> requires the attribute 'value'", sChildPath, null);
          break;
        default:
          throw PLScriptException.createForElement ("Only <param>, <let> and <return> are allowed in <function>, but found <" +
                                                    PLScriptXML.getLocalName (aChild) +
                                                    ">",
                                                    sChildPath,
                                                    null);
      }
    }
    if (sReturn == null)
      throw PLScriptException.createForElement ("<function> requires a <return> element", sPath, null);
    return new ScriptFunction (sName.trim (), aParams, aLets, sReturn, sPath);
  }

  @NonNull
  private static Macro _readMacro (@NonNull final IMicroElement aMacroElement)
  {
    final ICommonsOrderedMap <String, MacroParam> aParams = new CommonsLinkedHashMap <> ();
    boolean bContentStarted = false;
    for (final IMicroElement aChild : aMacroElement.getAllChildElements ())
    {
      PLScriptXML.checkNamespace (aChild);
      if (ELEMENT_PARAM.equals (PLScriptXML.getLocalName (aChild)))
      {
        if (bContentStarted)
          throw PLScriptException.createForElement ("<param> elements must precede the macro content",
                                                    PLScriptXML.getPath (aChild),
                                                    null);
        final MacroParam aParam = _readParam (aChild);
        if (aParams.containsKey (aParam.getName ()))
          throw PLScriptException.createForElement ("Duplicate parameter '" + aParam.getName () + "'",
                                                    PLScriptXML.getPath (aChild),
                                                    null);
        aParams.put (aParam.getName (), aParam);
      }
      else
        bContentStarted = true;
    }
    return new Macro (aMacroElement, aParams);
  }

  /**
   * Split a CSS-like font list: comma separated, each entry optionally in single or double quotes.
   */
  @NonNull
  static ICommonsList <String> splitFontList (@NonNull final String sFonts)
  {
    final ICommonsList <String> ret = new CommonsArrayList <> ();
    for (final String sPart : sFonts.split (",", -1))
    {
      String sFont = sPart.trim ();
      if (sFont.length () >= 2 &&
          (sFont.charAt (0) == '\'' || sFont.charAt (0) == '"') &&
          sFont.charAt (sFont.length () - 1) == sFont.charAt (0))
        sFont = sFont.substring (1, sFont.length () - 1).trim ();
      if (sFont.isEmpty ())
        throw new PLScriptException ("Empty entry in the font list '" + sFonts + "'");
      ret.add (sFont);
    }
    return ret;
  }

  @NonNull
  private static FontFamilyDecl _readFontFamily (@NonNull final IMicroElement aElement)
  {
    final String sPath = PLScriptXML.getPath (aElement);
    try
    {
      for (final IMicroAttribute aAttr : PLScriptXML.getAllAttributes (aElement))
      {
        final String sName = aAttr.getAttributeName ();
        if (!aAttr.hasNamespaceURI () &&
            !sName.startsWith ("xmlns") &&
            !"id".equals (sName) &&
            !"fonts".equals (sName) &&
            !"hhea-line-height".equals (sName))
          throw new PLScriptException ("Unknown attribute '" + sName + "' on element <font-family>");
      }
      if (aElement.getAllChildElements ().isNotEmpty () || PLScriptXML.hasNonWhitespaceText (aElement))
        throw new PLScriptException ("<font-family> must be empty");
      final String sID = aElement.getAttributeValue ("id");
      if (sID == null || sID.trim ().isEmpty ())
        throw new PLScriptException ("<font-family> requires the attribute 'id'");
      final String sFonts = aElement.getAttributeValue ("fonts");
      if (sFonts == null || sFonts.trim ().isEmpty ())
        throw new PLScriptException ("<font-family> requires the attribute 'fonts'");
      final String sHhea = aElement.getAttributeValue ("hhea-line-height");
      return new FontFamilyDecl (sID.trim (),
                                 splitFontList (sFonts),
                                 sHhea != null && PLScriptValueParser.parseBoolean (sHhea),
                                 sPath);
    }
    catch (final PLScriptException ex)
    {
      throw ex.hasElementPath () ? ex : ex.getWithElementPath (sPath);
    }
  }

  /**
   * Parse a script from a micro document.
   *
   * @param aDoc
   *        The document. May not be <code>null</code>.
   * @return The parsed script. Never <code>null</code>.
   * @throws PLScriptException
   *         if the document is not a valid script
   */
  @NonNull
  public static PLScript parse (@NonNull final IMicroDocument aDoc)
  {
    ValueEnforcer.notNull (aDoc, "Doc");
    // Use an own copy, so that later changes of the passed document have no effect
    return _parse (aDoc.getClone ());
  }

  /**
   * @return An exception with the first error of the XML parser, e.g. the reason why the XML is not
   *         well-formed or a limit of the parser.
   */
  @NonNull
  private static PLScriptException _getReadException (@NonNull final String sMessage,
                                                      @NonNull final CollectingSAXErrorHandler aErrors)
  {
    final IError aError = aErrors.getErrorList ().getFirstOrNull ();
    return new PLScriptException (aError == null ? sMessage : sMessage + ": " + aError.getAsString (Locale.ROOT));
  }

  @NonNull
  private static PLScript _parse (@NonNull final IMicroDocument aDoc)
  {
    final IMicroElement aRoot = aDoc.getDocumentElement ();
    if (aRoot == null)
      throw new PLScriptException ("The XML document has no root element");
    _checkNestingDepth (aRoot);
    PLScriptXML.checkNamespace (aRoot);
    if (!ELEMENT_DOCUMENT.equals (PLScriptXML.getLocalName (aRoot)))
      throw new PLScriptException ("The root element must be <document> but is <" + PLScriptXML.getLocalName (aRoot) + ">");
    final String sVersion = aRoot.getAttributeValue ("version");
    if (sVersion == null)
      throw new PLScriptException ("The attribute 'version' of <document> is required, e.g. version=\"" + CURRENT_VERSION + "\"");
    if (!SUPPORTED_VERSIONS.contains (sVersion))
      throw new PLScriptException ("The version '" + sVersion + "' is not supported; supported versions are " + SUPPORTED_VERSIONS);

    final ICommonsMap <String, IMicroElement> aStyleElements = new CommonsHashMap <> ();
    final ICommonsMap <String, Macro> aMacros = new CommonsHashMap <> ();
    final ICommonsList <FontFamilyDecl> aFontFamilies = new CommonsArrayList <> ();
    final ICommonsOrderedMap <String, MacroParam> aParams = new CommonsLinkedHashMap <> ();
    final ICommonsOrderedMap <String, ScriptFunction> aFunctions = new CommonsLinkedHashMap <> ();
    for (final IMicroElement aChild : aRoot.getAllChildElements ())
    {
      PLScriptXML.checkNamespace (aChild);
      final String sName = PLScriptXML.getLocalName (aChild);
      if (ELEMENT_FUNCTION.equals (sName))
      {
        final ScriptFunction aFunction = _readFunction (aChild);
        if (aFunctions.containsKey (aFunction.getName ()))
          throw PLScriptException.createForElement ("Duplicate function '" + aFunction.getName () + "'",
                                                    aFunction.getPath (),
                                                    null);
        aFunctions.put (aFunction.getName (), aFunction);
      }
      else
        if (ELEMENT_PARAM.equals (sName))
        {
          final MacroParam aParam = _readParam (aChild);
          if (aParams.containsKey (aParam.getName ()))
            throw PLScriptException.createForElement ("Duplicate parameter '" + aParam.getName () + "'",
                                                      PLScriptXML.getPath (aChild),
                                                      null);
          aParams.put (aParam.getName (), aParam);
        }
        else
          if (ELEMENT_FONT_FAMILY.equals (sName))
          {
            final FontFamilyDecl aDecl = _readFontFamily (aChild);
            if (aFontFamilies.containsAny (x -> x.getID ().equals (aDecl.getID ())))
              throw PLScriptException.createForElement ("Duplicate font family '" + aDecl.getID () + "'", aDecl.getPath (), null);
            aFontFamilies.add (aDecl);
          }
          else
            if (ELEMENT_STYLE.equals (sName))
            {
              final String sID = aChild.getAttributeValue ("id");
              if (sID == null || sID.trim ().isEmpty ())
                throw PLScriptException.createForElement ("<style> requires the attribute 'id'", PLScriptXML.getPath (aChild), null);
              if (aStyleElements.containsKey (sID))
                throw PLScriptException.createForElement ("Duplicate style '" + sID + "'", PLScriptXML.getPath (aChild), null);
              aStyleElements.put (sID, aChild);
            }
            else
              if (ELEMENT_MACRO.equals (sName))
              {
                final String sMacroName = aChild.getAttributeValue ("name");
                if (sMacroName == null || sMacroName.trim ().isEmpty ())
                  throw PLScriptException.createForElement ("<macro> requires the attribute 'name'",
                                                            PLScriptXML.getPath (aChild),
                                                            null);
                if (aMacros.containsKey (sMacroName))
                  throw PLScriptException.createForElement ("Duplicate macro '" + sMacroName + "'",
                                                            PLScriptXML.getPath (aChild),
                                                            null);
                aMacros.put (sMacroName, _readMacro (aChild));
              }
    }

    final ICommonsMap <String, ICommonsOrderedMap <String, String>> aStyles = new CommonsHashMap <> ();
    final ICommonsList <String> aStyleIDs = new CommonsArrayList <> (aStyleElements.keySet ());
    for (final String sID : aStyleIDs)
      try
      {
        _resolveStyleRecursive (sID, aStyleElements, aStyles, new CommonsLinkedHashSet <> ());
      }
      catch (final PLScriptException ex)
      {
        throw ex.getWithElementPath (PLScriptXML.getPath (aStyleElements.get (sID)));
      }

    return new PLScript (aRoot, aStyles, aMacros, aFontFamilies, aParams, aFunctions, sVersion);
  }

  /**
   * Parse a script from an XML string.
   *
   * @param sXML
   *        The XML source. May not be <code>null</code>.
   * @return The parsed script. Never <code>null</code>.
   * @throws PLScriptException
   *         if the XML cannot be parsed or is not a valid script
   */
  @NonNull
  public static PLScript parse (@NonNull final String sXML)
  {
    ValueEnforcer.notNull (sXML, "XML");
    final CollectingSAXErrorHandler aErrors = new CollectingSAXErrorHandler ();
    final IMicroDocument aDoc = MicroReader.readMicroXML (sXML, new SAXReaderSettings ().setErrorHandler (aErrors));
    if (aDoc == null)
      throw _getReadException ("Failed to parse the script XML", aErrors);
    return _parse (aDoc);
  }

  /**
   * Read a script from a resource.
   *
   * @param aRes
   *        The resource. May not be <code>null</code>.
   * @return The parsed script. Never <code>null</code>.
   * @throws PLScriptException
   *         if the resource cannot be read or is not a valid script
   */
  @NonNull
  public static PLScript read (@NonNull final IReadableResource aRes)
  {
    ValueEnforcer.notNull (aRes, "Resource");
    final CollectingSAXErrorHandler aErrors = new CollectingSAXErrorHandler ();
    final IMicroDocument aDoc = MicroReader.readMicroXML (aRes, new SAXReaderSettings ().setErrorHandler (aErrors));
    if (aDoc == null)
      throw _getReadException ("Failed to read the script XML from " + aRes.getPath (), aErrors);
    return _parse (aDoc);
  }
}
