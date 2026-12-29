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
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.awt.Rectangle;
import java.util.Arrays;
import java.util.List;

/**
 * Unit tests for the vertical gap that {@link TupletsBuilder} measures between a tuplet sign
 * and its chords: a number with no bracket is accepted only close to them.
 * And for the pieces of a worn sign, which are not to be taken for its neighbors, and the signs
 * read on a word.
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

    /** "cresc." looks like a "ppp", but its "e" is better read, as a tuplet sign. */
    @Test
    public void testIsInWord ()
    {
        final Rectangle letter = new Rectangle(1963, 2067, 23, 25);
        final Rectangle sign = new Rectangle(1915, 2067, 79, 25);

        assertTrue(TupletsBuilder.isInWord(sign, 0.39, letter, 0.49));
        assertFalse("A better sign", TupletsBuilder.isInWord(sign, 0.8, letter, 0.49));
        assertFalse("Another sign nearby", TupletsBuilder.isInWord(
                new Rectangle(2010, 2067, 79, 25),
                0.39,
                letter,
                0.49));
    }

    /** A true "p" is read as a tuplet sign as well, on the same ink. */
    @Test
    public void testIsInWord_sameInk ()
    {
        final Rectangle box = new Rectangle(664, 2406, 34, 33);

        assertFalse(TupletsBuilder.isInWord(box, 0.53, box, 0.62));
    }

    /** The right part of a worn "3" looks like a quarter rest. */
    @Test
    public void testIsPiece ()
    {
        final Rectangle sign = new Rectangle(1768, 2005, 17, 23);

        assertTrue(
                TupletsBuilder.isPiece(new Rectangle(1772, 2005, 13, 23), 0.368, sign, 0.787));
    }

    /** The end of a "Ped." mark may look like a "3". */
    @Test
    public void testIsPiece_pedal ()
    {
        final Rectangle pedal = new Rectangle(1016, 1102, 82, 45);

        assertTrue(
                TupletsBuilder.isPiece(new Rectangle(1059, 1111, 30, 36), 0.517, pedal, 0.753));
    }

    /** A better candidate, or one which goes beyond the sign, is a neighbor. */
    @Test
    public void testIsPiece_neighbor ()
    {
        final Rectangle sign = new Rectangle(1768, 2005, 17, 23);

        assertFalse(
                TupletsBuilder.isPiece(new Rectangle(1772, 2005, 13, 23), 0.79, sign, 0.428));
        assertFalse(
                TupletsBuilder.isPiece(new Rectangle(1772, 2005, 17, 53), 0.368, sign, 0.787));
    }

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
