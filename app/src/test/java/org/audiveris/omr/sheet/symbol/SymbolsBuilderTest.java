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
}
