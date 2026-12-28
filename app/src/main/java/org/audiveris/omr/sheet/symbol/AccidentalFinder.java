//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                A c c i d e n t a l F i n d e r                                 //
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
import org.audiveris.omr.sheet.Picture;
import org.audiveris.omr.sheet.Sheet;

import ij.process.ByteProcessor;

import java.awt.Insets;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Class <code>AccidentalFinder</code> looks at the ink on the left side of a note head, to tell
 * whether there is an accidental sign.
 * <p>
 * In a heavy or tight print, an accidental often touches its note, a ledger or the previous note.
 * It is then not a glyph by itself, and it cannot be recognized by the glyph classifier.
 * Here, no glyph is needed: a window of the size of an accidental is moved around the only place
 * where it can be, since an accidental is always at the same height as its note.
 * The content of the window, once staff lines are removed, is compared with the accidentals of
 * several music fonts, see {@link FontImages}.
 * <p>
 * A double sharp is much smaller than the other accidentals, so it is looked for separately.
 */
public class AccidentalFinder
{
    //~ Static fields/initializers -----------------------------------------------------------------

    /** Maximum gap between accidental and head, in interlines. */
    private static final double MAX_GAP = 1.0;

    /** Maximum overlap of accidental and head, in interlines. */
    private static final double MAX_OVERLAP = 0.2;

    /** Maximum vertical shift between accidental and head, in interlines. */
    private static final double MAX_SHIFT = 0.2;

    /** Upper limit for the size of white margin, in interlines. */
    private static final double MAX_MARGIN = 0.4;

    /** Search step, in interlines. */
    private static final double STEP = 0.08;

    /**
     * White margin around an accidental, in cells. A cell is about 1/16 of interline.
     * Without it, there would be a natural sign within every sharp sign.
     * It is smaller on the right side, where the accidental may touch its note.
     */
    private static final Insets MARGIN = new Insets(2, 4, 2, 2);

    /** Maximum white part at the top or bottom of an accidental, as a ratio of its height. */
    private static final double MAX_WHITE_END = 0.12;

    /** Standard deviation of the blur, in interlines. This is the size of a cell. */
    private static final double BLUR = 0.058;

    /** Minimum correlation after the rough search, to go on with the fine one. */
    private static final double MIN_ROUGH = 0.45;

    /** Minimum ratio of ink in a window. */
    private static final double MIN_INK = 0.15;

    //~ Enumerations -------------------------------------------------------------------------------

    /**
     * The signs looked for, with their size in interline fractions.
     */
    private static enum Model
    {
        SHARP(Shape.SHARP, 18, 46, 0.9, 1.35, 2.3, 3.2, 0.5),
        NATURAL(Shape.NATURAL, 14, 46, 0.55, 0.95, 2.3, 3.2, 0.5),
        FLAT(Shape.FLAT, 16, 42, 0.7, 1.35, 2.0, 3.1, 0.715),
        DOUBLE_SHARP(Shape.DOUBLE_SHARP, 18, 18, 0.9, 1.4, 0.9, 1.45, 0.5),

        // Fingering digits. The digits of time signatures are as heavy, except for their size
        TWO(Shape.TIME_TWO, 14, 22, 0.7, 1.4, 1.0, 1.8, 0.5),
        THREE(Shape.TIME_THREE, 14, 22, 0.7, 1.4, 1.0, 1.8, 0.5),
        FOUR(Shape.TIME_FOUR, 14, 22, 0.7, 1.4, 1.0, 1.8, 0.5),
        FIVE(Shape.TIME_FIVE, 14, 22, 0.7, 1.4, 1.0, 1.8, 0.5);

        final Shape shape;

        /** Width of the reduced image. */
        final int cols;

        /** Height of the reduced image. */
        final int rows;

        final double minWidth;

        final double maxWidth;

        final double minHeight;

        final double maxHeight;

        /** Position of the altered pitch, as a ratio of height. */
        final double pitchRatio;

        /** Reduced images, one per font, for the fine search. Built on first use. */
        private List<double[]> images;

        /** The same images with half the resolution, for the rough search. */
        private List<double[]> roughImages;

