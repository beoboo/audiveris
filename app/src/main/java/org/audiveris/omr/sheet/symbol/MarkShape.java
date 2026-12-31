//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                       M a r k S h a p e                                        //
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

import org.audiveris.omr.classifier.Evaluation;
import org.audiveris.omr.constant.Constant;
import org.audiveris.omr.constant.ConstantSet;
import org.audiveris.omr.glyph.Glyph;
import org.audiveris.omr.glyph.Shape;
import org.audiveris.omr.glyph.ShapeSet;
import org.audiveris.omr.run.RunTable;
import org.audiveris.omr.run.RunTableFactory;

import ij.process.ByteProcessor;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Class <code>MarkShape</code> recognizes the marcato and tenuto marks by their shape.
 * <p>
 * The classifier gives poor grades to the marcato signs located below their chord, and the text
 * recognition reads the same signs as a letter "v", with a better grade.
 * But the sign is quite specific: a small solid wedge, which gets regularly wider from its tip, and
 * splits into two strokes, one thick and one thin.
 * <p>
 * Likewise, the classifier may take a tenuto for a tremolo stroke, which is not horizontal,
 * and the text recognition reads it as an underscore.
 *
 * @author Hervé Bitteur
 */
public abstract class MarkShape
{
    //~ Static fields/initializers -----------------------------------------------------------------

    private static final Constants constants = new Constants();

    //~ Constructors -------------------------------------------------------------------------------

    /** Not meant to be instantiated. */
    private MarkShape ()
    {
    }

    //~ Static Methods -----------------------------------------------------------------------------

    //----------//
    // evaluate //
    //----------//
    /**
     * Complete the evaluations of a glyph, if its shape is the one of a marcato or a tenuto.
     *
     * @param glyph     the glyph to evaluate
     * @param evals     the evaluations given by the classifier
     * @param interline the staff interline
     * @return the evaluations, perhaps modified
     */
    public static Evaluation[] evaluate (Glyph glyph,
                                         Evaluation[] evals,
                                         int interline)
    {
        final int width = glyph.getWidth();
        final int height = glyph.getHeight();

        if (!hasMarcatoSize(width, height, interline) && !hasTenutoSize(width, height, interline)) {
            return evals;
        }

        final boolean[][] rows = getRows(glyph);

        if (isTenuto(rows, interline)) {
            return improve(evals, Shape.TENUTO);
        }

        // Nothing else is drawn like a marcato
        for (Shape shape : new Shape[] { Shape.MARCATO, Shape.MARCATO_BELOW }) {
            if (isMarcato(rows, shape == Shape.MARCATO, interline)) {
                return new Evaluation[] { Arrays.stream(improve(evals, shape)).filter(
                        eval -> eval.shape == shape).findFirst().get() };
            }
        }

        return evals;
    }

    //--------//
    // getInk //
    //--------//
    /**
     * Report the box of the ink found in some rows.
     *
     * @param rows   the pixels, row by row
     * @param top    index of the first row
     * @param height number of rows
     * @return the box or null if there is no ink
     */
    private static Rectangle getInk (boolean[][] rows,
                                     int top,
                                     int height)
    {
        Rectangle box = null;

        for (int y = top; y < (top + height); y++) {
            for (int x = 0; x < rows[y].length; x++) {
                if (rows[y][x]) {
                    final Rectangle pixel = new Rectangle(x, y, 1, 1);
                    box = (box == null) ? pixel : box.union(pixel);
                }
            }
        }

        return box;
    }

    //---------//
    // getRows //
    //---------//
    /**
     * Report the pixels of a glyph.
     *
     * @param glyph the glyph
     * @return the pixels, row by row, true for ink
     */
    static boolean[][] getRows (Glyph glyph)
    {
        final RunTable table = glyph.getRunTable();
        final boolean[][] rows = new boolean[glyph.getHeight()][glyph.getWidth()];

        for (int y = 0; y < rows.length; y++) {
            for (int x = 0; x < rows[y].length; x++) {
                rows[y][x] = table.get(x, y) == 0;
            }
        }

        return rows;
    }

