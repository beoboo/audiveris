//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                         R e s i d u a l C l e f B u i l d e r T e s t                          //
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
package org.audiveris.omr.sheet.clef;

import org.audiveris.omr.sig.inter.BeamInter;
import org.audiveris.omr.sig.inter.Inter;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

import java.awt.Rectangle;
import java.awt.geom.Line2D;
import java.util.List;

/**
 * Class <code>ResidualClefBuilderTest</code> checks that the remains of a beamed group are not
 * taken for a clef.
 */
public class ResidualClefBuilderTest
{
    //~ Static fields/initializers -----------------------------------------------------------------

    /** Seen on a poor scan, between the heads and the beams of three sixteenths. */
    private static final Rectangle BOX = new Rectangle(641, 1623, 58, 69);

    //~ Methods ------------------------------------------------------------------------------------

    @Test
    public void testBeamAcross ()
    {
        assertTrue(check(beam(667, 1680, 704, 1659)));
        assertTrue(check(beam(600, 1650, 750, 1650)));
        assertTrue("Second beam", check(beam(600, 1500, 750, 1500), beam(600, 1650, 750, 1650)));
    }

    @Test
    public void testBeamAway ()
    {
        assertFalse(check());
        assertFalse("Above", check(beam(600, 1600, 750, 1600)));
        assertFalse("Below", check(beam(600, 1720, 750, 1700)));
        assertFalse("Next", check(beam(720, 1680, 800, 1680)));
    }

    @Test
    public void testBeamTouchingSide ()
    {
        assertFalse(check(beam(560, 1650, 645, 1650)));
        assertFalse(check(beam(600, 1628, 750, 1628)));
    }

    private static Inter beam (int x1,
                               int y1,
                               int x2,
                               int y2)
    {
        return new BeamInter(0.8, new Line2D.Double(x1, y1, x2, y2), 6);
    }

    private static boolean check (Inter... beams)
    {
        return ResidualClefBuilder.isCrossedByBeam(BOX, List.of(beams));
    }
}
