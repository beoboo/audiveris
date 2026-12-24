//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                  B e a m L i n k e r T e s t                                   //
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
package org.audiveris.omr.sheet.stem;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Unit tests for the beam height which, in {@link BeamLinker}, lets a standard beam accept
 * small heads.
 * <p>
 * Values are the ones of an engraved page where standard beams are 12 pixels high and the two
 * beams of a pair of grace sixteenths are 8.7 and 9.2 pixels high.
 */
public class BeamLinkerTest
{
    //~ Static fields/initializers -----------------------------------------------------------------

    /** Standard beam height. */
    private static final double THICKNESS = 12;

    /** Maximum ratio for a cue beam. */
    private static final double MAX_RATIO = 0.85;

    //~ Methods ------------------------------------------------------------------------------------

    /** The thin beams of grace notes accept small heads. */
    @Test
    public void testIsCueHeight_graceBeams ()
    {
        assertTrue(BeamLinker.isCueHeight(8.7, THICKNESS, MAX_RATIO));
        assertTrue(BeamLinker.isCueHeight(9.2, THICKNESS, MAX_RATIO));
    }

    /** A standard beam does not, even when it is a bit thinner than the typical one. */
    @Test
    public void testIsCueHeight_standardBeams ()
    {
        assertFalse(BeamLinker.isCueHeight(12, THICKNESS, MAX_RATIO));
        assertFalse(BeamLinker.isCueHeight(10.5, THICKNESS, MAX_RATIO));
        assertFalse(BeamLinker.isCueHeight(13.4, THICKNESS, MAX_RATIO));
    }
}
