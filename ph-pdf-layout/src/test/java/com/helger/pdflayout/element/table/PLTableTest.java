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
package com.helger.pdflayout.element.table;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.function.Function;
import java.util.function.IntFunction;

import javax.imageio.ImageIO;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.text.PDFTextStripper;
import org.jspecify.annotations.NonNull;
import org.junit.Rule;
import org.junit.Test;

import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.base.io.nonblocking.NonBlockingByteArrayOutputStream;
import com.helger.base.string.StringHelper;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.ICommonsList;
import com.helger.io.resource.FileSystemResource;
import com.helger.pdflayout.PDFCreationException;
import com.helger.pdflayout.PDFTestComparer;
import com.helger.pdflayout.PLDebugTestRule;
import com.helger.pdflayout.PageLayoutPDF;
import com.helger.pdflayout.base.AbstractPLElement;
import com.helger.pdflayout.base.PLColor;
import com.helger.pdflayout.base.PLPageSet;
import com.helger.pdflayout.debug.PLDebugRender;
import com.helger.pdflayout.element.box.PLBox;
import com.helger.pdflayout.element.hbox.PLHBox;
import com.helger.pdflayout.element.image.PLImage;
import com.helger.pdflayout.element.special.PLPageBreak;
import com.helger.pdflayout.element.special.PLSpacerX;
import com.helger.pdflayout.element.special.PLSpacerY;
import com.helger.pdflayout.element.text.PLText;
import com.helger.pdflayout.element.vbox.PLVBox;
import com.helger.pdflayout.spec.BorderSpec;
import com.helger.pdflayout.spec.BorderStyleSpec;
import com.helger.pdflayout.spec.EHorzAlignment;
import com.helger.pdflayout.spec.FontSpec;
import com.helger.pdflayout.spec.HeightSpec;
import com.helger.pdflayout.spec.LineDashPatternSpec;
import com.helger.pdflayout.spec.MarginSpec;
import com.helger.pdflayout.spec.PaddingSpec;
import com.helger.pdflayout.spec.PreloadFont;
import com.helger.pdflayout.spec.WidthSpec;

/**
 * Test class for class {@link PLTable}.
 *
 * @author Philip Helger
 */
public final class PLTableTest
{
  @Rule
  public final PLDebugTestRule m_aRule = new PLDebugTestRule ();

  @Test
  public void testTableWithOnlyNonSplittableRowsIsSplitBetweenRows () throws PDFCreationException, IOException
  {
    final FontSpec r10 = new FontSpec (PreloadFont.REGULAR, 10);
    final PLTable aTable = PLTable.createWithEvenlySizedColumns (2);
    aTable.setHeaderRowCount (1);
    aTable.addAndReturnRow (new PLTableCell (new PLText ("Header 1", r10)),
                            new PLTableCell (new PLText ("Header 2", r10))).setVertSplittable (false);
    for (int i = 0; i < 150; ++i)
      aTable.addAndReturnRow (new PLTableCell (new PLText ("Row " + i, r10)),
                              new PLTableCell (new PLText ("Value " + i, r10))).setVertSplittable (false);

    assertFalse (aTable.getRowAtIndex (1).isVertSplittable ());
    assertTrue (aTable.isVertSplittable ());

    final PLPageSet aPS1 = new PLPageSet (PDRectangle.A4);
    // The table is one row of a VBox, as in a document that consists of a few blocks
    final PLVBox aPage = new PLVBox ();
    aPage.addRow (new PLText ("First dummy line", r10));
    aPage.addRow (aTable);
    aPS1.addElement (aPage);
    final PageLayoutPDF aPageLayout = new PageLayoutPDF ();
    aPageLayout.addPageSet (aPS1);

    final NonBlockingByteArrayOutputStream aBAOS = new NonBlockingByteArrayOutputStream ();
    aPageLayout.renderTo (aBAOS);
    try (final PDDocument aDoc = Loader.loadPDF (aBAOS.toByteArray ()))
    {
      // 150 rows do not fit on one page, and every page repeats the header
      assertTrue (aDoc.getNumberOfPages () >= 3);
      for (int nPage = 1; nPage <= aDoc.getNumberOfPages (); ++nPage)
      {
        final PDFTextStripper aStripper = new PDFTextStripper ();
        aStripper.setStartPage (nPage);
        aStripper.setEndPage (nPage);
        assertTrue (aStripper.getText (aDoc).contains ("Header 1"));
      }
      final String sAll = new PDFTextStripper ().getText (aDoc);
      assertTrue (sAll.contains ("Row 0"));
      assertTrue (sAll.contains ("Value 149"));
    }
  }

  @Test
  public void testIssue43_NonSplittableRowHigherThanPage () throws PDFCreationException, IOException
  {
    final FontSpec r10 = new FontSpec (PreloadFont.REGULAR, 10);
    final PaddingSpec aPadding = new PaddingSpec (2);
    final PLTable aTable = PLTable.createWithEvenlySizedColumns (4);
    aTable.setHeaderRowCount (1);
    aTable.setMargin (10);
    aTable.addAndReturnRow (new PLTableCell (new PLText ("No", r10).setPadding (aPadding)),
                            new PLTableCell (new PLText ("B", r10).setPadding (aPadding)),
                            new PLTableCell (new PLText ("C", r10).setPadding (aPadding)),
                            new PLTableCell (new PLText ("Page Break", r10).setPadding (aPadding)))
          .setFillColor (PLColor.GRAY);
    // Each row is higher than a page, but no cell is vertically splittable
    final String sLongText = "1234567890\n" + StringHelper.getRepeated ("pagebreak", 150);
    for (int i = 0; i <= 3; ++i)
      aTable.addRow (new PLTableCell (new PLText (Integer.toString (i), r10).setPadding (aPadding)
                                                                         .setVertSplittable (false)),
                     new PLTableCell (new PLText ("column B", r10).setPadding (aPadding).setVertSplittable (false)),
                     new PLTableCell (new PLText ("column C", r10).setPadding (aPadding).setVertSplittable (false)),
                     new PLTableCell (new PLText (sLongText, r10).setPadding (aPadding).setVertSplittable (false)));
    EPLTableGridType.FULL.applyGridToTable (aTable, new BorderStyleSpec (PLColor.BLACK, 1f));

    final PLPageSet aPS1 = new PLPageSet (new PDRectangle (PDRectangle.A4.getHeight (), PDRectangle.A4.getWidth ()))
                                                                                                                       .setMargin (40);
    aPS1.addElement (aTable);
    final PageLayoutPDF aPageLayout = new PageLayoutPDF ();
    aPageLayout.addPageSet (aPS1);

    // Previously failed with "The value of 'StartTop' must be >= 0!"
    final NonBlockingByteArrayOutputStream aBAOS = new NonBlockingByteArrayOutputStream ();
    aPageLayout.renderTo (aBAOS);
    try (final PDDocument aDoc = Loader.loadPDF (aBAOS.toByteArray ()))
    {
      // Every row is split over two pages
      assertTrue (aDoc.getNumberOfPages () >= 8);
      final String sAll = new PDFTextStripper ().getText (aDoc);
      for (int i = 0; i <= 3; ++i)
        assertTrue (sAll.contains (i + " column B column C"));
    }
  }

