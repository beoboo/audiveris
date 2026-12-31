//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                   D o t F a c t o r y T e s t                                  //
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
package org.audiveris.omr.sheet.symbol;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;

/**
 * Unit tests for the order in which {@link DotFactory} browses its dot candidates.
 */
public class DotFactoryTest
{
    //~ Static fields/initializers -----------------------------------------------------------------

    /** Maximum abscissa shift within a column: a quarter of an interline of 20 pixels. */
    private static final int MAX_DX = 5;

    //~ Methods ------------------------------------------------------------------------------------

    /** The two dots of a dotted interval come upper dot first, whatever the order in input. */
    @Test
    public void testDotsOfChordTopDown ()
    {
        final Rectangle upper = dot(923, 121);
        final Rectangle lower = dot(923, 144);

        assertEquals(Arrays.asList(upper, lower), sorted(upper, lower));
        assertEquals(Arrays.asList(upper, lower), sorted(lower, upper));
    }

    /** In a scan, the dots of a chord are not aligned to the pixel. */
    @Test
    public void testDotsOfChordNotAligned ()
    {
        final Rectangle top = dot(502, 100);
        final Rectangle mid = dot(500, 120);
        final Rectangle low = dot(504, 140);
        final List<Rectangle> expected = Arrays.asList(top, mid, low);

        assertEquals(expected, sorted(low, mid, top));
        assertEquals(expected, sorted(mid, top, low));
        assertEquals(expected, sorted(top, low, mid));
    }

    /** Columns come from left to right, even when a later column is higher on the sheet. */
    @Test
    public void testColumnsLeftToRight ()
    {
        final Rectangle a1 = dot(300, 200);
        final Rectangle a2 = dot(301, 223);
        final Rectangle b1 = dot(400, 50);
        final Rectangle c1 = dot(520, 210);
        final Rectangle c2 = dot(519, 233);

        assertEquals(Arrays.asList(a1, a2, b1, c1, c2), sorted(c2, b1, a2, c1, a1));
    }

    /** A column does not chain: a dot too far from the column start begins another column. */
    @Test
    public void testColumnDoesNotChain ()
    {
        final Rectangle a = dot(100, 300);
        final Rectangle b = dot(104, 200);
        final Rectangle c = dot(108, 100);

        // a and b share a column, c (8 pixels from a) starts the next one
        assertEquals(Arrays.asList(b, a, c), sorted(c, b, a));
    }

    /** The dot of a head on ledger, printed at the height of the ledger but clear of it. */
    @Test
    public void testDotBesideLedger ()
    {
        final Rectangle ledger = new Rectangle(1325, 2966, 39, 6);

        assertTrue(DotFactory.isBesideLedger(new Rectangle(1377, 2962, 8, 8), ledger, 4.75));
        assertFalse(DotFactory.isBesideLedger(new Rectangle(1366, 2962, 8, 8), ledger, 4.75));
        assertFalse(DotFactory.isBesideLedger(new Rectangle(1340, 2962, 8, 8), ledger, 4.75));
        assertFalse(DotFactory.isBesideLedger(new Rectangle(1305, 2962, 8, 8), ledger, 4.75));
    }

    /** The second dot of a double dot, at the same height, stays after the first one. */
    @Test
    public void testDoubleDot ()
    {
        final Rectangle first = dot(700, 150);
        final Rectangle second = dot(716, 150);

        assertEquals(Arrays.asList(first, second), sorted(second, first));
    }

    /** The order never depends on the order in input. */
    @Test
    public void testIndependentOfInputOrder ()
    {
        final List<Rectangle> dots = new ArrayList<>();

        for (int col = 0; col < 6; col++) {
            for (int row = 0; row < 4; row++) {
                dots.add(dot(200 + (col * 90) + ((row * 3) % 5), 100 + (row * 23)));
            }
        }

        final List<Rectangle> expected = DotFactory.sortedByColumn(
                dots,
                Function.identity(),
                MAX_DX);

        for (int i = 0; i < 20; i++) {
            Collections.shuffle(dots, new java.util.Random(i));
            assertEquals(expected, DotFactory.sortedByColumn(dots, Function.identity(), MAX_DX));
        }
    }

    /** No dot, one dot. */
    @Test
    public void testTrivialCases ()
    {
        assertEquals(Collections.emptyList(), sorted());

        final Rectangle single = dot(10, 10);
        assertEquals(Arrays.asList(single), sorted(single));
    }

    /** The upper edge of a ledger, left over at the tip of a head, is no dot. */
    @Test
    public void testLedgerEdge ()
    {
        final Rectangle ledger = new Rectangle(1386, 2184, 35, 5);

        assertTrue(DotFactory.isLedgerEdge(new Rectangle(1413, 2180, 5, 4), ledger, 6));
        assertTrue(DotFactory.isLedgerEdge(new Rectangle(1413, 2189, 5, 4), ledger, 6));

        // In the space above the ledger, or after its end
        assertFalse(DotFactory.isLedgerEdge(new Rectangle(1413, 2176, 5, 5), ledger, 6));
        assertFalse(DotFactory.isLedgerEdge(new Rectangle(1424, 2181, 5, 5), ledger, 6));

        // A true dot which touches the end of a worn ledger
        assertFalse(DotFactory.isLedgerEdge(new Rectangle(1412, 2175, 9, 10), ledger, 6));
    }

    private static Rectangle dot (int x,
                                  int y)
    {
        return new Rectangle(x, y, 10, 10);
    }

    private static List<Rectangle> sorted (Rectangle... dots)
    {
        return DotFactory.sortedByColumn(Arrays.asList(dots), Function.identity(), MAX_DX);
    }
}
