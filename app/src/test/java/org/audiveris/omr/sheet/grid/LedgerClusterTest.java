//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                               L e d g e r C l u s t e r T e s t                                //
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
package org.audiveris.omr.sheet.grid;

import org.audiveris.omr.lag.BasicSection;
import org.audiveris.omr.lag.DynamicSection;
import org.audiveris.omr.run.Orientation;
import org.audiveris.omr.run.Run;
import org.audiveris.omr.sheet.Scale.InterlineScale;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * Class <code>LedgerClusterTest</code> checks that aligned ledgers are not taken for a staff.
 */
public class LedgerClusterTest
{
    //~ Static fields/initializers -----------------------------------------------------------------

    private static final int INTERLINE = 20;

    /** Height of a staff. */
    private static final int HEIGHT = 4 * INTERLINE;

    private static final int STAFF_TOP = 500;

    //~ Methods ------------------------------------------------------------------------------------

    @Test
    public void testLedgersAbove ()
    {
        assertTrue(check(ledgers(STAFF_TOP - INTERLINE - HEIGHT), staff(STAFF_TOP)));
    }

    @Test
    public void testLedgersBelow ()
    {
        assertTrue(check(ledgers(STAFF_TOP + HEIGHT + INTERLINE), staff(STAFF_TOP)));
    }

    /** A staff with many holes is still a staff, if there is room for it. */
    @Test
    public void testFarFromStaff ()
    {
        assertFalse(check(ledgers(STAFF_TOP - (3 * INTERLINE) - HEIGHT), staff(STAFF_TOP)));
    }

    @Test
    public void testFilledStaves ()
    {
        final LineCluster one = staff(STAFF_TOP);
        final LineCluster two = staff(STAFF_TOP + HEIGHT + INTERLINE);
        assertFalse(check(one, two));
        assertFalse(check(two, one));
        assertFalse(check(one, one));
    }

    /** The staff must not be discarded because of its ledgers. */
    @Test
    public void testStaffIsKept ()
    {
        assertFalse(check(staff(STAFF_TOP), ledgers(STAFF_TOP - INTERLINE - HEIGHT)));
    }

    /** Another staff side by side has no common abscissa. */
    @Test
    public void testSideBySide ()
    {
        final LineCluster right = cluster(STAFF_TOP - INTERLINE - HEIGHT, 1300, 1600, 30, 80);
        assertFalse(check(right, staff(STAFF_TOP)));
    }

    private static boolean check (LineCluster cluster,
                                  LineCluster other)
    {
        return LinesRetriever.isMadeOfLedgers(cluster, other, 0.5, 1.5);
    }

    /** Build a cluster of 5 lines, each made of segments at regular intervals. */
    private static LineCluster cluster (int top,
                                        int xMin,
                                        int xMax,
                                        int length,
                                        int step)
    {
        final FilamentComb comb = new FilamentComb(0);

        for (int i = 0; i < 5; i++) {
            final int y = top + (i * INTERLINE);
            final StaffFilament filament = new StaffFilament(INTERLINE);

            for (int x = xMin; x < xMax; x += step) {
                final DynamicSection ds = new DynamicSection(Orientation.HORIZONTAL);
                ds.setFirstPos(y);
                ds.append(new Run(x, length));
                ds.append(new Run(x, length));
                filament.addSection(new BasicSection(ds));
            }

            comb.append(filament, y);
            filament.addComb(0, comb);
        }

        return new LineCluster(
                null,
                new InterlineScale(INTERLINE - 1, INTERLINE, INTERLINE + 1),
                comb.getFilament(0));
    }

    private static LineCluster ledgers (int top)
    {
        return cluster(top, 300, 1000, 30, 80);
    }

    private static LineCluster staff (int top)
    {
        return cluster(top, 100, 1200, 50, 50);
    }
}
