//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                  T i m e D i g i t s T e s t                                   //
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
import static org.audiveris.omr.glyph.Shape.TIME_EIGHT;
import static org.audiveris.omr.glyph.Shape.TIME_NINE;
import static org.audiveris.omr.glyph.Shape.TIME_SIX;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

import ij.process.ByteProcessor;

/**
 * Class <code>TimeDigitsTest</code> checks the geometry of time signature digits.
 */
public class TimeDigitsTest
{
    //~ Static fields/initializers -----------------------------------------------------------------

    private static final String[] NINE = {
            "..#####...",
            ".##...##..",
            "###...###.",
            "###...###.",
            "###...###.",
            ".##...###.",
            "..#######.",
            "......###.",
            ".##...##..",
            ".######..." };

    /** A nine whose top has been erased with the staff line. */
    private static final String[] OPEN_NINE = {
            ".##...##..",
            "###...###.",
            "###...###.",
            "###...###.",
            ".##...###.",
            "..#######.",
            "......###.",
            ".##...##..",
            ".######..." };

    /** A two, no cavity. */
    private static final String[] TWO = {
            "..#####...",
            ".##...##..",
            ".##...###.",
            "......###.",
            ".....###..",
            "...###....",
            "..##......",
            ".##.....#.",
            ".########.",
            ".###..##.." };

    private static final String[] ONE = {
            "..##.",
            "####.",
            "..##.",
            "..##.",
            "..##.",
            "..##.",
            "..##.",
            "..##.",
            "..##.",
            "#####" };

    //~ Methods ------------------------------------------------------------------------------------

    @Test
    public void testNine ()
    {
        assertEquals(TIME_NINE, check(TIME_SIX, NINE));
        assertEquals(TIME_NINE, check(TIME_NINE, NINE));
    }

    @Test
    public void testNineOpenAtTop ()
    {
        assertEquals(TIME_NINE, check(TIME_SIX, OPEN_NINE));
    }

    @Test
    public void testSix ()
    {
        assertEquals(TIME_SIX, check(TIME_NINE, rotated(NINE)));
        assertEquals(TIME_SIX, check(TIME_SIX, rotated(NINE)));
        assertEquals(TIME_SIX, check(TIME_SIX, rotated(OPEN_NINE)));
    }

    @Test
    public void testNotConclusive ()
    {
        assertNull(TimeDigits.cavityPosition(buffer(TWO), TWO.length));
        assertEquals(TIME_SIX, check(TIME_SIX, TWO));
        assertEquals(TIME_NINE, check(TIME_NINE, TWO));
    }

    @Test
    public void testOtherShape ()
    {
        assertEquals(TIME_EIGHT, check(TIME_EIGHT, NINE));
    }

    /** Only the top digit is considered in a whole signature. */
    @Test
    public void testTopDigitOnly ()
    {
        final String[] whole = new String[2 * NINE.length];
        System.arraycopy(NINE, 0, whole, 0, NINE.length);
        System.arraycopy(rotated(NINE), 0, whole, NINE.length, NINE.length);

        assertEquals(
                TIME_NINE,
                TimeDigits.checkSixNine(TIME_SIX, buffer(whole), NINE.length));
    }

    @Test
    public void testOne ()
    {
        assertTrue(TimeDigits.isOne(buffer(ONE), 10));
        assertFalse("Too short", TimeDigits.isOne(buffer(ONE), 20));
        assertFalse("No stroke", TimeDigits.isOne(buffer(TWO), 10));
        assertFalse("Too wide", TimeDigits.isOne(buffer(NINE), 10));
    }

    private static ByteProcessor buffer (String[] rows)
    {
        final ByteProcessor buffer = new ByteProcessor(rows[0].length(), rows.length);

        for (int y = 0; y < rows.length; y++) {
            for (int x = 0; x < rows[y].length(); x++) {
                buffer.set(x, y, (rows[y].charAt(x) == '#') ? 0 : 255);
            }
        }

        return buffer;
    }

    private static Shape check (Shape shape,
                                String[] rows)
    {
        return TimeDigits.checkSixNine(shape, buffer(rows), rows.length);
    }

    /** Report the same drawing, upside down. */
    private static String[] rotated (String[] rows)
    {
        final String[] result = new String[rows.length];

        for (int y = 0; y < rows.length; y++) {
            result[rows.length - 1 - y] = new StringBuilder(rows[y]).reverse().toString();
        }

        return result;
    }
}
