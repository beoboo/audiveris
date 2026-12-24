//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                  B r o k e n S t e m T e s t                                   //
//                                                                                                //
//------------------------------------------------------------------------------------------------//
package org.audiveris.omr.sheet.stem;

import org.audiveris.omr.glyph.Glyph;
import org.audiveris.omr.glyph.Shape;
import org.audiveris.omr.sheet.stem.StemItem.GapItem;
import org.audiveris.omr.sheet.stem.StemItem.HalfLinkerItem;
import org.audiveris.omr.sig.inter.BeamInter;
import org.audiveris.omr.sig.inter.HeadInter;
import org.audiveris.omr.sig.inter.Inter;
import static org.audiveris.omr.util.HorizontalSide.LEFT;
import static org.audiveris.omr.util.HorizontalSide.RIGHT;
import static org.audiveris.omr.util.VerticalSide.BOTTOM;
import static org.audiveris.omr.util.VerticalSide.TOP;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

import java.awt.Rectangle;
import java.awt.geom.Area;
import java.awt.geom.Line2D;
import java.awt.geom.Point2D;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * Tests for {@link StemBuilder#isBeamBehindGap}: a stem going up from its head, with a tiny cut
 * before its beam.
 */
public class BrokenStemTest
{
    //~ Methods ------------------------------------------------------------------------------------

    @Test
    public void beamBehindTinyGap ()
    {
        assertTrue(StemBuilder.isBeamBehindGap(List.of(head(100), gap(60, 1), beam(30)), 0, 6));
    }

    @Test
    public void beamWithNoGap ()
    {
        assertFalse(StemBuilder.isBeamBehindGap(List.of(head(100), beam(30)), 0, 6));
    }

    @Test
    public void beamBehindLargeGap ()
    {
        assertFalse(StemBuilder.isBeamBehindGap(List.of(head(100), gap(60, 7), beam(30)), 0, 6));
    }

    @Test
    public void gapWithNoBeam ()
    {
        assertFalse(StemBuilder.isBeamBehindGap(List.of(head(100), gap(60, 1)), 0, 6));
        assertFalse(StemBuilder.isBeamBehindGap(List.of(), 0, 6));
    }

    /** The other head may belong to another voice, with its own stem. */
    @Test
    public void headBetweenGapAndBeam ()
    {
        assertFalse(
                StemBuilder.isBeamBehindGap(
                        List.of(head(100), gap(80, 1), head(70), beam(30)),
                        0,
                        6));
    }

    /** Say a part of a sharp sign. */
    @Test
    public void unlikelyHead ()
    {
        assertTrue(HeadLinker.mayHaveCutStem(Shape.NOTEHEAD_BLACK, 0.65, RIGHT, TOP, 0.4));
        assertFalse(HeadLinker.mayHaveCutStem(Shape.NOTEHEAD_BLACK, 0.25, RIGHT, TOP, 0.4));
        assertFalse(HeadLinker.mayHaveCutStem(Shape.NOTEHEAD_VOID, 0.65, RIGHT, TOP, 0.4));
    }

    /** The sign that follows the head may look like a stem going down on the right side. */
    @Test
    public void wrongSideOfHead ()
    {
        assertTrue(HeadLinker.mayHaveCutStem(Shape.NOTEHEAD_BLACK, 0.65, LEFT, BOTTOM, 0.4));
        assertFalse(HeadLinker.mayHaveCutStem(Shape.NOTEHEAD_BLACK, 0.65, RIGHT, BOTTOM, 0.4));
        assertFalse(HeadLinker.mayHaveCutStem(Shape.NOTEHEAD_BLACK, 0.65, LEFT, TOP, 0.4));
    }

    /** The head shares its stump with the beam, and is thus sorted after the beam. */
    @Test
    public void headListedAfterBeam ()
    {
        assertFalse(
                StemBuilder.isBeamBehindGap(
                        List.of(head(100), gap(80, 1), beam(30), head(70)),
                        0,
                        6));
    }

    /** All heads of a chord are on the same side of the cut. */
    @Test
    public void headBeforeGap ()
    {
        assertTrue(
                StemBuilder.isBeamBehindGap(
                        List.of(head(100), head(80), gap(60, 1), beam(30)),
                        0,
                        6));
    }

    //~ Helper methods -----------------------------------------------------------------------------

    private static StemItem beam (int y)
    {
        return new HalfLinkerItem(new FakeHalfLinker(y, new BeamInter(1.0)), 0);
    }

    private static StemItem gap (int y,
                                 int height)
    {
        return new GapItem(new Line2D.Double(100, y - height, 100, y));
    }

    private static StemItem head (int y)
    {
        final HeadInter head = new HeadInter(
                new Rectangle(80, y - 5, 20, 10),
                Shape.NOTEHEAD_BLACK,
                1.0,
                null,
                0.0);

        return new HalfLinkerItem(new FakeHalfLinker(y, head), 0);
    }

    //~ Inner classes ------------------------------------------------------------------------------

    /** Minimal linker, with just a position and a source (either head or beam). */
    private static class FakeHalfLinker
            extends StemHalfLinker
    {
        private final Point2D refPt;

        private final Inter source;

        FakeHalfLinker (double refY,
                        Inter source)
        {
            this.refPt = new Point2D.Double(100, refY);
            this.source = source;
        }

        @Override
        public Collection<? extends StemHalfLinker> getHalfLinkers ()
        {
            return Collections.emptyList();
        }

        @Override
        public String getId ()
        {
            return "fake-" + refPt.getY();
        }

        @Override
        public Area getLookupArea ()
        {
            return null;
        }

        @Override
        public Point2D getReferencePoint ()
        {
            return refPt;
        }

        @Override
        public Inter getSource ()
        {
            return source;
        }

        @Override
        public Glyph getStump ()
        {
            return null;
        }

        @Override
        public Line2D getTheoreticalLine ()
        {
            return null;
        }

        @Override
        public boolean isClosed ()
        {
            return false;
        }

        @Override
        public boolean isLinked ()
        {
            return false;
        }

        @Override
        public void setClosed (boolean closed)
        {
        }

        @Override
        public void setLinked (boolean linked)
        {
        }
    }
}