  @Test
  public void testIssue30_ContinuedTableTopBorderDoesNotModifyOriginalRows () throws PDFCreationException, IOException
  {
    final FontSpec r10 = new FontSpec (PreloadFont.REGULAR, 10);
    final PLTable aTable = PLTable.createWithEvenlySizedColumns (2);
    for (int i = 0; i < 150; ++i)
      aTable.addAndReturnRow (new PLTableCell (new PLText ("Row " + i, r10)),
                              new PLTableCell (new PLText ("Value " + i, r10))).setVertSplittable (false);
    EPLTableGridType.FULL.applyGridToTable (aTable, new BorderStyleSpec (PLColor.RED));

    final PLPageSet aPS1 = new PLPageSet (PDRectangle.A4);
    aPS1.addElement (aTable);
    final PageLayoutPDF aPageLayout = new PageLayoutPDF ();
    aPageLayout.addPageSet (aPS1);

    final NonBlockingByteArrayOutputStream aBAOS = new NonBlockingByteArrayOutputStream ();
    aPageLayout.renderTo (aBAOS);
    try (final PDDocument aDoc = Loader.loadPDF (aBAOS.toByteArray ()))
    {
      assertTrue (aDoc.getNumberOfPages () >= 3);
      assertTrue (new PDFTextStripper ().getText (aDoc).contains ("Value 149"));
    }

    // The continued tables use copies of their first rows - the rows of the original table are
    // unchanged
    assertNotNull (aTable.getRowAtIndex (0).getFirstCell ().getBorder ().getTop ());
    for (int i = 1; i < aTable.getRowCount (); ++i)
    {
      final int nRow = i;
      aTable.getRowAtIndex (i).forEachCell (x -> assertNull ("Row " + nRow, x.getBorder ().getTop ()));
    }
  }

  @Test
  public void testBasic () throws PDFCreationException
  {
    final FontSpec r10 = new FontSpec (PreloadFont.REGULAR, 10);
    final FontSpec r14b = new FontSpec (PreloadFont.REGULAR_BOLD, 14);
    final MarginSpec aMargin = new MarginSpec (5);
    final PaddingSpec aPadding = new PaddingSpec (2);

    final PLPageSet aPS1 = new PLPageSet (PDRectangle.A4);
    aPS1.addElement (new PLText ("First dummy line", r10));

    // Start table
    final PLTable aTable = true ? PLTable.createWithEvenlySizedColumns (4)
                                : PLTable.createWithPercentage (10, 40, 25, 25);
    aTable.setHeaderRowCount (1);
    aTable.setMargin (40);

    // Add row
    final PLTableRow aHeaderRow = aTable.addAndReturnRow (new PLTableCell (new PLText ("ID", r14b).setPadding (aPadding)
                                                                                                  .setFillColor (PLColor.YELLOW)),
                                                          new PLTableCell (new PLText ("Name", r14b).setPadding (
                                                                                                                 aPadding)
                                                                                                    .setFillColor (PLColor.YELLOW)),
                                                          new PLTableCell (new PLText ("Sum1", r14b).setPadding (
                                                                                                                 aPadding)
                                                                                                    .setFillColor (PLColor.YELLOW)),
                                                          new PLTableCell (new PLText ("Sum2", r14b).setPadding (
                                                                                                                 aPadding)
                                                                                                    .setFillColor (PLColor.YELLOW)));
    aHeaderRow.setFillColor (PLColor.GRAY);
    aHeaderRow.getCellAtIndex (2).setHorzAlign (EHorzAlignment.CENTER);
    aHeaderRow.getCellAtIndex (3).setHorzAlign (EHorzAlignment.RIGHT);

    // Test colspan
    aTable.addRow (new PLTableCell (new PLText ("Colspan 2a", r10), 2),
                   new PLTableCell (new PLText ("Colspan 2b", r10).setFillColor (PLColor.YELLOW), 2));
    aTable.addRow (new PLTableCell (new PLText ("Colspan 3a", r10), 3),
                   new PLTableCell (new PLText ("Colspan 1b", r10).setFillColor (PLColor.YELLOW), 1));
    aTable.addRow (new PLTableCell (new PLText ("Colspan 1a", r10), 1),
                   new PLTableCell (new PLText ("Colspan 3b", r10).setFillColor (PLColor.YELLOW), 3));
    aTable.addRow (new PLTableCell (new PLText ("Colspan 4", r10).setFillColor (PLColor.YELLOW), 4));

    // Add content lines
    for (int i = 0; i < 184; ++i)
    {
      // Width is determined by the width passed to the table creating method
      aTable.addRow (new PLTableCell (new PLText (Integer.toString (i), r10).setPadding (aPadding).setMargin (aMargin)),
                     new PLTableCell (new PLText ("Name " +
                                                  i +
                                                  (i == 2 ? " this is extra text for row 2 that makes this line longer"
                                                          : ""),
                                                  r10.getCloneWithDifferentColor (i % 3 == 0 ? PLColor.RED
                                                                                             : PLColor.BLACK)).setPadding (aPadding)
                                                                                                              .setMargin (aMargin)),
                     new PLTableCell (new PLText (Integer.toString (i * i), r10).setPadding (aPadding)
                                                                                .setMargin (aMargin)).setHorzAlign (EHorzAlignment.CENTER),
                     new PLTableCell (new PLText (Integer.toString (i + i), r10).setPadding (aPadding)
                                                                                .setMargin (aMargin)).setHorzAlign (EHorzAlignment.RIGHT));
    }
    EPLTableGridType.FULL.applyGridToTable (aTable, new BorderStyleSpec (PLColor.PINK, 1));
    aPS1.addElement (aTable);
    aPS1.addElement (new PLText ("Last line", r10));

    final PageLayoutPDF aPageLayout = new PageLayoutPDF ();
    aPageLayout.addPageSet (aPS1);
    PDFTestComparer.renderAndCompare (aPageLayout, new File ("pdf/pltable/basic.pdf"));
  }

  @NonNull
  @ReturnsMutableCopy
  public static <T> ICommonsList <T> createList (final int nCount, final IntFunction <T> aSupplier)
  {
    final ICommonsList <T> ret = new CommonsArrayList <> (nCount);
    for (int i = 0; i < nCount; ++i)
      ret.add (aSupplier.apply (i));
    return ret;
  }

