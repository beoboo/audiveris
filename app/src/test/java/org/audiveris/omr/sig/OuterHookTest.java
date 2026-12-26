//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                    O u t e r H o o k T e s t                                   //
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
package org.audiveris.omr.sig;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Class <code>OuterHookTest</code> checks which beam hooks are refused beyond a full beam.
 */
public class OuterHookTest
{
    //~ Methods ------------------------------------------------------------------------------------

    /** Fingering digits, above the beam of a stem up and below the beam of a stem down. */
    @Test
    public void testFingering ()
    {
        assertTrue(SigReducer.isBeyondBeam(378, 336, 315, 0.462));
        assertTrue(SigReducer.isBeyondBeam(672, 694, 716, 0.506));
    }

    /** The visible part of a true outer beam: the stem goes up to it. */
    @Test
    public void testOuterBeam ()
    {
        assertFalse(SigReducer.isBeyondBeam(2865, 2849, 2837, 0));
        assertFalse(SigReducer.isBeyondBeam(2863, 2834, 2833.9, 0.076));
    }

    /** A true hook, between the full beam and the heads, or with no full beam beyond the stem. */
    @Test
    public void testInnerHook ()
    {
        assertFalse(SigReducer.isBeyondBeam(378, 336, 352, 0.2));
        assertFalse(SigReducer.isBeyondBeam(378, 400, 315, 0.462));
    }
}
