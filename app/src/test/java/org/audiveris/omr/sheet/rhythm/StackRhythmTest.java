//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                 S t a c k R h y t h m T e s t                                  //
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

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Unit tests for the rule by which {@link StackRhythm} gives a measure a second reading with
 * implicit tuplets, while the implicit tuplets switch is off.
 */
public class StackRhythmTest
{
    //~ Methods ------------------------------------------------------------------------------------

    /** A measure that adds up is never read again. */
    @Test
    public void testMayContinueTuplets_correctMeasure ()
    {
        assertFalse(StackRhythm.mayContinueTuplets(true, false, true, true));
    }

    /** With the switch on, the first reading already looked for implicit tuplets. */
    @Test
    public void testMayContinueTuplets_switchOn ()
    {
        assertFalse(StackRhythm.mayContinueTuplets(false, true, true, true));
    }

    /** A wrong measure with no tuplet in it or just before it is left as it is. */
    @Test
    public void testMayContinueTuplets_noTupletAround ()
    {
        assertFalse(StackRhythm.mayContinueTuplets(false, false, false, false));
    }

    /** A wrong measure with a printed sign on its first groups only. */
    @Test
    public void testMayContinueTuplets_signInMeasure ()
    {
        assertTrue(StackRhythm.mayContinueTuplets(false, false, true, false));
    }

    /** A wrong measure with no sign at all, right after a measure of tuplets. */
    @Test
    public void testMayContinueTuplets_afterTuplets ()
    {
        assertTrue(StackRhythm.mayContinueTuplets(false, false, false, true));
    }
}
