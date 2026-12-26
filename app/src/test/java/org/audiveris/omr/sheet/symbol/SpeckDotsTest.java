//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                   S p e c k D o t s T e s t                                    //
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
package org.audiveris.omr.sheet.symbol;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import ij.process.ByteProcessor;

import java.awt.Rectangle;
import java.util.List;

/**
 * Class <code>SpeckDotsTest</code> checks how a speck is told from an augmentation dot.
 */
public class SpeckDotsTest
{
    //~ Methods ------------------------------------------------------------------------------------

    /** The whole blob is measured, even if the glyph is only a part of it. */
    @Test
    public void testBlobArea ()
    {
        final ByteProcessor image = image();
        fill(image, 20, 20, 7, 7);

        assertEquals(49, SpeckDots.blobArea(image, new Rectangle(20, 20, 7, 7), 20));
        assertEquals(49, SpeckDots.blobArea(image, new Rectangle(20, 20, 7, 3), 20));
        assertEquals(0, SpeckDots.blobArea(image, new Rectangle(50, 50, 7, 7), 20));
    }

    /** At the border of the image. */
    @Test
    public void testBlobAtBorder ()
    {
        final ByteProcessor image = image();
        fill(image, 95, 0, 5, 4);

        assertEquals(20, SpeckDots.blobArea(image, new Rectangle(95, 0, 5, 4), 20));
    }

    /** Ink linked to something much larger is not a blob on its own. */
    @Test
    public void testNotIsolated ()
    {
        final ByteProcessor image = image();
        fill(image, 20, 20, 7, 7);
        fill(image, 27, 22, 40, 2);

        assertEquals(0, SpeckDots.blobArea(image, new Rectangle(20, 20, 7, 7), 20));
    }

    /** A true dot may touch the end of a ledger, a piece of a larger sign is not a dot. */
    @Test
    public void testRoundness ()
    {
        // Dot of diameter 9, alone
        final ByteProcessor alone = image();
        disc(alone, 50, 50, 4.5);
        assertTrue(roundness(alone, new Rectangle(46, 46, 9, 9)) > 0.95);

        // The same dot, after the end of a ledger
        final ByteProcessor dotLedger = image();
        disc(dotLedger, 50, 50, 4.5);
        fill(dotLedger, 20, 49, 27, 2);
        assertTrue(roundness(dotLedger, new Rectangle(46, 46, 9, 9)) > 0.8);

        // End of a ledger
        final ByteProcessor ledger = image();
        fill(ledger, 20, 49, 33, 3);
        assertTrue(roundness(ledger, new Rectangle(47, 49, 6, 3)) < 0.8);

        // Edge of a head
        final ByteProcessor head = image();
        disc(head, 40, 50, 12);
        assertTrue(roundness(head, new Rectangle(46, 46, 6, 9)) < 0.8);

        // Bar of a sharp
        final ByteProcessor bar = image();
        fill(bar, 48, 30, 3, 40);
        assertTrue(roundness(bar, new Rectangle(48, 45, 3, 10)) < 0.8);
    }

    /** Sizes met on real pages. */
    @Test
    public void testSpeck ()
    {
        assertTrue(speck(0.255, 0.533)); // Speck between a head and a sharp
        assertTrue(speck(0.280, 0.599)); // Speck below a beam
        assertTrue(speck(0.217, 0.272)); // Speck where all dots are small
        assertTrue(speck(0.215, 0)); // Usual size not known

        assertFalse(speck(0.294, 0.381)); // The smallest dot of its page
        assertFalse(speck(0.272, 0.330)); // The smallest true dot
        assertFalse(speck(0.343, 0.492)); // Usual size too large, because of false staccato dots
        assertFalse(speck(0.385, 0.428));
        assertFalse(speck(0.300, 0));
    }

    /** The usual size is not known with just a few dots. */
    @Test
    public void testUsualSize ()
    {
        assertEquals(0.4, SpeckDots.usualSize(List.of(0.4, 0.2, 0.41, 0.39, 0.4), 5), 0.001);
        assertEquals(0, SpeckDots.usualSize(List.of(0.4, 0.2, 0.41, 0.39), 5), 0.001);
    }

    private static void disc (ByteProcessor image,
                              int x0,
                              int y0,
                              double radius)
    {
        for (int x = 0; x < image.getWidth(); x++) {
            for (int y = 0; y < image.getHeight(); y++) {
                if (Math.hypot(x - x0, y - y0) <= radius) {
                    image.set(x, y, 0);
                }
            }
        }
    }

    private static void fill (ByteProcessor image,
                              int x,
                              int y,
                              int width,
                              int height)
    {
        for (int i = x; i < (x + width); i++) {
            for (int j = y; j < (y + height); j++) {
                image.set(i, j, 0);
            }
        }
    }

    private static ByteProcessor image ()
    {
        final ByteProcessor image = new ByteProcessor(100, 100);
        image.setValue(255);
        image.fill();

        return image;
    }

    private static double roundness (ByteProcessor image,
                                     Rectangle box)
    {
        return SpeckDots.roundness(image, image, box, 8, 1.6);
    }

    private static boolean speck (double size,
                                  double usual)
    {
        return SpeckDots.isSpeck(size, usual, 0.26, 0.55);
    }
}
