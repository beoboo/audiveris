//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                       S p e c k D o t s                                        //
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
import org.audiveris.omr.glyph.Shape;
import org.audiveris.omr.sheet.Picture;
import org.audiveris.omr.sheet.Scale;
import org.audiveris.omr.sheet.Sheet;
import org.audiveris.omr.sheet.Staff;
import org.audiveris.omr.sheet.SystemInfo;
import org.audiveris.omr.sig.inter.AugmentationDotInter;
import org.audiveris.omr.sig.inter.Inter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import ij.process.ByteProcessor;

import java.awt.Point;
import java.awt.Rectangle;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Class <code>SpeckDots</code> discards the augmentation dots which are just specks on the paper,
 * or small pieces of broken signs.
 * <p>
 * To the classifier, a speck looks like a dot, because it works on a normalized size.
 * But all the dots of a page (augmentation, staccato, repeat) are printed with about the same size,
 * and a speck is generally much smaller than them.
 * This usual size is only a rough one, because some staccato dots may be pieces of other signs.
 * <p>
 * The glyph of a true dot may be only a part of the printed dot, so the size is measured on the
 * whole blob of ink the glyph belongs to, in the binary image.
 * <p>
 * This must be done after the reduction of the LINKS step: before it, there are many weak dots which
 * are not dots, and the usual size would be wrong.
 */
public class SpeckDots
{
    //~ Static fields/initializers -----------------------------------------------------------------

    private static final Constants constants = new Constants();

    private static final Logger logger = LoggerFactory.getLogger(SpeckDots.class);

    //~ Instance fields ----------------------------------------------------------------------------

    private final Sheet sheet;

    private final Scale scale;

    //~ Constructors -------------------------------------------------------------------------------

    /**
     * Creates a new <code>SpeckDots</code> object.
     *
     * @param sheet the sheet to process
     */
    public SpeckDots (Sheet sheet)
    {
        this.sheet = sheet;
        scale = sheet.getScale();
    }

    //~ Methods ------------------------------------------------------------------------------------

    //---------//
    // process //
    //---------//
    /**
     * Process all the dots of the sheet.
     */
    public void process ()
    {
        final ByteProcessor binary = sheet.getPicture().getSource(Picture.SourceKey.BINARY);

        if (binary == null) {
            return;
        }

        // The size of each dot. The same ink may have several interpretations: count it once.
        final Map<AugmentationDotInter, Double> augmentations = new LinkedHashMap<>();
        final Map<Rectangle, Double> sizes = new LinkedHashMap<>();

        for (SystemInfo system : sheet.getSystems()) {
            for (Inter inter : system.getSig().vertexSet()) {
                if (!isDot(inter.getShape())) {
                    continue;
                }

                final Rectangle box = inter.getBounds();
                final Staff staff = inter.getStaff();
                final int interline = (staff != null) ? staff.getSpecificInterline()
                        : scale.getInterline();
                final int area = blobArea(
                        binary,
                        box,
                        (int) Math.rint(interline * constants.maxExtent.getValue()));

                if (area == 0) {
                    continue; // Not an isolated blob
                }

                final double size = Math.sqrt(area) / interline;
                sizes.put(box, size);

                if ((inter instanceof AugmentationDotInter dot) && !dot.isManual()) {
                    augmentations.put(dot, size);
                }
            }
        }

        final double usual = usualSize(sizes.values(), constants.minDotCount.getValue());

        for (Map.Entry<AugmentationDotInter, Double> entry : augmentations.entrySet()) {
            final AugmentationDotInter dot = entry.getKey();
            final double size = entry.getValue();

            if (isSpeck(size, usual, constants.minSize.getValue(), constants.minRatio.getValue())) {
                if (dot.isVip() || logger.isDebugEnabled()) {
                    logger.info(
                            "{} is a speck, size:{} usual:{}",
                            dot,
                            String.format("%.3f", size),
                            String.format("%.3f", usual));
                }

                // A dot which depends only on this one goes with it
                final AugmentationDotInter second = dot.getSecondAugmentationDot();
                dot.remove();

                if ((second != null) && !second.isRemoved() && second.checkAbnormal()) {
                    second.remove();
                }
            }
        }
    }

