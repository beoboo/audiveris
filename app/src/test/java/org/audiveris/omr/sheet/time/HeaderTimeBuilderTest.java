//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                           H e a d e r T i m e B u i l d e r T e s t                            //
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
package org.audiveris.omr.sheet.time;

import org.audiveris.omr.glyph.Shape;
import static org.audiveris.omr.sheet.time.TimeBuilder.TimeKind.DEN;
import static org.audiveris.omr.sheet.time.TimeBuilder.TimeKind.NUM;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

import ij.process.ByteProcessor;

import java.awt.Rectangle;
import java.util.Arrays;

/**
 * Class <code>HeaderTimeBuilderTest</code> checks the trimming of time signature digits, and
 * the place of digits and signs in the staff.
 */
public class HeaderTimeBuilderTest
{
    //~ Methods ------------------------------------------------------------------------------------

    /** An eight, joined to a staff line remnant on its right side. */
    @Test
    public void testTrimRemnant ()
    {
        assertEquals(
                new Rectangle(1, 0, 6, 5),
                HeaderTimeBuilder.getCore(
                        buffer(
                                "..####.....",
                                ".##..##....",
                                "..####.....",
                                ".##..##....",
                                "#.####.####"),
                        1));
    }

    /** Nothing but a line. */
    @Test
    public void testTrimAll ()
    {
        assertNull(HeaderTimeBuilder.getCore(buffer("......", "######"), 1));
    }

    /** The inks between wide spaces, whatever the narrow space within one of them. */
    @Test
    public void testFarBlocks ()
    {
        assertEquals(
                "[Space(166-207), Space(261-289)]",
                HeaderTimeBuilder.getFarBlocks(
                        Arrays.asList(
                                space(100, 165),
                                space(180, 184),
                                space(208, 260),
                                space(290, 300)),
                        178,
                        10).toString());
    }

    /** No ink, no space after the ink, or first ink that is too far away. */
    @Test
    public void testFarBlocks_none ()
    {
        assertTrue(HeaderTimeBuilder.getFarBlocks(Arrays.asList(), 178, 10).isEmpty());
        assertTrue(
                HeaderTimeBuilder.getFarBlocks(Arrays.asList(space(100, 165)), 178, 10).isEmpty());
        assertTrue(
                HeaderTimeBuilder.getFarBlocks(
                        Arrays.asList(space(100, 165), space(180, 184)),
                        178,
                        10).isEmpty());
        assertTrue(
                HeaderTimeBuilder.getFarBlocks(
                        Arrays.asList(space(100, 190), space(208, 260)),
                        178,
                        10).isEmpty());
    }

    /** A digit goes from an outer staff line to the middle line. */
    @Test
    public void testDigitPlace ()
    {
        assertTrue(HeaderTimeBuilder.isDigitPlace(NUM, -3.8, -0.3));
        assertTrue(HeaderTimeBuilder.isDigitPlace(DEN, 0.3, 3.8));
        // Lines removed together with a part of the digit
        assertTrue(HeaderTimeBuilder.isDigitPlace(NUM, -3.4, -0.7));
        assertTrue(HeaderTimeBuilder.isDigitPlace(DEN, 0.7, 3.4));
        // Upper and lower halves of a rest
        assertFalse(HeaderTimeBuilder.isDigitPlace(NUM, -2.8, -0.3));
        assertFalse(HeaderTimeBuilder.isDigitPlace(DEN, 0.3, 2.9));
        // A note head on the second line
        assertFalse(HeaderTimeBuilder.isDigitPlace(NUM, -3.8, -1.5));
        assertFalse(HeaderTimeBuilder.isDigitPlace(DEN, 1.5, 3.8));
    }

    /** A common time sign and a cut time sign are centered on the middle line. */
    @Test
    public void testCentered ()
    {
        assertTrue(HeaderTimeBuilder.isCentered(Shape.COMMON_TIME, -2.2, 2.1));
        assertTrue(HeaderTimeBuilder.isCentered(Shape.CUT_TIME, -3.8, 3.7));
        // Digit 6 of number 16
        assertFalse(HeaderTimeBuilder.isCentered(Shape.COMMON_TIME, -0.1, 3.8));
        // Upper half of digit 3
        assertFalse(HeaderTimeBuilder.isCentered(Shape.COMMON_TIME, -3.9, 0.2));
        // An eighth note, higher than a common time sign
        assertFalse(HeaderTimeBuilder.isCentered(Shape.COMMON_TIME, -3.4, 3.6));
        // A quarter note, with its head on the top line
        assertFalse(HeaderTimeBuilder.isCentered(Shape.CUT_TIME, -3.9, 2.2));
    }

    private static ByteProcessor buffer (String... rows)
    {
        final ByteProcessor buffer = new ByteProcessor(rows[0].length(), rows.length);

        for (int y = 0; y < rows.length; y++) {
            for (int x = 0; x < rows[y].length(); x++) {
                buffer.set(x, y, (rows[y].charAt(x) == '#') ? 0 : 255);
            }
        }

        return buffer;
    }

    private static HeaderTimeBuilder.Space space (int start,
                                                  int stop)
    {
        return new HeaderTimeBuilder.Space(start, stop);
    }
}