        Model (Shape shape,
               int cols,
               int rows,
               double minWidth,
               double maxWidth,
               double minHeight,
               double maxHeight,
               double pitchRatio)
        {
            this.shape = shape;
            this.cols = cols;
            this.rows = rows;
            this.minWidth = minWidth;
            this.maxWidth = maxWidth;
            this.minHeight = minHeight;
            this.maxHeight = maxHeight;
            this.pitchRatio = pitchRatio;
        }

        synchronized List<double[]> getImages (boolean rough)
        {
            if (images == null) {
                final int width = MARGIN.left + cols + MARGIN.right;
                images = new ArrayList<>();
                roughImages = new ArrayList<>();

                for (double[] image : FontImages.getImages(shape, cols, rows, MARGIN)) {
                    images.add(normalize(image));
                    roughImages.add(normalize(halve(image, width)));
                }
            }

            return rough ? roughImages : images;
        }
    }

    /** The accidentals of about the same height. */
    private static final List<Model> ACCIDENTALS = List.of(Model.SHARP, Model.NATURAL, Model.FLAT);

    /** The digits that may look like a double sharp. */
    private static final List<Model> DIGITS = List.of(
            Model.TWO,
            Model.THREE,
            Model.FOUR,
            Model.FIVE);

    //~ Instance fields ----------------------------------------------------------------------------

    /** Sheet image, without the staff lines. */
    private final ByteProcessor source;

    //~ Constructors -------------------------------------------------------------------------------

    /**
     * Creates a new <code>AccidentalFinder</code> object.
     *
     * @param sheet the sheet to process
     */
    public AccidentalFinder (Sheet sheet)
    {
        this(sheet.getPicture().getSource(Picture.SourceKey.NO_STAFF));
    }

    /**
     * Creates a new <code>AccidentalFinder</code> object.
     *
     * @param source the image, without the staff lines
     */
    AccidentalFinder (ByteProcessor source)
    {
        this.source = source;
    }

    //~ Methods ------------------------------------------------------------------------------------

    //------//
    // find //
    //------//
    /**
     * Look for a sharp, a natural and a flat on the left side of the provided head.
     *
     * @param head      bounds of the head
     * @param interline the interline value of the staff
     * @param filter    to tell which areas are acceptable
     * @return the best candidate for each kind of accidental, best grade first, whatever the grade
     */
    public List<Candidate> find (Rectangle head,
                                 int interline,
                                 Predicate<Rectangle> filter)
    {
        final Search search = new Search(head, interline, filter);
        final List<Candidate> candidates = new ArrayList<>();

        for (Model model : ACCIDENTALS) {
            final Candidate candidate = search.process(model);

            if (candidate != null) {
                candidates.add(candidate);
            }
        }

        candidates.sort( (c1,
                          c2) -> Double.compare(c2.grade, c1.grade));

        return candidates;
    }

    //-----------------//
    // findDoubleSharp //
    //-----------------//
    /**
     * Look for a double sharp on the left side of the provided head.
     * <p>
     * A double sharp is as small as a fingering digit, and once blurred they look a bit the same.
     * So, nothing is reported if a digit looks better.
     *
     * @param head      bounds of the head
     * @param interline the interline value of the staff
     * @param minGrade  the minimum grade of a double sharp
     * @param filter    to tell which areas are acceptable
     * @return the best candidate, or null if there is none with a sufficient grade
     */
    public Candidate findDoubleSharp (Rectangle head,
                                      int interline,
                                      double minGrade,
                                      Predicate<Rectangle> filter)
    {
        final Search search = new Search(head, interline, filter);
        final Candidate best = search.process(Model.DOUBLE_SHARP);

        if ((best == null) || (best.grade < minGrade)) {
            return null;
        }

        for (Model digit : DIGITS) {
            final Candidate candidate = search.process(digit);

            if ((candidate != null) && (candidate.grade > best.grade)
                    && candidate.box.intersects(best.box)) {
                return null;
            }
        }

        return best;
    }

    //~ Static Methods -----------------------------------------------------------------------------

