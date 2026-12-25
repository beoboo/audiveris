//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                      G l y p h s T e s t                                       //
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
package org.audiveris.omr.glyph;

import static org.audiveris.omr.run.Orientation.VERTICAL;

import org.audiveris.omr.run.Run;
import org.audiveris.omr.run.RunTable;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Class <code>GlyphsTest</code> checks the order of glyphs by decreasing weight.
 */
public class GlyphsTest
{
    /**
     * Glyphs of same weight must be sorted the same way, whatever their initial order.
     */
    @Test
    public void testReverseWeightIgnoresInitialOrder ()
    {
        final Glyph heavy = bar(50, 50, 1, 9);
        final Glyph left = bar(10, 40, 1, 6);
        final Glyph top = bar(20, 10, 1, 6);
        final Glyph narrow = bar(20, 30, 1, 6);
        final Glyph wide = bar(20, 30, 2, 3);
        final Glyph light = bar(0, 0, 1, 2);
        final List<Glyph> expected = List.of(heavy, left, top, narrow, wide, light);

        final Random random = new Random(0);

        for (int i = 0; i < 50; i++) {
            final List<Glyph> glyphs = new ArrayList<>(expected);
            Collections.shuffle(glyphs, random);
            Collections.sort(glyphs, Glyphs.byReverseWeight);
            assertEquals(expected, glyphs);
        }
    }

    /** Build a full rectangular glyph. */
    private static Glyph bar (int left,
                              int top,
                              int width,
                              int height)
    {
        final RunTable table = new RunTable(VERTICAL, width, height);

        for (int x = 0; x < width; x++) {
            table.addRun(x, new Run(0, height));
        }

        return new Glyph(left, top, table);
    }
}
