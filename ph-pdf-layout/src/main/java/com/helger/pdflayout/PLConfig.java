/*
 * Copyright (C) 2014-2026 Philip Helger (www.helger.com)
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
package com.helger.pdflayout;

import com.helger.annotation.concurrent.Immutable;
import com.helger.base.version.BuildVersionInfo;

/**
 * Contains global configuration constants.
 *
 * @author Philip Helger
 */
@Immutable
public final class PLConfig
{
  /** Project name */
  public static final String PROJECT_NAME = "ph-pdf-layout";
  /** Project URL */
  public static final String PROJECT_URL = "https://github.com/phax/ph-pdf-layout";
  /**
   * Current version - from properties file
   *
   * @deprecated Use {@link #BUILD_VERSION} instead
   */
  @Deprecated (forRemoval = true, since = "8.5.0")
  public static final String PROJECT_VERSION;
  /**
   * Current version - from properties file
   *
   * @since 8.5.0
   */
  public static final String BUILD_VERSION;
  /**
   * Build timestamp - from properties file
   *
   * @since 8.5.0
   */
  public static final String BUILD_TIMESTAMP;

  static
  {
    final BuildVersionInfo aInfo = BuildVersionInfo.readFromClassPath (PLConfig.class,
                                                                       "ph-pdf-layout-version.properties");
    PROJECT_VERSION = aInfo.getVersion ();
    BUILD_VERSION = aInfo.getVersion ();
    BUILD_TIMESTAMP = aInfo.getTimestamp ();
  }

  private PLConfig ()
  {}
}
