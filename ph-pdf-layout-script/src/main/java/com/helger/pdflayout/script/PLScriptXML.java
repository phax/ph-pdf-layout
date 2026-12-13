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

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.Immutable;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.xml.microdom.IMicroAttribute;
import com.helger.xml.microdom.IMicroElement;
import com.helger.xml.microdom.IMicroNode;

/**
 * XML helper methods for the script evaluation.
 *
 * @author Philip Helger
 */
@Immutable
final class PLScriptXML
{
  private PLScriptXML ()
  {}

  /**
   * @param aElement
   *        The element. May not be <code>null</code>.
   * @return The local name of the element, without a namespace prefix.
   */
  @NonNull
  static String getLocalName (@NonNull final IMicroElement aElement)
  {
    final String sLocalName = aElement.getLocalName ();
    if (sLocalName != null)
      return sLocalName;
    final String sTagName = aElement.getTagName ();
    final int nColon = sTagName.indexOf (':');
    return nColon >= 0 ? sTagName.substring (nColon + 1) : sTagName;
  }

  /**
   * Ensure that the element is in the script namespace or in no namespace.
   *
   * @param aElement
   *        The element to check. May not be <code>null</code>.
   * @throws PLScriptException
   *         if the element is in a different namespace
   */
  static void checkNamespace (@NonNull final IMicroElement aElement)
  {
    final String sNamespaceURI = aElement.getNamespaceURI ();
    if (sNamespaceURI == null || sNamespaceURI.isEmpty ())
      throw new PLScriptException ("The element <" +
                                   getLocalName (aElement) +
                                   "> must be in the namespace '" +
                                   PLScript.NAMESPACE_URI +
                                   "'");
    if (!PLScript.NAMESPACE_URI.equals (sNamespaceURI))
      throw new PLScriptException ("The element <" +
                                   getLocalName (aElement) +
                                   "> is in the unsupported namespace '" +
                                   sNamespaceURI +
                                   "'");
  }

  /**
   * @param aElement
   *        The element. May not be <code>null</code>.
   * @return A path like <code>/document/pageset[1]/table[2]</code>.
   */
  @NonNull
  static String getPath (@NonNull final IMicroElement aElement)
  {
    final StringBuilder aSB = new StringBuilder ();
    IMicroElement aCur = aElement;
    while (aCur != null)
    {
      final String sName = getLocalName (aCur);
      final IMicroNode aParent = aCur.getParent ();
      String sSegment = "/" + sName;
      if (aParent instanceof final IMicroElement aParentElement)
      {
        int nIndex = 0;
        for (final IMicroElement aSibling : aParentElement.getAllChildElements ())
          if (getLocalName (aSibling).equals (sName))
          {
            nIndex++;
            if (aSibling == aCur)
              break;
          }
        sSegment += "[" + nIndex + "]";
        aSB.insert (0, sSegment);
        aCur = aParentElement;
      }
      else
      {
        aSB.insert (0, sSegment);
        aCur = null;
      }
    }
    return aSB.toString ();
  }

  /**
   * @param aElement
   *        The element. May not be <code>null</code>.
   * @return All child nodes. Never <code>null</code>.
   */
  @NonNull
  static ICommonsList <IMicroNode> getAllChildren (@NonNull final IMicroElement aElement)
  {
    final ICommonsList <IMicroNode> ret = aElement.getAllChildren ();
    return ret != null ? ret : new CommonsArrayList <> ();
  }

  /**
   * @param aElement
   *        The element. May not be <code>null</code>.
   * @return All attributes. Never <code>null</code>.
   */
  @NonNull
  static ICommonsList <? extends IMicroAttribute> getAllAttributes (@NonNull final IMicroElement aElement)
  {
    final ICommonsList <? extends IMicroAttribute> ret = aElement.getAllAttributeObjs ();
    return ret != null ? ret : new CommonsArrayList <> ();
  }

  /**
   * @param aNode
   *        The node. May not be <code>null</code>.
   * @return The text of a text or CDATA node, <code>null</code> for all other nodes.
   */
  @Nullable
  static String getTextValue (@NonNull final IMicroNode aNode)
  {
    if (aNode.isText () || aNode.isCDATA ())
      return aNode.getNodeValue ();
    return null;
  }

  /**
   * @param aElement
   *        The element. May not be <code>null</code>.
   * @return <code>true</code> if the element has a text or CDATA child that is not only whitespace.
   */
  static boolean hasNonWhitespaceText (@NonNull final IMicroElement aElement)
  {
    for (final IMicroNode aNode : getAllChildren (aElement))
    {
      final String sText = getTextValue (aNode);
      if (sText != null && !sText.trim ().isEmpty ())
        return true;
    }
    return false;
  }
}
