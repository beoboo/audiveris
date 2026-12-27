//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                     C l e f C h e c k e r                                      //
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

import org.audiveris.omr.constant.Constant;
import org.audiveris.omr.constant.ConstantSet;
import org.audiveris.omr.glyph.Glyph;
import org.audiveris.omr.glyph.GlyphFactory;
import org.audiveris.omr.glyph.Glyphs;
import org.audiveris.omr.glyph.Shape;
import org.audiveris.omr.sheet.clef.ClefChangeBuilder.Model;
import org.audiveris.omr.sheet.symbol.FontImages;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import ij.process.ByteProcessor;

import java.awt.Point;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;

/**
 * Class <code>ClefChecker</code> tells whether a glyph, which the classifier takes for a clef,
 * looks like the clef of a music font.
 * <p>
 * The classifier works on the moments of a glyph. It may give a good grade to a chord with its
 * accidentals, to a group of beamed notes, to a time signature or to the letters of a title.
 * Such a false clef is worse than a missed symbol, since all the notes that follow are read at a
 * wrong pitch.
 * <p>
 * On 130 pages of piano music, the comparison with the clefs of music fonts gives less than 0.36 to
 * the false clefs, with two exceptions, and more than 0.42 to the real ones, even when they are
 * worn.
 */
public abstract class ClefChecker
{
    //~ Static fields/initializers -----------------------------------------------------------------

    private static final Constants constants = new Constants();

    private static final Logger logger = LoggerFactory.getLogger(ClefChecker.class);

    /** Maximum number of parts for which all the combinations are tried. */
    private static final int MAX_PARTS = 7;

    /** Search steps for a clef within a larger glyph, in interlines. */
    private static final double SIZE_STEP = 0.25;

    private static final double MOVE_STEP = 0.15;

    //~ Constructors -------------------------------------------------------------------------------

    /** Not meant to be instantiated. */
    private ClefChecker ()
    {
    }

    //~ Static Methods -----------------------------------------------------------------------------

    //------------//
    // isClefLike //
    //------------//
    /**
     * Report whether the provided glyph looks like the provided clef.
     *
     * @param glyph     the glyph to check
     * @param shape     the shape assigned by the classifier
     * @param interline the interline value of the staff
     * @return false if the glyph is clearly not a clef,
     *         true otherwise and for the shapes that are not checked
     */
    public static boolean isClefLike (Glyph glyph,
                                      Shape shape,
                                      int interline)
    {
        final Model model = switch (shape) {
            case G_CLEF, G_CLEF_SMALL -> Model.TREBLE;
            case F_CLEF, F_CLEF_SMALL -> Model.BASS;
            default -> null;
        };

        if (model == null) {
            return true;
        }

        if ((evaluateParts(glyph, model, interline) >= constants.minGrade.getValue())
                || (evaluateInside(glyph, model, interline) >= constants.minInsideGrade
                        .getValue())) {
            return true;
        }

        logger.debug("{} does not look like {}", glyph, shape);

        return false;
    }

