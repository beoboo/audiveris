//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                 C l e f C h e c k e r T e s t                                  //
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
package org.audiveris.omr.sheet.clef;

import org.audiveris.omr.glyph.Glyph;
import org.audiveris.omr.glyph.Shape;
import static org.audiveris.omr.run.Orientation.VERTICAL;
import org.audiveris.omr.run.RunTable;
import org.audiveris.omr.run.RunTableFactory;
import org.audiveris.omr.ui.symbol.MusicFamily;
import org.audiveris.omr.ui.symbol.MusicFont;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

import ij.process.ByteProcessor;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.function.Consumer;

/**
 * Class <code>ClefCheckerTest</code> checks which glyphs are accepted as clefs.
 */
public class ClefCheckerTest
{
    //~ Static fields/initializers -----------------------------------------------------------------

    /** Interline of the images. */
    private static final int IL = 16;

    //~ Methods ------------------------------------------------------------------------------------

    @Test
    public void testBeamedNotes ()
    {
        final Glyph notes = glyph(g -> {
            for (int i = 0; i < 3; i++) {
                final double x = IL * (1 + (1.2 * i));
                g.fill(new Ellipse2D.Double(x, (5 - i) * IL, 1.1 * IL, 0.9 * IL));
                g.fill(new Rectangle2D.Double(x + IL, IL, 3, (4.5 - i) * IL));
            }

            g.fill(new Rectangle2D.Double(2 * IL, IL, 2.4 * IL, IL / 2));
            g.fill(new Rectangle2D.Double(2 * IL, 1.8 * IL, 2.4 * IL, IL / 2));
        });

        checkNone(notes);
    }

    @Test
    public void testChord ()
    {
        final Glyph chord = glyph(g -> {
            for (int i = 0; i < 3; i++) {
                paint(g, Shape.NATURAL, IL, (1 + (2 * i)) * IL, 2.7 * IL, 0);
                g.fill(new Ellipse2D.Double(2 * IL, (2 + (2 * i)) * IL, 1.3 * IL, IL));
            }

            g.fill(new Rectangle2D.Double(3.2 * IL, IL, 3, 5.5 * IL));
        });

        checkNone(chord);
    }

    /** A font which is not one of the models, small or in a header, with a thin or heavy print. */
    @Test
    public void testClefs ()
    {
        for (int bold = 0; bold <= 3; bold++) {
            for (double height : new double[] { 4.8, 5.6, 7.0, 8.0 }) {
                final int b = bold;
                final Glyph clef = glyph(g -> paint(g, Shape.G_CLEF, IL, IL, height * IL, b));
                assertTrue("Treble " + height + " bold:" + bold, isClef(clef, Shape.G_CLEF));
                assertFalse("As bass " + height + " bold:" + bold, isClef(clef, Shape.F_CLEF));
            }

            for (double height : new double[] { 2.4, 3.3 }) {
                final int b = bold;
                final Glyph clef = glyph(g -> paint(g, Shape.F_CLEF, IL, IL, height * IL, b));
                assertTrue("Bass " + height + " bold:" + bold, isClef(clef, Shape.F_CLEF));
                assertFalse("As treble " + height + " bold:" + bold, isClef(clef, Shape.G_CLEF));
            }
        }
    }

    /** The other clefs have no model. */
    @Test
    public void testOtherClefs ()
    {
        final Glyph square = glyph(g -> g.fill(new Rectangle2D.Double(IL, IL, 2 * IL, 4 * IL)));

        assertFalse(isClef(square, Shape.G_CLEF));
        assertFalse(isClef(square, Shape.F_CLEF_SMALL));
        assertTrue(isClef(square, Shape.C_CLEF));
        assertTrue(isClef(square, Shape.PERCUSSION_CLEF));
    }

    /** A bar line next to the clef. */
    @Test
    public void testWithBarline ()
    {
        final Glyph glyph = glyph(g -> {
            g.fill(new Rectangle2D.Double(IL, IL, 3, 5.6 * IL));
            paint(g, Shape.G_CLEF, 2 * IL, IL, 5.6 * IL, 0);
        });

        assertTrue(isClef(glyph, Shape.G_CLEF));
    }

    /** A ledger that touches the clef. */
    @Test
    public void testWithLedger ()
    {
        final Glyph glyph = glyph(g -> {
            g.fill(new Rectangle2D.Double(IL, 4 * IL, 1.6 * IL, 3));
            paint(g, Shape.F_CLEF, 2 * IL, 2 * IL, 2.8 * IL, 0);
        });

        assertTrue(isClef(glyph, Shape.F_CLEF));
    }

    @Test
    public void testTimeSignature ()
    {
        final Glyph time = glyph(g -> {
            paint(g, Shape.TIME_ONE, IL, IL, 2 * IL, 0);
            paint(g, Shape.TIME_TWO, 2.1 * IL, IL, 2 * IL, 0);
            paint(g, Shape.TIME_EIGHT, 1.7 * IL, 3 * IL, 2 * IL, 0);
        });

        checkNone(time);
    }

    private static void checkNone (Glyph glyph)
    {
        for (Shape shape : new Shape[] {
                Shape.G_CLEF,
                Shape.G_CLEF_SMALL,
                Shape.F_CLEF,
                Shape.F_CLEF_SMALL }) {
            assertFalse("As " + shape, isClef(glyph, shape));
        }
    }

    private static Glyph glyph (Consumer<Graphics2D> painter)
    {
        final BufferedImage img = new BufferedImage(
                8 * IL,
                10 * IL,
                BufferedImage.TYPE_BYTE_GRAY);
        final Graphics2D g = img.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, img.getWidth(), img.getHeight());
        g.setColor(Color.BLACK);
        painter.accept(g);
        g.dispose();

        final ByteProcessor buffer = new ByteProcessor(img);
        buffer.threshold(127);

        final Point offset = new Point();
        final RunTable table = new RunTableFactory(VERTICAL).createTable(buffer).trim(offset);

        return new Glyph(offset.x, offset.y, table);
    }

    private static boolean isClef (Glyph glyph,
                                   Shape shape)
    {
        return ClefChecker.isClefLike(glyph, shape, IL);
    }

    private static void paint (Graphics2D g,
                               Shape shape,
                               double x,
                               double y,
                               double height,
                               int bold)
    {
        final java.awt.Shape outline = MusicFont.getBaseFontBySize(MusicFamily.Primus, 200) //
                .layoutShapeByCode(shape).getOutline(null);
        final Rectangle2D box = outline.getBounds2D();
        final double scale = height / box.getHeight();
        final AffineTransform at = AffineTransform.getTranslateInstance(x, y);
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
