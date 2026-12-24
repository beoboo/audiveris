//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                              S y m b o l s B u i l d e r T e s t                               //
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
package org.audiveris.omr.sheet.symbol;

import org.audiveris.omr.classifier.Evaluation;
import org.audiveris.omr.glyph.Shape;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

import java.awt.Rectangle;

/**
 * Unitary tests for class <code>SymbolsBuilder</code>.
 */
public class SymbolsBuilderTest
{
    //~ Static fields/initializers -----------------------------------------------------------------

    private static final double DELTA = 1e-9;

    //~ Methods ------------------------------------------------------------------------------------

    /**
     * A treble clef change the classifier hesitates about the size of is one clef, graded with
     * the confidence that it is a treble clef.
     * (Values observed on a clef change printed by LilyPond, where each size alone was too weak
     * to survive and the clef change was lost.)
     */
    @Test
    public void testPoolClefSizes_bothSizes ()
    {
        final Evaluation[] evals = SymbolsBuilder.poolClefSizes(
                new Evaluation[] { new Evaluation(Shape.G_CLEF_SMALL, 0.49962), new Evaluation(
                        Shape.G_CLEF,
                        0.33725) });

        assertEquals(1, evals.length);
        assertEquals(Shape.G_CLEF_SMALL, evals[0].shape);
        assertEquals(0.83687, evals[0].grade, DELTA);
    }

    /**
     * Same thing for a bass clef, with the standard size as the better one.
     */
    @Test
    public void testPoolClefSizes_bassClef ()
    {
        final Evaluation[] evals = SymbolsBuilder.poolClefSizes(
                new Evaluation[] { new Evaluation(Shape.F_CLEF, 0.6), new Evaluation(
                        Shape.F_CLEF_SMALL,
                        0.5) });

        assertEquals(1, evals.length);
        assertEquals(Shape.F_CLEF, evals[0].shape);
        assertEquals(1.0, evals[0].grade, DELTA); // Capped
    }

    /**
     * Different clefs, or a clef and anything else, are left as they are.
     */
    @Test
    public void testPoolClefSizes_unrelated ()
    {
        final Evaluation[] evals = SymbolsBuilder.poolClefSizes(
                new Evaluation[] { new Evaluation(Shape.G_CLEF_SMALL, 0.5), new Evaluation(
                        Shape.F_CLEF,
                        0.3) });

        assertEquals(2, evals.length);
        assertEquals(Shape.G_CLEF_SMALL, evals[0].shape);
        assertEquals(0.5, evals[0].grade, DELTA);
        assertEquals(Shape.F_CLEF, evals[1].shape);
        assertEquals(0.3, evals[1].grade, DELTA);

        final Evaluation[] others = SymbolsBuilder.poolClefSizes(
                new Evaluation[] { new Evaluation(Shape.FLAG_1, 0.5), new Evaluation(
                        Shape.G_CLEF,
                        0.3) });

        assertEquals(2, others.length);
        assertEquals(0.5, others[0].grade, DELTA);
        assertEquals(0.3, others[1].grade, DELTA);
    }

    /**
     * No evaluation at all is fine.
     */
    @Test
    public void testPoolClefSizes_empty ()
    {
        assertEquals(0, SymbolsBuilder.poolClefSizes(new Evaluation[0]).length);
    }

    /**
     * The grade given to the standard flag is added to the small flag of the same direction,
     * the standard flag is left as it is.
     * (Values observed on the slashed flag of a grace note printed by LilyPond, where the small
     * flag alone was too weak to survive and the grace note came out as a small quarter.)
     */
    @Test
    public void testPoolFlagSizes_bothSizes ()
    {
        final Evaluation[] evals = SymbolsBuilder.poolFlagSizes(
                new Evaluation[] { new Evaluation(Shape.FLAG_1, 0.21142), new Evaluation(
                        Shape.SMALL_FLAG_SLASH,
                        0.16092) });

        assertEquals(2, evals.length);
        assertEquals(Shape.SMALL_FLAG_SLASH, evals[0].shape);
        assertEquals(0.37234, evals[0].grade, DELTA);
        assertEquals(Shape.FLAG_1, evals[1].shape);
        assertEquals(0.21142, evals[1].grade, DELTA);
    }

