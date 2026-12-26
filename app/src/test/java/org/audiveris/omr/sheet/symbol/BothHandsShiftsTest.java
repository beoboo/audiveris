//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                              B o t h H a n d s S h i f t s T e s t                             //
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

import java.awt.Rectangle;
import java.util.List;

/**
 * Class <code>BothHandsShiftsTest</code> checks how an octave shift is found to apply to both hands.
 */
public class BothHandsShiftsTest
{
    //~ Methods ------------------------------------------------------------------------------------

    /** The words, in some languages, alone or not. */
    @Test
    public void testBothHands ()
    {
        for (String text : List.of(
                "both hands",
                "Both hands 8va",
                "(both hands)",
                "beide Hände",
                "les deux mains",
                "le due mani",
                "ambas manos")) {
            assertTrue(text, BothHandsShifts.isBothHands(text));
        }

        for (String text : List.of("left hand", "hands", "both", "mano destra", "12 mains", "")) {
            assertFalse(text, BothHandsShifts.isBothHands(text));
        }
    }

    /** The words are printed right above, right below or right after the number. */
    @Test
    public void testNextTo ()
    {
        final Rectangle number = new Rectangle(1683, 1066, 27, 40);

        assertTrue(next(new Rectangle(1692, 1021, 238, 38), number));
        assertTrue(next(new Rectangle(1692, 1115, 238, 38), number));
        assertTrue(next(new Rectangle(1770, 1070, 238, 38), number));

        assertFalse(next(new Rectangle(1692, 960, 238, 38), number)); // Too high
        assertFalse(next(new Rectangle(1900, 1021, 238, 38), number)); // Too far on right
        assertFalse(next(new Rectangle(1300, 1021, 238, 38), number)); // Too far on left
    }

    private static boolean next (Rectangle words,
                                 Rectangle number)
    {
        return BothHandsShifts.isNextTo(words, number, 100, 38);
    }
}