  @Test
  public void testTableWithStyleVariations () throws PDFCreationException
  {
    final FontSpec r10 = new FontSpec (PreloadFont.REGULAR, 10);
    final FontSpec r14b = new FontSpec (PreloadFont.REGULAR_BOLD, 14);
    final MarginSpec aMargin = new MarginSpec (5);
    final PaddingSpec aPadding = new PaddingSpec (2);
    final PLColor aBGElement = PLColor.WHITE;
    final PLColor aBGCell = PLColor.BLUE;
    final PLColor aBGRow = PLColor.RED;
    final PLColor aBGTable = PLColor.MAGENTA;
    final BorderSpec aBorder = new BorderSpec (new BorderStyleSpec (1));

    final PLPageSet aPS1 = new PLPageSet (PDRectangle.A4).setMargin (30).setFillColor (aBGTable);

    // Start table
    final int nCols = 4;
    final int nRepeats = 3;

    final PLTable aTable = PLTable.createWithEvenlySizedColumns (nCols);
    // Add header row
    aTable.setHeaderRowCount (1);

    aTable.addRow (createList (nCols,
                               nIdx -> new PLTableCell (new PLText ("Col " + (nIdx + 1),
                                                                    r14b.getCloneWithDifferentColor (PLColor.GRAY)).setPadding (aPadding))));

    final ICommonsList <Function <PLTableRow, PLTableRow>> aRowFcts = new CommonsArrayList <> (x -> x,
                                                                                               x -> x.setFillColor (aBGRow));

    final ICommonsList <Function <PLTableCell, PLTableCell>> aCellFcts = new CommonsArrayList <> (x -> x,
                                                                                                  x -> x.setFillColor (aBGCell),
                                                                                                  x -> ((PLText) x.getElement ()).getText ()
                                                                                                                                 .startsWith ("Cell 2") ? x.setFillColor (aBGCell)
                                                                                                                                                        : x);

    final ICommonsList <Function <AbstractPLElement <?>, AbstractPLElement <?>>> aElementFcts = new CommonsArrayList <> (x -> x,
                                                                                                                         x -> x.setFillColor (aBGElement),
                                                                                                                         x -> x.setBorder (aBorder),
                                                                                                                         x -> x.setBorder (aBorder)
                                                                                                                               .setFillColor (aBGElement),
                                                                                                                         x -> x.setBorder (aBorder)
                                                                                                                               .setPadding (aPadding)
                                                                                                                               .setFillColor (aBGElement),
                                                                                                                         x -> x.setBorder (aBorder)
                                                                                                                               .setMargin (aMargin)
                                                                                                                               .setFillColor (aBGElement),
                                                                                                                         x -> x.setBorder (aBorder)
                                                                                                                               .setPadding (aPadding)
                                                                                                                               .setMargin (aMargin)
                                                                                                                               .setFillColor (aBGElement));

    int nRowFunc = 0;
    for (final Function <PLTableRow, PLTableRow> aRowFct : aRowFcts)
    {
      final int nCurRowFunc = nRowFunc;
      int nCellFunc = 0;
      for (final Function <PLTableCell, PLTableCell> aCellFct : aCellFcts)
      {
        final int nCurCellFunc = nCellFunc;
        int nElementFunc = 0;
        for (final Function <AbstractPLElement <?>, AbstractPLElement <?>> aElementFct : aElementFcts)
        {
          final int nCurElementFunc = nElementFunc;
          for (int i = 0; i < nRepeats; ++i)
            aRowFct.apply (aTable.addAndReturnRow (createList (nCols,
                                                               nIdx -> aCellFct.apply (new PLTableCell (aElementFct.apply (new PLText ("Cell " +
                                                                                                                                       (nIdx +
                                                                                                                                        1) +
                                                                                                                                       " @ " +
                                                                                                                                       nCurRowFunc +
                                                                                                                                       "/" +
                                                                                                                                       nCurCellFunc +
                                                                                                                                       "/" +
                                                                                                                                       nCurElementFunc,
                                                                                                                                       r10)))))));
          aTable.addRow (new PLTableCell (new PLSpacerY (5), nCols));
          ++nElementFunc;
        }
        nCellFunc++;
      }
      nRowFunc++;
    }

    aPS1.addElement (aTable);
    final PageLayoutPDF aPageLayout = new PageLayoutPDF ();
    aPageLayout.addPageSet (aPS1);
    PDFTestComparer.renderAndCompare (aPageLayout, new File ("pdf/pltable/variations.pdf"));
  }

  @Test
  public void testGridTypes () throws PDFCreationException
  {
    final FontSpec r10 = new FontSpec (PreloadFont.REGULAR, 10);
    final FontSpec r14b = new FontSpec (PreloadFont.REGULAR_BOLD, 14);
    final PaddingSpec aPadding = new PaddingSpec (2);

    final PLPageSet aPS1 = new PLPageSet (PDRectangle.A4);

    for (final EPLTableGridType eGridType : EPLTableGridType.values ())
    {
      aPS1.addElement (new PLText ("Following is a table with grid type " + eGridType, r10));

      // Start table
      final PLTable aTable = true ? PLTable.createWithEvenlySizedColumns (4)
                                  : PLTable.createWithPercentage (10, 40, 25, 25);
      aTable.setHeaderRowCount (1);

      // Add row
      final PLTableRow aHeaderRow = aTable.addAndReturnRow (new PLTableCell (new PLText ("ID", r14b).setPadding (
                                                                                                                 aPadding)
                                                                                                    .setFillColor (PLColor.YELLOW)),
                                                            new PLTableCell (new PLText ("Name", r14b).setPadding (
                                                                                                                   aPadding)
                                                                                                      .setFillColor (PLColor.YELLOW)),
                                                            new PLTableCell (new PLText ("Sum1", r14b).setPadding (
                                                                                                                   aPadding)
                                                                                                      .setFillColor (PLColor.YELLOW)),
                                                            new PLTableCell (new PLText ("Sum2", r14b).setPadding (
                                                                                                                   aPadding)
                                                                                                      .setFillColor (PLColor.YELLOW)));
      aHeaderRow.getCellAtIndex (2).setHorzAlign (EHorzAlignment.CENTER);
      aHeaderRow.getCellAtIndex (3).setHorzAlign (EHorzAlignment.RIGHT);
      aHeaderRow.setFillColor (PLColor.GRAY);

      // Add content lines
      for (int i = 0; i < 10; ++i)
      {
        // Width is determined by the width passed to the table creating method
        final PLTableRow aRow = aTable.addAndReturnRow (new PLTableCell (new PLText (Integer.toString (i), r10)),
                                                        new PLTableCell (new PLText ("Name " +
                                                                                     i +
                                                                                     (i == 2 ? " this is extra text for row 2 that makes this line longer"
                                                                                             : ""),
                                                                                     r10.getCloneWithDifferentColor (i %
                                                                                                                     3 == 0 ? PLColor.RED
                                                                                                                            : PLColor.BLACK))),
                                                        new PLTableCell (new PLText (Integer.toString (i * i), r10)),
                                                        new PLTableCell (new PLText (Integer.toString (i + i), r10)));
        aRow.getCellAtIndex (2).setHorzAlign (EHorzAlignment.CENTER);
        aRow.getCellAtIndex (3).setHorzAlign (EHorzAlignment.RIGHT);
      }
      eGridType.applyGridToTable (aTable, new BorderStyleSpec (PLColor.PINK, 3));
      aPS1.addElement (aTable);
      aPS1.addElement (new PLText ("Text after table", r10));
    }

    final PageLayoutPDF aPageLayout = new PageLayoutPDF ();
    aPageLayout.addPageSet (aPS1);
    PDFTestComparer.renderAndCompare (aPageLayout, new File ("pdf/pltable/grid-types.pdf"));
  }

