//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                               M e a s u r e R h y t h m T e s t                                //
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

import org.audiveris.omr.math.Rational;
import org.audiveris.omr.sheet.rhythm.MeasureRhythm.Quality;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

/**
 * Unit tests for the choice between two readings of the same measure, and for the choice of times.
 */
public class MeasureRhythmTest
{
    //~ Static fields/initializers -----------------------------------------------------------------

    private static final Rational NONE = Rational.ZERO;

    private static final Rational EIGHTH = new Rational(1, 8);

    //~ Methods ------------------------------------------------------------------------------------

    /** A correct reading always wins. */
    @Test
    public void testIsBetterThan_correct ()
    {
        final Quality correct = new Quality(true, 0, 0, NONE);
        final Quality wrong = new Quality(false, 0, 0, EIGHTH);
        assertTrue(correct.isBetterThan(wrong));
        assertFalse(wrong.isBetterThan(correct));
    }

    /** Fewer chords left over, or a shorter excess, with nothing worse. */
    @Test
    public void testIsBetterThan_onOneCriterion ()
    {
        final Quality ref = new Quality(false, 3, 3, EIGHTH);
        assertTrue(new Quality(false, 1, 1, EIGHTH).isBetterThan(ref));
        assertTrue(new Quality(false, 3, 3, NONE).isBetterThan(ref));
    }

    /** Neither the same quality nor a mixed result is better. */
    @Test
    public void testIsBetterThan_sameOrMixed ()
    {
        final Quality ref = new Quality(false, 3, 3, EIGHTH);
        assertFalse(new Quality(false, 3, 3, EIGHTH).isBetterThan(ref));
        assertFalse(new Quality(false, 4, 4, NONE).isBetterThan(ref));
        assertFalse(new Quality(false, 1, 1, new Rational(1, 4)).isBetterThan(ref));
    }

    /** A whole note printed just before the notes that move under it, in 4/4. */
    @Test
    public void testIsHeldFromStart ()
    {
        assertTrue(MeasureRhythm.isHeldFromStart(List.of(Rational.ONE), Rational.ONE, 87, 78));
    }

    /** No room under a shorter chord, even if another chord of the slot is held. */
    @Test
    public void testIsHeldFromStart_shorter ()
    {
        final Rational half = new Rational(1, 2);
        assertFalse(MeasureRhythm.isHeldFromStart(List.of(half), Rational.ONE, 87, 78));
        assertFalse(
                MeasureRhythm.isHeldFromStart(List.of(Rational.ONE, half), Rational.ONE, 87, 78));
    }

    /** A half note followed by quarters, where 4/4 was read as 2/4, or no signature is known. */
    @Test
    public void testIsHeldFromStart_wrongSignature ()
    {
        final List<Rational> half = List.of(new Rational(1, 2));
        assertFalse(MeasureRhythm.isHeldFromStart(half, new Rational(1, 2), 150, 100));
        assertFalse(MeasureRhythm.isHeldFromStart(half, null, 87, 78));
    }

    /**
     * Two chords after rests that end together in several voices: the second chord follows the
     * first one, rather than another rest.
     */
    @Test
    public void testGetPastTimes ()
    {
        final Rational half = new Rational(1, 2);
        final Rational previous = new Rational(3, 8);
        assertEquals(
                List.of(previous),
                MeasureRhythm.getPastTimes(List.of(previous, half), previous));
        assertEquals(
                List.of(EIGHTH, previous),
                MeasureRhythm.getPastTimes(List.of(EIGHTH, previous, half), previous));
    }

    /** Nothing is discarded when no later time would be left, or with no previous slot. */
    @Test
    public void testGetPastTimes_noChoice ()
    {
        final Rational half = new Rational(1, 2);
        assertEquals(List.of(), MeasureRhythm.getPastTimes(List.of(EIGHTH, half), half));
        assertEquals(List.of(), MeasureRhythm.getPastTimes(List.of(EIGHTH, half), null));
        assertEquals(List.of(), MeasureRhythm.getPastTimes(List.of(half), EIGHTH));
    }

    /**
     * A chord that comes too late for the measure goes at the first end of the previous chords, if
     * that is still within the measure.
     */
    @Test
    public void testGuessTime_firstEnd ()
    {
        assertEquals(
                new Rational(3, 4),
                MeasureRhythm.guessTime(
                        new Rational(1, 2),
                        List.of(EIGHTH, Rational.ONE, new Rational(3, 4)),
                        new Rational(1, 2),
                        Rational.ONE));
    }

    /**
     * A triplet that starts with a missing rest, against a whole note.
     */
    @Test
    public void testGuessTime_oneStep ()
    {
        assertEquals(
                new Rational(1, 12),
                MeasureRhythm.guessTime(
                        Rational.ZERO,
                        List.of(Rational.ONE),
                        new Rational(1, 12),
                        Rational.ONE));
    }

    /**
     * With no expected duration, the first end is always right.
     */
    @Test
    public void testGuessTime_noExpected ()
    {
        assertEquals(
                Rational.ONE,
                MeasureRhythm.guessTime(Rational.ZERO, List.of(Rational.ONE), EIGHTH, null));
    }

    /** A voice that fills the measure goes on with the chords printed after it. */
    @Test
    public void testMayGoOn ()
    {
        final Rational last = new Rational(3, 4);
        assertTrue(MeasureRhythm.mayGoOn(last, Rational.ONE, last, null, Rational.ONE));
        assertTrue(MeasureRhythm.mayGoOn(last, Rational.ONE, null, null, Rational.ONE));
        final Rational end = new Rational(5, 4);
        assertTrue(MeasureRhythm.mayGoOn(Rational.ONE, end, Rational.ONE, null, Rational.ONE));
    }

    /** The chords that follow a measure-long chord are played under it. */
    @Test
    public void testMayGoOn_measureLong ()
    {
        final Rational zero = Rational.ZERO;
        assertFalse(MeasureRhythm.mayGoOn(zero, Rational.ONE, zero, null, Rational.ONE));
        assertTrue(MeasureRhythm.mayGoOn(zero, EIGHTH, zero, null, Rational.ONE));
        assertTrue(MeasureRhythm.mayGoOn(zero, Rational.ONE, zero, null, null));
    }

    /** The previous slot is already as late, or a next one comes earlier. */
    @Test
    public void testMayGoOn_order ()
    {
        final Rational last = new Rational(3, 4);
        final Rational next = new Rational(7, 8);
        assertFalse(MeasureRhythm.mayGoOn(last, Rational.ONE, Rational.ONE, null, Rational.ONE));
        assertFalse(MeasureRhythm.mayGoOn(last, Rational.ONE, last, next, Rational.ONE));
        assertTrue(MeasureRhythm.mayGoOn(last, next, last, next, Rational.ONE));
    }
}