    //~ Static Methods -----------------------------------------------------------------------------

    //----------//
    // blobArea //
    //----------//
    /**
     * Measure the blob of ink found at the provided location.
     *
     * @param binary    the binary image
     * @param box       where to look for the ink
     * @param maxExtent maximum distance of the ink from the box, in pixels
     * @return the number of pixels, or 0 if there is no ink or if it extends too far
     */
    static int blobArea (ByteProcessor binary,
                         Rectangle box,
                         int maxExtent)
    {
        final Rectangle image = new Rectangle(0, 0, binary.getWidth(), binary.getHeight());
        final Rectangle seed = box.intersection(image);
        final Rectangle limit = new Rectangle(box);
        limit.grow(maxExtent, maxExtent);

        final Set<Point> blob = new HashSet<>();
        final Deque<Point> todo = new ArrayDeque<>();

        for (int y = seed.y; y < (seed.y + seed.height); y++) {
            for (int x = seed.x; x < (seed.x + seed.width); x++) {
                if (binary.get(x, y) == 0) {
                    final Point p = new Point(x, y);
                    blob.add(p);
                    todo.add(p);
                }
            }
        }

        while (!todo.isEmpty()) {
            final Point p = todo.remove();

            for (int dy = -1; dy <= 1; dy++) {
                for (int dx = -1; dx <= 1; dx++) {
                    final Point q = new Point(p.x + dx, p.y + dy);

                    if (image.contains(q) && (binary.get(q.x, q.y) == 0) && blob.add(q)) {
                        if (!limit.contains(q)) {
                            return 0;
                        }

                        todo.add(q);
                    }
                }
            }
        }

        return blob.size();
    }

    //-------//
    // isDot //
    //-------//
    private static boolean isDot (Shape shape)
    {
        return (shape == Shape.AUGMENTATION_DOT) || (shape == Shape.STACCATO)
                || (shape == Shape.REPEAT_DOT);
    }

    //---------//
    // isSpeck //
    //---------//
    /**
     * Tell whether a blob is too small to be a dot.
     *
     * @param size     size of the blob, in interlines
     * @param usual    usual size of the dots in the page, 0 if not known
     * @param minSize  minimum size of any dot, in interlines
     * @param minRatio minimum size, as a ratio of the usual size
     * @return true if so
     */
    static boolean isSpeck (double size,
                            double usual,
                            double minSize,
                            double minRatio)
    {
        return (size < minSize) || (size < (usual * minRatio));
    }

    //-----------//
    // usualSize //
    //-----------//
    /**
     * Report the usual size of the dots, as their median.
     *
     * @param sizes    all the sizes found
     * @param minCount minimum number of dots to rely on
     * @return the usual size, or 0 if there are too few dots
     */
    static double usualSize (Iterable<Double> sizes,
                             int minCount)
    {
        final List<Double> sorted = new ArrayList<>();
        sizes.forEach(sorted::add);
        Collections.sort(sorted);

        return (sorted.size() < minCount) ? 0 : sorted.get(sorted.size() / 2);
    }

    //~ Inner Classes ------------------------------------------------------------------------------

    //-----------//
    // Constants //
    //-----------//
    private static class Constants
            extends ConstantSet
    {
        private final Constant.Ratio minSize = new Constant.Ratio(
                0.26,
                "Minimum size (square root of area) of an augmentation dot, in interlines");

        private final Constant.Ratio minRatio = new Constant.Ratio(
                0.55,
                "Minimum size of an augmentation dot, vs the usual dot size in the page");

        private final Constant.Integer minDotCount = new Constant.Integer(
                "dots",
                5,
                "Minimum number of dots needed to know their usual size");

        private final Constant.Ratio maxExtent = new Constant.Ratio(
                1.0,
                "Maximum extent of an isolated blob around a dot, in interlines");
    }
}
