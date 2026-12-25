//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                     O c t a v e S i g n s                                      //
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
import org.audiveris.omr.image.PixelSource;
import static org.audiveris.omr.run.Orientation.VERTICAL;
import org.audiveris.omr.run.RunTableFactory;
import org.audiveris.omr.sheet.Scale;
import org.audiveris.omr.sheet.Sheet;
import org.audiveris.omr.sheet.Staff;
import org.audiveris.omr.sheet.SystemInfo;
import org.audiveris.omr.sig.inter.HeadInter;
import org.audiveris.omr.sig.inter.Inter;

import ij.process.Blitter;
import ij.process.ByteProcessor;

import java.awt.Point;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Class <code>OctaveSigns</code> helps to recognize the number of an octave shift ("8", "8va"),
 * thanks to the dashed line that follows it.
 * <p>
 * Taken alone, this number is easily missed: the text recognition may read it, dashes included,
 * as a word like "8.......", and the classifier may give it a low grade or take it for the "8" of a
 * time signature. But a "8" outside the staves with a dashed line on its right is an octave shift.
 * <p>
 * An instance keeps the location of all note heads in the sheet. It is built before the systems are
 * processed, perhaps in parallel, and is not modified afterwards.
 */
public class OctaveSigns
{
    //~ Static fields/initializers -----------------------------------------------------------------

    private static final Constants constants = new Constants();

    /** The number, perhaps in parentheses, perhaps with a suffix, perhaps with its dashes. */
    private static final Pattern NUMBER_WORD = Pattern.compile(
            "[\\W_]*(8|15|22)[\\W_]*(v|va|vb|ma|mb|a|b)?[\\W_]*");

    /** Some dashes only. */
    private static final Pattern DASHES_WORD = Pattern.compile("[\\W_]+");

    //~ Instance fields ----------------------------------------------------------------------------

    /** Centers of note heads, per staff. */
    private final Map<Staff, List<Point>> heads = new LinkedHashMap<>();

    //~ Constructors -------------------------------------------------------------------------------

    /**
     * Creates a new <code>OctaveSigns</code> object.
     *
     * @param sheet the sheet to process
     */
    public OctaveSigns (Sheet sheet)
    {
        for (SystemInfo system : sheet.getSystems()) {
            for (Inter head : system.getSig().inters(HeadInter.class)) {
                if (head.getStaff() != null) {
                    heads.computeIfAbsent(head.getStaff(), s -> new ArrayList<>()).add(
                            head.getCenter());
                }
            }
        }
    }

    //~ Methods ------------------------------------------------------------------------------------

    //-------------//
    // chooseStaff //
    //-------------//
    /**
     * Report the staff an octave shift applies to.
     *
     * @param sign  bounds of the number
     * @param xMax  abscissa of the line end
     * @param sheet the containing sheet
     * @return the staff with the heads closest to the line, or null if no head was found
     */
    public Staff chooseStaff (Rectangle sign,
                              int xMax,
                              Sheet sheet)
    {
        final Point center = new Point(sign.x + (sign.width / 2), sign.y + (sign.height / 2));
        final Map<Staff, List<Point>> candidates = new LinkedHashMap<>();

        for (Staff staff : sheet.getStaffManager().getStavesOf(center)) {
            candidates.put(staff, heads.getOrDefault(staff, List.of()));
        }

        return closest(candidates, sign.x, xMax, center.y);
    }

    //~ Static Methods -----------------------------------------------------------------------------

    //---------//
    // closest //
    //---------//
    /**
     * Report the key with the point closest, vertically, to a horizontal line.
     *
     * @param <K>    type of key
     * @param points the points of each key
     * @param xMin   abscissa of line start
     * @param xMax   abscissa of line end
     * @param y      ordinate of the line
     * @return the best key, or null if there is no point in the abscissa range
     */
    static <K> K closest (Map<K, List<Point>> points,
                          int xMin,
                          int xMax,
                          int y)
    {
        K best = null;
        int bestDy = Integer.MAX_VALUE;

        for (Map.Entry<K, List<Point>> entry : points.entrySet()) {
            for (Point point : entry.getValue()) {
                if ((point.x >= xMin) && (point.x <= xMax)) {
                    final int dy = Math.abs(point.y - y);

                    if (dy < bestDy) {
                        bestDy = dy;
                        best = entry.getKey();
                    }
                }
            }
        }

        return best;
    }

    //----------------//
    // getNumberWidth //
    //----------------//
    /**
     * Report the width of the number, without the dot that touches its right side.
     *
     * @param buffer       the glyph pixels
     * @param maxDotHeight maximum height of a dot
     * @param minDotWidth  minimum width of a dot
     * @return the width of the number, which is the full width if there is no dot
     */
    static int getNumberWidth (ByteProcessor buffer,
                               int maxDotHeight,
                               int minDotWidth)
    {
        int x = buffer.getWidth();

        while (x > 0) {
            int top = -1;
            int bottom = -1;

            for (int y = 0; y < buffer.getHeight(); y++) {
                if (buffer.get(x - 1, y) == PixelSource.FOREGROUND) {
                    top = (top == -1) ? y : top;
                    bottom = y;
                }
            }

            if ((bottom - top + 1) > maxDotHeight) {
                break;
            }

            x--;
        }

        return ((x > 0) && ((buffer.getWidth() - x) >= minDotWidth)) ? x : buffer.getWidth();
    }