  @Test
  public void testPartialGridTypes () throws PDFCreationException
  {
    final FontSpec r10 = new FontSpec (PreloadFont.REGULAR, 10);
    final FontSpec r14b = new FontSpec (PreloadFont.REGULAR_BOLD, 14);
    final PaddingSpec aPadding = new PaddingSpec (2);

    final PLPageSet aPS1 = new PLPageSet (PDRectangle.A4);

    for (final EPLTableGridType eGridType : EPLTableGridType.values ())
    {
      aPS1.addElement (new PLText ("Following is a table with grid type " + eGridType, r10));

      // Start table
      final PLTable aTable = PLTable.createWithEvenlySizedColumns (8);
      aTable.setHeaderRowCount (1);

      // Add row
      final PLTableRow aHeaderRow = aTable.addAndReturnRow (new PLTableCell (new PLText ("ID", r14b).setPadding (
                                                                                                                 aPadding)
                                                                                                    .setFillColor (PLColor.YELLOW)),
                                                            new PLTableCell (new PLText ("Name", r14b).setPadding (
                                                                                                                   aPadding)
                                                                                                      .setFillColor (PLColor.YELLOW)),
                                                            new PLTableCell (new PLText ("Sum1", r14b).setPadding (
                                                                                                                   aPadding)
                                                                                                      .setFillColor (PLColor.YELLOW)),
                                                            new PLTableCell (new PLText ("Sum2", r14b).setPadding (
                                                                                                                   aPadding)
                                                                                                      .setFillColor (PLColor.YELLOW)),
                                                            new PLTableCell (new PLText ("ID", r14b).setPadding (
                                                                                                                 aPadding)),
                                                            new PLTableCell (new PLText ("Name", r14b).setPadding (
                                                                                                                   aPadding)),
                                                            new PLTableCell (new PLText ("Sum1", r14b).setPadding (
                                                                                                                   aPadding)),
                                                            new PLTableCell (new PLText ("Sum2", r14b).setPadding (
                                                                                                                   aPadding)));
      aHeaderRow.getCellAtIndex (2).setHorzAlign (EHorzAlignment.CENTER);
      aHeaderRow.getCellAtIndex (3).setHorzAlign (EHorzAlignment.RIGHT);
      aHeaderRow.setFillColor (PLColor.GRAY);

      // Add content lines
      for (int i = 0; i < 10; ++i)
      {
        // Width is determined by the width passed to the table creating method
        final PLTableRow aRow = aTable.addAndReturnRow (new PLTableCell (new PLText (Integer.toString (i), r10)),
                                                        new PLTableCell (new PLText ("Name " +
                                                                                     i +
                                                                                     (i == 2 ? " this is extra text for row 2 that makes this line longer"
                                                                                             : ""),
                                                                                     r10.getCloneWithDifferentColor (i %
                                                                                                                     3 == 0 ? PLColor.RED
                                                                                                                            : PLColor.BLACK))),
                                                        new PLTableCell (new PLText (Integer.toString (i * i), r10)),
                                                        new PLTableCell (new PLText (Integer.toString (i + i), r10)),
                                                        new PLTableCell (new PLText (Integer.toString (i * i), r10)),
                                                        new PLTableCell (new PLText (Integer.toString (i + i), r10)),
                                                        new PLTableCell (new PLText (Integer.toString (i * i), r10)),
                                                        new PLTableCell (new PLText (Integer.toString (i + i), r10)));
        aRow.getCellAtIndex (2).setHorzAlign (EHorzAlignment.CENTER);
        aRow.getCellAtIndex (3).setHorzAlign (EHorzAlignment.RIGHT);
      }
      eGridType.applyGridToTable (aTable,
                                  new PLCellRange (1, aTable.getRowCount () - 2, 1, aTable.getColumnCount () - 2),
                                  new BorderStyleSpec (PLColor.PINK, 3));
      aPS1.addElement (aTable);
      aPS1.addElement (new PLText ("Text after table", r10));
    }

    final PageLayoutPDF aPageLayout = new PageLayoutPDF ();
    aPageLayout.addPageSet (aPS1);
    PDFTestComparer.renderAndCompare (aPageLayout, new File ("pdf/pltable/grid-types-partial.pdf"));
  }

  @Test
  public void testGridTypesColspan () throws PDFCreationException
  {
    final FontSpec r10 = new FontSpec (PreloadFont.REGULAR, 10);

    final PLPageSet aPS1 = new PLPageSet (PDRectangle.A4);

    for (final EPLTableGridType eGridType : EPLTableGridType.values ())
    {
      aPS1.addElement (new PLText ("Following is a table with grid type " + eGridType, r10));

      // Start table
      final PLTable aTable = true ? PLTable.createWithEvenlySizedColumns (4)
                                  : PLTable.createWithPercentage (10, 40, 25, 25);
      aTable.setHeaderRowCount (1);

      // Add content lines
      aTable.addRow (new PLTableCell (new PLText ("10%", r10)),
                     new PLTableCell (new PLText ("20%", r10)),
                     new PLTableCell (new PLText ("30%", r10)),
                     new PLTableCell (new PLText ("40%", r10)));
      // Test colspan
      aTable.addRow (new PLTableCell (_createNestedTable (r10, EPLTableGridType.NONE), 2),
                     new PLTableCell (_createNestedTable (r10, EPLTableGridType.NONE), 2));
      aTable.addRow (new PLTableCell (_createNestedTable (r10, EPLTableGridType.NONE), 3),
                     new PLTableCell (_createNestedTable (r10, EPLTableGridType.NONE), 1));
      aTable.addRow (new PLTableCell (_createNestedTable (r10, EPLTableGridType.NONE), 1),
                     new PLTableCell (_createNestedTable (r10, EPLTableGridType.NONE), 3));
      aTable.addRow (new PLTableCell (_createNestedTable (r10, EPLTableGridType.NONE), 4));
      eGridType.applyGridToTable (aTable, new BorderStyleSpec (PLColor.PINK, 3));
      aPS1.addElement (aTable);
      aPS1.addElement (new PLText ("Text after table", r10));
      aPS1.addElement (new PLPageBreak (false));
    }

    final PageLayoutPDF aPageLayout = new PageLayoutPDF ();
    aPageLayout.addPageSet (aPS1);
    PDFTestComparer.renderAndCompare (aPageLayout, new File ("pdf/pltable/grid-types-colspan.pdf"));
  }

