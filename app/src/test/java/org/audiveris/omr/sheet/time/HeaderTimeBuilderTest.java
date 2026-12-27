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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import org.junit.Test;

import ij.process.ByteProcessor;

import java.awt.Rectangle;

/**
 * Class <code>HeaderTimeBuilderTest</code> checks the trimming of time signature digits.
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
}
