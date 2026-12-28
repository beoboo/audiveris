//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                     S I G r a p h T e s t                                      //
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
package org.audiveris.omr.sig;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Class <code>SIGraphTest</code> tests the selection of the best compatible items.
 */
public class SIGraphTest
{
    //~ Methods ------------------------------------------------------------------------------------

    /** The best total must be the one found by trying all the selections. */
    @Test
    public void testSameAsAllSelections ()
    {
        final Random random = new Random(1);

        for (int run = 0; run < 2000; run++) {
            final int n = random.nextInt(11);
            final double density = random.nextDouble();
            final List<Set<Integer>> concurrents = new ArrayList<>();
            final double[] values = new double[n];

            for (int i = 0; i < n; i++) {
                values[i] = 0.01 + random.nextDouble();
                concurrents.add(new HashSet<>());

                for (int j = i + 1; j < n; j++) {
                    if (random.nextDouble() < density) {
                        concurrents.get(i).add(j);
                    }
                }
            }

            double expected = 0;

            for (int mask = 0; mask < (1 << n); mask++) {
                final BitSet items = BitSet.valueOf(new long[]{mask});

                if (isCompatible(items, concurrents)) {
                    expected = Math.max(expected, total(items, values));
                }
            }

            final BitSet found = SIGraph.bestCompatible(concurrents, values);
            assertTrue(isCompatible(found, concurrents));
            assertEquals(expected, total(found, values), 1e-9);
        }
    }

    /** One hundred pairs of concurrents: there are 2^100 selections. */
    @Test(timeout = 10000)
    public void testManyConflicts ()
    {
        final int n = 200;
        final List<Set<Integer>> concurrents = new ArrayList<>();
        final double[] values = new double[n];

        for (int i = 0; i < n; i++) {
            values[i] = 1 + (i % 2);
            concurrents.add((i % 2 == 0) ? Set.of(i + 1) : Set.of());
        }

        final BitSet found = SIGraph.bestCompatible(concurrents, values);
        assertEquals(100, found.cardinality());
        assertEquals(200, total(found, values), 1e-9);
    }

    private static boolean isCompatible (BitSet items,
                                         List<Set<Integer>> concurrents)
    {
        return items.stream().allMatch(
                i -> concurrents.get(i).stream().noneMatch(j -> items.get(j)));
    }

    private static double total (BitSet items,
                                 double[] values)
    {
        return items.stream().mapToDouble(i -> values[i]).sum();
    }
}