  @NonNull
  private static PLTable _createNestedTable (@NonNull final FontSpec r10)
  {
    return _createNestedTable (r10, EPLTableGridType.FULL);
  }

  @NonNull
  private static PLTable _createNestedTable (@NonNull final FontSpec r10, @NonNull final IPLTableGridType aGT)
  {
    final PLTable aTable = PLTable.createWithEvenlySizedColumns (4);
    // Test colspan
    aTable.addRow (new PLTableCell (new PLText ("Colspan 2a", r10), 2),
                   new PLTableCell (new PLText ("Colspan 2b", r10).setFillColor (PLColor.YELLOW), 2));
    aTable.addRow (new PLTableCell (new PLText ("Colspan 3a", r10), 3),
                   new PLTableCell (new PLText ("Colspan 1b", r10).setFillColor (PLColor.YELLOW), 1));
    aTable.addRow (new PLTableCell (new PLText ("Colspan 1a", r10), 1),
                   new PLTableCell (new PLText ("Colspan 3b", r10).setFillColor (PLColor.YELLOW), 3));
    aTable.addRow (new PLTableCell (new PLText ("Colspan 4", r10).setFillColor (PLColor.YELLOW), 4));
    aGT.applyGridToTable (aTable, new BorderStyleSpec (PLColor.PINK));
    return aTable;
  }

  @Test
  public void testNestedTable () throws PDFCreationException
  {
    final FontSpec r10 = new FontSpec (PreloadFont.REGULAR, 10);

    final PLPageSet aPS1 = new PLPageSet (PDRectangle.A4);
    aPS1.addElement (new PLText ("First dummy line", r10));

    // Start table
    final PLTable aTable = PLTable.createWithPercentage (10, 20, 30, 40);
    aTable.addRow (new PLTableCell (new PLText ("10%", r10)),
                   new PLTableCell (new PLText ("20%", r10)),
                   new PLTableCell (new PLText ("30%", r10)),
                   new PLTableCell (new PLText ("40%", r10)));
    // Test colspan
    aTable.addRow (new PLTableCell (_createNestedTable (r10), 2), new PLTableCell (_createNestedTable (r10), 2));
    aTable.addRow (new PLTableCell (_createNestedTable (r10), 3), new PLTableCell (_createNestedTable (r10), 1));
    aTable.addRow (new PLTableCell (_createNestedTable (r10), 1), new PLTableCell (_createNestedTable (r10), 3));
    aTable.addRow (new PLTableCell (_createNestedTable (r10), 4));
    EPLTableGridType.FULL.applyGridToTable (aTable, new BorderStyleSpec (PLColor.BLACK, LineDashPatternSpec.SOLID, 1f));
    aPS1.addElement (aTable);

    // Add content lines
    aPS1.addElement (new PLText ("Last line", r10));

    final PageLayoutPDF aPageLayout = new PageLayoutPDF ();
    aPageLayout.addPageSet (aPS1);
    PDFTestComparer.renderAndCompare (aPageLayout, new File ("pdf/pltable/nested.pdf"));
  }

  @Test
  public void testManyAutoHeightRows () throws PDFCreationException
  {
    final FontSpec r10 = new FontSpec (PreloadFont.REGULAR, 10);

    final PLPageSet aPS1 = new PLPageSet (PDRectangle.A4);
    aPS1.addElement (new PLText ("First dummy line", r10));

    // Start table
    final PLTable aTable = PLTable.createWithPercentage (10, 20, 30, 40);
    for (int i = 0; i < 1000; ++i)
    {
      final ICommonsList <PLTableCell> aRow = new CommonsArrayList <> ();
      for (int c = 0; c < aTable.getColumnCount (); ++c)
        aRow.add (new PLTableCell (new PLText ("Col " + c, r10)).setHorzAlign (EHorzAlignment.CENTER));
      // Setting the padding on the table cell (that's what happens internally)
      // may crash the existing algorithm
      aTable.addAndReturnRow (aRow, HeightSpec.auto ()).setPadding (4);
    }
    EPLTableGridType.FULL.applyGridToTable (aTable, new BorderStyleSpec (PLColor.BLUE));
    aPS1.addElement (aTable);

    // Add content lines
    aPS1.addElement (new PLText ("Last line", r10));

    final PageLayoutPDF aPageLayout = new PageLayoutPDF ();
    aPageLayout.addPageSet (aPS1);
    PDFTestComparer.renderAndCompare (aPageLayout, new File ("pdf/pltable/many-rows.pdf"));
  }

  @Test
  public void testCellSpawningPage () throws PDFCreationException
  {
    final FontSpec r10 = new FontSpec (PreloadFont.REGULAR, 10);

    final PLPageSet aPS1 = new PLPageSet (PDRectangle.A4);

    aPS1.addElement (new PLText ("First line", r10).setID ("first-line"));

    // Start table
    final String sLongText = StringHelper.getRepeated ("Lorem ipsum dolor sit amet, consetetur sadipscing elitr, sed diam nonumy eirmod tempor invidunt ut labore et dolore magna aliquyam erat, sed diam voluptua. At vero eos et accusam et justo duo dolores et ea rebum. Stet clita kasd gubergren, no sea takimata sanctus est Lorem ipsum dolor sit amet. Lorem ipsum dolor sit amet, consetetur sadipscing elitr, sed diam nonumy eirmod tempor invidunt ut labore et dolore magna aliquyam erat, sed diam voluptua. At vero eos et accusam et justo duo dolores et ea rebum. Stet clita kasd gubergren, no sea takimata sanctus est Lorem ipsum dolor sit amet.\n",
                                                       10);
    final PLTable aTable = PLTable.createWithEvenlySizedColumns (3).setID ("table");
    aTable.addAndReturnRow (new PLTableCell (new PLText (sLongText, r10).setID ("longtext")).setID ("celllongtext"),
                            new PLTableCell (new PLSpacerX ().setID ("empty")).setID ("cellempty"),
                            new PLTableCell (new PLText ("Short text", r10).setID ("shorttext")).setID (
                                                                                                        "cellshorttext"))
          .setID ("row");
    EPLTableGridType.FULL.applyGridToTable (aTable, new BorderStyleSpec (PLColor.RED));
    aPS1.addElement (aTable);

    aPS1.addElement (new PLText ("Last line", r10).setID ("last-line"));

    final PageLayoutPDF aPageLayout = new PageLayoutPDF ().setCompressPDF (false);
    aPageLayout.addPageSet (aPS1);
    PDFTestComparer.renderAndCompare (aPageLayout, new File ("pdf/pltable/cell-spawning-page.pdf"));
  }

