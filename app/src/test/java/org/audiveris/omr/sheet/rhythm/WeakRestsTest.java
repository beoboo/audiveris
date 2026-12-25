//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                   W e a k R e s t s T e s t                                    //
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
package org.audiveris.omr.sheet.rhythm;

import org.audiveris.omr.glyph.Shape;
import org.audiveris.omr.sig.inter.RestInter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.awt.Rectangle;
import java.util.Collections;
import java.util.List;

/**
 * Class <code>WeakRestsTest</code> checks in which order the purged rests of a measure are tried.
 */
public class WeakRestsTest
{
    //~ Instance fields ----------------------------------------------------------------------------

    private final RestInter a = rest(0.40, 100);

    private final RestInter b = rest(0.35, 200);

    private final RestInter c = rest(0.30, 300);

    //~ Methods ------------------------------------------------------------------------------------

    /** No purged rest, nothing to try. */
    @Test
    public void testSubsets_none ()
    {
        assertTrue(WeakRests.subsets(Collections.emptyList(), 3).isEmpty());
    }

    /** The fewer rests the better, then the higher the grades. */
    @Test
    public void testSubsets_order ()
    {
        assertEquals(
                List.of(
                        List.of(a),
                        List.of(b),
                        List.of(c),
                        List.of(a, b),
                        List.of(a, c),
                        List.of(b, c),
                        List.of(a, b, c)),
                WeakRests.subsets(List.of(a, b, c), 3));
    }

    /** The number of rests put back in a measure is limited. */
    @Test
    public void testSubsets_maxSize ()
    {
        assertEquals(
                List.of(List.of(a), List.of(b), List.of(c)),
                WeakRests.subsets(List.of(a, b, c), 1));
    }

    /** Two readings of the same sign, say a 16th and an 8th rest, are never tried together. */
    @Test
    public void testSubsets_sameSign ()
    {
        final RestInter twin = rest(0.33, 205);

        assertEquals(
                List.of(
                        List.of(a),
                        List.of(b),
                        List.of(twin),
                        List.of(a, b),
                        List.of(a, twin)),
                WeakRests.subsets(List.of(a, b, twin), 3));
    }

    private static RestInter rest (double grade,
                                   int x)
    {
        final RestInter rest = new RestInter(null, Shape.ONE_16TH_REST, grade, null, 0.0);
        rest.setBounds(new Rectangle(x, 50, 20, 40));

        return rest;
    }
}
