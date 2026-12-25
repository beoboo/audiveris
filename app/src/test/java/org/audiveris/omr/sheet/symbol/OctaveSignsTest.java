//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                 O c t a v e S i g n s T e s t                                  //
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

import org.audiveris.omr.classifier.Evaluation;
import org.audiveris.omr.glyph.Shape;
import org.audiveris.omr.image.PixelSource;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import ij.process.Blitter;
import ij.process.ByteProcessor;

import java.awt.Point;
import java.util.List;
import java.util.Map;

/**
 * Class <code>OctaveSignsTest</code> checks how the number of an octave shift is recognized.
 */
public class OctaveSignsTest
{
    //~ Methods ------------------------------------------------------------------------------------

    /** The staff with the heads closest to the line wins, whatever its distance to the line. */
    @Test
    public void testClosest ()
    {
        final Map<String, List<Point>> heads = Map.of(
                "above",
                List.of(new Point(150, 20), new Point(400, 95)),
                "below",
                List.of(new Point(120, 140), new Point(200, 130)));

        assertEquals("below", OctaveSigns.closest(heads, 100, 300, 100));
        assertEquals("above", OctaveSigns.closest(heads, 100, 500, 100));
        assertNull(OctaveSigns.closest(heads, 500, 600, 100));
    }

    /** A line of dots read as punctuation. */
    @Test
    public void testDashesWord ()
    {
        assertTrue(OctaveSigns.isDashesWord("....."));
        assertTrue(OctaveSigns.isDashesWord("- - _"));
        assertFalse(OctaveSigns.isDashesWord("..a.."));
        assertFalse(OctaveSigns.isDashesWord("5"));
    }

    /** A dot which touches the number is removed, the round side of a number is kept. */
    @Test
    public void testNumberWidth ()
    {
        final ByteProcessor buffer = new ByteProcessor(31, 30);
        buffer.setColor(PixelSource.BACKGROUND);
        buffer.fill();
        buffer.setColor(PixelSource.FOREGROUND);
        buffer.fillRect(0, 0, 21, 30); // Number
        buffer.fillRect(21, 10, 2, 8); // Its round side

        assertEquals(23, OctaveSigns.getNumberWidth(crop(buffer, 23), 8, 5));

        buffer.fillRect(23, 11, 8, 7); // Dot

        assertEquals(21, OctaveSigns.getNumberWidth(buffer, 8, 5));
    }

    private static ByteProcessor crop (ByteProcessor buffer,
                                       int width)
    {
        final ByteProcessor copy = new ByteProcessor(width, buffer.getHeight());
        copy.copyBits(buffer, 0, 0, Blitter.COPY);

        return copy;
    }

    /** A number, read alone, with its suffix or with its dashes. */
    @Test
    public void testNumberWord ()
    {
        for (String value : List.of("8", "8va", "(8va)", "8.........", "15ma", "8va---", "8-_-")) {
            assertTrue(value, OctaveSigns.isNumberWord(value));
        }

        for (String value : List.of("18", "88", "3", "1885", "Op.8", "8.Allegro", "...", "va")) {
            assertFalse(value, OctaveSigns.isNumberWord(value));
        }
    }

    /** A number hesitating between octave and time signature is an octave. */
    @Test
    public void testPool ()
    {
        final Evaluation eval = OctaveSigns.pool(
                List.of(
                        new Evaluation(Shape.TIME_EIGHT, 0.29),
                        new Evaluation(Shape.CLUTTER, 0.5),
                        new Evaluation(Shape.OTTAVA, 0.03)));

        assertEquals(Shape.OTTAVA, eval.shape);
        assertEquals(0.728, eval.grade, 0.001);
    }

    /** Another sign, or nothing which looks like a number 8. */
    @Test
    public void testPoolOther ()
    {
        assertNull(
                OctaveSigns.pool(
                        List.of(
                                new Evaluation(Shape.TIME_FOUR, 0.77),
                                new Evaluation(Shape.OTTAVA, 0.12))));
        assertNull(OctaveSigns.pool(List.of(new Evaluation(Shape.OTTAVA, 0.05))));
    }
}
