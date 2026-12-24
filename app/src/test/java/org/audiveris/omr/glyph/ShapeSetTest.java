//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                    S h a p e S e t T e s t                                     //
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
package org.audiveris.omr.glyph;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Unit tests for the image resolution below which {@link ShapeSet} does not have the heads of
 * grace notes looked up.
 */
public class ShapeSetTest
{
    //~ Methods ------------------------------------------------------------------------------------

    /** A 300 DPI image, with an interline of 20 pixels or so, is fine enough. */
    @Test
    public void testIsFineEnoughForGraces_usual ()
    {
        assertTrue(ShapeSet.isFineEnoughForGraces(20, 18));
        assertTrue(ShapeSet.isFineEnoughForGraces(18, 18));
    }

    /** A coarse image, with an interline of 15 pixels, is not: a small head is 12 pixels wide. */
    @Test
    public void testIsFineEnoughForGraces_coarse ()
    {
        assertFalse(ShapeSet.isFineEnoughForGraces(15, 18));
    }
}
