//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                   O p e n B e a m s T e s t                                    //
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
package org.audiveris.omr.sheet.beam;

import org.audiveris.omr.sig.inter.BeamInter;
import static org.audiveris.omr.util.HorizontalSide.LEFT;
import static org.audiveris.omr.util.HorizontalSide.RIGHT;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import ij.gui.Roi;
import ij.process.ByteProcessor;

import java.awt.Point;
import java.awt.geom.Line2D;
import java.awt.geom.Point2D;

/**
 * Class <code>OpenBeamsTest</code> checks how a beam is cut or extended, and when the ink of a lost
 * beam is free.
 */
public class OpenBeamsTest
{
    //~ Methods ------------------------------------------------------------------------------------

    /** A cut beam keeps its slope and its other end. */
    @Test
    public void testMoveEnd ()
    {
        final BeamInter beam = beam(100, 200, 300, 240);
        beam.moveEnd(RIGHT, new Point2D.Double(250, 230));
        assertLine(100, 200, 250, 230, beam);

        beam.moveEnd(LEFT, new Point2D.Double(150, 210));
        assertLine(150, 210, 250, 230, beam);
        assertTrue(beam.getArea().contains(200, 224));
        assertFalse("Beyond the cut", beam.getArea().contains(280, 236));
    }

    /** Two beams of a pile, as seen in b03-p17: 14 pixels between two beams of 12 pixels. */
    @Test
    public void testPile ()
    {
        final BeamInter beam = beam(571, 2630, 640, 2629);
        assertFalse(OpenBeams.isSameInk(beam, beam(485, 2616, 764, 2616), 0));
        assertFalse(OpenBeams.isSameInk(beam, beam(571, 2645, 641, 2644), 0));
        assertFalse("Next group", OpenBeams.isSameInk(beam, beam(661, 2630, 765, 2630), 0));
        assertTrue("Next piece", OpenBeams.isSameInk(beam, beam(643, 2629, 765, 2629), 5));
    }

    /** A hook is one step away from a beam, ledgers below high notes are not (b10-p23 bar 6). */
    @Test
    public void testHookStep ()
    {
        final Line2D beam = new Line2D.Double(1166, 1392, 1315, 1385);
        final double il = 17;
        assertTrue(step(new Line2D.Double(1290, 1370, 1314, 1369), beam, il));
        assertFalse("Ledgers", step(new Line2D.Double(1220, 1358, 1260, 1358), beam, il));
        assertFalse("Same ink", step(new Line2D.Double(1220, 1389, 1260, 1388), beam, il));
        assertFalse("Beside", step(new Line2D.Double(1320, 1370, 1344, 1369), beam, il));
    }

    private static boolean step (Line2D hook,
                                 Line2D beam,
                                 double il)
    {
        return BeamsBuilder.isStep(hook, beam, 0.4 * il, 1.22 * il);
    }

    /** Another reading of the same beam, or of a part of it. */
    @Test
    public void testSameInk ()
    {
        final BeamInter beam = beam(100, 200, 300, 240);
        assertTrue(OpenBeams.isSameInk(beam, beam(102, 203, 298, 239), 0));
        assertTrue(OpenBeams.isSameInk(beam, beam(200, 220, 300, 240), 0));
        assertTrue(OpenBeams.isSameInk(beam(200, 220, 300, 240), beam, 0));
    }

    /** The heads of a beam are away from it, whereas a blob in its ink is not. */
    @Test
    public void testCrossing ()
    {
        final BeamInter beam = beam(100, 200, 300, 240);
        assertTrue(OpenBeams.isCrossing(beam, new Point(200, 222)));
        assertFalse(OpenBeams.isCrossing(beam, new Point(200, 280)));
        assertFalse(OpenBeams.isCrossing(beam, new Point(320, 244)));
    }

    /** The ink of a beam which gets less and less steep, with staff lines and a stem. */
    @Test
    public void testBentBeam ()
    {
        final ByteProcessor ink = staff();
        double y = 150;

        for (int x = 300; x >= 200; x--) {
            fill(ink, x, (int) Math.rint(y) - 6, 1, 12);
            y += 0.2 * ((x - 150) / 150.0);
        }

        fill(ink, 240, 100, 4, 100); // Stem
        final Double yEnd = OpenBeams.followInk(ink, new Point(300, 150), -0.2, 12, 200);
        assertNotNull(yEnd);
        assertEquals(y, yEnd, 2);
        assertNull("Beyond", OpenBeams.followInk(ink, new Point(300, 150), -0.2, 12, 150));
    }

    /** No beam ink: just the staff lines, or a large hole in the beam. */
    @Test
    public void testNoBeam ()
    {
        final ByteProcessor ink = staff();
        assertNull(OpenBeams.followInk(ink, new Point(200, 141), 0, 12, 280));

        fill(ink, 200, 135, 30, 12);
        fill(ink, 250, 135, 30, 12);
        assertNull(OpenBeams.followInk(ink, new Point(200, 141), 0, 12, 280));

        fill(ink, 230, 135, 12, 12);
        assertNotNull("Small hole", OpenBeams.followInk(ink, new Point(200, 141), 0, 12, 280));

        fill(ink, 242, 135, 8, 12);
        assertEquals(141, OpenBeams.followInk(ink, new Point(200, 141), 0, 12, 279), 1);
    }

    private static ByteProcessor staff ()
    {
        final ByteProcessor ink = new ByteProcessor(400, 300);
        ink.invert(); // White

        for (int i = 0; i < 5; i++) {
            fill(ink, 0, 100 + (i * 20), 400, 2);
        }

        return ink;
    }

    private static void fill (ByteProcessor ink,
                              int x,
                              int y,
                              int width,
                              int height)
    {
        ink.setValue(0);
        ink.fill(new Roi(x, y, width, height));
    }

    private static void assertLine (double x1,
                                    double y1,
                                    double x2,
                                    double y2,
                                    BeamInter beam)
    {
        final Line2D median = beam.getMedian();
        assertEquals(x1, median.getX1(), 0.001);
        assertEquals(y1, median.getY1(), 0.001);
        assertEquals(x2, median.getX2(), 0.001);
        assertEquals(y2, median.getY2(), 0.001);
    }

    private static BeamInter beam (int x1,
                                   int y1,
                                   int x2,
                                   int y2)
    {
        return new BeamInter(0.6, new Line2D.Double(x1, y1, x2, y2), 12);
    }
}
