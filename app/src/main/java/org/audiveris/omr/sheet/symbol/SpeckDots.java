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
 * When this ink is part of something larger, even without the staff lines, the dot is generally a
 * piece of it: end of a ledger, edge of a head, bar of a sharp...
 * But a true dot may also touch its neighbor. We can then still see a round spot of the usual size,
 * with nearly nothing around it.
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

        // The dots which are part of something larger
        final List<AugmentationDotInter> attached = new ArrayList<>();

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
                final int maxExtent = (int) Math.rint(interline * constants.maxExtent.getValue());
                final int area = blobArea(binary, box, maxExtent);

                if (area == 0) {
                    // Not an isolated blob
                    if ((inter instanceof AugmentationDotInter dot) && !dot.isManual()) {
                        attached.add(dot);
                    }

                    continue;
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

                discard(dot);
            }
        }

        for (AugmentationDotInter dot : attached) {
            if (dot.isRemoved()) {
                continue;
            }

            final Staff staff = dot.getStaff();
            final int interline = (staff != null) ? staff.getSpecificInterline()
                    : scale.getInterline();

            if (isPiece(sheet, dot.getBounds(), interline, usual)) {
                if (dot.isVip() || logger.isDebugEnabled()) {
                    logger.info("{} is a piece of something else", dot);
                }

                discard(dot);
            }
        }
    }

    //---------//
    // discard //
    //---------//
    /**
     * Remove the provided dot, and the second dot which depends only on it, if any.
     *
     * @param dot the dot to remove
     */
    private void discard (AugmentationDotInter dot)
    {
        final AugmentationDotInter second = dot.getSecondAugmentationDot();
        dot.remove();

        if ((second != null) && !second.isRemoved() && second.checkAbnormal()) {
            second.remove();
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

    //---------//
    // isPiece //
    //---------//
    /**
     * Tell whether the item at the provided location is just a piece of something larger, rather
     * than a dot, be it isolated or touching another sign.
     *
     * @param sheet     the containing sheet
     * @param box       bounds of the item
     * @param interline the staff interline
     * @param usual     usual size of the dots in the page, 0 if not known
     * @return true if so
     */
    static boolean isPiece (Sheet sheet,
                            Rectangle box,
                            int interline,
                            double usual)
    {
        final ByteProcessor binary = sheet.getPicture().getSource(Picture.SourceKey.BINARY);
        final ByteProcessor noStaff = sheet.getPicture().getSource(Picture.SourceKey.NO_STAFF);

        if ((binary == null) || (noStaff == null)) {
            return false;
        }

        final int maxExtent = (int) Math.rint(interline * constants.maxExtent.getValue());

        // Isolated, or linked to the rest just by a staff line?
        if ((blobArea(binary, box, maxExtent) != 0) || (blobArea(noStaff, box, maxExtent) != 0)) {
            return false;
        }

        final double size = (usual != 0) ? usual : constants.defaultSize.getValue();

        return roundness(
                binary,
                noStaff,
                box,
                size * interline,
                interline * constants.ringWidth.getValue()) < constants.minRoundness.getValue();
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

    //-------//
    // isInk //
    //-------//
    private static boolean isInk (ByteProcessor image,
                                  int x,
                                  int y)
    {
        return (x >= 0) && (x < image.getWidth()) && (y >= 0) && (y < image.getHeight())
                && (image.get(x, y) == 0);
    }

    //-----------//
    // roundness //
    //-----------//
    /**
     * Tell how much the ink around the provided location looks like a round dot, perhaps touching
     * another sign.
     * <p>
     * This is the part of a disc filled with ink, minus the part of the ring around it which has
     * ink as well. The location may be a bit off, so the best one nearby is used.
     *
     * @param binary    the binary image
     * @param noStaff   the binary image without the staff lines
     * @param box       where to look for the dot
     * @param size      size (square root of area) of a dot, in pixels
     * @param ringWidth width of the ring, in pixels
     * @return the roundness value, 1 for an isolated dot
     */
    static double roundness (ByteProcessor binary,
                             ByteProcessor noStaff,
                             Rectangle box,
                             double size,
                             double ringWidth)
    {
        final double radius = size / Math.sqrt(Math.PI);
        final double discRadius = 0.9 * radius; // The edge of a printed dot is not so clean
        final double ringMin = 1.3 * radius;
        final double ringMax = ringMin + Math.max(1.01, ringWidth);
        final int reach = (int) Math.ceil(ringMax);
        final List<Point> disc = new ArrayList<>();
        final List<Point> ring = new ArrayList<>();

        for (int y = -reach; y <= reach; y++) {
            for (int x = -reach; x <= reach; x++) {
                final double d = Math.hypot(x, y);

                if (d <= discRadius) {
                    disc.add(new Point(x, y));
                } else if ((d > ringMin) && (d <= ringMax)) {
                    ring.add(new Point(x, y));
                }
            }
        }

        final int shift = (int) radius + 1;
        final int x0 = (int) Math.rint(box.x + ((box.width - 1) / 2.0));
        final int y0 = (int) Math.rint(box.y + ((box.height - 1) / 2.0));
        double best = -1;

        for (int y = y0 - shift; y <= (y0 + shift); y++) {
            for (int x = x0 - shift; x <= (x0 + shift); x++) {
                int inDisc = 0;
                int inRing = 0;

                for (Point p : disc) {
                    if (isInk(binary, x + p.x, y + p.y)) {
                        inDisc++;
                    }
                }

                for (Point p : ring) {
                    if (isInk(noStaff, x + p.x, y + p.y)) {
                        inRing++;
                    }
                }

                best = Math.max(
                        best,
                        ((double) inDisc / disc.size()) - ((double) inRing / ring.size()));
            }
        }

        return best;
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

        private final Constant.Ratio defaultSize = new Constant.Ratio(
                0.42,
                "Size of a dot when the usual size in the page is not known, in interlines");

        private final Constant.Ratio ringWidth = new Constant.Ratio(
                0.08,
                "Width of the ring checked around a dot, in interlines");

        private final Constant.Ratio minRoundness = new Constant.Ratio(
                0.8,
                "Minimum roundness of a dot which touches another sign");
    }
}
