//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                              T u p l e t s B u i l d e r T e s t                               //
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
package org.audiveris.omr.sheet.rhythm;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.awt.Rectangle;
import java.util.Arrays;
import java.util.List;

/**
 * Unit tests for the vertical gap that {@link TupletsBuilder} measures between a tuplet sign
 * and its chords: a number with no bracket is accepted only close to them.
 */
public class TupletsBuilderTest
{
    //~ Static fields/initializers -----------------------------------------------------------------

    /** Three beamed chords, stems up: each box goes from its stem end down to its head. */
    private static final List<Rectangle> CHORDS = Arrays.asList(
            new Rectangle(1834, 2641, 25, 92),
            new Rectangle(1875, 2645, 25, 88),
            new Rectangle(1917, 2649, 25, 84));

    //~ Methods ------------------------------------------------------------------------------------

    /** A number just above the beam: the gap is counted to the closest chord. */
    @Test
    public void testVerticalGap_signAbove ()
    {
        assertEquals(5, TupletsBuilder.verticalGap(new Rectangle(1880, 2614, 17, 22), CHORDS));
    }

    /** A number just below the heads. */
    @Test
    public void testVerticalGap_signBelow ()
    {
        assertEquals(7, TupletsBuilder.verticalGap(new Rectangle(1880, 2740, 17, 22), CHORDS));
    }

    /** A number that overlaps a chord vertically has no gap. */
    @Test
    public void testVerticalGap_overlap ()
    {
        assertEquals(0, TupletsBuilder.verticalGap(new Rectangle(1880, 2630, 17, 22), CHORDS));
    }

    /** A letter of a word between the staves, far above the beam. */
    @Test
    public void testVerticalGap_farAbove ()
    {
        assertEquals(65, TupletsBuilder.verticalGap(new Rectangle(1896, 2554, 18, 22), CHORDS));
    }
}
