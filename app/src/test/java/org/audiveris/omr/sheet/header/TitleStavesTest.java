//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                 T i t l e S t a v e s T e s t                                  //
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
package org.audiveris.omr.sheet.header;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.awt.Rectangle;

import ij.process.ByteProcessor;

/**
 * Unit tests for the way {@link TitleStaves} tells a title from music, on a staff with an
 * interline of 10 pixels.
 */
public class TitleStavesTest
{
    //~ Static fields/initializers -----------------------------------------------------------------

    private static final int WIDTH = 300;

    private static final int HEIGHT = 80;

    private static final Rectangle ZONE = new Rectangle(0, 10, WIDTH, 60);

    //~ Methods ------------------------------------------------------------------------------------

    /** The strokes of large letters are counted, staff lines or not. */
    @Test
    public void testCountStrokes_letters ()
    {
        final ByteProcessor buffer = staff();
        letterH(buffer, 50);
        letterH(buffer, 100);

        assertEquals(4, TitleStaves.countStrokes(buffer, ZONE, 15, 5));
    }

    /** Neither stems, nor heads, nor beams are strokes of letters. */
    @Test
    public void testCountStrokes_music ()
    {
        final ByteProcessor buffer = staff();

        for (int x = 50; x <= 200; x += 50) {
            draw(buffer, x, 45, 13, 10); // Head
            draw(buffer, x + 11, 15, 2, 35); // Stem
        }

        draw(buffer, 61, 15, 152, 5); // Beam

        assertEquals(0, TitleStaves.countStrokes(buffer, ZONE, 15, 5));
    }

    /** What lies above or below the zone is ignored, even if the zone exceeds the image. */
    @Test
    public void testCountStrokes_outOfZone ()
    {
        final ByteProcessor buffer = staff();
        draw(buffer, 50, 0, 8, 20);

        assertEquals(0, TitleStaves.countStrokes(buffer, ZONE, 15, 5));
        assertEquals(1, TitleStaves.countStrokes(buffer, new Rectangle(-5, -5, 400, 90), 15, 5));
        assertEquals(0, TitleStaves.countStrokes(buffer, new Rectangle(0, 90, 300, 60), 15, 5));
    }

    /** Staff lines are long but thin, a beam is thick but rather short. */
    @Test
    public void testLongestLine_music ()
    {
        final ByteProcessor buffer = staff();
        assertEquals(0, TitleStaves.longestLine(buffer, ZONE, 4));

        draw(buffer, 61, 14, 100, 5); // Beam

        assertEquals(100, TitleStaves.longestLine(buffer, ZONE, 4));
        assertEquals(0, TitleStaves.longestLine(buffer, new Rectangle(0, 90, 300, 60), 4));
    }

    /** The line under a title is found in one piece, even if it is slightly bent. */
    @Test
    public void testLongestLine_underline ()
    {
        final ByteProcessor buffer = staff();

        for (int i = 0; i < 4; i++) {
            draw(buffer, 40 + (50 * i), 52 + i, 50, 8);
        }

        assertEquals(200, TitleStaves.longestLine(buffer, ZONE, 4));
    }

    //~ Static Methods -----------------------------------------------------------------------------

    private static void draw (ByteProcessor buffer,
                              int x,
                              int y,
                              int width,
                              int height)
    {
        for (int iy = y; iy < (y + height); iy++) {
            for (int ix = x; ix < (x + width); ix++) {
                buffer.set(ix, iy, 0);
            }
        }
    }

    /** A letter "H", 32 pixels high. */
    private static void letterH (ByteProcessor buffer,
                                 int x)
    {
        draw(buffer, x, 20, 6, 32);
        draw(buffer, x + 20, 20, 6, 32);
        draw(buffer, x, 33, 26, 6);
    }

    /** A staff with 5 lines, 2 pixels thick. */
    private static ByteProcessor staff ()
    {
        final ByteProcessor buffer = new ByteProcessor(WIDTH, HEIGHT);
        buffer.invert(); // All white

        for (int i = 0; i < 5; i++) {
            draw(buffer, 0, 20 + (10 * i), WIDTH, 2);
        }

        return buffer;
    }
}
