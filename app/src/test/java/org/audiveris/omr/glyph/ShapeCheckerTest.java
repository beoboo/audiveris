//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                S h a p e C h e c k e r T e s t                                 //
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
package org.audiveris.omr.glyph;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import ij.process.ByteProcessor;

/**
 * Unit tests for the way {@link ShapeChecker} tells a tuplet 3 from a tuplet 6, and both of them
 * from a letter.
 */
public class ShapeCheckerTest
{
    //~ Methods ------------------------------------------------------------------------------------

    /** The end of "simile" or the middle of "cresc.": the hole is in the upper half. */
    @Test
    public void testTupletDigit_letter ()
    {
        assertNull(
                ShapeChecker.tupletDigit(
                        draw(
                                "......####..",
                                "....###..##.",
                                "...##....##.",
                                "..###....##.",
                                ".###....##..",
                                ".##..####...",
                                "#######.....",
                                "###.........",
                                "###.........",
                                "###......#..",
                                ".###...###..",
                                "..######....")));
    }

    /** The "d" of a "Ped." mark: open on its left side, but with a hole in the lower half. */
    @Test
    public void testTupletDigit_pedal ()
    {
        assertNull(
                ShapeChecker.tupletDigit(
                        draw(
                                "..######....",
                                "....######..",
                                ".......####.",
                                "........####",
                                "......######",
                                "....###..###",
                                "...###...###",
                                "...###...###",
                                "..####...##.",
                                "..#####..##.",
                                "...########.",
                                ".....####...")));
    }

    /** A 6 is closed on its left side, and has its hole in the lower half. */
    @Test
    public void testTupletDigit_six ()
    {
        assertEquals(
                Shape.TUPLET_SIX,
                ShapeChecker.tupletDigit(
                        draw(
                                ".......####.",
                                ".....###..##",
                                "....##......",
                                "...##.......",
                                "..###.......",
                                "..########..",
                                ".####...###.",
                                ".###.....##.",
                                "###......##.",
                                "###.....###.",
                                ".##.....##..",
                                "..#######...")));
    }

    /** A worn 6, with a broken ring, is no letter. */
    @Test
    public void testTupletDigit_sixWithBrokenRing ()
    {
        assertEquals(
                Shape.TUPLET_THREE,
                ShapeChecker.tupletDigit(
                        draw(
                                ".......####.",
                                ".....###..##",
                                "....##......",
                                "...##.......",
                                "..###.......",
                                "..###.####..",
                                ".####...###.",
                                ".###.....##.",
                                "###......##.",
                                "###.....###.",
                                ".##.....##..",
                                "..#..###....")));
    }

    /** A 3 has no hole. */
    @Test
    public void testTupletDigit_three ()
    {
        assertEquals(
                Shape.TUPLET_THREE,
                ShapeChecker.tupletDigit(
                        draw(
                                "....######..",
                                "...##...###.",
                                "........###.",
                                "........##..",
                                ".......##...",
                                "....####....",
                                "......####..",
                                "........###.",
                                "........###.",
                                "##......###.",
                                "###....###..",
                                ".#######....")));
    }

    /** A heavy print may close the upper bowl of a 3: this does not make it a 6. */
    @Test
    public void testTupletDigit_threeWithHole ()
    {
        assertEquals(
                Shape.TUPLET_THREE,
                ShapeChecker.tupletDigit(
                        draw(
                                "....######..",
                                "...###.####.",
                                "...###..###.",
                                "....##..##..",
                                "....#####...",
                                "....####....",
                                "......####..",
                                "........###.",
                                "........###.",
                                "##......###.",
                                "###....###..",
                                ".#######....")));
    }

    /** Draw a glyph, one string per row, with a '#' for each black pixel. */
    private static ByteProcessor draw (String... rows)
    {
        final ByteProcessor buffer = new ByteProcessor(rows[0].length(), rows.length);

        for (int y = 0; y < rows.length; y++) {
            for (int x = 0; x < rows[y].length(); x++) {
                buffer.set(x, y, (rows[y].charAt(x) == '#') ? 0 : 255);
            }
        }

        return buffer;
    }
}
