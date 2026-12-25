//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                 D a s h e d L i n e F i n d e r                                //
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

import org.audiveris.omr.constant.Constant;
import org.audiveris.omr.constant.ConstantSet;
import org.audiveris.omr.glyph.Glyph;
import org.audiveris.omr.glyph.GlyphFactory;
import static org.audiveris.omr.run.Orientation.VERTICAL;
import org.audiveris.omr.run.RunTable;
import org.audiveris.omr.run.RunTableFactory;
import org.audiveris.omr.sheet.Scale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import ij.process.Blitter;
import ij.process.ByteProcessor;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Class <code>DashedLineFinder</code> looks, in the sheet image, for the horizontal dashed
 * (or dotted) line printed on the right side of a sign, as found after the number of an octave
 * shift.
 * <p>
 * The line is searched as a sequence of small flat items, located within the sign height, aligned
 * horizontally and separated by short gaps.
 * The sequence must begin close to the sign, with enough room left for a suffix like the "va" in
 * "8va" or the "ma" in "15ma".
 */
public abstract class DashedLineFinder
{
    //~ Static fields/initializers -----------------------------------------------------------------

    private static final Constants constants = new Constants();

    private static final Logger logger = LoggerFactory.getLogger(DashedLineFinder.class);

    //~ Constructors -------------------------------------------------------------------------------

    /** Not meant to be instantiated. */
    private DashedLineFinder ()
    {
    }

    //~ Static Methods -----------------------------------------------------------------------------

    //------//
    // find //
    //------//
    /**
     * Look for a dashed line on the right side of the provided sign.
     *
     * @param source the sheet image (foreground pixels are black)
     * @param sign   the bounds of the sign
     * @param xMax   the abscissa the line cannot go beyond
     * @param scale  the sheet scale
     * @return the bounds of the dashed line, or null if none was found
     */
    public static Rectangle find (ByteProcessor source,
                                  Rectangle sign,
                                  int xMax,
                                  Scale scale)
    {
        return find(source, sign, xMax, new Parameters(scale));
    }

    //------//
    // find //
    //------//
    /**
     * Look for a dashed line on the right side of the provided sign.
     *
     * @param source the sheet image (foreground pixels are black)
     * @param sign   the bounds of the sign
     * @param xMax   the abscissa the line cannot go beyond
     * @param params the scaled parameters
     * @return the bounds of the dashed line, or null if none was found
     */
    static Rectangle find (ByteProcessor source,
                           Rectangle sign,
                           int xMax,
                           Parameters params)
    {
        // The band to inspect, on the right of the sign.
        // It is made a bit higher than the sign, to tell a dash from the tip of a higher item.
        final int margin = params.maxDashThickness + 1;
        final int xStart = sign.x + sign.width;
        final Rectangle band = new Rectangle(
                xStart,
                sign.y - margin,
                Math.min(xMax, source.getWidth()) - xStart,
                sign.height + 2 * margin).intersection(
                        new Rectangle(0, 0, source.getWidth(), source.getHeight()));

        if (band.isEmpty()) {
            return null;
        }

        final ByteProcessor buf = new ByteProcessor(band.width, band.height);
        buf.copyBits(source, -band.x, -band.y, Blitter.COPY);

        final RunTable runTable = new RunTableFactory(VERTICAL).createTable(buf);
        final List<Rectangle> dashes = new ArrayList<>();

        for (Glyph part : GlyphFactory.buildGlyphs(runTable, band.getLocation())) {
            final Rectangle box = part.getBounds();

            // A dash is short and flat, and lies fully within the band
            if ((box.height <= params.maxDashThickness) && (box.width >= params.minDashLength)
                    && (box.width <= params.maxDashLength) && (box.y > band.y) && ((box.y
                            + box.height) < (band.y + band.height))) {
                dashes.add(box);
            }
        }

        dashes.sort(Comparator.comparingInt(box -> box.x));

        Rectangle best = null;
        int bestCount = 0;

        for (int i = 0; i < dashes.size(); i++) {
            final Rectangle first = dashes.get(i);

            if ((first.x - xStart) > params.maxFirstGap) {
                break;
            }

            Rectangle last = first;
            int count = 1;

            for (int j = i + 1; j < dashes.size(); j++) {
                final Rectangle dash = dashes.get(j);

                if ((dash.x - (last.x + last.width)) > params.maxDashGap) {
                    break;
                }

                // An item at another height is not part of this line
                if (Math.abs(dash.getCenterY() - last.getCenterY()) <= params.maxDashShift) {
                    last = dash;
                    count++;
                }
            }

            if ((count >= params.minDashCount) && (count > bestCount)) {
                bestCount = count;
                best = first.union(last);
            }
        }

        logger.debug("Dashed line after {}: {} dashes {}", sign, bestCount, best);

        return best;
    }

