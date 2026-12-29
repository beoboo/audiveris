//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                    L o s t H e a d s T e s t                                   //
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

import static org.audiveris.omr.sheet.note.LostHeads.isBeamCrossed;
import static org.audiveris.omr.sheet.note.LostHeads.isCleanStem;
import static org.audiveris.omr.sheet.note.LostHeads.isLink;
import static org.audiveris.omr.sheet.note.LostHeads.isPoorReading;
import static org.audiveris.omr.sheet.note.LostHeads.isSameInk;
import static org.audiveris.omr.sheet.note.LostHeads.isStem;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Before;
import org.junit.Test;

import ij.process.ByteProcessor;

import java.awt.Rectangle;
import java.awt.geom.Line2D;

/**
 * Class <code>LostHeadsTest</code> checks how the ink of a stem is followed from a black head, on
 * small drawings, and when this ink is enough for a stem.
 */
public class LostHeadsTest
{
    private static final int INTERLINE = 20;

    private static final int STEM = 4;

    /** The stem goes up from its right side, or down from its left side. */
    private static final Rectangle HEAD = new Rectangle(100, 200, 24, 20);

    private ByteProcessor ink;

    @Before
    public void setUp ()
    {
        ink = new ByteProcessor(300, 400);
        ink.invert(); // White

        for (int i = 0; i < 5; i++) {
            fill(0, 160 + (i * INTERLINE), 300, 2); // Staff lines
        }

        fill(HEAD.x, HEAD.y, HEAD.width, HEAD.height);
    }

    @Test
    public void testNoStem ()
    {
        for (int dir : new int[] { -1, 1 }) {
            assertFalse(isLink(trace(dir)));
            assertFalse(isStem(trace(dir)));
            assertFalse(isCleanStem(trace(dir)));
        }
    }

    @Test
    public void testFullStem ()
    {
        fill(120, 140, STEM, 60);

        final StemTrace trace = trace(-1);
        assertTrue(isStem(trace));
        assertTrue(isCleanStem(trace));
        assertEquals(140, trace.getTail());
        assertEquals(3.5, trace.getLength(), 0.01);
        assertEquals(1.0, trace.getRatio(), 0.01);
        assertFalse(isStem(trace(1)));

        final Line2D line = trace.getLine(trace.getTail());
        assertEquals(121.5, line.getX1(), 0.6);
        assertEquals(121.5, line.getX2(), 0.6);
        assertEquals(140, line.getY1(), 0.01);
        assertEquals(210, line.getY2(), 0.01);
    }

    @Test
    public void testSlantedStem ()
    {
        for (int y = 220; y < 290; y++) {
            fill(100 + ((y - 220) / 14), y, STEM, 1);
        }

        final StemTrace trace = trace(1);
        assertTrue(isCleanStem(trace));
        assertEquals(289, trace.getTail());

        final Line2D line = trace.getLine(trace.getTail());
        assertEquals(5, line.getX2() - line.getX1(), 1.5);
    }

    @Test
    public void testBrokenStem ()
    {
        fill(120, 140, STEM, 25);
        fill(120, 174, STEM, 26);

        final StemTrace trace = trace(-1);
        assertEquals(140, trace.getTail());
        assertTrue(isStem(trace));
        assertFalse(isCleanStem(trace));
    }

    @Test
    public void testShortStem ()
    {
        fill(120, 170, STEM, 30);
        assertTrue(isCleanStem(trace(-1)));

        // Too short to be created, but long enough to reach a stem
        ink.setColor(255);
        fill(120, 162, STEM, 17);
        assertFalse(isStem(trace(-1)));
        assertFalse(isCleanStem(trace(-1)));
        assertTrue(isLink(trace(-1)));
    }

    @Test
    public void testSpecks ()
    {
        // One third of a stem, up to a beam
        fill(120, 185, STEM, 5);
        fill(120, 170, STEM, 6);
        fill(120, 145, STEM, 8);
        fill(120, 120, 80, 10);

        final StemTrace trace = trace(-1);
        assertEquals(121.5, trace.getX(), 1.0); // On these specks, though there is mostly white
        assertFalse(isStem(trace));
        assertEquals(0.33, trace.getPartRatio(125), 0.01);
        assertEquals(0.1, trace.getOppositeInk(), 0.01); // Just a staff line
        assertEquals(0, trace(1).getPartRatio(270), 0.01);

        final StemTrace.Pixels pixels = trace.getPixels(125);
        assertEquals(75, pixels.buffer().getHeight());
        assertEquals(125, pixels.top());
        assertTrue(pixels.left() <= 120);
        assertTrue((pixels.left() + pixels.buffer().getWidth()) >= (120 + STEM));
        assertEquals(0, pixels.buffer().get(121 - pixels.left(), 187 - pixels.top()));
        assertEquals(255, pixels.buffer().get(121 - pixels.left(), 192 - pixels.top()));
    }

    @Test
    public void testSharp ()
    {
        // The bars of a sharp stick out on both sides of the blob in its middle
        fill(120, 185, STEM, 50);
        assertTrue(trace(-1).getOppositeInk() > 0.5);
    }

    @Test
    public void testBeamCrossed ()
    {
        // A quarter note, its stem crosses the staff lines and ends on a fingering digit
        fill(120, 130, STEM, 70);
        fill(114, 120, 16, 14);
        assertFalse(isBeamCrossed(trace(-1)));

        // First note of a group, then last one, then a note inside the group
        for (Rectangle beam : new Rectangle[] {
                new Rectangle(120, 125, 80, 11),
                new Rectangle(44, 125, 80, 11),
                new Rectangle(60, 125, 120, 11) }) {
            setUp();
            fill(120, 125, STEM, 75);
            fill(beam.x, beam.y, beam.width, beam.height);
            assertTrue(isBeamCrossed(trace(-1)));
            assertFalse(isBeamCrossed(trace(1)));
        }
    }

    @Test
    public void testSameInk ()
    {
        assertTrue(isSameInk(HEAD, HEAD));
        assertTrue(isSameInk(HEAD, new Rectangle(102, 210, 24, 20)));

        // The next heads in a chord
        assertFalse(isSameInk(HEAD, new Rectangle(100, 220, 24, 20)));
        assertFalse(isSameInk(HEAD, new Rectangle(121, 210, 24, 20)));
    }

    @Test
    public void testPoorReading ()
    {
        // A good head, one step above a poor one
        assertTrue(isPoorReading(0.46, 2, 0.74, 1));

        // Same pitch, or not so poor
        assertFalse(isPoorReading(0.46, 1, 0.74, 1));
        assertFalse(isPoorReading(0.62, 2, 0.74, 1));
        assertFalse(isPoorReading(0.80, 2, 0.74, 1));
    }

    private void fill (int x,
                       int y,
                       int width,
                       int height)
    {
        ink.setRoi(x, y, width, height);
        ink.fill();
        ink.resetRoi();
    }

    private StemTrace trace (int dir)
    {
        return StemTrace.trace(ink, HEAD, dir, INTERLINE, STEM);
    }
}
