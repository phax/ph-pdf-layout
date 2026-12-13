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

import java.io.File;
import java.io.IOException;

import org.jspecify.annotations.NonNull;

import com.helger.annotation.concurrent.Immutable;
import com.helger.pdflayout.PDFCreationException;
import com.helger.pdflayout.PageLayoutPDF;

import de.redsix.pdfcompare.CompareResult;
import de.redsix.pdfcompare.PdfComparator;
import de.redsix.pdfcompare.RenderingException;

/**
 * Renders a layout created by a script and compares it pixel by pixel with a reference PDF of the
 * <code>example-files</code> folder, which was created with the Java API.
 *
 * @author Philip Helger
 */
@Immutable
public final class PLScriptTestComparer
{
  public static final String REFERENCE_DIR = "../example-files";

  private PLScriptTestComparer ()
  {}

  /**
   * @param aPageLayout
   *        The layout to render. May not be <code>null</code>.
   * @param sReferencePath
   *        Path of the reference PDF relative to <code>example-files</code>, e.g.
   *        <code>watermark/top.pdf</code>. The rendered PDF is written to
   *        <code>target/test-pdfs/reference/</code> with the same path.
   * @throws PDFCreationException
   *         on rendering or comparison errors
   */
  public static void renderAndCompare (@NonNull final PageLayoutPDF aPageLayout,
                                       @NonNull final String sReferencePath) throws PDFCreationException
  {
    final File aReference = new File (REFERENCE_DIR, sReferencePath);
    assertTrue ("Reference PDF not found: " + aReference.getAbsolutePath (), aReference.isFile ());

    final File aTarget = new File ("target/test-pdfs/reference", sReferencePath);
    aTarget.getParentFile ().mkdirs ();
    aPageLayout.renderTo (aTarget);
    try
    {
      final CompareResult aResult = new PdfComparator <> (aReference, aTarget).compare ();
      assertTrue ("The script output " + aTarget.getAbsolutePath () + " differs from " + aReference.getAbsolutePath (),
                  aResult.isEqual ());
    }
    catch (final RenderingException | IOException ex)
    {
      throw new PDFCreationException ("Failed to compare PDFs", ex);
    }
  }
}
