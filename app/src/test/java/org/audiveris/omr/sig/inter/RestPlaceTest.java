//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                   R e s t P l a c e T e s t                                    //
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

import java.util.List;

/**
 * Class <code>RestPlaceTest</code> checks how a "7" far from the staff is told from an eighth rest.
 */
public class RestPlaceTest
{
    //~ Methods ------------------------------------------------------------------------------------

    /** Places met on real pages. */
    @Test
    public void testBeyond ()
    {
        assertTrue("7 of a chord symbol", beyond(-10.7, 1.0, 3.0, -2.0));
        assertTrue("Same, no note at all", beyond(-14.5));
        assertTrue("Digit below a beam", beyond(10.8, 5.0));

        assertFalse("Within staff", beyond(0.5));
        assertFalse("Above the staff", beyond(-8.5));
        assertFalse("Next to notes on ledger lines", beyond(-11.1, -8.0, 2.0));
        assertFalse("Next to notes of the other staff", beyond(9.8, 13.0));
        assertFalse("Notes further away", beyond(11.0, 14.0));
    }

    private static boolean beyond (double pitch,
                                   Double... notes)
    {
        return RestInter.isBeyond(pitch, 4, List.of(notes), 5.2);
    }
}
