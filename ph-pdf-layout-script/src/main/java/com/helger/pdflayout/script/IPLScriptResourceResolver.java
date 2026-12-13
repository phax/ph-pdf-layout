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
import java.io.IOException;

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
   * @throws PLScriptException
   *         if the path is not allowed
   */
  @Nullable
  IReadableResource getResource (@NonNull String sPath);

  /**
   * Check that a path contains no <code>..</code> segment.
   *
   * @param sPath
   *        The path to check. May not be <code>null</code>.
   * @return <code>true</code> if a segment is <code>..</code>.
   */
  private static boolean _hasParentSegment (@NonNull final String sPath)
  {
    for (final String sSegment : sPath.split ("[/\\\\]", -1))
      if ("..".equals (sSegment))
        return true;
    return false;
  }

  /**
   * Create the default resolver, which only provides resources below a base: paths starting with
   * <code>classpath:</code> are class path resources, all other paths are files relative to the
   * base directory. Absolute paths, paths with <code>..</code> segments and paths that leave the
   * base directory (e.g. via a symbolic link) are rejected. Use this resolver if the script or the
   * data are not trusted.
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
      {
        final String sClassPath = sPath.substring (PREFIX_CLASSPATH.length ());
        if (_hasParentSegment (sClassPath))
          throw new PLScriptException ("The path '" + sPath + "' must not contain '..'");
        return new ClassPathResource (sClassPath);
      }
      if (_hasParentSegment (sPath))
        throw new PLScriptException ("The path '" + sPath + "' must not contain '..'");
      final File aFile = new File (sPath);
      if (aFile.isAbsolute () || sPath.startsWith ("/") || sPath.startsWith ("\\") || sPath.indexOf (':') >= 0)
        throw new PLScriptException ("The path '" + sPath + "' must be relative");
      try
      {
        final File aBase = (aBaseDir != null ? aBaseDir : new File (".")).getCanonicalFile ();
        final File aTarget = new File (aBase, sPath).getCanonicalFile ();
        if (!aTarget.toPath ().startsWith (aBase.toPath ()))
          throw new PLScriptException ("The path '" + sPath + "' is outside of the base directory");
        return new FileSystemResource (aTarget);
      }
      catch (final IOException ex)
      {
        throw new PLScriptException ("The path '" + sPath + "' cannot be resolved", ex);
      }
    };
  }

  /**
   * Create a resolver without restrictions: paths starting with <code>classpath:</code> are class
   * path resources, all other paths are files, either absolute or relative to the provided base
   * directory. Use it only if the script and the data are trusted, as it can read any file.
   *
   * @param aBaseDir
   *        The base directory for relative file paths. May be <code>null</code> to use the current
   *        working directory.
   * @return The resolver. Never <code>null</code>.
   */
  @NonNull
  static IPLScriptResourceResolver createUnrestricted (@Nullable final File aBaseDir)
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
