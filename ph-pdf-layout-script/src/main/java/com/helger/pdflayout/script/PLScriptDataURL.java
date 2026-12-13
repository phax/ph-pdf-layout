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

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Pattern;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.Immutable;
import com.helger.base.codec.DecodeException;
import com.helger.base.codec.base64.Base64;
import com.helger.base.codec.impl.RFC3986Codec;

/**
 * Decoding of data URLs (RFC 2397) like <code>data:image/png;base64,iVBORw0...</code>, as used by
 * <code>&lt;image src&gt;</code>.
 *
 * <pre>
 *   dataurl    := "data:" [ mediatype ] [ ";base64" ] "," data
 *   mediatype  := [ type "/" subtype ] *( ";" parameter )
 * </pre>
 *
 * @author Philip Helger
 */
@Immutable
public final class PLScriptDataURL
{
  /** The prefix of data URLs */
  public static final String PREFIX = "data:";

  private static final String BASE64_MARKER = ";base64";
  private static final Pattern WHITESPACE = Pattern.compile ("\\s+");

  private PLScriptDataURL ()
  {}

  /**
   * @param sURL
   *        The URL to check. May be <code>null</code>.
   * @return <code>true</code> if the URL starts with <code>data:</code> (case insensitive, leading
   *         whitespace is ignored).
   */
  public static boolean isDataURL (@Nullable final String sURL)
  {
    if (sURL == null)
      return false;
    final String sTrimmed = sURL.trim ();
    return sTrimmed.length () >= PREFIX.length () &&
           sTrimmed.substring (0, PREFIX.length ()).toLowerCase (Locale.ROOT).equals (PREFIX);
  }

  /**
   * @param sURL
   *        The URL. May not be <code>null</code>.
   * @return The URL shortened to 40 characters for messages, as data URLs may be very long.
   */
  @NonNull
  public static String getShortened (@NonNull final String sURL)
  {
    return sURL.length () <= 40 ? sURL : sURL.substring (0, 40) + "...";
  }

  /**
   * Get the maximum number of bytes that the content of a data URL decodes to, without decoding it:
   * Base64 needs 4 characters (without whitespace and padding) for 3 bytes, a percent encoded byte
   * needs 3 characters and all other characters are one byte.
   *
   * @param sURL
   *        The data URL. May not be <code>null</code>.
   * @return The maximum number of bytes. 0 if the value is no valid data URL.
   */
  public static long getMaxDecodedLength (@NonNull final String sURL)
  {
    if (!isDataURL (sURL))
      return 0;
    final String sRest = sURL.trim ().substring (PREFIX.length ());
    final int nComma = sRest.indexOf (',');
    if (nComma < 0)
      return 0;
    final String sMediaType = sRest.substring (0, nComma).trim ();
    final int nLen = sRest.length ();
    if (sMediaType.toLowerCase (Locale.ROOT).endsWith (BASE64_MARKER))
    {
      // Whitespace and the padding "=" are no data; 4 characters are 3 bytes, a partial group of 2
      // or 3 characters is 1 or 2 bytes
      long nChars = 0;
      for (int i = nComma + 1; i < nLen; ++i)
      {
        final char c = sRest.charAt (i);
        if (c != '=' && !Character.isWhitespace (c))
          nChars++;
      }
      return nChars * 3 / 4;
    }
    long nBytes = 0;
    for (int i = nComma + 1; i < nLen; ++i)
    {
      if (sRest.charAt (i) == '%')
        i += 2;
      nBytes++;
    }
    return nBytes;
  }

  /**
   * Get the decoded content of a data URL. Base64 content may contain whitespace (e.g. line breaks
   * in an XML attribute), other content is percent decoded.
   *
   * @param sURL
   *        The data URL. May not be <code>null</code>.
   * @return The decoded bytes. Never <code>null</code> but maybe empty.
   * @throws PLScriptException
   *         if the value is no valid data URL
   */
  public static byte @NonNull [] getDecodedContent (@NonNull final String sURL)
  {
    if (!isDataURL (sURL))
      throw new PLScriptException ("'" + getShortened (sURL) + "' is no data URL");

    final String sRest = sURL.trim ().substring (PREFIX.length ());
    final int nComma = sRest.indexOf (',');
    if (nComma < 0)
      throw new PLScriptException ("The data URL '" + getShortened (sURL) + "' has no ',' before the content");

    final String sMediaType = sRest.substring (0, nComma).trim ();
    final String sContent = sRest.substring (nComma + 1);
    if (sMediaType.toLowerCase (Locale.ROOT).endsWith (BASE64_MARKER))
    {
      final byte [] ret = Base64.safeDecode (WHITESPACE.matcher (sContent).replaceAll (""));
      if (ret == null)
        throw new PLScriptException ("The data URL '" + getShortened (sURL) + "' contains invalid Base64 content");
      return ret;
    }

    try
    {
      return new RFC3986Codec ().getDecoded (sContent.getBytes (StandardCharsets.US_ASCII));
    }
    catch (final DecodeException ex)
    {
      throw new PLScriptException ("The data URL '" + getShortened (sURL) + "' contains invalid percent encoding", ex);
    }
  }
}
