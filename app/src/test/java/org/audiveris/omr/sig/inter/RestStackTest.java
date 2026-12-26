//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                   R e s t S t a c k T e s t                                    //
//                                                                                                //
//------------------------------------------------------------------------------------------------//
// <editor-fold defaultstate="collapsed" desc="hdr">
//
//  Copyright © Audiveris 2026. All rights reserved.
//
//  This program is free software: you can redistribute it and/or modify it under the terms of the
//  GNU Affero General Public License as published by the Free Software Foundation, either version
//  3 of the License, or (at your option) any later version.
//
//  This program is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY;
//  without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
//  See the GNU Affero General Public License for more details.
//
//  You should have received a copy of the GNU Affero General Public License along with this
//  program.  If not, see <http://www.gnu.org/licenses/>.
//------------------------------------------------------------------------------------------------//
// </editor-fold>
package org.audiveris.omr.sig.inter;

import org.audiveris.omr.glyph.Shape;
import org.audiveris.omr.run.Orientation;
import org.audiveris.omr.run.Run;
import org.audiveris.omr.run.RunTable;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Class <code>RestStackTest</code> checks how the pieces of a glyph taken for a rest are found.
 */
public class RestStackTest
{
    //~ Methods ------------------------------------------------------------------------------------

    /** One piece, in the two orientations of a run table. */
    @Test
    public void testOnePiece ()
    {
        for (Orientation orientation : Orientation.values()) {
            assertEquals(0, RestInter.maxVerticalGap(rows(orientation, "XXX", "X..", "..X")));
        }
    }

    /** Several pieces: the largest gap is reported. */
    @Test
    public void testPieces ()
    {
        for (Orientation orientation : Orientation.values()) {
            assertEquals(
                    3,
                    RestInter.maxVerticalGap(
                            rows(orientation, "XX", "..", ".X", "..", "..", "..", "X.")));
        }
    }

    /** Gaps met on real pages, in interlines. */
    @Test
    public void testLargeGap ()
    {
        assertTrue("3 over 1", RestInter.isLargeGap(0.75, Shape.QUARTER_REST, false));
        assertTrue("5 over 4", RestInter.isLargeGap(0.19, Shape.QUARTER_REST, false));
        assertTrue("1 over 4, on line", RestInter.isLargeGap(0.38, Shape.QUARTER_REST, true));
        assertTrue("2 and top of 4", RestInter.isLargeGap(0.68, Shape.EIGHTH_REST, false));

        assertFalse("Worn stroke", RestInter.isLargeGap(0.20, Shape.EIGHTH_REST, false));
        assertFalse("Worn stroke", RestInter.isLargeGap(0.08, Shape.ONE_16TH_REST, false));
        assertFalse("Removed line", RestInter.isLargeGap(0.28, Shape.QUARTER_REST, true));
        assertFalse("One piece", RestInter.isLargeGap(0, Shape.QUARTER_REST, false));
    }

    /** Blank rows before or after the ink are not gaps. */
    @Test
    public void testBlankEnds ()
    {
        for (Orientation orientation : Orientation.values()) {
            assertEquals(
                    1,
                    RestInter.maxVerticalGap(rows(orientation, "..", "..", "X.", "..", "X.", "..")));
        }
    }

    private static RunTable rows (Orientation orientation,
                                  String... rows)
    {
        final int width = rows[0].length();
        final RunTable table = new RunTable(orientation, width, rows.length);

        for (int y = 0; y < rows.length; y++) {
            for (int x = 0; x < width; x++) {
                if (rows[y].charAt(x) == 'X') {
                    if (orientation == Orientation.HORIZONTAL) {
                        table.addRun(y, new Run(x, 1));
                    } else {
                        table.addRun(x, new Run(y, 1));
                    }
                }
            }
        }

        return table;
    }
}
