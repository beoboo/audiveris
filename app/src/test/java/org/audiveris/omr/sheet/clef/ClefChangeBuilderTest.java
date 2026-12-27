//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                            C l e f C h a n g e B u i l d e r T e s t                           //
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
import org.audiveris.omr.sheet.clef.ClefChangeBuilder.Model;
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
import java.util.List;
import java.util.function.Consumer;

/**
 * Class <code>ClefChangeBuilderTest</code> checks what looks like a clef and what does not.
 */
public class ClefChangeBuilderTest
{
    //~ Static fields/initializers -----------------------------------------------------------------

    /** Interline of the images. */
    private static final int IL = 16;

    /** Minimum correlation required by {@link ClefChangeBuilder}. */
    private static final double MIN = 0.6;

    //~ Methods ------------------------------------------------------------------------------------

    @Test
    public void testChord ()
    {
        // Three heads on a stem
        final Glyph chord = paint(2 * IL, 6 * IL, g -> {
            for (int i = 0; i < 3; i++) {
                g.fill(new Ellipse2D.Double(2, (3 + i) * IL, 1.3 * IL, IL));
            }
            g.fill(new Rectangle2D.Double(1.4 * IL, 0, 3, 4 * IL));
        });

        assertTrue(evaluate(chord, Model.TREBLE) < 0.55);
        assertTrue(evaluate(chord, Model.BASS) < 0.55);
    }

    /** A font which is not one of the models, at several sizes, with a thin and a heavy print. */
    @Test
    public void testClefs ()
    {
        for (double height : new double[] { 4.8, 5.6, 7.0 }) {
            for (int bold = 0; bold <= 3; bold++) {
                final Glyph clef = clef(MusicFamily.Primus, Shape.G_CLEF, height, bold);
                final String msg = "Treble " + height + " bold:" + bold;
                assertTrue(msg, evaluate(clef, Model.TREBLE) >= MIN);
                assertTrue(msg, evaluate(clef, Model.BASS) < MIN);
            }
        }

        for (double height : new double[] { 2.4, 3.3 }) {
            for (int bold = 0; bold <= 2; bold++) {
                final Glyph clef = clef(MusicFamily.Primus, Shape.F_CLEF, height, bold);
                final String msg = "Bass " + height + " bold:" + bold;
                assertTrue(msg, evaluate(clef, Model.BASS) >= MIN);
                assertTrue(msg, evaluate(clef, Model.TREBLE) < MIN);
            }
        }
    }

    @Test
    public void testRepeatSign ()
    {
        final Glyph sign = paint(2 * IL, 5 * IL, g -> {
            g.fill(new Rectangle2D.Double(1.4 * IL, 0, 0.6 * IL, 5 * IL));
            g.fill(new Rectangle2D.Double(IL, 0, 3, 5 * IL));
            g.fill(new Ellipse2D.Double(0, 1.8 * IL, 7, 7));
            g.fill(new Ellipse2D.Double(0, 2.8 * IL, 7, 7));
        });

        assertTrue(evaluate(sign, Model.TREBLE) < 0.55);
    }

    @Test
    public void testSize ()
    {
        assertTrue(Model.TREBLE.hasSize(2.2, 5.6));
        assertTrue(Model.BASS.hasSize(2.4, 2.8));
        assertFalse("An accidental", Model.TREBLE.hasSize(1.0, 2.8));
        assertFalse("An accidental", Model.BASS.hasSize(1.0, 2.8));
        assertFalse("A beamed group", Model.TREBLE.hasSize(6.0, 5.0));
    }

    private static Glyph clef (MusicFamily family,
                               Shape shape,
                               double height,
                               int bold)
    {
        final java.awt.Shape outline = MusicFont.getBaseFontBySize(family, 200) //
                .layoutShapeByCode(shape).getOutline(null);
        final Rectangle2D box = outline.getBounds2D();
        final double scale = (height * IL) / box.getHeight();
        final AffineTransform at = AffineTransform.getTranslateInstance(4, 4);
        at.scale(scale, scale);
        at.translate(-box.getX(), -box.getY());

        return paint((int) (box.getWidth() * scale) + 8, (int) (height * IL) + 8, g -> {
            final java.awt.Shape clef = at.createTransformedShape(outline);
            g.fill(clef);

            if (bold > 0) {
                g.setStroke(new BasicStroke(bold));
                g.draw(clef);
            }
        });
    }

    private static double evaluate (Glyph glyph,
                                    Model model)
    {
        return ClefChangeBuilder.evaluate(List.of(glyph), glyph.getBounds(), model);
    }

    private static Glyph paint (int width,
                                int height,
                                Consumer<Graphics2D> painter)
    {
        final BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_BYTE_GRAY);
        final Graphics2D g = img.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, width, height);
        g.setColor(Color.BLACK);
        painter.accept(g);
        g.dispose();

        final ByteProcessor buffer = new ByteProcessor(img);
        buffer.threshold(127);

        final Point offset = new Point();
        final RunTable table = new RunTableFactory(VERTICAL).createTable(buffer).trim(offset);

        return new Glyph(offset.x, offset.y, table);
    }
}