    //-------//
    // halve //
    //-------//
    /**
     * Report the provided image with half its width and half its height.
     *
     * @param image the image, row after row, with even width and height
     * @param width the width of the image
     * @return the smaller image
     */
    private static double[] halve (double[] image,
                                   int width)
    {
        final double[] half = new double[image.length / 4];

        for (int i = 0; i < image.length; i++) {
            half[((i / width / 2) * (width / 2)) + ((i % width) / 2)] += image[i] / 4;
        }

        return half;
    }

    //-----------//
    // normalize //
    //-----------//
    /**
     * Give a mean value of 0 and a norm of 1 to the provided image.
     * The correlation of two such images is just the sum of the products of their cells.
     *
     * @param image the image, modified by this method
     * @return the same image
     */
    private static double[] normalize (double[] image)
    {
        double mean = 0;
        double norm = 0;

        for (double value : image) {
            mean += value / image.length;
        }

        for (double value : image) {
            norm += (value - mean) * (value - mean);
        }

        norm = Math.sqrt(norm);

        for (int i = 0; i < image.length; i++) {
            image[i] = (norm == 0) ? 0 : ((image[i] - mean) / norm);
        }

        return image;
    }

    //~ Inner Classes ------------------------------------------------------------------------------

    //-----------//
    // Candidate //
    //-----------//
    /**
     * An area that may contain an accidental.
     */
    public static class Candidate
    {
        /** SHARP, NATURAL, FLAT or DOUBLE_SHARP. */
        public final Shape shape;

        /** The area. */
        public final Rectangle box;

        /** Correlation with the music fonts. */
        public final double grade;

        Candidate (Shape shape,
                   Rectangle box,
                   double grade)
        {
            this.shape = shape;
            this.box = box;
            this.grade = grade;
        }

        @Override
        public String toString ()
        {
            return String.format("%s %.3f %s", shape, grade, box);
        }
    }

    //--------//
    // Search //
    //--------//
    /**
     * The search around a given head.
     */
    private class Search
    {
        final double interline;

        final Predicate<Rectangle> filter;

        /** Left side of head. */
        final double xHead;

        /** Middle ordinate of head. */
        final double yHead;

        /** The area where an accidental can be. */
        final Rectangle area;

        /** Quantity of ink above and on the left of each point of the area, once blurred. */
        final double[] sums;

        Search (Rectangle head,
                int interline,
                Predicate<Rectangle> filter)
        {
            this.interline = interline;
            this.filter = filter;
            xHead = head.x;
            yHead = head.getCenterY();

            final int left = (int) Math.ceil(
                    (MAX_GAP + Model.SHARP.maxWidth + MAX_MARGIN) * interline) + 1;
            final int right = (int) Math.ceil((MAX_OVERLAP + MAX_MARGIN) * interline) + 1;
            final int half = (int) Math.ceil(
                    ((Model.FLAT.pitchRatio * Model.FLAT.maxHeight) + MAX_SHIFT + MAX_MARGIN)
                            * interline) + 1;
            area = new Rectangle(head.x - left, (int) yHead - half, left + right, 2 * half);
            sums = new double[(area.width + 1) * (area.height + 1)];

            final double[] ink = getBlurredInk();

            for (int y = 0; y < area.height; y++) {
                double row = 0;

                for (int x = 0; x < area.width; x++) {
                    row += ink[(y * area.width) + x];
                    sums[((y + 1) * (area.width + 1)) + x + 1] = sums[(y * (area.width + 1)) + x + 1]
                            + row;
                }
            }
        }

