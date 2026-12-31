//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                   P e a k G r a p h T e s t                                    //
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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;
import java.util.Set;

/**
 * Unit tests for the way {@link PeakGraph} tells the bar lines of a system from other vertical
 * strokes between two staves.
 */
public class PeakGraphTest
{
    //~ Methods ------------------------------------------------------------------------------------

    /** Several bar lines, the first one being a double bar located after the clefs. */
    @Test
    public void testAreWellSpread_bars ()
    {
        assertTrue(PeakGraph.areWellSpread(List.of(93, 108, 704, 1382, 1994), 1037, 92));
    }

    /** A few strokes at one place only. */
    @Test
    public void testAreWellSpread_close ()
    {
        assertFalse(PeakGraph.areWellSpread(List.of(800, 900, 1000, 1100), 1037, 92));
    }

    /** Two double bars are just two bar lines. */
    @Test
    public void testAreWellSpread_doubleBars ()
    {
        assertFalse(PeakGraph.areWellSpread(List.of(93, 108, 1980, 1994), 1037, 92));
    }

    /** No connection at all. */
    @Test
    public void testAreWellSpread_none ()
    {
        assertFalse(PeakGraph.areWellSpread(List.of(), 1037, 92));
    }

    /**
     * A final double bar in a slanted system: the upper thin line connects better with the lower
     * thick line than the upper thick line does, but it has got its own fellow.
     */
    @Test
    public void testGetWidows ()
    {
        final StaffPeak thin1 = peak(2375, 2377);
        final StaffPeak thick1 = peak(2384, 2392);
        final StaffPeak thin2 = peak(2368, 2372);
        final StaffPeak thick2 = peak(2377, 2386);
        final BarAlignment thins = connection(thin1, thin2, 0.7);
        final BarAlignment crossed = connection(thin1, thick2, 0.6);
        final BarAlignment thicks = connection(thick1, thick2, 0.5);

        assertEquals(
                Set.of(thicks),
                PeakGraph.getWidows(List.of(thins, crossed, thicks), List.of(crossed, thicks)));

        // Nothing to keep if the lower thick line is already connected
        assertEquals(
                Set.of(),
                PeakGraph.getWidows(List.of(thins, crossed, thicks), List.of(thins, thicks)));
    }

    private static BarAlignment connection (StaffPeak top,
                                            StaffPeak bottom,
                                            double quality)
    {
        return new BarConnection(
                null,
                new BarAlignment(top, bottom, 0, 0, new BarAlignment.Impacts(quality, quality)),
                quality,
                quality);
    }

    private static StaffPeak peak (int start,
                                   int stop)
    {
        return new StaffPeak(null, 0, 80, start, stop, null);
    }
}
