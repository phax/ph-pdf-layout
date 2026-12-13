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

import java.io.File;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.io.resource.ClassPathResource;
import com.helger.io.resource.FileSystemResource;
import com.helger.io.resource.IReadableResource;

/**
 * Resolves resources referenced from a script, e.g. <code>&lt;image src="..."&gt;</code>.
 *
 * @author Philip Helger
 */
@FunctionalInterface
public interface IPLScriptResourceResolver
{
  /** Prefix for class path resources */
  String PREFIX_CLASSPATH = "classpath:";

  /**
   * Resolve a resource.
   *
   * @param sPath
   *        The path as written in the script. May not be <code>null</code>.
   * @return The resource. May be <code>null</code> if it cannot be resolved.
   */
  @Nullable
  IReadableResource getResource (@NonNull String sPath);

  /**
   * Create the default resolver: paths starting with <code>classpath:</code> are class path
   * resources, all other paths are files, relative to the provided base directory.
   *
   * @param aBaseDir
   *        The base directory for relative file paths. May be <code>null</code> to use the current
   *        working directory.
   * @return The resolver. Never <code>null</code>.
   */
  @NonNull
  static IPLScriptResourceResolver createDefault (@Nullable final File aBaseDir)
  {
    return sPath -> {
      if (sPath.startsWith (PREFIX_CLASSPATH))
        return new ClassPathResource (sPath.substring (PREFIX_CLASSPATH.length ()));
      final File aFile = new File (sPath);
      if (aFile.isAbsolute () || aBaseDir == null)
        return new FileSystemResource (aFile);
      return new FileSystemResource (new File (aBaseDir, sPath));
    };
  }
}
