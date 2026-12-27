//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                             M e a s u r e s B u i l d e r T e s t                              //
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
package org.audiveris.omr.sheet;

import static org.audiveris.omr.sheet.SystemInfo.isAtEnd;
import static org.audiveris.omr.util.HorizontalSide.LEFT;
import static org.audiveris.omr.util.HorizontalSide.RIGHT;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * Class <code>SystemInfoTest</code> checks which staves go up to the system ends, when some of them
 * cover just a portion of the system width.
 * <p>
 * Values come from a scanned edition with the small staff of an <i>ossia</i> in some systems.
 */
public class SystemInfoTest
{
    //~ Static fields/initializers -----------------------------------------------------------------

    private static final int MAX_GAP = 80;

    //~ Methods ------------------------------------------------------------------------------------

    /** The small staff starts in the middle of the system. */
    @Test
    public void testLateStaff ()
    {
        final int[] lefts = {1371, 321, 321};
        final int[] rights = {2493, 2491, 2491};

        assertFalse(isAtEnd(lefts[0], lefts, LEFT, MAX_GAP));
        assertTrue(isAtEnd(lefts[1], lefts, LEFT, MAX_GAP));
        assertTrue(isAtEnd(rights[0], rights, RIGHT, MAX_GAP));
    }

    /** The small staff stops at the first barline. */
    @Test
    public void testShortStaff ()
    {
        final int[] lefts = {381, 384, 385};
        final int[] rights = {1237, 2535, 2535};

        assertTrue(isAtEnd(lefts[0], lefts, LEFT, MAX_GAP));
        assertFalse(isAtEnd(rights[0], rights, RIGHT, MAX_GAP));
        assertTrue(isAtEnd(rights[2], rights, RIGHT, MAX_GAP));
    }

    /** Small differences do not matter. */
    @Test
    public void testFullStaves ()
    {
        assertTrue(isAtEnd(345, new int[] {345, 343}, LEFT, MAX_GAP));
        assertTrue(isAtEnd(2514, new int[] {2514, 2517}, RIGHT, MAX_GAP));
    }
}
