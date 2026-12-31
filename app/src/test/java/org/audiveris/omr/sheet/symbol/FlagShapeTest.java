//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                   F l a g S h a p e T e s t                                    //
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

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Unit tests for {@link FlagShape}, with flags found in Schumann op. 68 no. 2.
 */
public class FlagShapeTest
{
    //~ Static fields/initializers -----------------------------------------------------------------

    private static final double INTERLINE = 20;

    /** A flag cut in two by the removal of a staff line. */
    private static final String[] CUT = {
            "#.................",
            "##................",
            "###...............",
            "###...............",
            "###...............",
            "###...............",
            "###...............",
            "###...............",
            "###....###........",
            "###....###........",
            "###....###........",
            ".......###........",
            ".......###........",
            "......####........",
            ".......####.......",
            ".......#####......",
            "........####......",
            ".........####.....",
            "..........###.....",
            "...........##.....",
            "...........###....",
            "...........###....",
            "............###...",
            "............###...",
            "............###...",
            "............####..",
            "............####..",
            "............#####.",
            "............#####.",
            "............#####.",
            "..............###.",
            "..............###.",
            "..............###.",
            "..............###.",
            "...............###",
            "...............###",
            "...............###",
            "...............###",
            "..............####",
            "..............###.",
            "..............###.",
            "..............###.",
            "..............###.",
            "..............###.",
            ".............####.",
            "...........######.",
            "...........######.",
            "...........######.",
            "...........####...",
            "...........####...",
            "...........###....",
            "..........####....",
            "..........####....",
            "...........##....." };

    /** The flag of a stem down. */
    private static final String[] DOWN = {
            "..................##.",
            "................####.",
            ".................###.",
            "..................##.",
            "..................###",
            "..................###",
            "..................###",
            "..................###",
            "..................###",
            "...................##",
            "...................##",
            "...................##",
            "...................##",
            "...................##",
            "...................##",
            "..................###",
            "..................###",
            "..................###",
            "..................###",
            ".................###.",
            ".................###.",
            ".................###.",
            "................###..",
            ".............######..",
            ".............######..",
            ".............######..",
            ".............######..",
            ".............#####...",
            ".............###.....",
            "............####.....",
            "...........#####.....",
            "..........#####......",
            ".........#####.......",
            "........#####........",
            "......#######........",
            ".....#######.........",
            "....#######..........",
            "..#########..........",
            "##########...........",
            "#########............",
            "#######..............",
            "######...............",
            "######...............",
            "######...............",
            "######...............",
            "######...............",
            "###..................",
            "##...................",
            "##...................",
            "#....................",
            "#...................." };

    //~ Methods ------------------------------------------------------------------------------------

    /** The flag is recognized, although it is cut. */
    @Test
    public void testCutFlag ()
    {
        assertTrue(FlagShape.isSingleFlag(pixels(CUT), true, INTERLINE));
        assertFalse(FlagShape.isSingleFlag(pixels(CUT), false, INTERLINE));
    }

    /** The direction of the stem matters. */
    @Test
    public void testFlagDown ()
    {
        assertTrue(FlagShape.isSingleFlag(pixels(DOWN), false, INTERLINE));
        assertFalse(FlagShape.isSingleFlag(pixels(DOWN), true, INTERLINE));
    }

    /** A flag of another size, or no flag at all. */
    @Test
    public void testOtherShapes ()
    {
        assertFalse(FlagShape.isSingleFlag(pixels(CUT), true, INTERLINE / 2));
        assertFalse(FlagShape.isSingleFlag(pixels(CUT), true, INTERLINE * 2));

        // A solid block
        final boolean[][] block = new boolean[54][18];

        for (boolean[] row : block) {
            java.util.Arrays.fill(row, true);
        }

        assertFalse(FlagShape.isSingleFlag(block, true, INTERLINE));
        assertFalse(FlagShape.isSingleFlag(new boolean[54][18], true, INTERLINE));
    }

    /** Convert a drawing to pixels. */
    static boolean[][] pixels (String[] drawing)
    {
        final boolean[][] rows = new boolean[drawing.length][];

        for (int y = 0; y < rows.length; y++) {
            rows[y] = new boolean[drawing[y].length()];

            for (int x = 0; x < rows[y].length; x++) {
                rows[y][x] = drawing[y].charAt(x) == '#';
            }
        }

        return rows;
    }
}