        /**
         * Report the ink of the area, once blurred as the font images are.
         *
         * @return the quantity of ink in each pixel
         */
        private double[] getBlurredInk ()
        {
            final double[] ink = new double[area.width * area.height];

            for (int y = 0; y < area.height; y++) {
                for (int x = 0; x < area.width; x++) {
                    final int xs = area.x + x;
                    final int ys = area.y + y;

                    if ((xs >= 0) && (xs < source.getWidth()) && (ys >= 0)
                            && (ys < source.getHeight()) && (source.get(xs, ys) == 0)) {
                        ink[(y * area.width) + x] = 1;
                    }
                }
            }

            final double sigma = BLUR * interline;
            final int radius = (int) Math.ceil(2.5 * sigma);
            final double[] kernel = new double[radius + 1];
            double total = 0;

            for (int k = 0; k <= radius; k++) {
                kernel[k] = Math.exp(-(k * k) / (2 * sigma * sigma));
                total += (k == 0) ? kernel[k] : (2 * kernel[k]);
            }

            final double[] temp = new double[ink.length];
            final double[] result = new double[ink.length];

            for (int y = 0; y < area.height; y++) {
                for (int x = 0; x < area.width; x++) {
                    final double value = ink[(y * area.width) + x] / total;

                    if (value != 0) {
                        for (int k = -radius; k <= radius; k++) {
                            if (((x + k) >= 0) && ((x + k) < area.width)) {
                                temp[(y * area.width) + x + k] += value * kernel[Math.abs(k)];
                            }
                        }
                    }
                }
            }

            for (int y = 0; y < area.height; y++) {
                for (int k = -radius; k <= radius; k++) {
                    if (((y + k) >= 0) && ((y + k) < area.height)) {
                        final double factor = kernel[Math.abs(k)] / total;

                        for (int x = 0; x < area.width; x++) {
                            result[((y + k) * area.width) + x] += factor * temp[(y * area.width)
                                    + x];
                        }
                    }
                }
            }

            return result;
        }

        /**
         * Report the quantity of ink above and on the left of the provided point.
         *
         * @param x abscissa with respect to area
         * @param y ordinate with respect to area
         * @return the quantity of ink, a fraction of pixel being counted as such
         */
        double sumAt (double x,
                      double y)
        {
            final int x0 = Math.max(0, Math.min(area.width - 1, (int) Math.floor(x)));
            final int y0 = Math.max(0, Math.min(area.height - 1, (int) Math.floor(y)));
            final double dx = Math.max(0, Math.min(1, x - x0));
            final double dy = Math.max(0, Math.min(1, y - y0));
            final int i = (y0 * (area.width + 1)) + x0;
            final int j = i + area.width + 1;

            return ((1 - dy) * (((1 - dx) * sums[i]) + (dx * sums[i + 1]))) //
                    + (dy * (((1 - dx) * sums[j]) + (dx * sums[j + 1])));
        }

        /**
         * Find the best window for the provided model.
         *
         * @param model the accidental to look for
         * @return the best candidate, or null if none
         */
        Candidate process (Model model)
        {
            // Rough search
            Window best = null;

            for (double w = model.minWidth + STEP; w <= model.maxWidth; w += 2 * STEP) {
                for (double h = model.minHeight + (2 * STEP); h <= model.maxHeight; h += 4 * STEP) {
                    for (double x = -MAX_GAP; x <= MAX_OVERLAP; x += 2 * STEP) {
                        best = getBest(best, new Window(this, model, true, w, h, x, 0));
                    }
                }
            }

            if ((best == null) || (best.grade < MIN_ROUGH)) {
                return null;
            }

            // Finer and finer search around the best window
            best = new Window(this, model, false, best.w, best.h, best.x, best.y);

            for (double step = STEP; step >= (STEP / 2); step /= 2) {
                Window from;

                do {
                    from = best;

                    for (int i = -1; i <= 1; i += 2) {
                        final double d = i * step;
                        best = getBest(best, new Window(this, model, false, from.w + d, from.h, from.x, from.y));
                        best = getBest(best, new Window(this, model, false, from.w, from.h + d, from.x, from.y));
                        best = getBest(best, new Window(this, model, false, from.w, from.h, from.x + d, from.y));
                        best = getBest(best, new Window(this, model, false, from.w, from.h, from.x, from.y + d));
                    }
                } while (best != from);
            }

            return hasBothEnds(best.box) ? new Candidate(model.shape, best.box, best.grade) : null;
        }

        /**
         * Report whether there is ink at the top and at the bottom of the provided window.
         * This is not the case for a digit, which is not as high as an accidental.
         *
         * @param box the window
         * @return true if so
         */
        private boolean hasBothEnds (Rectangle box)
        {
            final double left = box.x - area.x;
            final double right = left + box.width;
            final double top = box.y - area.y;
            final double bottom = top + box.height;
            final double end = MAX_WHITE_END * box.height;

            return (inkOf(left, top, right, top + end) >= 1) //
                    && (inkOf(left, bottom - end, right, bottom) >= 1);
        }

