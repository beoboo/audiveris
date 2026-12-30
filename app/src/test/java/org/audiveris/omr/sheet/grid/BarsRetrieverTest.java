//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                               B a r s R e t r i e v e r T e s t                                //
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
package org.audiveris.omr.sheet.grid;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import ij.process.ByteProcessor;

import java.awt.Point;

/**
 * Unit tests for the way {@link BarsRetriever} tells a brace from other things drawn before a bar.
 */
public class BarsRetrieverTest
{
    //~ Static fields/initializers -----------------------------------------------------------------

    /** Bottom of the first bar and top of the second one. */
    private static final Point TOP = new Point(60, 99);

    private static final Point BOTTOM = new Point(70, 200);

    //~ Methods ------------------------------------------------------------------------------------

    /** A stroke all along the bar, but too far from it. */
    @Test
    public void testGetInkRatio_away ()
    {
        final ByteProcessor image = image();
        image.fillRect(5, 0, 10, 300);
        assertEquals(0.0, BarsRetriever.getInkRatio(image, TOP, BOTTOM, 40), 0.001);
    }

    /** A brace, which goes from one staff to the other one. */
    @Test
    public void testGetInkRatio_brace ()
    {
        final ByteProcessor image = image();
        image.fillRect(40, 0, 10, 300);
        assertEquals(1.0, BarsRetriever.getInkRatio(image, TOP, BOTTOM, 40), 0.001);
    }

    /** The digits of two time signatures, which go a bit beyond their staves. */
    @Test
    public void testGetInkRatio_digits ()
    {
        final ByteProcessor image = image();
        image.fillRect(40, 0, 10, 110);
        image.fillRect(40, 195, 10, 105);
        assertEquals(0.15, BarsRetriever.getInkRatio(image, TOP, BOTTOM, 40), 0.001);
    }

    /** The bar itself is not on its own left side, even if it is leaning. */
    @Test
    public void testGetInkRatio_leaning ()
    {
        final ByteProcessor image = image();

        for (int y = TOP.y; y <= BOTTOM.y; y++) {
            image.fillRect(TOP.x + 1 + ((y - TOP.y) / 10), y, 5, 1);
        }

        assertEquals(0.0, BarsRetriever.getInkRatio(image, TOP, BOTTOM, 40), 0.001);
    }

    //~ Static Methods -----------------------------------------------------------------------------

    private static ByteProcessor image ()
    {
        final ByteProcessor image = new ByteProcessor(100, 300);
        image.setValue(255);
        image.fill();
        image.setValue(0);

        return image;
    }
}