    //~ Inner Classes ------------------------------------------------------------------------------

    //-----------//
    // Constants //
    //-----------//
    private static class Constants
            extends ConstantSet
    {
        private final Scale.Fraction maxFirstGap = new Scale.Fraction(
                5.0,
                "Maximum horizontal gap between the sign and the first dash");

        private final Scale.Fraction maxDashGap = new Scale.Fraction(
                1.5,
                "Maximum horizontal gap between two dashes");

        private final Scale.Fraction maxDashShift = new Scale.Fraction(
                0.15,
                "Maximum vertical shift between two dashes in sequence");

        private final Scale.Fraction maxDashThickness = new Scale.Fraction(
                0.5,
                "Maximum thickness of a dash");

        private final Scale.Fraction minDashLength = new Scale.Fraction(
                0.1,
                "Minimum length of a dash (or diameter of a dot)");

        private final Scale.Fraction maxDashLength = new Scale.Fraction(
                5.0,
                "Maximum length of a dash, or of several dots touching one another");

        private final Constant.Integer minDashCount = new Constant.Integer(
                "dashes",
                5,
                "Minimum number of dashes for a dashed line");
    }

    //------------//
    // Parameters //
    //------------//
    /**
     * The scale-dependent parameters, in pixels.
     */
    static class Parameters
    {
        final int maxFirstGap;

        final int maxDashGap;

        final int maxDashShift;

        final int maxDashThickness;

        final int minDashLength;

        final int maxDashLength;

        final int minDashCount;

        /**
         * Build the parameters from the constants and the sheet scale.
         *
         * @param scale the sheet scale
         */
        Parameters (Scale scale)
        {
            this(
                    scale.toPixels(constants.maxFirstGap),
                    scale.toPixels(constants.maxDashGap),
                    Math.max(1, scale.toPixels(constants.maxDashShift)),
                    Math.max(2, scale.toPixels(constants.maxDashThickness)),
                    Math.max(2, scale.toPixels(constants.minDashLength)),
                    scale.toPixels(constants.maxDashLength),
                    constants.minDashCount.getValue());
        }

        /**
         * Build the parameters from explicit pixel values.
         *
         * @param maxFirstGap      maximum gap between sign and first dash
         * @param maxDashGap       maximum gap between two dashes
         * @param maxDashShift     maximum vertical shift between two dashes
         * @param maxDashThickness maximum thickness of a dash
         * @param minDashLength    minimum length of a dash
         * @param maxDashLength    maximum length of a dash
         * @param minDashCount     minimum number of dashes
         */
        Parameters (int maxFirstGap,
                    int maxDashGap,
                    int maxDashShift,
                    int maxDashThickness,
                    int minDashLength,
                    int maxDashLength,
                    int minDashCount)
        {
            this.maxFirstGap = maxFirstGap;
            this.maxDashGap = maxDashGap;
            this.maxDashShift = maxDashShift;
            this.maxDashThickness = maxDashThickness;
            this.minDashLength = minDashLength;
            this.maxDashLength = maxDashLength;
            this.minDashCount = minDashCount;
        }
    }
}
