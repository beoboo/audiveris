//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                             S m a l l C h o r d I n t e r T e s t                              //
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

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Collections;
import java.util.List;

/**
 * Class <code>SmallChordInterTest</code> checks how normal notes printed small are told from grace
 * notes.
 * <p>
 * Abscissae are the ones of real pages, with an interline of 20 pixels or so.
 */
public class SmallChordInterTest
{
    //~ Static fields/initializers -----------------------------------------------------------------

    /** 1.6 interline. */
    private static final double MIN_RUN_DX = 1.6 * 20;

    /** 2.5 interlines. */
    private static final double MIN_PAIR_DX = 2.5 * 20;

    //~ Methods ------------------------------------------------------------------------------------

    /** The tightest run of the left hand printed small, one single beam. */
    @Test
    public void testIsPlainRun_smallHand ()
    {
        assertTrue(isPlainRun(1, 1587, 1625, 1662, 1702));
    }

    /** The order of chords does not matter. */
    @Test
    public void testIsPlainRun_anyOrder ()
    {
        assertTrue(isPlainRun(1, 1702, 1587, 1662, 1625));
    }

    /** A grace group, packed before its main note. */
    @Test
    public void testIsPlainRun_graceGroup ()
    {
        assertFalse(isPlainRun(2, 1625, 1650, 1672, 1695));
    }

    /** A grace group with one single beam is still packed. */
    @Test
    public void testIsPlainRun_graceGroupWithOneBeam ()
    {
        assertFalse(isPlainRun(1, 474, 499, 525));
    }

    /** Several beams: perhaps grace notes with accidentals, which push them apart. */
    @Test
    public void testIsPlainRun_severalBeams ()
    {
        assertFalse(isPlainRun(2, 1587, 1625, 1662, 1702));
    }

    /** Two grace notes, perhaps with an accidental in between. */
    @Test
    public void testIsPlainRun_gracePair ()
    {
        assertFalse(isPlainRun(1, 803, 828));
        assertFalse(isPlainRun(1, 803, 845));
    }

    /** Two notes really far apart. */
    @Test
    public void testIsPlainRun_widePair ()
    {
        assertTrue(isPlainRun(1, 517, 592));
    }

    /** One note tells nothing. */
    @Test
    public void testIsPlainRun_tooFew ()
    {
        assertFalse(isPlainRun(1, 517));
        assertFalse(isPlainRun(1));
    }

    private static boolean isPlainRun (int beamCount,
                                       Integer... abscissae)
    {
        final List<Integer> list = (abscissae.length == 0) ? Collections.emptyList()
                : List.of(abscissae);

        return SmallChordInter.isPlainRun(list, beamCount, MIN_RUN_DX, MIN_PAIR_DX);
    }
}
