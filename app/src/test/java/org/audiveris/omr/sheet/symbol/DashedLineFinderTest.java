//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                             D a s h e d L i n e F i n d e r T e s t                            //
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
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import ij.process.ByteProcessor;

import java.awt.Rectangle;

/**
 * Unit tests for {@link DashedLineFinder}, on small synthetic images.
 */
public class DashedLineFinderTest
{
    //~ Static fields/initializers -----------------------------------------------------------------

    private static final int WIDTH = 1200;

    private static final int HEIGHT = 200;

    /** The sign: the "8" of an "8va", about 1.3 x 1.8 interlines for an interline of 20. */
    private static final Rectangle SIGN = new Rectangle(100, 50, 26, 36);

    /** Parameters in pixels, for an interline of 20. */
    private static final DashedLineFinder.Parameters PARAMS = new DashedLineFinder.Parameters(
            100, // maxFirstGap
            30, // maxDashGap
            3, // maxDashShift
            6, // maxDashThickness
            2, // minDashLength
            60, // maxDashLength
            5); // minDashCount

    //~ Methods ------------------------------------------------------------------------------------

    /** A plain dashed line, after the letters of the suffix. */
    @Test
    public void testDashedLine ()
    {
        final ByteProcessor img = blank();
        fill(img, SIGN.x + 4, SIGN.y, 18, SIGN.height); // The sign itself
        fill(img, 132, 62, 14, 22); // "v"
        fill(img, 150, 62, 14, 22); // "a"
        dashes(img, 180, 1000, 68, 8, 8, 1);

        final Rectangle line = DashedLineFinder.find(img, SIGN, WIDTH, PARAMS);
        assertNotNull(line);
        assertEquals(180, line.x);
        assertEquals(1004, line.x + line.width); // Last dash is 996..1003
        assertEquals(68, line.y);
    }

    /** A dotted line counts as well. */
    @Test
    public void testDottedLine ()
    {
        final ByteProcessor img = blank();
        dashes(img, 140, 600, 80, 3, 9, 3);

        final Rectangle line = DashedLineFinder.find(img, SIGN, WIDTH, PARAMS);
        assertNotNull(line);
        assertEquals(140, line.x);
    }

    /** A slightly slanted line, as in a skewed scan, is followed to its end. */
    @Test
    public void testSlantedLine ()
    {
        final ByteProcessor img = blank();

        for (int x = 140, i = 0; x < 900; x += 20, i++) {
            fill(img, x, 60 + (i / 4), 10, 2); // One pixel down every 80 pixels
        }

        final Rectangle line = DashedLineFinder.find(img, SIGN, WIDTH, PARAMS);
        assertNotNull(line);
        assertEquals(890, line.x + line.width);
    }

    /** The line stops where the dashes stop, whatever comes later. */
    @Test
    public void testLineEnd ()
    {
        final ByteProcessor img = blank();
        dashes(img, 140, 400, 68, 8, 8, 1); // Last dash is 396..403
        dashes(img, 700, 1000, 68, 8, 8, 1); // Another line, further on the right

        final Rectangle line = DashedLineFinder.find(img, SIGN, WIDTH, PARAMS);
        assertNotNull(line);
        assertEquals(404, line.x + line.width);
    }

    /** A number alone, like a measure number. */
    @Test
    public void testNoLine ()
    {
        final ByteProcessor img = blank();
        fill(img, SIGN.x + 4, SIGN.y, 18, SIGN.height);

        assertNull(DashedLineFinder.find(img, SIGN, WIDTH, PARAMS));
    }

    /** A number within a sentence: the letters are no dashes. */
    @Test
    public void testLettersOnly ()
    {
        final ByteProcessor img = blank();

        for (int x = 132; x < 600; x += 18) {
            fill(img, x, 62, 14, 22);
        }

        assertNull(DashedLineFinder.find(img, SIGN, WIDTH, PARAMS));
    }

    /** Too few dashes. */
    @Test
    public void testTooFewDashes ()
    {
        final ByteProcessor img = blank();
        dashes(img, 140, 200, 68, 8, 8, 1); // 4 dashes

        assertNull(DashedLineFinder.find(img, SIGN, WIDTH, PARAMS));
    }

    /** A plain line, like the line of an ending or a piece of slur. */
    @Test
    public void testPlainLine ()
    {
        final ByteProcessor img = blank();
        fill(img, 140, 68, 500, 2);

        assertNull(DashedLineFinder.find(img, SIGN, WIDTH, PARAMS));
    }

    /** Dashes that begin too far from the sign. */
    @Test
    public void testFarLine ()
    {
        final ByteProcessor img = blank();
        dashes(img, 300, 1000, 68, 8, 8, 1);

        assertNull(DashedLineFinder.find(img, SIGN, WIDTH, PARAMS));
    }

    /** Flat items at different heights, like tenuto signs that follow the notes. */
    @Test
    public void testNotAligned ()
    {
        final ByteProcessor img = blank();

        for (int x = 140, i = 0; x < 600; x += 40, i++) {
            fill(img, x, 55 + ((i % 3) * 10), 20, 3);
        }

        assertNull(DashedLineFinder.find(img, SIGN, WIDTH, PARAMS));
    }

    /** Tips of larger items that just reach the sign height, like stems or note heads. */
    @Test
    public void testTips ()
    {
        final ByteProcessor img = blank();

        for (int x = 140; x < 600; x += 25) {
            fill(img, x, 88, 12, 60); // From the bottom of the inspected band to far below
            fill(img, x, 10, 12, 37); // From far above to the top of the inspected band
        }

        assertNull(DashedLineFinder.find(img, SIGN, WIDTH, PARAMS));
    }

    /** The search does not go beyond the provided abscissa. */
    @Test
    public void testMaxAbscissa ()
    {
        final ByteProcessor img = blank();
        dashes(img, 140, 1000, 68, 8, 8, 1);

        final Rectangle line = DashedLineFinder.find(img, SIGN, 500, PARAMS);
        assertNotNull(line);
        assertEquals(500, line.x + line.width);
    }

    /** A sign at the right end of the image. */
    @Test
    public void testSignAtImageEnd ()
    {
        final ByteProcessor img = blank();
        final Rectangle sign = new Rectangle(WIDTH - 26, 50, 26, 36);

        assertNull(DashedLineFinder.find(img, sign, WIDTH + 100, PARAMS));
    }

    //-------//
    // blank //
    //-------//
    private static ByteProcessor blank ()
    {
        final ByteProcessor img = new ByteProcessor(WIDTH, HEIGHT);
        img.setColor(255);
        img.fill();

        return img;
    }

    //--------//
    // dashes //
    //--------//
    /** Draw dashes from xStart until xStop is reached. */
    private static void dashes (ByteProcessor img,
                                int xStart,
                                int xStop,
                                int y,
                                int length,
                                int gap,
                                int thickness)
    {
        for (int x = xStart; x < xStop; x += (length + gap)) {
            fill(img, x, y, length, thickness);
        }
    }

    //------//
    // fill //
    //------//
    /** Paint a black rectangle. */
    private static void fill (ByteProcessor img,
                              int x,
                              int y,
                              int width,
                              int height)
    {
        for (int ix = x; ix < (x + width); ix++) {
            for (int iy = y; iy < (y + height); iy++) {
                img.set(ix, iy, 0);
            }
        }
    }
}
