//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                               S p e c k l e d H e a d s T e s t                                //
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
package org.audiveris.omr.sheet.note;

import static org.audiveris.omr.sheet.note.SpeckledHeads.countSpots;
import static org.audiveris.omr.sheet.note.SpeckledHeads.isSpeckled;
import static org.audiveris.omr.sheet.note.SpeckledHeads.usualRatio;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

import java.awt.Point;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Class <code>SpeckledHeadsTest</code> checks when a void head is a black one with specks.
 * The figures are the ones measured on scanned pages.
 */
public class SpeckledHeadsTest
{
    @Test
    public void testBeam ()
    {
        // Specks, in a page where the holes are wide open
        assertTrue(isSpeckled(0.21, 0.96, true, () -> 1));
        assertTrue(isSpeckled(0.60, 0.96, true, () -> 1));

        // Half notes sharing their head with a beamed voice
        assertFalse(isSpeckled(0.78, 0.96, true, () -> 1));
        assertFalse(isSpeckled(0.85, 0.96, true, () -> 1));
    }

    @Test
    public void testNoBeam ()
    {
        // Six specks
        assertTrue(isSpeckled(0.30, 0.96, false, () -> 6));

        // Half notes, the last ones with holes drawn as slits
        assertFalse(isSpeckled(0.36, 0.79, false, () -> 6));
        assertFalse(isSpeckled(0.49, 0.79, false, () -> 6));
        assertFalse(isSpeckled(0.26, 0.39, false, () -> 6));
    }

    @Test
    public void testThickPen ()
    {
        // Half notes with a tiny hole, perhaps cut by a staff line, in a page with larger holes
        assertFalse(isSpeckled(0.20, 0.77, false, () -> 1));
        assertFalse(isSpeckled(0.17, 0.70, false, () -> 3));
        assertFalse(isSpeckled(0.10, 0.66, false, () -> 1));

        // Black heads of the same pages
        assertTrue(isSpeckled(0.00, 0.72, false, () -> 0));
        assertTrue(isSpeckled(0.03, 0.72, false, () -> 1));
    }

    @Test
    public void testSpots ()
    {
        // '#' is white, '|' is a staff line
        final String[] rows = { "..##....", "||||||||", "..##...#", "#....#..", "....#..." };
        final Set<Point> whites = new HashSet<>();
        final Set<Point> lines = new HashSet<>();

        for (int y = 0; y < rows.length; y++) {
            for (int x = 0; x < rows[y].length(); x++) {
                if (rows[y].charAt(x) == '#') {
                    whites.add(new Point(x, y));
                } else if (rows[y].charAt(x) == '|') {
                    lines.add(new Point(x, y));
                }
            }
        }

        // Everything which touches the line is one spot, pixels in diagonal are separate ones
        assertEquals(4, countSpots(whites, lines));
        assertEquals(0, countSpots(Set.of(), lines));
    }

    @Test
    public void testUsual ()
    {
        assertEquals(0.95, usualRatio(List.of(0.97, 0.3, 0.95, 0.98, 0.9)), 0.001);
        assertEquals(0.0, usualRatio(List.of(0.0, 0.0, 0.1)), 0.001);
    }
}