    //------------//
    // hasSizeOf8 //
    //------------//
    /**
     * Tell whether the provided box has the size of an octave number "8".
     *
     * @param box   the glyph bounds
     * @param scale the sheet scale
     * @return true if so
     */
    public static boolean hasSizeOf8 (Rectangle box,
                                      Scale scale)
    {
        final double width = scale.pixelsToFrac(box.width);
        final double height = scale.pixelsToFrac(box.height);

        return (height >= constants.minHeight.getValue()) //
                && (height <= constants.maxHeight.getValue())
                && (width >= constants.minWidth.getValue())
                && (width <= constants.maxWidth.getValue());
    }

    //--------------//
    // isDashesWord //
    //--------------//
    /**
     * Tell whether a word contains nothing but dashes, dots and the like.
     *
     * @param value the word content
     * @return true if so
     */
    public static boolean isDashesWord (String value)
    {
        return DASHES_WORD.matcher(value).matches();
    }

    //--------------//
    // isNumberWord //
    //--------------//
    /**
     * Tell whether a word may be the number of an octave shift, with or without its dashes.
     *
     * @param value the word content
     * @return true if so
     */
    public static boolean isNumberWord (String value)
    {
        return NUMBER_WORD.matcher(value).matches();
    }

    //------//
    // pool //
    //------//
    /**
     * Report the evaluation as an octave shift, for a glyph followed by a dashed line.
     * <p>
     * The grades as "8" of an octave shift and as "8" of a time signature are put together, and the
     * line is one more reason to believe it.
     *
     * @param evals all the evaluations of the glyph
     * @return the evaluation as OTTAVA, or null if the glyph does not look like a "8"
     */
    static Evaluation pool (Collection<Evaluation> evals)
    {
        double grade = 0;
        double best = 0;

        for (Evaluation eval : evals) {
            if ((eval.shape == Shape.OTTAVA) || (eval.shape == Shape.TIME_EIGHT)) {
                grade += eval.grade;
            } else if (eval.shape != Shape.CLUTTER) {
                best = Math.max(best, eval.grade);
            }
        }

        if ((grade < constants.minGrade.getValue()) || (grade < best)) {
            return null;
        }

        final double doubt = (1 - Math.min(1, grade)) * (1 - constants.lineGrade.getValue());

        return new Evaluation(Shape.OTTAVA, 1 - doubt);
    }

    //-----------//
    // removeDot //
    //-----------//
    /**
     * Remove the first dot of the line, when it touches the right side of the number.
     *
     * @param glyph the glyph to process
     * @param scale the sheet scale
     * @return the number alone, or the provided glyph if there is no such dot
     */
    public static Glyph removeDot (Glyph glyph,
                                   Scale scale)
    {
        final ByteProcessor buffer = glyph.getRunTable().getBuffer();
        final int width = getNumberWidth(
                buffer,
                scale.toPixels(constants.maxDotHeight),
                scale.toPixels(constants.minDotWidth));

        if (width == buffer.getWidth()) {
            return glyph;
        }

        final ByteProcessor number = new ByteProcessor(width, buffer.getHeight());
        number.copyBits(buffer, 0, 0, Blitter.COPY);

        return new Glyph(
                glyph.getLeft(),
                glyph.getTop(),
                new RunTableFactory(VERTICAL).createTable(number));
    }

    //~ Inner Classes ------------------------------------------------------------------------------

    //-----------//
    // Constants //
    //-----------//
    private static class Constants
            extends ConstantSet
    {
        private final Scale.Fraction minHeight = new Scale.Fraction(
                1.2,
                "Minimum height of an octave number");

        private final Scale.Fraction maxHeight = new Scale.Fraction(
                2.5,
                "Maximum height of an octave number");

        private final Scale.Fraction minWidth = new Scale.Fraction(
                0.8,
                "Minimum width of an octave number");

        private final Scale.Fraction maxWidth = new Scale.Fraction(
                2.0,
                "Maximum width of an octave number");

        private final Scale.Fraction maxDotHeight = new Scale.Fraction(
                0.5,
                "Maximum height of a dot touching an octave number");

        private final Scale.Fraction minDotWidth = new Scale.Fraction(
                0.3,
                "Minimum width of a dot touching an octave number");

        private final Constant.Ratio minGrade = new Constant.Ratio(
                0.1,
                "Minimum total grade as a number 8");

        private final Constant.Ratio lineGrade = new Constant.Ratio(
                0.6,
                "Grade brought by the dashed line");
    }
}
