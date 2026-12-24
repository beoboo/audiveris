//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                             N o t e H e a d s B u i l d e r T e s t                            //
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
package org.audiveris.omr.sheet.note;

import org.audiveris.omr.glyph.Shape;
import org.audiveris.omr.sig.inter.HeadInter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.awt.Rectangle;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Unit tests for the selection, in {@link NoteHeadsBuilder}, of the weak stem-less heads which
 * are backed by a good one.
 * <p>
 * Geometry is the one of a final chord of whole notes, for an interline of 20 pixels:
 * a head is 40 x 24, and pitch p stands at ordinate 100 + 10 * p.
 */
public class NoteHeadsBuilderTest
{
    //~ Static fields/initializers -----------------------------------------------------------------

    /** Maximum abscissa shift between aligned heads. */
    private static final int MAX_DX = 8;

    //~ Methods ------------------------------------------------------------------------------------

    /** The notes stacked below a good whole note are accepted, the lowest via the middle one. */
    @Test
    public void testChord ()
    {
        final HeadInter good = whole(1000, -1, 0.54);
        final HeadInter third = whole(998, 2, 0.47);
        final HeadInter fifth = whole(1001, 4, 0.41);

        final List<HeadInter> backed = NoteHeadsBuilder.selectBackedHeads(
                Arrays.asList(fifth, third),
                Arrays.asList(good),
                MAX_DX);

        assertEquals(2, backed.size());
        assertSame("Best first", third, backed.get(0));
        assertSame(fifth, backed.get(1));
    }

    /** A weak whole note far below, as in the other staff, is accepted when aligned. */
    @Test
    public void testOtherStaff ()
    {
        final HeadInter good = whole(1000, -1, 0.54);
        final HeadInter bass = whole(997, 33, 0.35);

        final List<HeadInter> backed = NoteHeadsBuilder.selectBackedHeads(
                Arrays.asList(bass),
                Arrays.asList(good),
                MAX_DX);

        assertEquals(Arrays.asList(bass), backed);
    }

    /** A candidate which is not aligned with any good head is not accepted. */
    @Test
    public void testNotAligned ()
    {
        final HeadInter good = whole(1000, -1, 0.54);
        final HeadInter elsewhere = whole(1030, 2, 0.47);

        assertTrue(
                NoteHeadsBuilder.selectBackedHeads(
                        Arrays.asList(elsewhere),
                        Arrays.asList(good),
                        MAX_DX).isEmpty());
    }

    /** With no good stem-less head around, nothing is accepted, even a whole weak chord. */
    @Test
    public void testNoGoodHead ()
    {
        final HeadInter third = whole(998, 2, 0.47);
        final HeadInter fifth = whole(1001, 4, 0.41);

        assertTrue(
                NoteHeadsBuilder.selectBackedHeads(
                        Arrays.asList(third, fifth),
                        Collections.emptyList(),
                        MAX_DX).isEmpty());
    }

    /** Another reading of the ink of the good head itself is not accepted. */
    @Test
    public void testSameInkAsGood ()
    {
        final HeadInter good = whole(1000, -1, 0.54);
        final HeadInter shifted = whole(1004, -1, 0.40); // Same pitch, slightly shifted
        final HeadInter nextPitch = whole(1001, 0, 0.35); // Adjacent pitch, same abscissa
        final HeadInter breve = head(Shape.BREVE, 994, -1, 0.33); // Another shape

        assertTrue(
                NoteHeadsBuilder.selectBackedHeads(
                        Arrays.asList(shifted, nextPitch, breve),
                        Arrays.asList(good),
                        MAX_DX).isEmpty());
    }

    /** Among several readings of the same weak ink, only the best one is accepted. */
    @Test
    public void testSameInkAmongWeaks ()
    {
        final HeadInter good = whole(1000, -1, 0.54);
        final HeadInter best = whole(999, 2, 0.47);
        final HeadInter left = whole(996, 2, 0.42);
        final HeadInter right = whole(1002, 2, 0.44);

        final List<HeadInter> backed = NoteHeadsBuilder.selectBackedHeads(
                Arrays.asList(left, best, right),
                Arrays.asList(good),
                MAX_DX);

        assertEquals(Arrays.asList(best), backed);
    }

    /**
     * A small candidate in the corner of a standard head is discarded, even when it matches a
     * bit better, and a real small head is kept against a poor standard candidate.
     * (Values observed on a scan for the former, on a grace note printed by LilyPond for the
     * latter.)
     */
    @Test
    public void testSizeTieLoser ()
    {
        final double margin = 0.15;

        assertTrue(NoteHeadsBuilder.sizeTieLoser(0.613, 0.743, margin)); // Standard is better
        assertTrue(NoteHeadsBuilder.sizeTieLoser(0.662, 0.662, margin)); // Same grades
        assertTrue(NoteHeadsBuilder.sizeTieLoser(0.655, 0.616, margin)); // Small a bit better
        assertFalse(NoteHeadsBuilder.sizeTieLoser(0.644, 0.304, margin)); // Small far better
        assertFalse(NoteHeadsBuilder.sizeTieLoser(0.765, 0.236, margin));
    }

    //------//
    // head //
    //------//
    private static HeadInter head (Shape shape,
                                   int x,
                                   int pitch,
                                   double grade)
    {
        return new HeadInter(
                new Rectangle(x, (100 + (10 * pitch)) - 12, 40, 24),
                shape,
                grade,
                null,
                (double) pitch);
    }

    //-------//
    // whole //
    //-------//
    private static HeadInter whole (int x,
                                    int pitch,
                                    double grade)
    {
        return head(Shape.WHOLE_NOTE, x, pitch, grade);
    }
}
