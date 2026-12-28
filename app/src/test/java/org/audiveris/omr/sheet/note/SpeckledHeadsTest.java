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

import static org.audiveris.omr.sheet.note.SpeckledHeads.isSpeckled;
import static org.audiveris.omr.sheet.note.SpeckledHeads.usualRatio;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

import java.util.List;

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
        assertTrue(isSpeckled(0.21, 0.96, true));
        assertTrue(isSpeckled(0.60, 0.96, true));

        // Half notes sharing their head with a beamed voice
        assertFalse(isSpeckled(0.78, 0.96, true));
        assertFalse(isSpeckled(0.85, 0.96, true));
    }

    @Test
    public void testNoBeam ()
    {
        assertTrue(isSpeckled(0.30, 0.96, false));

        // Half notes, the last ones with holes drawn as slits
        assertFalse(isSpeckled(0.36, 0.79, false));
        assertFalse(isSpeckled(0.49, 0.79, false));
        assertFalse(isSpeckled(0.26, 0.39, false));
    }

    @Test
    public void testUsual ()
    {
        assertEquals(0.95, usualRatio(List.of(0.97, 0.3, 0.95, 0.98, 0.9)), 0.001);
        assertEquals(0.0, usualRatio(List.of(0.0, 0.0, 0.1)), 0.001);
    }
}
