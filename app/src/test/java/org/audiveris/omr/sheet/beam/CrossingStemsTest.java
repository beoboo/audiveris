//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                              C r o s s i n g S t e m s T e s t                                 //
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
package org.audiveris.omr.sheet.beam;

import org.audiveris.omr.sheet.beam.CrossingStems.Alien;
import static org.audiveris.omr.sheet.beam.CrossingStems.findAlien;
import static org.audiveris.omr.sheet.beam.CrossingStems.isStack;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Class <code>CrossingStemsTest</code> checks how the beams of two voices along a stem are told from
 * the beams of a stack.
 * <p>
 * All figures were measured on scans, in interlines: how far the inner beam goes past the outer one,
 * the gap between them, the length of the stem past the inner beam, the longest white part.
 */
public class CrossingStemsTest
{
    //~ Methods ------------------------------------------------------------------------------------

    /** The stem goes through the beam of another voice, up to its own beam. */
    @Test
    public void testCrossed ()
    {
        assertEquals(Alien.INNER, findAlien(false, true, 0.44, 0.79, 1.35, 0.0));
        assertEquals(Alien.INNER, findAlien(false, true, 8.76, 1.46, 2.10, 0.0));
        assertEquals("Worn stem", Alien.INNER, findAlien(false, true, 0.53, 1.53, 1.24, 0.29));
        assertEquals("Same group", Alien.INNER, findAlien(true, true, 0.80, 0.55, 1.19, 0.0));
    }

    /** The stem ends at its own beam, and there is another voice beyond. */
    @Test
    public void testNotReached ()
    {
        assertEquals(Alien.OUTER, findAlien(false, false, 0.70, 0.90, 0.0, 0.90));
        assertEquals(Alien.OUTER, findAlien(false, true, 0.70, 0.80, 0.02, 0.80));
        assertEquals("Same width", Alien.OUTER, findAlien(false, false, -0.61, 0.85, 0.0, 0.83));
        assertEquals("Very close", Alien.OUTER, findAlien(false, false, 1.30, 0.18, 0.0, 0.10));
    }

    /** Two beams of a stack. */
    @Test
    public void testStack ()
    {
        assertEquals("Short beam", Alien.NONE, findAlien(false, false, 0.0, 0.31, 1.0, 0.0));
        assertEquals("Worn stem", Alien.NONE, findAlien(false, true, 0.08, 0.35, 0.0, 0.31));
        assertEquals("Stem up to one beam", Alien.NONE, findAlien(true, true, 0.0, 0.43, 0.0, 0.41));
        assertEquals("Lost beam between", Alien.NONE, findAlien(false, true, -2.06, 1.23, 0.0, 0.29));
        assertEquals("Outer beam in two pieces", Alien.NONE, findAlien(false, true, 3.41, 0.12, 0.7, 0.0));
    }

    /** Two beams with the same ends, though in two groups because of broken stems. */
    @Test
    public void testSameEnds ()
    {
        assertTrue(isStack(0.0, 0.0, 0.45));
        assertTrue(isStack(0.08, -0.20, 0.55));
        assertFalse("Next voice", isStack(0.44, 0.44, 0.69));
        assertFalse("Shorter beam", isStack(0.0, -3.35, 0.35));
        assertFalse("A slur below", isStack(0.10, 0.05, 2.55));
    }
}