    //----------------//
    // hasMarcatoSize //
    //----------------//
    private static boolean hasMarcatoSize (int width,
                                           int height,
                                           double interline)
    {
        return (width >= (constants.minWidth.getValue() * interline)) //
                && (width <= (constants.maxWidth.getValue() * interline)) //
                && (height >= (constants.minHeight.getValue() * interline)) //
                && (height <= (constants.maxHeight.getValue() * interline));
    }

    //---------------//
    // hasTenutoSize //
    //---------------//
    private static boolean hasTenutoSize (int width,
                                          int height,
                                          double interline)
    {
        return (width >= (constants.minDashWidth.getValue() * interline)) //
                && (width <= (constants.maxDashWidth.getValue() * interline)) //
                && (height >= (constants.minDashHeight.getValue() * interline)) //
                && (height <= (constants.maxDashHeight.getValue() * interline));
    }

    //---------//
    // improve //
    //---------//
    /**
     * Make sure that the evaluations contain the shape, with a sufficient grade.
     *
     * @param evals the evaluations, by decreasing grade
     * @param shape the shape recognized
     * @return the evaluations, by decreasing grade
     */
    static Evaluation[] improve (Evaluation[] evals,
                                 Shape shape)
    {
        final List<Evaluation> list = new ArrayList<>(Arrays.asList(evals));
        double grade = constants.shapeGrade.getValue();

        for (Evaluation eval : evals) {
            if (eval.shape == shape) {
                grade = Math.max(grade, eval.grade);
                list.remove(eval);
            }
        }

        list.add(new Evaluation(shape, grade));
        list.sort( (e1,
                    e2) -> Double.compare(e2.grade, e1.grade));

        return list.toArray(new Evaluation[0]);
    }

    //-----------//
    // isMarcato //
    //-----------//
    /**
     * Tell whether a glyph has the shape of the provided marcato sign.
     *
     * @param glyph     the glyph to check
     * @param shape     MARCATO or MARCATO_BELOW
     * @param interline the staff interline
     * @return true if so
     */
    public static boolean isMarcato (Glyph glyph,
                                     Shape shape,
                                     int interline)
    {
        return (glyph != null) //
                && ((shape == Shape.MARCATO) || (shape == Shape.MARCATO_BELOW)) //
                && isMarcato(getRows(glyph), shape == Shape.MARCATO, interline);
    }