  @Test
  public void testCellSpawningPage2 () throws PDFCreationException
  {
    final FontSpec r10 = new FontSpec (PreloadFont.REGULAR, 10);
    final PLPageSet aPS1 = new PLPageSet (PDRectangle.A4);

    aPS1.addElement (new PLText ("First line", r10).setID ("first-line"));

    final String sLongText = "Line 1\n  Line 2\nLine 3\n  Line 4\nLine 5\n  Line 6\nLine 7\n  Line 8\nLine 9";

    // Start table
    final PLTable aTable = PLTable.createWithEvenlySizedColumns (3).setID ("table");
    for (int i = 0; i < 12; ++i)
    {
      aTable.addAndReturnRow (new PLTableCell (new PLText (sLongText, r10).setID ("longtext").setPadding (2)).setID (
                                                                                                                     "celllongtext"),
                              new PLTableCell (new PLSpacerX ().setWidth (0).setID ("empty")).setID ("cellempty"),
                              new PLTableCell (new PLText ("Short text", r10).setID ("shorttext")).setID (
                                                                                                          "cellshorttext"))
            .setID ("row" + i);
    }
    EPLTableGridType.FULL.applyGridToTable (aTable, new BorderStyleSpec (PLColor.RED));
    aPS1.addElement (aTable);

    aPS1.addElement (new PLText ("Last line", r10).setID ("last-line"));

    final PageLayoutPDF aPageLayout = new PageLayoutPDF ().setCompressPDF (false);
    aPageLayout.addPageSet (aPS1);
    PDFTestComparer.renderAndCompare (aPageLayout, new File ("pdf/pltable/cell-spawning-page2.pdf"));
  }

  @Test
  public void testCellSpawningPageInnerTable () throws PDFCreationException
  {
    final FontSpec r10 = new FontSpec (PreloadFont.REGULAR, 10);
    final PLPageSet aPS1 = new PLPageSet (PDRectangle.A4);

    aPS1.addElement (new PLText ("First line", r10).setID ("first-line"));

    final String sLongText = "Line 1\n  Line 2\nLine 3\n  Line 4\nLine 5\n  Line 6\nLine 7\n  Line 8\nLine 9";

    // Start table
    final PLTable aTable = PLTable.createWithPercentage (30, 70).setID ("table");
    for (int i = 0; i < 3; ++i)
    {
      final PLTable aInnerTable = PLTable.createWithPercentage (70, 30).setID ("inner-table-" + i);
      for (int j = 0; j < 20; ++j)
        aInnerTable.addAndReturnRow (new PLTableCell (new PLText (sLongText, r10).setID ("longtext").setPadding (2))
                                                                                                                    .setID ("celllongtext"),
                                     new PLTableCell (new PLText ("Short text", r10).setID ("shorttext")).setID (
                                                                                                                 "cellshorttext"))
                   .setID ("inner-row-" + i + "-" + j);
      EPLTableGridType.FULL.applyGridToTable (aInnerTable, new BorderStyleSpec (PLColor.BLUE));
      aTable.addAndReturnRow (new PLTableCell (new PLText ("First column", r10)),
                              new PLTableCell (aInnerTable).setID ("cellshorttext")).setID ("row-" + i);
    }
    EPLTableGridType.FULL.applyGridToTable (aTable, new BorderStyleSpec (PLColor.RED));
    aPS1.addElement (aTable);

    aPS1.addElement (new PLText ("Last line", r10).setID ("last-line"));

    final PageLayoutPDF aPageLayout = new PageLayoutPDF ().setCompressPDF (false);
    aPageLayout.addPageSet (aPS1);
    PDFTestComparer.renderAndCompare (aPageLayout, new File ("pdf/pltable/cell-spawning-page-inner-table.pdf"));
  }

  @Test
  public void testColSpanRightAlign () throws PDFCreationException
  {
    final FontSpec r10 = new FontSpec (PreloadFont.REGULAR, 10);
    final PLPageSet aPS1 = new PLPageSet (PDRectangle.A4);

    aPS1.addElement (new PLText ("First line", r10).setID ("first-line"));

    final String sLongText = StringHelper.getRepeated ("This is a dummy text to fill the table cell. Some other real information expected here in practice. ",
                                                       6);

    final String sMediumText = StringHelper.getRepeated ("This is a dummy text to fill the table cell. Some other real information expected here in practice. ",
                                                         2);

    // Start table
    final PLTable aTable = PLTable.createWithPercentage (10, 60, 15, 15).setHeaderRowCount (1).setID ("table");
    aTable.addAndReturnRow (new PLTableCell (new PLText ("Header col 1", r10)),
                            new PLTableCell (new PLText ("Header col 2", r10)),
                            new PLTableCell (new PLText ("Header col 3", r10)),
                            new PLTableCell (new PLText ("Header col 4", r10)))
          .setID ("row-header")
          .setPadding (2)
          .setFillColor (PLColor.LIGHT_GRAY);
    for (int i = 0; i < 12; ++i)
    {
      aTable.addAndReturnRow (new PLTableCell (new PLText (Integer.toString (i), r10).setID ("idx")).setID ("cell-idx"),
                              new PLTableCell (new PLText (sLongText, r10).setID ("longtext")).setID ("cell-longtext"),
                              new PLTableCell (new PLSpacerX ().setWidth (0).setID ("empty")).setID ("cell-empty"),
                              new PLTableCell (new PLText ("Short text", r10).setID ("shorttext")).setID (
                                                                                                          "cell-shorttext"))
            .setID ("row-content-" + i)
            .setPadding (2);
      aTable.addAndReturnRow (new PLTableCell (new PLText (sMediumText, r10).setID ("spanned")
                                                                            .setHorzAlign (EHorzAlignment.RIGHT),
                                               aTable.getColumnCount ()).setID ("cell-spanned")
                                                                        .setHorzAlign (EHorzAlignment.RIGHT))
            .setID ("row-summary-" + i)
            .setPadding (2);
    }
    EPLTableGridType.FULL.applyGridToTable (aTable, new BorderStyleSpec (PLColor.PINK));
    aPS1.addElement (aTable);

    aPS1.addElement (new PLText ("Last line", r10).setID ("last-line"));

    PLDebugRender.withDebugRender (false, () -> {
      final PageLayoutPDF aPageLayout = new PageLayoutPDF ().setCompressPDF (false);
      aPageLayout.addPageSet (aPS1);
      PDFTestComparer.renderAndCompare (aPageLayout, new File ("pdf/pltable/colspan-right-align.pdf"));
    });
  }

