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

import com.helger.annotation.concurrent.Immutable;
import com.helger.io.resource.ClassPathResource;
import com.helger.io.resource.IReadableResource;

/**
 * Constants for the XML Schema of the script language. The schema is meant for editors and checks
 * the element structure and the attribute names; {@link PLScript#parse(String)} does not validate
 * against it, as it has its own, more precise checks.
 *
 * @author Philip Helger
 */
@Immutable
public final class CPLScriptXSD
{
  /** The class path of the XML Schema of version 1.0 */
  public static final String XSD_1_0_PATH = "schemas/ph-pdf-layout-script-1.0.xsd";

  private CPLScriptXSD ()
  {}

  /**
   * @return The XML Schema of version 1.0 of the script language. Never <code>null</code>.
   */
  @NonNull
  public static IReadableResource getXSD_1_0 ()
  {
    return new ClassPathResource (XSD_1_0_PATH);
  }
}