    /**
     * Only the best small flag receives the grade of the standard flag.
     */
    @Test
    public void testPoolFlagSizes_twoSmalls ()
    {
        final Evaluation[] evals = SymbolsBuilder.poolFlagSizes(
                new Evaluation[] { new Evaluation(Shape.SMALL_FLAG, 0.4), new Evaluation(
                        Shape.FLAG_1,
                        0.3), new Evaluation(Shape.SMALL_FLAG_SLASH, 0.2) });

        assertEquals(3, evals.length);
        assertEquals(Shape.SMALL_FLAG, evals[0].shape);
        assertEquals(0.7, evals[0].grade, DELTA);
        assertEquals(Shape.FLAG_1, evals[1].shape);
        assertEquals(0.3, evals[1].grade, DELTA);
        assertEquals(Shape.SMALL_FLAG_SLASH, evals[2].shape);
        assertEquals(0.2, evals[2].grade, DELTA);
    }

    /**
     * With no small flag proposed, a plain small flag is proposed with the grade of the standard
     * flag of the same direction.
     */
    @Test
    public void testPoolFlagSizes_standardOnly ()
    {
        final Evaluation[] evals = SymbolsBuilder.poolFlagSizes(
                new Evaluation[] { new Evaluation(Shape.FLAG_1_DOWN, 0.9) });

        assertEquals(2, evals.length);
        assertEquals(Shape.FLAG_1_DOWN, evals[0].shape);
        assertEquals(0.9, evals[0].grade, DELTA);
        assertEquals(Shape.SMALL_FLAG_DOWN, evals[1].shape);
        assertEquals(0.9, evals[1].grade, DELTA);
    }

    /**
     * Flags of opposite directions, flags with several hooks and other shapes are not pooled.
     */
    @Test
    public void testPoolFlagSizes_unrelated ()
    {
        final Evaluation[] evals = SymbolsBuilder.poolFlagSizes(
                new Evaluation[] { new Evaluation(Shape.FLAG_2, 0.5), new Evaluation(
                        Shape.SMALL_FLAG_SLASH_DOWN,
                        0.3), new Evaluation(Shape.QUARTER_REST, 0.2) });

        assertEquals(3, evals.length);
        assertEquals(Shape.FLAG_2, evals[0].shape);
        assertEquals(0.5, evals[0].grade, DELTA);
        assertEquals(Shape.SMALL_FLAG_SLASH_DOWN, evals[1].shape);
        assertEquals(0.3, evals[1].grade, DELTA);
        assertEquals(Shape.QUARTER_REST, evals[2].shape);
        assertEquals(0.2, evals[2].grade, DELTA);

        assertEquals(0, SymbolsBuilder.poolFlagSizes(new Evaluation[0]).length);
    }

    /**
     * A small head has a standard counterpart, any other shape is returned as it is.
     */
    @Test
    public void testStandardOf ()
    {
        assertEquals(Shape.NOTEHEAD_BLACK, SymbolsBuilder.standardOf(Shape.NOTEHEAD_BLACK_SMALL));
        assertEquals(Shape.NOTEHEAD_VOID, SymbolsBuilder.standardOf(Shape.NOTEHEAD_VOID_SMALL));
        assertEquals(Shape.WHOLE_NOTE, SymbolsBuilder.standardOf(Shape.WHOLE_NOTE_SMALL));
        assertEquals(Shape.BREVE, SymbolsBuilder.standardOf(Shape.BREVE_SMALL));
        assertEquals(Shape.NOTEHEAD_BLACK, SymbolsBuilder.standardOf(Shape.NOTEHEAD_BLACK));
    }

    /**
     * The core of a head box is its central half: a symbol must cover it to be made of the
     * ink of the head, a symbol that just reaches the box does not.
     */
    @Test
    public void testCoreOf ()
    {
        assertEquals(new Rectangle(1869, 3034, 11, 8), SymbolsBuilder.coreOf(
                new Rectangle(1865, 3030, 19, 16)));

        // Never empty
        assertEquals(new Rectangle(10, 20, 1, 1), SymbolsBuilder.coreOf(
                new Rectangle(10, 20, 1, 1)));
    }
}
