//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                     R e s t B e a m T e s t                                    //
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
package org.audiveris.omr.sig.inter;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.awt.Rectangle;
import java.awt.geom.Line2D;
import java.util.List;

/**
 * Class <code>RestBeamTest</code> checks that a piece of beam is not taken for a rest.
 */
public class RestBeamTest
{
    //~ Methods ------------------------------------------------------------------------------------

    /** The ink left over by a second beam, right above or right below the one recognized. */
    @Test
    public void testPieceOfBeam ()
    {
        final Inter beam = beam(971, 2394, 1150, 2394);

        assertTrue(check(new Rectangle(985, 2376, 37, 12), beam));
        assertTrue(check(new Rectangle(985, 2401, 37, 12), beam));
        assertTrue("Other beam", check(new Rectangle(985, 2376, 37, 12), beam(1, 1, 9, 9), beam));
    }

    /** A true rest, away from the beam. */
    @Test
    public void testRest ()
    {
        final Inter beam = beam(971, 2394, 1150, 2394);

        assertFalse(check(new Rectangle(985, 2376, 37, 12)));
        assertFalse("Above", check(new Rectangle(985, 2366, 37, 12), beam));
        assertFalse("Below", check(new Rectangle(985, 2411, 37, 12), beam));
        assertFalse("Next", check(new Rectangle(1160, 2388, 37, 12), beam));
    }

    private static Inter beam (int x1,
                               int y1,
                               int x2,
                               int y2)
    {
        return new BeamInter(0.8, new Line2D.Double(x1, y1, x2, y2), 12);
    }

    private static boolean check (Rectangle box,
                                  Inter... beams)
    {
        return RestInter.isPieceOfBeam(box, List.of(beams), 2.4);
    }
}