    //-----------//
    // isMarcato //
    //-----------//
    /**
     * Tell whether the pixels draw a marcato sign.
     *
     * @param rows      the pixels, row by row, true for ink
     * @param tipUp     true for the tip at the top (marcato above), false for the tip at the bottom
     * @param interline the staff interline
     * @return true if so
     */
    static boolean isMarcato (boolean[][] rows,
                              boolean tipUp,
                              double interline)
    {
        final int height = rows.length;
        final int width = (height == 0) ? 0 : rows[0].length;

        if (!hasMarcatoSize(width, height, interline) || (height < width) //
                || !isOpen(rows, tipUp)) {
            return false;
        }

        final double maxStep = constants.maxStep.getValue() * interline;
        final double maxBack = constants.maxBack.getValue() * interline;
        final double minGap = constants.minGap.getValue() * interline;
        final double regular = constants.openPart.getValue() * height;
        int minLeft = Integer.MAX_VALUE;
        int maxRight = -1;
        int split = -1; // First row with two strokes
        int broken = 0; // Count of irregular rows
        double leftInk = 0; // Ink of the left stroke
        double rightInk = 0; // Ink of the right stroke

        // Rows are browsed from the tip
        for (int i = 0; i < height; i++) {
            final boolean[] row = rows[tipUp ? i : (height - 1 - i)];
            int left = -1;
            int right = -1;
            int gaps = 0;
            int gap = -1; // Abscissa after the space between the strokes

            for (int x = 0; x < width; x++) {
                if (row[x]) {
                    if (left == -1) {
                        left = x;
                    } else if ((x - right - 1) >= minGap) {
                        gaps++;
                        gap = x;
                    }

                    right = x;
                }
            }

            if (i == 0) {
                final double tip = (left + right) / 2.0;

                if ((left == -1) //
                        || ((right - left + 1) > (constants.maxTip.getValue() * interline))
                        || (tip < (constants.minTipPosition.getValue() * width))
                        || (tip > ((1 - constants.minTipPosition.getValue()) * width))) {
                    return false;
                }
            } else {
                // Both sides go away from the tip, by small steps, and the strokes never join again
                final boolean regularRow = (left != -1) && (gaps <= 1) //
                        && (left <= (minLeft + maxBack)) && (right >= (maxRight - maxBack))
                        && ((split == -1) || (gaps == 1));

                if (regularRow) {
                    if ((i < regular) //
                            && ((left < (minLeft - maxStep)) || (right > (maxRight + maxStep)))) {
                        return false;
                    }
                } else if (i < regular) {
                    if (++broken > (constants.maxBroken.getValue() * height)) {
                        return false;
                    }

                    continue;
                }
            }

            if (left == -1) {
                continue;
            }

            minLeft = Math.min(minLeft, left);
            maxRight = Math.max(maxRight, right);

            if (gaps == 1) {
                split = (split == -1) ? i : split;

                for (int x = left; x <= right; x++) {
                    if (row[x]) {
                        if (x < gap) {
                            leftInk++;
                        } else {
                            rightInk++;
                        }
                    }
                }
            }
        }

        return (split != -1) //
                && (split >= (constants.minSplit.getValue() * height))
                && (split <= (constants.maxSplit.getValue() * height))
                && (Math.max(leftInk, rightInk) >= (constants.minStrokeRatio.getValue() * Math.min(
                        leftInk,
                        rightInk)));
    }

    //--------//
    // isOpen //
    //--------//
    /**
     * Tell whether the half away from the tip is made of two strokes, wide apart.
     * <p>
     * In the digits 2 and 4, the strokes join again, or only one is left.
     *
     * @param rows  the pixels, row by row, true for ink
     * @param tipUp true for the tip at the top
     * @return true if so
     */
    private static boolean isOpen (boolean[][] rows,
                                   boolean tipUp)
    {
        final int height = rows.length;
        final int width = rows[0].length;
        final int start = (int) (height * constants.openHalf.getValue());
        final double maxRun = constants.maxOpenRun.getValue() * width;
        final double minGap = constants.minOpenGap.getValue() * width;
        int openRows = 0;

        for (int i = start; i < height; i++) {
            final boolean[] row = rows[tipUp ? i : (height - 1 - i)];
            int last = -1; // Last ink
            int run = 0; // Length of the current run of ink
            boolean open = false;

            for (int x = 0; x < width; x++) {
                if (row[x]) {
                    open |= (last != -1) && ((x - last - 1) >= minGap);
                    last = x;

                    if (++run > maxRun) {
                        return false;
                    }
                } else {
                    run = 0;
                }
            }

            if (open) {
                openRows++;
            }
        }

        return openRows >= (constants.minOpenRows.getValue() * (height - start));
    }

    //--------//
    // isRest //
    //--------//
    /**
     * Tell whether the classifier is quite sure to see a rest.
     * <p>
     * The dot and the leg of an eighth rest look like a marcato below.
     *
     * @param evals the evaluations given by the classifier, by decreasing grade
     * @return true if so
     */
    public static boolean isRest (Evaluation[] evals)
    {
        return (evals.length > 0) && ShapeSet.Rests.contains(evals[0].shape)
                && (evals[0].grade >= constants.minRestGrade.getValue());
    }

