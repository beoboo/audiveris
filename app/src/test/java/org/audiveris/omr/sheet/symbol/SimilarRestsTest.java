//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                S i m i l a r R e s t s T e s t                                 //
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

import org.audiveris.omr.glyph.Glyph;
import org.audiveris.omr.run.Orientation;
import org.audiveris.omr.run.RunTableFactory;

import org.junit.Test;

import ij.process.ByteProcessor;

import java.awt.Rectangle;
import java.util.List;

/**
 * Class <code>SimilarRestsTest</code> checks how two rests are compared.
 */
public class SimilarRestsTest
{
    //~ Static fields/initializers -----------------------------------------------------------------

    private static final int INTERLINE = 16;

    /** An eighth rest: a ball, a small arm and a slanted stroke. */
    private static final String[] EIGHTH = { //
            "..###.........##", //
            ".#####........##", //
            "######.......##.", //
            "######......###.", //
            ".#####....####..", //
            "..###########...", //
            "....#####.###...", //
            "..........##....", //
            ".........###....", //
            ".........##.....", //
            "........###.....", //
            "........##......", //
            ".......###......", //
            ".......##.......", //
            "......###.......", //
            "......##........", //
            ".....###........", //
            ".....##........." };

    /** The same one, printed with less ink, and with some bumps. */
    private static final String[] WORN = { //
            "..##..........##", //
            ".####.........#.", //
            "#####........##.", //
            ".#####......##..", //
            ".#####....####..", //
            "..####.######...", //
            ".....####.##....", //
            "..........##....", //
            ".........####...", //
            ".........##.....", //
            "........##......", //
            "........##......", //
            ".......##.......", //
            ".......##.......", //
            "......####......", //
            "......##........", //
            ".....##.........", //
            ".....##........." };

    /** A sharp has about the same size. */
    private static final String[] SHARP = { //
            ".....##...##....", //
            ".....##...##....", //
            ".....##...##....", //
            ".....##...##..##", //
            ".....##..#######", //
            "..############..", //
            "########..##....", //
            "###..##...##....", //
            ".....##...##....", //
            ".....##...##....", //
            ".....##...##..##", //
            ".....##..#######", //
            "..############..", //
            "########..##....", //
            "###..##...##....", //
            ".....##...##....", //
            ".....##...##....", //
            ".....##...##...." };

    //~ Methods ------------------------------------------------------------------------------------

    /** A wave goes on above or below any piece of it, unlike a note head next to a rest. */
    @Test
    public void testIsCut ()
    {
        final ByteProcessor image = new ByteProcessor(100, 200);
        image.setValue(255);
        image.fill();

        for (int y = 40; y < 160; y++) {
            final int x = 50 + (int) Math.rint(3 * Math.sin(y / 4.0));
            image.set(x, y, 0);
            image.set(x + 1, y, 0);
        }

        assertTrue(isCut(image, new Rectangle(45, 40, 11, 50))); // Top of the wave
        assertTrue(isCut(image, new Rectangle(45, 80, 11, 40))); // Middle
        assertTrue(isCut(image, new Rectangle(45, 110, 11, 50))); // Bottom
        assertFalse(isCut(image, new Rectangle(45, 40, 11, 120))); // The whole wave
        assertFalse(isCut(image, new Rectangle(45, 40, 11, 117))); // Just a few pixels left out
        assertFalse(isCut(image, new Rectangle(45, 0, 11, 37))); // Something above, after a gap
        assertFalse(isCut(image, new Rectangle(0, 0, 11, 200))); // Up to the image limits
    }

    /** Location in the page does not matter. */
    @Test
    public void testLikeness_same ()
    {
        assertEquals(1, likeness(glyph(100, 200, EIGHTH), glyph(1500, 30, EIGHTH)), 0.001);
    }

    /** Rests of the same shape look like each other, even if one of them is worn. */
    @Test
    public void testLikeness_worn ()
    {
        final double likeness = likeness(glyph(100, 200, EIGHTH), glyph(1500, 30, WORN));
        assertTrue("" + likeness, likeness > 0.8);
        assertEquals(
                likeness,
                likeness(glyph(1500, 30, WORN), glyph(100, 200, EIGHTH)),
                0.001);
    }

    /** Another sign, of the same size, does not. */
    @Test
    public void testLikeness_other ()
    {
        final double likeness = likeness(glyph(100, 200, EIGHTH), glyph(1500, 30, SHARP));
        assertTrue("" + likeness, likeness < 0.6);
    }

    /** With rather different sizes, there is no need to compare further. */
    @Test
    public void testLikeness_size ()
    {
        final String[] half = new String[9];
        System.arraycopy(EIGHTH, 0, half, 0, half.length);

        assertEquals(0, likeness(glyph(100, 200, EIGHTH), glyph(1500, 30, half)), 0.001);
    }

    /** At least half of the models must be similar, and there must be enough of them. */
    @Test
    public void testUsualLikeness ()
    {
        assertEquals(0, SimilarRests.usualLikeness(List.of(), 3), 0.001);
        assertEquals(0, SimilarRests.usualLikeness(List.of(0.9, 0.95), 3), 0.001);
        assertEquals(0.85, SimilarRests.usualLikeness(List.of(0.9, 0.2, 0.85), 3), 0.001);
        assertEquals(0.3, SimilarRests.usualLikeness(List.of(0.9, 0.2, 0.3), 3), 0.001);
        assertEquals(0.8, SimilarRests.usualLikeness(List.of(0.9, 0.2, 0.8, 0.1), 3), 0.001);
    }

    private static Glyph glyph (int left,
                                int top,
                                String[] rows)
    {
        final ByteProcessor buffer = new ByteProcessor(rows[0].length(), rows.length);

        for (int y = 0; y < rows.length; y++) {
            for (int x = 0; x < rows[y].length(); x++) {
                buffer.set(x, y, (rows[y].charAt(x) == '#') ? 0 : 255);
            }
        }

        return new Glyph(
                left,
                top,
                new RunTableFactory(Orientation.VERTICAL).createTable(buffer));
    }

    private static boolean isCut (ByteProcessor image,
                                  Rectangle box)
    {
        return SimilarRests.isCut(image, box, INTERLINE);
    }

    private static double likeness (Glyph one,
                                    Glyph two)
    {
        return SimilarRests.likeness(one, two, INTERLINE);
    }
}