  @Test
  public void testDifferentColWidthTypes () throws PDFCreationException
  {
    final FontSpec r10 = new FontSpec (PreloadFont.REGULAR, 10);
    final PLPageSet aPS1 = new PLPageSet (PDRectangle.A4);

    aPS1.addElement (new PLText ("First line", r10).setID ("first-line"));

    final String sLongText = "Line 1\n  Line 2\nLine 3\n  Line 4\nLine 5";

    // Start table
    final PLTable aTable = new PLTable (WidthSpec.abs (100), WidthSpec.star (), WidthSpec.perc (25)).setID ("table");
    aTable.addAndReturnRow (new PLTableCell (new PLText ("100f", r10)),
                            new PLTableCell (new PLText ("star", r10)),
                            new PLTableCell (new PLText ("25%", r10))).setFillColor (PLColor.GREEN).setID ("headerrow");
    for (int i = 0; i < 12; ++i)
    {
      aTable.addAndReturnRow (new PLTableCell (new PLText (sLongText, r10)),
                              new PLTableCell (new PLText (sLongText, r10)),
                              new PLTableCell (new PLText (sLongText, r10))).setID ("row" + i);
    }
    EPLTableGridType.FULL.applyGridToTable (aTable, new BorderStyleSpec (PLColor.RED));
    aPS1.addElement (aTable);

    aPS1.addElement (new PLText ("Last line", r10).setID ("last-line"));

    final PageLayoutPDF aPageLayout = new PageLayoutPDF ().setCompressPDF (false);
    aPageLayout.addPageSet (aPS1);
    PDFTestComparer.renderAndCompare (aPageLayout, new File ("pdf/pltable/different-width-types.pdf"));
  }

  @Test
  public void testDifferentColWidthTypesNotFullWidth () throws PDFCreationException
  {
    final FontSpec r10 = new FontSpec (PreloadFont.REGULAR, 10);
    final PLPageSet aPS1 = new PLPageSet (PDRectangle.A4);

    aPS1.addElement (new PLText ("First line", r10).setID ("first-line"));

    final String sLongText = "Line 1\n  Line 2\nLine 3\n  Line 4\nLine 5";

    // Start table
    final PLTable aTable = new PLTable (WidthSpec.abs (100), WidthSpec.perc (25), WidthSpec.perc (25)).setID ("table");
    aTable.addAndReturnRow (new PLTableCell (new PLText ("100f", r10)),
                            new PLTableCell (new PLText ("25%", r10)),
                            new PLTableCell (new PLText ("25%", r10))).setFillColor (PLColor.GREEN).setID ("headerrow");
    for (int i = 0; i < 12; ++i)
    {
      aTable.addAndReturnRow (new PLTableCell (new PLText (sLongText, r10)),
                              new PLTableCell (new PLText (sLongText, r10)),
                              new PLTableCell (new PLText (sLongText, r10))).setID ("row" + i);
    }
    EPLTableGridType.FULL.applyGridToTable (aTable, new BorderStyleSpec (PLColor.RED));
    aPS1.addElement (aTable);

    aPS1.addElement (new PLText ("Last line", r10).setID ("last-line"));

    final PageLayoutPDF aPageLayout = new PageLayoutPDF ().setCompressPDF (false);
    aPageLayout.addPageSet (aPS1);
    PDFTestComparer.renderAndCompare (aPageLayout, new File ("pdf/pltable/different-width-types-not-full-width.pdf"));
  }

  @Test
  public void testDifferentColWidthTypesTooWide () throws PDFCreationException
  {
    final FontSpec r10 = new FontSpec (PreloadFont.REGULAR, 10);
    final PLPageSet aPS1 = new PLPageSet (PDRectangle.A4);

    aPS1.addElement (new PLText ("First line", r10).setID ("first-line"));

    final String sLongText = "Line 1\n  Line 2\nLine 3\n  Line 4\nLine 5";

    // Start table
    final PLTable aTable = new PLTable (WidthSpec.abs (100), WidthSpec.perc (50), WidthSpec.perc (50)).setID ("table");
    aTable.addAndReturnRow (new PLTableCell (new PLText ("100f", r10)),
                            new PLTableCell (new PLText ("50%", r10)),
                            new PLTableCell (new PLText ("50%", r10))).setFillColor (PLColor.GREEN).setID ("headerrow");
    for (int i = 0; i < 12; ++i)
    {
      aTable.addAndReturnRow (new PLTableCell (new PLText (sLongText, r10)),
                              new PLTableCell (new PLText (sLongText, r10)),
                              new PLTableCell (new PLText (sLongText, r10))).setID ("row" + i);
    }
    EPLTableGridType.FULL.applyGridToTable (aTable, new BorderStyleSpec (PLColor.RED));
    aPS1.addElement (aTable);

    aPS1.addElement (new PLText ("Last line", r10).setID ("last-line"));

    final PageLayoutPDF aPageLayout = new PageLayoutPDF ().setCompressPDF (false);
    aPageLayout.addPageSet (aPS1);
    PDFTestComparer.renderAndCompare (aPageLayout, new File ("pdf/pltable/different-width-types-too-wide.pdf"));
  }

  @Test
  public void testWithImage () throws PDFCreationException, IOException
  {
    final FontSpec r10 = new FontSpec (PreloadFont.REGULAR, 10);
    final PLPageSet aPS1 = new PLPageSet (PDRectangle.A4);

    // Source image has 33x33 pixels
    final BufferedImage aImg = ImageIO.read (new FileSystemResource ("src/test/resources/images/test1.jpg").getInputStream ());
    assertNotNull (aImg);

    // Start table
    final PLTable aTable = PLTable.createWithEvenlySizedColumns (3);
    for (int i = 0; i < 12; ++i)
    {
      // Scale image
      final PLImage aPLImage = new PLImage (aImg, 20 + i * 3, 20 + i * 3);
      final PLHBox aImageAndText = new PLHBox ();
      aImageAndText.addColumn (new PLTableCell (aPLImage), WidthSpec.abs (aPLImage.getImageWidth () + 5));
      aImageAndText.addColumn (new PLText ("This is a text", r10), WidthSpec.star ());

      aTable.addRow (i % 3 == 0 ? new PLTableCell (aPLImage) : PLTableCell.createEmptyCell (),
                     i % 3 == 1 ? new PLTableCell (aImageAndText) : PLTableCell.createEmptyCell (),
                     i % 3 == 2 ? new PLTableCell (aPLImage) : PLTableCell.createEmptyCell ());
    }
    EPLTableGridType.FULL_NO_BORDER.applyGridToTable (aTable, new BorderStyleSpec (PLColor.RED));
    aPS1.addElement (aTable);

    final PageLayoutPDF aPageLayout = new PageLayoutPDF ().setCompressPDF (false);
    aPageLayout.addPageSet (aPS1);
    PDFTestComparer.renderAndCompare (aPageLayout, new File ("pdf/pltable/table-with-images.pdf"));
  }

  @Test
  public void testColumnWidthStar () throws PDFCreationException
  {
    final FontSpec r10 = new FontSpec (PreloadFont.REGULAR, 10);
    final PLPageSet aPS1 = new PLPageSet (PDRectangle.A4);

    aPS1.addElement (new PLText ("First line", r10).setID ("first-line"));

    final String sShortText = "Dummy";
    final String sLongText = "This is a cell with a lot more text in it";

    // Outer table
    final PLTable aOuterTable = new PLTable (WidthSpec.star (), WidthSpec.star ());
    for (int i = 0; i < 20; ++i)
    {
      aOuterTable.addRow (new PLTableCell (new PLText (sShortText, r10)),
                          new PLTableCell (new PLText (sLongText, r10)));
    }
    EPLTableGridType.FULL.applyGridToTable (aOuterTable, new BorderStyleSpec (PLColor.RED));
    aPS1.addElement (aOuterTable);

    aPS1.addElement (new PLText ("Last line", r10).setID ("last-line"));

    final PageLayoutPDF aPageLayout = new PageLayoutPDF ().setCompressPDF (false);
    aPageLayout.addPageSet (aPS1);
    PDFTestComparer.renderAndCompare (aPageLayout, new File ("pdf/pltable/column-width-star.pdf"));
  }