    //----------------//
    // evaluateInside //
    //----------------//
    /**
     * Look for the clef anywhere within the provided glyph, because the clef may be stuck to a
     * ledger or to a note.
     *
     * @param glyph     the glyph to check
     * @param model     the clef to compare with
     * @param interline the interline value of the staff
     * @return the best correlation with the fonts
     */
    static double evaluateInside (Glyph glyph,
                                  Model model,
                                  int interline)
    {
        final ByteProcessor buffer = glyph.getRunTable().getBuffer();
        final int width = buffer.getWidth();
        final int height = buffer.getHeight();

        // Quantity of ink above and on the left of each point
        final double[][] sums = new double[height + 1][width + 1];

        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                sums[y + 1][x + 1] = ((sums[y][x + 1] + sums[y + 1][x]) - sums[y][x]) //
                        + ((buffer.get(x, y) == 0) ? 1 : 0);
            }
        }

        final double step = MOVE_STEP * interline;
        double best = -1;

        for (double w = model.minWidth; w <= model.maxWidth; w += SIZE_STEP) {
            for (double h = model.minHeight; h <= model.maxHeight; h += SIZE_STEP) {
                for (double x = 0; (x + (w * interline)) <= width; x += step) {
                    for (double y = 0; (y + (h * interline)) <= height; y += step) {
                        best = Math.max(
                                best,
                                evaluateWindow(sums, model, x, y, w * interline, h * interline));
                    }
                }
            }
        }

        return best;
    }

    //---------------//
    // evaluateParts //
    //---------------//
    /**
     * Compare the provided glyph with a clef, first as a whole, then without some of its parts,
     * because there may be a piece of bar line or a dot next to the clef.
     *
     * @param glyph     the glyph to check
     * @param model     the clef to compare with
     * @param interline the interline value of the staff
     * @return the best correlation with the fonts
     */
    static double evaluateParts (Glyph glyph,
                                 Model model,
                                 int interline)
    {
        double best = ClefChangeBuilder.evaluate(List.of(glyph), glyph.getBounds(), model);

        if (best >= constants.minGrade.getValue()) {
            return best;
        }

        List<Glyph> parts = new ArrayList<>(
                GlyphFactory.buildGlyphs(
                        glyph.getRunTable(),
                        new Point(glyph.getLeft(), glyph.getTop())));
        parts.sort(Glyphs.byReverseWeight);
        parts = parts.subList(0, Math.min(MAX_PARTS, parts.size()));

        for (int mask = 1; mask < (1 << parts.size()); mask++) {
            final List<Glyph> chosen = new ArrayList<>();
            Rectangle box = null;

            for (int i = 0; i < parts.size(); i++) {
                if ((mask & (1 << i)) != 0) {
                    final Glyph part = parts.get(i);
                    chosen.add(part);

                    if (box == null) {
                        box = part.getBounds();
                    } else {
                        box.add(part.getBounds());
                    }
                }
            }

            if (model.hasSize(box.width / (double) interline, box.height / (double) interline)) {
                best = Math.max(best, ClefChangeBuilder.evaluate(chosen, box, model));
            }
        }

        return best;
    }

    //----------------//
    // evaluateWindow //
    //----------------//
    /**
     * Compare a window of a glyph with a clef.
     *
     * @param sums   quantity of ink above and on the left of each point of the glyph
     * @param model  the clef to compare with
     * @param left   abscissa of window in glyph
     * @param top    ordinate of window in glyph
     * @param width  window width
     * @param height window height
     * @return the best correlation with the fonts
     */
    private static double evaluateWindow (double[][] sums,
                                          Model model,
                                          double left,
                                          double top,
                                          double width,
                                          double height)
    {
        final double dx = width / model.cols;
        final double dy = height / model.rows;
        final double[] cells = new double[model.cols * model.rows];

        for (int r = 0; r < model.rows; r++) {
            final double y = top + (r * dy);

            for (int c = 0; c < model.cols; c++) {
                final double x = left + (c * dx);
                cells[(r * model.cols) + c] = ((sumAt(sums, x + dx, y + dy) - sumAt(
                        sums,
                        x,
                        y + dy) - sumAt(sums, x + dx, y)) + sumAt(sums, x, y)) / (dx * dy);
            }
        }

        final double[] image = FontImages.smooth(cells, model.cols, model.rows);
        double best = -1;

        for (double[] reference : model.getImages()) {
            best = Math.max(best, FontImages.correlate(image, reference));
        }

        return best;
    }

    //-------//
    // sumAt //
    //-------//
    private static double sumAt (double[][] sums,
                                 double x,
                                 double y)
    {
        final int x0 = Math.max(0, Math.min(sums[0].length - 2, (int) x));
        final int y0 = Math.max(0, Math.min(sums.length - 2, (int) y));
        final double dx = Math.min(1, x - x0);
        final double dy = Math.min(1, y - y0);

        return ((1 - dy) * (((1 - dx) * sums[y0][x0]) + (dx * sums[y0][x0 + 1]))) //
                + (dy * (((1 - dx) * sums[y0 + 1][x0]) + (dx * sums[y0 + 1][x0 + 1])));
    }

    //~ Inner Classes ------------------------------------------------------------------------------

    //-----------//
    // Constants //
    //-----------//
    private static class Constants
            extends ConstantSet
    {
        private final Constant.Ratio minGrade = new Constant.Ratio(
                0.39,
                "Minimum correlation between a clef and the clef of a music font");

        private final Constant.Ratio minInsideGrade = new Constant.Ratio(
                0.7,
                "Minimum correlation for a clef that is only a part of the glyph");
    }
}
