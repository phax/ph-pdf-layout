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

import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import javax.xml.XMLConstants;
import javax.xml.transform.stream.StreamSource;
import javax.xml.validation.Schema;
import javax.xml.validation.SchemaFactory;
import javax.xml.validation.Validator;

import org.jspecify.annotations.NonNull;
import org.junit.Test;
import org.xml.sax.SAXException;

import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.io.resource.IReadableResource;

/**
 * Test the XML Schema of the script language: all test scripts must be valid.
 *
 * @author Philip Helger
 */
public final class PLScriptXSDTest
{
  @NonNull
  private static Schema _getSchema () throws IOException, SAXException
  {
    final IReadableResource aXSD = CPLScriptXSD.getXSD_1_0 ();
    assertTrue (aXSD.exists ());
    final SchemaFactory aFactory = SchemaFactory.newInstance (XMLConstants.W3C_XML_SCHEMA_NS_URI);
    try (final InputStream aIS = aXSD.getInputStream ())
    {
      return aFactory.newSchema (new StreamSource (aIS, aXSD.getAsURL ().toExternalForm ()));
    }
  }

  @Test
  public void testAllTestScriptsAreValid () throws Exception
  {
    final Validator aValidator = _getSchema ().newValidator ();
    final List <Path> aFiles;
    try (final Stream <Path> aStream = Files.walk (Path.of ("src/test/resources/scripts")))
    {
      aFiles = aStream.filter (p -> p.toString ().endsWith (".xml")).sorted ().toList ();
    }
    assertTrue (aFiles.size () > 10);
    final ICommonsList <String> aErrors = new CommonsArrayList <> ();
    for (final Path aFile : aFiles)
      try
      {
        aValidator.validate (new StreamSource (aFile.toFile ()));
      }
      catch (final SAXException ex)
      {
        aErrors.add (aFile + ": " + ex.getMessage ());
      }
    assertTrue (String.join ("\n", aErrors), aErrors.isEmpty ());
  }

  @Test
  public void testInvalidScripts () throws Exception
  {
    final Validator aValidator = _getSchema ().newValidator ();
    final String sNS = "xmlns='" + PLScript.NAMESPACE_URI + "'";
    for (final String sXML : new String [] { "<document " + sNS + "><pageset /></document>",
                                             "<document " + sNS + " version='1.1'><pageset /></document>",
                                             "<document " + sNS + " version='1.0'><pageset><text colour='red'>x</text></pageset></document>",
                                             "<document " + sNS + " version='1.0'><pageset><row /></pageset></document>",
                                             "<document " + sNS + " version='1.0'><pageset><table widths='*'><cell /></table></pageset></document>",
                                             "<document " + sNS + " version='1.0'><pageset><text><b /></text></pageset></document>",
                                             "<document " + sNS + " version='1.0'><function name='f' /></document>",
                                             "<document version='1.0'><pageset /></document>" })
      try
      {
        aValidator.validate (new StreamSource (new StringReader (sXML)));
        fail (sXML);
      }
      catch (final SAXException ex)
      {
        // expected
      }
  }
}