        /**
         * Report the quantity of ink in the provided rectangle.
         *
         * @param left   left side with respect to area
         * @param top    top side with respect to area
         * @param right  right side with respect to area
         * @param bottom bottom side with respect to area
         * @return the quantity of ink, in pixels
         */
        double inkOf (double left,
                      double top,
                      double right,
                      double bottom)
        {
            return (sumAt(right, bottom) - sumAt(left, bottom) - sumAt(right, top)) //
                    + sumAt(left, top);
        }

        private Window getBest (Window one,
                                Window two)
        {
            return ((two.grade > 0) && ((one == null) || (two.grade > one.grade))) ? two : one;
        }
    }

    //--------//
    // Window //
    //--------//
    /**
     * A window compared with an accidental.
     */
    private static class Window
    {
        /** Size, in interlines. */
        final double w;

        final double h;

        /** Horizontal overlap with the head, and vertical shift, in interlines. */
        final double x;

        final double y;

        /** Bounds in sheet. */
        final Rectangle box;

        /** Correlation with the music fonts, or 0 if not acceptable. */
        final double grade;

        Window (Search search,
                Model model,
                boolean rough,
                double w,
                double h,
                double x,
                double y)
        {
            this.w = w;
            this.h = h;
            this.x = x;
            this.y = y;

            final double il = search.interline;
            final double left = search.xHead + ((x - w) * il);
            final double top = search.yHead + ((y - (model.pitchRatio * h)) * il);
            box = new Rectangle(
                    (int) Math.rint(left),
                    (int) Math.rint(top),
                    (int) Math.rint(w * il),
                    (int) Math.rint(h * il));

            final boolean valid = (w >= model.minWidth) && (w <= model.maxWidth)
                    && (h >= model.minHeight) && (h <= model.maxHeight) && (x >= -MAX_GAP)
                    && (x <= MAX_OVERLAP) && (Math.abs(y) <= MAX_SHIFT);
            grade = (valid && search.filter.test(box)) ? evaluate(
                    search,
                    model,
                    rough,
                    left - search.area.x,
                    top - search.area.y) : 0;
        }

        /**
         * Compute the correlation of the window with the model.
         *
         * @param search the current search
         * @param model  the model to compare with
         * @param rough  true for half the resolution
         * @param left   abscissa of window with respect to search area
         * @param top    ordinate of window with respect to search area
         * @return the correlation, or 0 if there is not enough ink
         */
        private double evaluate (Search search,
                                 Model model,
                                 boolean rough,
                                 double left,
                                 double top)
        {
            final double right = left + (w * search.interline);
            final double bottom = top + (h * search.interline);

            if (search.inkOf(left, top, right, bottom) < (MIN_INK * (right - left) * (bottom
                    - top))) {
                return 0;
            }

            final int size = rough ? 2 : 1;
            final int cols = (MARGIN.left + model.cols + MARGIN.right) / size;
            final int rows = (MARGIN.top + model.rows + MARGIN.bottom) / size;
            final double dx = (size * (right - left)) / model.cols;
            final double dy = (size * (bottom - top)) / model.rows;
            final double x0 = left - ((MARGIN.left * dx) / size);
            final double y0 = top - ((MARGIN.top * dy) / size);

            // Ink ratio in each cell, from the sums at the four corners
            final double[] cells = new double[cols * rows];
            double[] above = new double[cols + 1];
            double[] below = new double[cols + 1];

            for (int r = 0; r <= rows; r++) {
                for (int c = 0; c <= cols; c++) {
                    below[c] = search.sumAt(x0 + (c * dx), y0 + (r * dy));

                    if ((r > 0) && (c > 0)) {
                        cells[((r - 1) * cols) + c - 1] = ((below[c] - below[c - 1] - above[c])
                                + above[c - 1]) / (dx * dy);
                    }
                }

                final double[] swap = above;
                above = below;
                below = swap;
            }

            normalize(cells);

            double best = 0;

            for (double[] reference : model.getImages(rough)) {
                double sum = 0;

                for (int i = 0; i < cells.length; i++) {
                    sum += cells[i] * reference[i];
                }

                best = Math.max(best, sum);
            }

            return best;
        }
    }
}
