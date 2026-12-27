//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                               B e a m S t r u c t u r e T e s t                                //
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

import org.audiveris.omr.glyph.Glyph;
import org.audiveris.omr.lag.BasicLag;
import org.audiveris.omr.run.Orientation;
import org.audiveris.omr.run.RunTableFactory;
import org.audiveris.omr.sheet.Scale;
import org.audiveris.omr.sheet.Scale.BeamScale;
import org.audiveris.omr.sheet.Scale.InterlineScale;
import org.audiveris.omr.sheet.beam.BeamsBuilder.ItemParameters;

import ij.process.ByteProcessor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import org.junit.Test;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.util.List;

/**
 * Class <code>BeamStructureTest</code> checks which thick glyphs can be split in two beams.
 */
public class BeamStructureTest
{
    //~ Static fields/initializers -----------------------------------------------------------------

    /** Interline is 20 pixels. */
    private static final ItemParameters params = new ItemParameters(
            new Scale(new InterlineScale(20, 20, 20), null, new BeamScale(12, false), null, null),
            12,
            false);

    //~ Methods ------------------------------------------------------------------------------------

    /** A black head is as thick as two beams. */
    @Test
    public void testHead ()
    {
        assertFalse(BeamStructure.isWideEnough(27, params, () -> 0.05));
        assertFalse(BeamStructure.isWideEnough(27, params, () -> 0));
    }

    /** Two heads side by side are wider, but they are round. */
    @Test
    public void testHeadPair ()
    {
        assertFalse(BeamStructure.isWideEnough(50, params, () -> 0.035));
    }

    /** The beams of a pair of notes close to each other. */
    @Test
    public void testShortBeams ()
    {
        assertTrue(BeamStructure.isWideEnough(41, params, () -> 0.011));
    }

    /** Worn beams, no need to look at their borders. */
    @Test
    public void testWideBeams ()
    {
        assertTrue(BeamStructure.isWideEnough(105, params, () -> {
            fail("Jitter is not needed");

            return 0;
        }));
    }

    /** Two beams stuck together, the lower one being shorter. */
    @Test
    public void testShorterBeamBelow ()
    {
        for (double slope : new double[] { 0, -0.15, 0.2 }) {
            final BeamStructure structure = structureOf(
                    beam(20, 220, 60, slope),
                    beam(20, 160, 73, slope));

            assertNotNull(structure.computeLines());

            final List<BeamLine> lines = structure.getLines();
            assertEquals(2, lines.size());
            checkLine(lines.get(0), 20, 220, 66, slope);
            checkLine(lines.get(1), 20, 160, 79, slope);
        }
    }

    /** Two beams at the usual distance, with ink all over the gap between them. */
    @Test
    public void testFilledGap ()
    {
        for (double slope : new double[] { 0, -0.15, 0.2 }) {
            final BeamStructure structure = structureOf(
                    beam(20, 220, 60, slope),
                    beam(20, 160, 70, slope), // The ink
                    beam(20, 160, 80, slope));

            assertNotNull(structure.computeLines());

            final List<BeamLine> lines = structure.getLines();
            assertEquals(2, lines.size());
            checkLine(lines.get(0), 20, 220, 66, slope);
            checkLine(lines.get(1), 20, 160, 86, slope);
        }
    }

    /** Two beams stuck together, the upper one being shorter. */
    @Test
    public void testShorterBeamAbove ()
    {
        for (double slope : new double[] { 0, -0.15, 0.2 }) {
            final BeamStructure structure = structureOf(
                    beam(100, 220, 60, slope),
                    beam(20, 220, 73, slope));

            assertNotNull(structure.computeLines());

            final List<BeamLine> lines = structure.getLines();
            assertEquals(2, lines.size());
            checkLine(lines.get(0), 100, 220, 66, slope);
            checkLine(lines.get(1), 20, 220, 79, slope);
        }
    }

    /** Heads which touch a beam are not a second beam. */
    @Test
    public void testHeadsOnBeam ()
    {
        final Shape one = new Ellipse2D.Double(60, 68, 27, 22);
        final Shape two = new Ellipse2D.Double(85, 68, 27, 22);

        assertNull(structureOf(beam(20, 220, 60, 0), one).computeLines());
        assertNull(structureOf(beam(20, 220, 60, 0), one, two).computeLines());
    }

    //~ Private methods ----------------------------------------------------------------------------

    /** A beam, 12 pixels high, with y as top ordinate at abscissa 0. */
    private static Shape beam (double x1,
                               double x2,
                               double y,
                               double slope)
    {
        final Path2D path = new Path2D.Double();
        path.moveTo(x1, y + (slope * x1));
        path.lineTo(x2, y + (slope * x2));
        path.lineTo(x2, y + (slope * x2) + 12);
        path.lineTo(x1, y + (slope * x1) + 12);
        path.closePath();

        return path;
    }

    private static void checkLine (BeamLine line,
                                   double x1,
                                   double x2,
                                   double y,
                                   double slope)
    {
        assertEquals(12, line.height, 1.5);
        assertEquals(x1, line.median.getX1(), 3);
        assertEquals(x2, line.median.getX2(), 3);
        assertEquals(y + (slope * x1), line.median.getY1(), 1.5);
        assertEquals(y + (slope * x2), line.median.getY2(), 1.5);
        assertEquals(1, line.getItems().size());
    }

    private static BeamStructure structureOf (Shape... shapes)
    {
        final BufferedImage img = new BufferedImage(240, 160, BufferedImage.TYPE_BYTE_GRAY);
        final Graphics2D g = img.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, 240, 160);
        g.setColor(Color.BLACK);

        for (Shape shape : shapes) {
            g.fill(shape);
        }

        g.dispose();

        return new BeamStructure(
                new Glyph(
                        0,
                        0,
                        new RunTableFactory(Orientation.VERTICAL).createTable(
                                new ByteProcessor(img))),
                new BasicLag("spotLag", Orientation.VERTICAL),
                params);
    }
}