    //----------//
    // isTenuto //
    //----------//
    /**
     * Tell whether the pixels draw a tenuto: a short, solid and horizontal dash.
     *
     * @param rows      the pixels, row by row, true for ink
     * @param interline the staff interline
     * @return true if so
     */
    static boolean isTenuto (boolean[][] rows,
                             double interline)
    {
        final int height = rows.length;
        final int width = (height == 0) ? 0 : rows[0].length;

        if (!hasTenutoSize(width, height, interline)) {
            return false;
        }

        // Ink and mean ordinate, in the left, middle and right thirds
        final double[] ink = new double[3];
        final double[] mean = new double[3];

        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (rows[y][x]) {
                    ink[(3 * x) / width]++;
                    mean[(3 * x) / width] += y;
                }
            }
        }

        for (int i = 0; i < 3; i++) {
            if (ink[i] < ((constants.minDashInk.getValue() * width * height) / 3)) {
                return false;
            }

            mean[i] /= ink[i];
        }

        return Math.abs(mean[2] - mean[0]) <= (constants.maxDashSlant.getValue() * interline);
    }

    //-------------//
    // removeDigit //
    //-------------//
    /**
     * Separate a marcato from the finger number which touches its tip.
     *
     * @param glyph     the glyph to check
     * @param interline the staff interline
     * @return the glyph of the marcato alone, or the provided glyph if there is no such thing
     */
    public static Glyph removeDigit (Glyph glyph,
                                     int interline)
    {
        final int maxHeight = (int) Math.floor(constants.maxHeight.getValue() * interline);
        final int height = glyph.getHeight();

        if ((height <= maxHeight) //
                || (height > (maxHeight + (constants.maxDigitHeight.getValue() * interline)))
                || (glyph.getWidth() > (constants.maxDigitWidth.getValue() * interline))) {
            return glyph;
        }

        final boolean[][] rows = getRows(glyph);

        for (boolean tipUp : new boolean[] { true, false }) {
            for (int h = maxHeight; h >= (constants.minHeight.getValue() * interline); h--) {
                final int top = tipUp ? (height - h) : 0;
                final Rectangle box = getInk(rows, top, h);

                if ((box == null) || (box.height != h)) {
                    continue;
                }

                final Rectangle rest = getInk(rows, tipUp ? 0 : h, height - h);

                if ((rest != null) //
                        && (rest.height > (constants.maxSpeckHeight.getValue() * interline))
                        && (rest.width < (constants.minDigitWidth.getValue() * interline))) {
                    continue; // Too narrow for a digit, but too high for a speck
                }

                final boolean[][] part = new boolean[h][];

                for (int y = 0; y < h; y++) {
                    part[y] = Arrays.copyOfRange(rows[top + y], box.x, box.x + box.width);
                }

                if (isMarcato(part, tipUp, interline)) {
                    final ByteProcessor buffer = new ByteProcessor(box.width, h);
                    buffer.setValue(255);
                    buffer.fill();

                    for (int y = 0; y < h; y++) {
                        for (int x = 0; x < box.width; x++) {
                            if (part[y][x]) {
                                buffer.set(x, y, 0);
                            }
                        }
                    }

                    return new Glyph(
                            glyph.getLeft() + box.x,
                            glyph.getTop() + top,
                            new RunTableFactory(SymbolsFilter.SYMBOL_ORIENTATION).createTable(
                                    buffer));
                }
            }
        }

        return glyph;
    }

    //~ Inner Classes ------------------------------------------------------------------------------

    //-----------//
    // Constants //
    //-----------//
    private static class Constants
            extends ConstantSet
    {
        private final Constant.Ratio minRestGrade = new Constant.Ratio(
                0.6,
                "Minimum grade given by the classifier to a sure rest");

        private final Constant.Ratio maxSpeckHeight = new Constant.Ratio(
                0.3,
                "Maximum height of a speck next to a marcato, in interlines");

        private final Constant.Ratio minDigitWidth = new Constant.Ratio(
                0.45,
                "Minimum width of what can be seen of a finger number, in interlines");

        private final Constant.Ratio openHalf = new Constant.Ratio(
                0.55,
                "Start of the open part of a marcato, from its tip");

        private final Constant.Ratio minOpenRows = new Constant.Ratio(
                0.35,
                "Minimum part of the open rows with two strokes");

        private final Constant.Ratio minOpenGap = new Constant.Ratio(
                0.2,
                "Minimum space between the two strokes, as a part of the marcato width");

        private final Constant.Ratio maxOpenRun = new Constant.Ratio(
                0.8,
                "Maximum ink run in the open part, as a part of the marcato width");

        private final Constant.Ratio shapeGrade = new Constant.Ratio(
                0.6,
                "Grade of a mark recognized by its shape");

        private final Constant.Ratio minDashWidth = new Constant.Ratio(
                1.1,
                "Minimum tenuto width, in interlines");

        private final Constant.Ratio maxDashWidth = new Constant.Ratio(
                1.65,
                "Maximum tenuto width, in interlines");

        private final Constant.Ratio minDashHeight = new Constant.Ratio(
                0.2,
                "Minimum tenuto height, in interlines");

        private final Constant.Ratio maxDashHeight = new Constant.Ratio(
                0.4,
                "Maximum tenuto height, in interlines");

        private final Constant.Ratio minDashInk = new Constant.Ratio(
                0.55,
                "Minimum part of ink in each third of a tenuto");

        private final Constant.Ratio maxDashSlant = new Constant.Ratio(
                0.1,
                "Maximum vertical shift between both ends of a tenuto, in interlines");

        private final Constant.Ratio minWidth = new Constant.Ratio(
                0.65,
                "Minimum marcato width, in interlines");

        private final Constant.Ratio maxWidth = new Constant.Ratio(
                1.15,
                "Maximum marcato width, in interlines");

        private final Constant.Ratio minHeight = new Constant.Ratio(
                0.85,
                "Minimum marcato height, in interlines");

        private final Constant.Ratio maxHeight = new Constant.Ratio(
                1.4,
                "Maximum marcato height, in interlines");

        private final Constant.Ratio maxDigitHeight = new Constant.Ratio(
                1.4,
                "Maximum height of a digit which touches a marcato, in interlines");

        private final Constant.Ratio maxDigitWidth = new Constant.Ratio(
                1.4,
                "Maximum width of a digit which touches a marcato, in interlines");

        private final Constant.Ratio maxTip = new Constant.Ratio(
                0.25,
                "Maximum width of the tip, in interlines");

        private final Constant.Ratio minTipPosition = new Constant.Ratio(
                0.25,
                "Minimum distance of the tip to each side, as a part of the width");

        private final Constant.Ratio maxStep = new Constant.Ratio(
                0.25,
                "Maximum widening between two rows, in interlines");

        private final Constant.Ratio minGap = new Constant.Ratio(
                0.1,
                "Minimum space between the two strokes, in interlines");

        private final Constant.Ratio maxBroken = new Constant.Ratio(
                0.25,
                "Maximum part of the height where a stroke is broken");

        private final Constant.Ratio maxBack = new Constant.Ratio(
                0.1,
                "Maximum narrowing between two rows, in interlines");

        private final Constant.Ratio openPart = new Constant.Ratio(
                0.85,
                "Part of the height, from the tip, which must be regular");

        private final Constant.Ratio minSplit = new Constant.Ratio(
                0.3,
                "Minimum height where the two strokes separate, as a part of the height");

        private final Constant.Ratio maxSplit = new Constant.Ratio(
                0.8,
                "Maximum height where the two strokes separate, as a part of the height");

        private final Constant.Ratio minStrokeRatio = new Constant.Ratio(
                1.5,
                "Minimum ratio between the thick stroke and the thin one");
    }
}