  @Test
  public void testIssue21 () throws PDFCreationException
  {
    final FontSpec r10 = new FontSpec (PreloadFont.REGULAR, 10);
    final PLPageSet aPS1 = new PLPageSet (PDRectangle.A4);

    aPS1.addElement (new PLText ("First line", r10).setID ("first-line"));

    final String sLongText = "Line 1\n  Line 2\nLine 3\n  Line 4\nLine 5";
    final String sShortText = "Dummy";

    // Outer table
    final PLTable aOuterTable = new PLTable (WidthSpec.perc (25), WidthSpec.star ()).setID ("outer-table");
    for (int i = 0; i < 25; ++i)
    {
      final PLTable aInnerTable = new PLTable (WidthSpec.perc (30), WidthSpec.perc (70)).setID ("inner-table-" + i);
      for (int j = 0; j < 4; ++j)
        aInnerTable.addAndReturnRow (new PLTableCell (new PLText (sShortText, r10)),
                                     new PLTableCell (new PLText (sShortText, r10))).setID ("inner-row" + j);
      EPLTableGridType.FULL.applyGridToTable (aInnerTable, new BorderStyleSpec (PLColor.GREEN));

      aOuterTable.addAndReturnRow (new PLTableCell (new PLText (sLongText, r10)).setPadding (5),
                                   new PLTableCell (aInnerTable)).setID ("outer-row" + i);
    }
    EPLTableGridType.FULL.applyGridToTable (aOuterTable, new BorderStyleSpec (PLColor.RED));
    aPS1.addElement (aOuterTable);

    aPS1.addElement (new PLText ("Last line", r10).setID ("last-line"));

    final PageLayoutPDF aPageLayout = new PageLayoutPDF ().setCompressPDF (false);
    aPageLayout.addPageSet (aPS1);
    PDFTestComparer.renderAndCompare (aPageLayout, new File ("pdf/pltable/issue21.pdf"));
  }

  @Test
  public void testIssue21_BoxWithPadding () throws PDFCreationException
  {
    final FontSpec r10 = new FontSpec (PreloadFont.REGULAR, 10);
    final PLPageSet aPS1 = new PLPageSet (PDRectangle.A4);

    aPS1.addElement (new PLText ("First line", r10).setID ("first-line"));

    final String sLongText = "Line 1\n  Line 2\nLine 3\n  Line 4\nLine 5";
    final String sShortText = "Dummy";

    // Outer table
    final PLTable aOuterTable = new PLTable (WidthSpec.perc (25), WidthSpec.star ()).setID ("outer-table");
    for (int i = 0; i < 25; ++i)
    {
      final PLTable aInnerTable = new PLTable (WidthSpec.perc (30), WidthSpec.perc (70)).setID ("inner-table-" + i);
      for (int j = 0; j < 4; ++j)
        aInnerTable.addAndReturnRow (new PLTableCell (new PLText (sShortText, r10)),
                                     new PLTableCell (new PLText (sShortText, r10))).setID ("inner-row" + j);
      EPLTableGridType.FULL.applyGridToTable (aInnerTable, new BorderStyleSpec (PLColor.GREEN));

      // Place text in box, and add padding to box instead of the table
      aOuterTable.addAndReturnRow (new PLTableCell (new PLBox (new PLText (sLongText, r10)).setPadding (5)),
                                   new PLTableCell (aInnerTable)).setID ("row" + i);
    }
    EPLTableGridType.FULL.applyGridToTable (aOuterTable, new BorderStyleSpec (PLColor.RED));
    aPS1.addElement (aOuterTable);

    aPS1.addElement (new PLText ("Last line", r10).setID ("last-line"));

    final PageLayoutPDF aPageLayout = new PageLayoutPDF ().setCompressPDF (false);
    aPageLayout.addPageSet (aPS1);
    PDFTestComparer.renderAndCompare (aPageLayout, new File ("pdf/pltable/issue21a.pdf"));
  }

  @Test
  public void testIssue30_NonSplittableRows () throws PDFCreationException
  {
    final FontSpec r10 = new FontSpec (PreloadFont.REGULAR, 10);
    final PLPageSet aPS1 = new PLPageSet (PDRectangle.A4);

    aPS1.addElement (new PLText ("First line (not splittable)", r10).setID ("first-line"));

    final String sShortText = "Dummy";
    final String sLongText = "Line 1\n  Line 2\nLine 3\n  Line 4\nLine 5\n  Line 6\nLine 7\n  Line 8";

    // Table with atomic rows
    {
      final PLTable aTable = PLTable.createWithEvenlySizedColumns (3).setID ("table1");
      for (int i = 0; i < 15; ++i)
      {
        final boolean bVertSplit = false;
        aTable.addAndReturnRow (new PLTableCell (new PLBox (new PLText (sLongText, r10)).setVertSplittable (
                                                                                                            bVertSplit)),
                                new PLTableCell (new PLText (sShortText, r10).setVertSplittable (bVertSplit)),
                                new PLTableCell (new PLText (sShortText, r10).setVertSplittable (bVertSplit)))
              .setID ("row" + i);
      }
      EPLTableGridType.FULL.applyGridToTable (aTable, new BorderStyleSpec (PLColor.RED));
      aPS1.addElement (aTable);
    }

    aPS1.addElement (new PLText ("In-Between line", r10).setID ("inbetween-line"));

    // Table with non-atomic rows
    {
      final PLTable aTable = PLTable.createWithEvenlySizedColumns (3).setID ("table2");
      for (int i = 0; i < 15; ++i)
      {
        final boolean bVertSplit = true;
        aTable.addAndReturnRow (new PLTableCell (new PLBox (new PLText (sLongText, r10)).setVertSplittable (
                                                                                                            bVertSplit)),
                                new PLTableCell (new PLText (sShortText, r10).setVertSplittable (bVertSplit)),
                                new PLTableCell (new PLText (sShortText, r10).setVertSplittable (bVertSplit)))
              .setID ("row2" + i);
      }
      EPLTableGridType.FULL.applyGridToTable (aTable, new BorderStyleSpec (PLColor.RED));
      aPS1.addElement (aTable);
    }

    aPS1.addElement (new PLText ("Last line", r10).setID ("last-line"));

    final PageLayoutPDF aPageLayout = new PageLayoutPDF ().setCompressPDF (false);
    aPageLayout.addPageSet (aPS1);
    PDFTestComparer.renderAndCompare (aPageLayout, new File ("pdf/pltable/issue30.pdf"));
  }
}
