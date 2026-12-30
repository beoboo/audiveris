//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                  F a l s e H o o k s T e s t                                   //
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

import static org.audiveris.omr.sheet.beam.FalseHooks.isApart;
import static org.audiveris.omr.sheet.beam.FalseHooks.isBeyond;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Class <code>FalseHooksTest</code> checks how a beam hook is told from a part of another sign.
 * <p>
 * All figures were measured on scans, in interlines.
 */
public class FalseHooksTest
{
    //~ Methods ------------------------------------------------------------------------------------

    /** Another sign between the heads and the beam: distance to the beam, white gap. */
    @Test
    public void testApart ()
    {
        assertTrue("Flat", isApart(1.25, 0.75));
        assertTrue("Bass clef", isApart(1.80, 1.04));
        assertTrue("Slur", isApart(1.69, 1.06));
        assertTrue("Note head", isApart(2.28, 1.40));
        assertTrue("Fingering", isApart(1.40, 0.65));
    }

    /** A true hook: distance to the beam, white gap. */
    @Test
    public void testNextToBeam ()
    {
        assertFalse("Usual hook", isApart(0.80, 0.25));
        assertFalse("Widest stack", isApart(1.20, 0.52));
        assertFalse("Thick beams", isApart(1.26, 0.52));
        assertFalse("Thin beams", isApart(1.01, 0.63));
    }

    /** A digit printed next to the beam: length, ink past the free end. */
    @Test
    public void testBeyond ()
    {
        assertTrue("Fingering", isBeyond(0.94, 0.0));
        assertTrue("Large fingering", isBeyond(1.36, 0.0));
        assertTrue("Triplet", isBeyond(0.77, 0.0));
        assertTrue("Close digits", isBeyond(1.07, 0.43));
    }

    /** The visible part of a true outer beam: length, ink past the free end. */
    @Test
    public void testOuterBeam ()
    {
        assertFalse("Piece of a beam", isBeyond(1.00, 1.0));
        assertFalse("Short beam", isBeyond(1.53, 0.0));
        assertFalse("Long beam", isBeyond(5.22, 0.0));
    }
}
