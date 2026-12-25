//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                               O r n a m e n t I n t e r T e s t                                //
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

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import ij.process.ByteProcessor;

/**
 * Unit tests for {@link OrnamentInter}: a mordent is in one piece, two digits are not.
 */
public class OrnamentInterTest
{
    /** The strokes of a zigzag overlap horizontally. */
    @Test
    public void testZigzagHasNoGap ()
    {
        assertEquals(
                0,
                OrnamentInter.widestGap(
                        image(
                                "..X...X...X",
                                ".X.X.X.X.X.",
                                "X...X...X..")));
    }

    /** Two digits. */
    @Test
    public void testDigitsHaveGap ()
    {
        assertEquals(
                3,
                OrnamentInter.widestGap(
                        image(
                                "XXX.....X.",
                                "..X....XX.",
                                "XXX...XXXX")));
    }

    /** Several gaps: the widest one is reported. */
    @Test
    public void testWidestGap ()
    {
        assertEquals(4, OrnamentInter.widestGap(image("X.X..X....X", "X.X..X....X")));
    }

    private static ByteProcessor image (String... rows)
    {
        final ByteProcessor buffer = new ByteProcessor(rows[0].length(), rows.length);

        for (int y = 0; y < rows.length; y++) {
            for (int x = 0; x < rows[y].length(); x++) {
                buffer.set(x, y, (rows[y].charAt(x) == 'X') ? 0 : 255);
            }
        }

        return buffer;
    }
}
