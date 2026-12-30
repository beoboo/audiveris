//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                             T u p l e t G e n e r a t o r T e s t                              //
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
import org.audiveris.omr.score.TimeRational;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Unit tests for the rule by which {@link TupletGenerator} takes a beam group for a run of
 * tuplets printed without their sign.
 */
public class TupletGeneratorTest
{
    //~ Static fields/initializers -----------------------------------------------------------------

    private static final Rational EIGHTH = new Rational(1, 8);

    private static final Rational SIXTEENTH = new Rational(1, 16);

    //~ Methods ------------------------------------------------------------------------------------

    /** Runs of 3, 6 or 12 equal notes may be tuplets. */
    @Test
    public void testIsTupletRun_equalNotes ()
    {
        assertTrue(TupletGenerator.isTupletRun(run(3, EIGHTH), false));
        assertTrue(TupletGenerator.isTupletRun(run(6, EIGHTH), false));
        assertTrue(TupletGenerator.isTupletRun(run(12, SIXTEENTH), false));
    }

    /** Other counts are plain groups. */
    @Test
    public void testIsTupletRun_otherCounts ()
    {
        assertFalse(TupletGenerator.isTupletRun(run(0, EIGHTH), false));
        assertFalse(TupletGenerator.isTupletRun(run(2, EIGHTH), false));
        assertFalse(TupletGenerator.isTupletRun(run(4, SIXTEENTH), false));
        assertFalse(TupletGenerator.isTupletRun(run(8, SIXTEENTH), false));
    }

    /** One eighth and two sixteenths make a plain beat. */
    @Test
    public void testIsTupletRun_mixedNotes ()
    {
        assertFalse(
                TupletGenerator.isTupletRun(Arrays.asList(EIGHTH, SIXTEENTH, SIXTEENTH), false));
    }

    /** Dotted notes are not considered, nor chords with no duration. */
    @Test
    public void testIsTupletRun_dottedOrUnknown ()
    {
        assertFalse(TupletGenerator.isTupletRun(run(3, new Rational(3, 16)), false));
        assertFalse(TupletGenerator.isTupletRun(run(3, null), false));
    }

    /** In 6/8, three eighths or six sixteenths are a plain beat, but three sixteenths are not. */
    @Test
    public void testIsTupletRun_compoundTime ()
    {
        assertFalse(TupletGenerator.isTupletRun(run(3, EIGHTH), true));
        assertFalse(TupletGenerator.isTupletRun(run(6, SIXTEENTH), true));
        assertTrue(TupletGenerator.isTupletRun(run(3, SIXTEENTH), true));
    }

    /** Stems of a quintuplet with an accidental, then of six notes when one of them is missed. */
    @Test
    public void testIsEvenlySpaced ()
    {
        assertTrue(TupletGenerator.isEvenlySpaced(List.of(100, 131, 160, 204, 233)));
        assertFalse(TupletGenerator.isEvenlySpaced(List.of(293, 349, 378, 437, 467)));
        assertFalse(TupletGenerator.isEvenlySpaced(List.of(100, 100, 130, 160, 190)));
    }

    /** Groups of 5 or 10 equal notes may be quintuplets, but are no run of triplets. */
    @Test
    public void testIsFiveRun ()
    {
        assertTrue(TupletGenerator.isFiveRun(run(5, SIXTEENTH)));
        assertTrue(TupletGenerator.isFiveRun(run(10, SIXTEENTH)));
        assertFalse(TupletGenerator.isTupletRun(run(5, SIXTEENTH), false));
        assertFalse(TupletGenerator.isTupletRun(run(10, SIXTEENTH), false));
    }

    /** Other counts, mixed notes, dotted notes and chords with no duration are no quintuplets. */
    @Test
    public void testIsFiveRun_others ()
    {
        assertFalse(TupletGenerator.isFiveRun(run(0, SIXTEENTH)));
        assertFalse(TupletGenerator.isFiveRun(run(4, SIXTEENTH)));
        assertFalse(TupletGenerator.isFiveRun(run(6, SIXTEENTH)));
        assertFalse(
                TupletGenerator.isFiveRun(
                        Arrays.asList(EIGHTH, SIXTEENTH, SIXTEENTH, SIXTEENTH, SIXTEENTH)));
        assertFalse(TupletGenerator.isFiveRun(run(5, new Rational(3, 32))));
        assertFalse(TupletGenerator.isFiveRun(run(5, null)));
    }

    @Test
    public void testIsCompound ()
    {
        assertTrue(TupletGenerator.isCompound(new TimeRational(6, 8)));
        assertTrue(TupletGenerator.isCompound(new TimeRational(3, 8)));
        assertFalse(TupletGenerator.isCompound(new TimeRational(3, 4)));
        assertFalse(TupletGenerator.isCompound(new TimeRational(4, 4)));
        assertFalse(TupletGenerator.isCompound(null));
    }

    private static List<Rational> run (int count,
                                       Rational duration)
    {
        return Collections.nCopies(count, duration);
    }
}
