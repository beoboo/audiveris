//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                            A c c i d e n t a l F i n d e r T e s t                             //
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

import org.audiveris.omr.glyph.Shape;
import org.audiveris.omr.sheet.symbol.AccidentalFinder.Candidate;
import org.audiveris.omr.ui.symbol.MusicFamily;
import org.audiveris.omr.ui.symbol.MusicFont;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

import ij.process.ByteProcessor;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.function.Consumer;

/**
 * Class <code>AccidentalFinderTest</code> checks what is found on the left side of a note head.
 */
public class AccidentalFinderTest
{
    //~ Static fields/initializers -----------------------------------------------------------------

    /** Interline of the images. */
    private static final int IL = 20;

    /** Minimum grade required by {@link AccidentalChecker}. */
    private static final double MIN = 0.72;

    /** The note head. */
    private static final Rectangle HEAD = new Rectangle(5 * IL, 4 * IL, (13 * IL) / 10, IL);

    //~ Methods ------------------------------------------------------------------------------------

    /** A font which is not one of the models, far from the head or touching it, thin or heavy. */
    @Test
    public void testAccidentals ()
    {
        for (double gap : new double[] { 0.5, 0.2, 0, -0.1 }) {
            for (int bold = 0; bold <= 2; bold++) {
                check(Shape.SHARP, 2.7, 0.5, gap, bold);
                check(Shape.NATURAL, 2.7, 0.5, gap, bold);
                check(Shape.FLAT, 2.4, 0.715, gap, bold);
            }
        }
    }

    @Test
    public void testBeam ()
    {
        checkNone("Beam", g -> {
            final Path2D beam = new Path2D.Double();
            beam.moveTo(HEAD.x - (4 * IL), HEAD.y);
            beam.lineTo(HEAD.x - (IL / 5), HEAD.y - (IL / 2));
            beam.lineTo(HEAD.x - (IL / 5), HEAD.y);
            beam.lineTo(HEAD.x - (4 * IL), HEAD.y + (IL / 2));
            beam.closePath();
            g.fill(beam);
        });
    }

    @Test
    public void testDigits ()
    {
        for (Shape digit : new Shape[] {
                Shape.TIME_ONE,
                Shape.TIME_TWO,
                Shape.TIME_THREE,
                Shape.TIME_FOUR,
                Shape.TIME_FIVE }) {
            for (double height : new double[] { 1.3, 1.7, 2.1 }) {
                checkNone(
                        digit + " " + height,
                        g -> paint(g, digit, height * IL, 0.5, HEAD.x - (0.2 * IL), 0));
            }
        }
    }

    @Test
    public void testNothing ()
    {
        assertTrue(find(g -> {}, false).isEmpty());
    }

    /** The previous note, with its stem. */
    @Test
    public void testNote ()
    {
        for (int up = 0; up <= 1; up++) {
            final int yStem = (up == 1) ? (HEAD.y - (3 * IL)) : (HEAD.y + (IL / 2));
            final double xStem = HEAD.x - ((up == 1) ? 0.4 : 1.6) * IL;

            checkNone("Note, stem up:" + up, g -> {
                g.fill(new Ellipse2D.Double(HEAD.x - (1.6 * IL), HEAD.y, 1.3 * IL, IL));
                g.fill(new Rectangle2D.Double(xStem, yStem, 3, 3.5 * IL));
            });
        }
    }

    /** An area which is not acceptable, because it belongs to something else. */
    @Test
    public void testObstacle ()
    {
        final Consumer<Graphics2D> sharp = g -> paint(
                g,
                Shape.SHARP,
                2.7 * IL,
                0.5,
                HEAD.x - (0.2 * IL),
                0);

        assertFalse(find(sharp, false).isEmpty());
        assertTrue(find(sharp, true).isEmpty());
    }

    private static void check (Shape shape,
                               double height,
                               double pitchRatio,
                               double gap,
                               int bold)
    {
        final List<Candidate> found = find(
                g -> paint(g, shape, height * IL, pitchRatio, HEAD.x - (gap * IL), bold),
                false);
        final String msg = shape + " gap:" + gap + " bold:" + bold + " " + found;

        assertFalse(msg, found.isEmpty());
        assertEquals(msg, shape, found.get(0).shape);
        assertTrue(msg, found.get(0).grade >= MIN);
    }

    private static void checkNone (String name,
                                   Consumer<Graphics2D> painter)
    {
        for (Candidate candidate : find(painter, false)) {
            assertTrue(name + " " + candidate, candidate.grade < MIN);
        }
    }

    /**
     * Paint a head and something else, and look for an accidental on the left side of the head.
     *
     * @param painter  to paint something else
     * @param obstacle true if the left side of the head is not acceptable
     * @return the accidentals found
     */
    private static List<Candidate> find (Consumer<Graphics2D> painter,
                                         boolean obstacle)
    {
        final BufferedImage img = new BufferedImage(
                10 * IL,
                9 * IL,
                BufferedImage.TYPE_BYTE_GRAY);
        final Graphics2D g = img.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, img.getWidth(), img.getHeight());
        g.setColor(Color.BLACK);
        g.fill(new Ellipse2D.Double(HEAD.x, HEAD.y, HEAD.width, HEAD.height));
        painter.accept(g);
        g.dispose();

        final ByteProcessor buffer = new ByteProcessor(img);
        buffer.threshold(127);

        return new AccidentalFinder(buffer).find(HEAD, IL, box -> !obstacle);
    }

    /**
     * Paint a music sign on the left side of the head.
     *
     * @param g          graphics context
     * @param shape      the sign
     * @param height     height of the sign, in pixels
     * @param pitchRatio what is at the height of the head, as a ratio of the sign height
     * @param right      abscissa of the right side of the sign
     * @param bold       additional thickness, in pixels
     */
    private static void paint (Graphics2D g,
                               Shape shape,
                               double height,
                               double pitchRatio,
                               double right,
                               int bold)
    {
        final java.awt.Shape outline = MusicFont.getBaseFontBySize(MusicFamily.Primus, 200) //
                .layoutShapeByCode(shape).getOutline(null);
        final Rectangle2D box = outline.getBounds2D();
        final double scale = height / box.getHeight();
        final AffineTransform at = AffineTransform.getTranslateInstance(
                right - (box.getWidth() * scale),
                HEAD.getCenterY() - (pitchRatio * height));
        at.scale(scale, scale);
        at.translate(-box.getX(), -box.getY());

        final java.awt.Shape sign = at.createTransformedShape(outline);
        g.fill(sign);

        if (bold > 0) {
            g.setStroke(new BasicStroke(bold));
            g.draw(sign);
        }
    }
}
