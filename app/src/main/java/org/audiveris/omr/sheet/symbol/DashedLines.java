//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                     D a s h e d L i n e s                                      //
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
import org.audiveris.omr.sheet.Scale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.Point;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Class <code>DashedLines</code> gathers the horizontal dashed or dotted lines printed outside the
 * staves of a sheet: the line of an octave shift, the dashes that follow words like "cresc." or
 * "rit.", the flat portion of a dashed slur.
 * <p>
 * Taken separately, a dash looks like a tenuto and a dot looks like a staccato. What tells them is
 * the whole row, made of many similar items, aligned and evenly spaced, provided that:
 * <ul>
 * <li>Either the items are closer to one another than notes could be,
 * <li>Or they are flat and most of them have no note head right above or below, which is not the
 * case for a row of tenuto signs.
 * </ul>
 * The line may end with a vertical hook, made of dashes or dots as well.
 */
public class DashedLines
{
    //~ Static fields/initializers -----------------------------------------------------------------

    private static final Constants constants = new Constants();

    private static final Logger logger = LoggerFactory.getLogger(DashedLines.class);

    //~ Instance fields ----------------------------------------------------------------------------

    /** Scaled parameters. */
    private final Parameters params;

    /** Dashed lines found, each as a sequence of dashes, from left to right. */
    private final List<List<Rectangle>> lines = new ArrayList<>();

    /** All items of the vertical hooks found at line ends. */
    private final List<Rectangle> hooks = new ArrayList<>();

    //~ Constructors -------------------------------------------------------------------------------

    /**
     * Creates a new <code>DashedLines</code> object.
     *
     * @param items the bounds of all items found outside the staves
     * @param heads the centers of all note heads
     * @param scale the sheet scale
     */
    public DashedLines (Collection<Rectangle> items,
                        Collection<Point> heads,
                        Scale scale)
    {
        this(items, heads, new Parameters(scale));
    }

    /**
     * Creates a new <code>DashedLines</code> object, with explicit parameters.
     *
     * @param items  the bounds of all items found outside the staves
     * @param heads  the centers of all note heads
     * @param params the scaled parameters
     */
    DashedLines (Collection<Rectangle> items,
                 Collection<Point> heads,
                 Parameters params)
    {
        this.params = params;

        final List<Rectangle> dashes = new ArrayList<>(
                items.stream().filter(
                        box -> isThin(box) && (box.width <= params.maxDashLength)).toList());
        dashes.sort(
                Comparator.comparingInt((Rectangle box) -> box.x).thenComparingInt(box -> box.y));

        final boolean[] used = new boolean[dashes.size()];

        for (int i = 0; i < used.length; i++) {
            if (!used[i]) {
                for (List<Rectangle> row : splitRow(growRow(dashes, used, i))) {
                    if (isLine(row, heads)) {
                        logger.debug("Dashed line {} {}", row.size(), row.get(0));
                        lines.add(row);
                        row.forEach(box -> used[dashes.indexOf(box)] = true);
                    }
                }
            }
        }

        final List<Rectangle> chunks = items.stream().filter(
                box -> (Math.min(box.width, box.height) >= params.minDashLength)
                        && (box.width <= params.maxHookThickness)
                        && (box.height <= params.maxHookLength)).toList();

        for (List<Rectangle> line : lines) {
            extendLine(line, dashes, 1);
            extendLine(line, dashes, -1);
            hooks.addAll(growHook(line, chunks, 1));
            hooks.addAll(growHook(line, chunks, -1));
        }
    }

    //~ Methods ------------------------------------------------------------------------------------

    //----------//
    // contains //
    //----------//
    /**
     * Tell whether the provided item is a part of a dashed line, or of its ending hook.
     *
     * @param box the item bounds
     * @return true if so
     */
    public boolean contains (Rectangle box)
    {
        if (hooks.contains(box)) {
            return true;
        }

        if (!isThin(box)) {
            return false;
        }

        for (List<Rectangle> line : lines) {
            final Rectangle first = line.get(0);
            final Rectangle last = line.get(line.size() - 1);

            if ((box.getCenterX() >= first.x) && (box.getCenterX() <= (last.x + last.width))) {
                // The line may be slightly slanted, so compare with the closest dash
                final Rectangle closest = Collections.min(
                        line,
                        Comparator.comparingDouble(
                                dash -> Math.abs(dash.getCenterX() - box.getCenterX())));

                if (isAligned(closest, box)) {
                    return true;
                }
            }
        }

        return false;
    }

    //------------//
    // extendLine //
    //------------//
    /**
     * Extend the provided line with the similar dashes which follow its end, a bit higher or lower.
     * <p>
     * This is the case at both ends of a dashed slur.
     *
     * @param line   the line to extend
     * @param dashes the candidate items, sorted by abscissa
     * @param dir    horizontal direction: 1 for right, -1 for left
     */
    private void extendLine (List<Rectangle> line,
                             List<Rectangle> dashes,
                             int dir)
    {
        final int width = median(line.stream().map(box -> box.width).toList());
        final int maxGap = 2 * medianGap(line);
        Rectangle next;

        do {
            final Rectangle end = (dir > 0) ? line.get(line.size() - 1) : line.get(0);
            next = null;

            for (Rectangle dash : dashes) {
                final int gap = (dir > 0) ? gap(end, dash) : gap(dash, end);

                if ((gap > 0) && (gap <= maxGap) && isSimilar(dash.width, width) //
                        && (Math.abs(dash.getCenterY() - end.getCenterY()) <= params.maxEndShift)
                        && ((next == null) || (gap < ((dir > 0) ? gap(end, next)
                                : gap(next, end))))) {
                    next = dash;
                }
            }

            if (next != null) {
                line.add((dir > 0) ? line.size() : 0, next);
            }
        } while (next != null);
    }

    //----------//
    // getLines //
    //----------//
    /**
     * Report the lines found.
     *
     * @return the lines, each as the sequence of its dashes
     */
    public List<List<Rectangle>> getLines ()
    {
        return Collections.unmodifiableList(lines);
    }

    //----------//
    // growHook //
    //----------//
    /**
     * Build the vertical sequence of items that starts from the right end of the provided line.
     *
     * @param line   the dashed line
     * @param chunks the candidate items
     * @param dir    vertical direction: 1 for down, -1 for up
     * @return the hook items, empty if there is no hook
     */
    private List<Rectangle> growHook (List<Rectangle> line,
                                      List<Rectangle> chunks,
                                      int dir)
    {
        final Rectangle end = line.get(line.size() - 1);
        final List<Rectangle> hook = new ArrayList<>();
        Rectangle last = end;

        while (true) {
            Rectangle next = null;
            int nextGap = Integer.MAX_VALUE;

            for (Rectangle chunk : chunks) {
                final int gap = (dir > 0) ? chunk.y - (last.y + last.height)
                        : last.y - (chunk.y + chunk.height);

                // The hook may start right below the last dash, or just after it
                final double dx = hook.isEmpty() ? chunk.getCenterX() - (end.x + end.width)
                        : chunk.getCenterX() - last.getCenterX();
                final int maxDx = hook.isEmpty() ? params.maxDashThickness + params.maxHookGap
                        : params.maxHookShift;

                if ((gap >= 0) && (gap <= params.maxHookGap) && (gap < nextGap) && (Math.abs(
                        dx) <= maxDx)) {
                    next = chunk;
                    nextGap = gap;
                }
            }

            if ((next == null) || (Math.abs(
                    (next.y + next.height / 2) - end.y) > params.maxHookLength)) {
                break;
            }

            hook.add(next);
            last = next;
        }

        if (hook.isEmpty()) {
            return hook;
        }

        // A single item may be a true sign, unless it continues the line with the same dot and gap
        if (hook.size() == 1) {
            final Rectangle dot = hook.get(0);
            final int gap = (dir > 0) ? dot.y - (end.y + end.height)
                    : end.y - (dot.y + dot.height);

            if (!isSimilar(dot.width, end.width) || !isSimilar(dot.height, end.height)
                    || !isSimilar(gap, medianGap(line)) || (Math.abs(
                            dot.getCenterX() - end.getCenterX()) > params.maxHookShift)) {
                return Collections.emptyList();
            }
        }

        // The corner dot, often thicker than the others
        final Rectangle corner = end.union(hook.get(0));
        chunks.stream().filter(
                chunk -> (chunk != end) && !hook.contains(chunk) && corner.contains(
                        chunk.getCenterX(),
                        chunk.getCenterY())).forEach(hook::add);

        return hook;
    }

    //---------//
    // growRow //
    //---------//
    /**
     * Build the sequence of aligned items that starts with the provided one.
     *
     * @param dashes the candidate items, sorted by abscissa
     * @param used   the items already in a line
     * @param start  index of the first item
     * @return the sequence of items
     */
    private List<Rectangle> growRow (List<Rectangle> dashes,
                                     boolean[] used,
                                     int start)
    {
        final List<Rectangle> row = new ArrayList<>();
        Rectangle last = dashes.get(start);
        row.add(last);

        for (int i = start + 1; i < dashes.size(); i++) {
            final Rectangle dash = dashes.get(i);
            final int gap = gap(last, dash);

            if (gap > params.maxDashGap) {
                break;
            }

            if (!used[i] && (gap > 0) && isAligned(last, dash)) {
                row.add(dash);
                last = dash;
            }
        }

        return row;
    }

    //------------//
    // hasHeadFor //
    //------------//
    /**
     * Tell whether there is a note head right above or below the provided item.
     *
     * @param dash  the item
     * @param heads the centers of all note heads
     * @return true if so
     */
    private boolean hasHeadFor (Rectangle dash,
                                Collection<Point> heads)
    {
        return heads.stream().anyMatch(
                head -> (Math.abs(head.x - dash.getCenterX()) <= params.maxHeadDx) && (Math.abs(
                        head.y - dash.getCenterY()) <= params.maxHeadDy));
    }

    //-----------//
    // isAligned //
    //-----------//
    private boolean isAligned (Rectangle one,
                               Rectangle two)
    {
        return Math.abs(one.getCenterY() - two.getCenterY()) <= params.maxDashShift;
    }

    //--------//
    // isLine //
    //--------//
    /**
     * Tell whether the provided row of items is a dashed line.
     *
     * @param row   the row to check
     * @param heads the centers of all note heads
     * @return true if so
     */
    private boolean isLine (List<Rectangle> row,
                            Collection<Point> heads)
    {
        final int count = row.size();

        if (count < params.minDashCount) {
            return false;
        }

        final List<Integer> widths = new ArrayList<>();
        final List<Integer> gaps = new ArrayList<>();

        for (int i = 0; i < count; i++) {
            widths.add(row.get(i).width);

            if (i > 0) {
                gaps.add(gap(row.get(i - 1), row.get(i)));
            }
        }

        if (!isRegular(gaps)) {
            return false;
        }

        // Many dense dots may touch one another, so the width of a dot is given by the small ones
        if ((lowQuartile(widths) + median(gaps)) <= params.maxDensePitch) {
            return true;
        }

        if (!isRegular(widths)) {
            return false;
        }

        final long flats = row.stream().filter(box -> box.width >= (2 * box.height)).count();
        final long signs = row.stream().filter(box -> hasHeadFor(box, heads)).count();

        return (flats >= (constants.minFlatRatio.getValue() * count))
                && (signs <= (constants.maxHeadRatio.getValue() * count));
    }

    //-----------//
    // isRegular //
    //-----------//
    /**
     * Tell whether most of the provided values are close to their median value.
     *
     * @param values the values to check
     * @return true if so
     */
    private static boolean isRegular (List<Integer> values)
    {
        final int median = median(values);
        final long count = values.stream().filter(v -> isSimilar(v, median)).count();

        return count >= (constants.minRegularRatio.getValue() * values.size());
    }

    //-----------//
    // isSimilar //
    //-----------//
    private static boolean isSimilar (int value,
                                      int reference)
    {
        final double maxDelta = Math.max(2, constants.maxDeviation.getValue() * reference);

        return Math.abs(value - reference) <= maxDelta;
    }

    //--------//
    // isThin //
    //--------//
    private boolean isThin (Rectangle box)
    {
        return (box.height <= params.maxDashThickness) && (box.width >= params.minDashLength);
    }

    //----------//
    // splitRow //
    //----------//
    /**
     * Split the provided row at the gaps much larger than the others.
     * <p>
     * A sign printed by chance at the height of a line, but away from its end, is thus left out.
     *
     * @param row the row to split
     * @return the sequence of rows
     */
    private List<List<Rectangle>> splitRow (List<Rectangle> row)
    {
        final List<List<Rectangle>> rows = new ArrayList<>();

        if (row.size() < 2) {
            return rows;
        }

        final List<Integer> gaps = new ArrayList<>();

        for (int i = 1; i < row.size(); i++) {
            gaps.add(gap(row.get(i - 1), row.get(i)));
        }

        final int median = median(gaps);
        final double maxGap = Math.max(
                constants.maxGapRatio.getValue() * median,
                median + params.maxDashThickness);
        List<Rectangle> current = new ArrayList<>();
        rows.add(current);

        for (int i = 0; i < row.size(); i++) {
            if ((i > 0) && (gaps.get(i - 1) > maxGap)) {
                current = new ArrayList<>();
                rows.add(current);
            }

            current.add(row.get(i));
        }

        return rows;
    }

    //-----//
    // gap //
    //-----//
    private static int gap (Rectangle left,
                            Rectangle right)
    {
        return right.x - (left.x + left.width);
    }

    //-------------//
    // lowQuartile //
    //-------------//
    private static int lowQuartile (List<Integer> values)
    {
        return values.stream().sorted().skip(values.size() / 4).findFirst().orElse(0);
    }

    //--------//
    // median //
    //--------//
    private static int median (List<Integer> values)
    {
        return values.stream().sorted().skip(values.size() / 2).findFirst().orElse(0);
    }

    //-----------//
    // medianGap //
    //-----------//
    private static int medianGap (List<Rectangle> row)
    {
        final List<Integer> gaps = new ArrayList<>();

        for (int i = 1; i < row.size(); i++) {
            gaps.add(gap(row.get(i - 1), row.get(i)));
        }

        return median(gaps);
    }

    //~ Inner Classes ------------------------------------------------------------------------------

    //-----------//
    // Constants //
    //-----------//
    private static class Constants
            extends ConstantSet
    {
        private final Scale.Fraction maxDashGap = new Scale.Fraction(
                3.0,
                "Maximum horizontal gap between two dashes");

        private final Scale.Fraction maxDashShift = new Scale.Fraction(
                0.15,
                "Maximum vertical shift between two dashes in sequence");

        private final Scale.Fraction maxEndShift = new Scale.Fraction(
                0.5,
                "Maximum vertical shift between two dashes at the end of a line");

        private final Scale.Fraction maxDashThickness = new Scale.Fraction(
                0.5,
                "Maximum thickness of a dash");

        private final Scale.Fraction minDashLength = new Scale.Fraction(
                0.1,
                "Minimum length of a dash (or diameter of a dot)");

        private final Scale.Fraction maxDashLength = new Scale.Fraction(
                5.0,
                "Maximum length of a dash, or of several dots touching one another");

        private final Scale.Fraction maxHookGap = new Scale.Fraction(
                0.8,
                "Maximum vertical gap between two items of the ending hook");

        private final Scale.Fraction maxHookShift = new Scale.Fraction(
                0.25,
                "Maximum horizontal shift between two items of the ending hook");

        private final Scale.Fraction maxHookThickness = new Scale.Fraction(
                0.8,
                "Maximum thickness of the ending hook, corner included");

        private final Scale.Fraction maxHookLength = new Scale.Fraction(
                4.0,
                "Maximum length of the ending hook");

        private final Scale.Fraction maxDensePitch = new Scale.Fraction(
                1.2,
                "Maximum mean distance between dashes too close to be signs on notes");

        private final Scale.Fraction maxHeadDx = new Scale.Fraction(
                0.35,
                "Maximum abscissa shift between a sign and its note head");

        private final Scale.Fraction maxHeadDy = new Scale.Fraction(
                6.0,
                "Maximum ordinate distance between a sign and its note head");

        private final Constant.Integer minDashCount = new Constant.Integer(
                "dashes",
                6,
                "Minimum number of dashes for a dashed line");

        private final Constant.Ratio maxGapRatio = new Constant.Ratio(
                2.5,
                "Maximum ratio between a gap and the median gap of the line");

        private final Constant.Ratio maxDeviation = new Constant.Ratio(
                0.35,
                "Maximum deviation from the median value, for a regular dash or gap");

        private final Constant.Ratio minRegularRatio = new Constant.Ratio(
                0.65,
                "Minimum ratio of regular dashes and gaps in a line");

        private final Constant.Ratio minFlatRatio = new Constant.Ratio(
                0.75,
                "Minimum ratio of flat dashes when they are not dense");

        private final Constant.Ratio maxHeadRatio = new Constant.Ratio(
                0.75,
                "Maximum ratio of dashes with a note head above or below");
    }

    //------------//
    // Parameters //
    //------------//
    /**
     * The scale-dependent parameters, in pixels.
     *
     * @param maxDashGap       maximum gap between two dashes
     * @param maxDashShift     maximum vertical shift between two dashes
     * @param maxEndShift      maximum vertical shift between two dashes at line end
     * @param maxDashThickness maximum thickness of a dash
     * @param minDashLength    minimum length of a dash
     * @param maxDashLength    maximum length of a dash
     * @param maxHookGap       maximum vertical gap between two items of the hook
     * @param maxHookShift     maximum horizontal shift between two items of the hook
     * @param maxHookThickness maximum thickness of the hook
     * @param maxHookLength    maximum length of the hook
     * @param maxDensePitch    maximum distance between dashes too close to be signs on notes
     * @param maxHeadDx        maximum abscissa shift between a sign and its head
     * @param maxHeadDy        maximum ordinate distance between a sign and its head
     * @param minDashCount     minimum number of dashes
     */
    static record Parameters (int maxDashGap,
                              int maxDashShift,
                              int maxEndShift,
                              int maxDashThickness,
                              int minDashLength,
                              int maxDashLength,
                              int maxHookGap,
                              int maxHookShift,
                              int maxHookThickness,
                              int maxHookLength,
                              double maxDensePitch,
                              int maxHeadDx,
                              int maxHeadDy,
                              int minDashCount)
    {
        /**
         * Build the parameters from the constants and the sheet scale.
         *
         * @param scale the sheet scale
         */
        Parameters (Scale scale)
        {
            this(
                    scale.toPixels(constants.maxDashGap),
                    Math.max(1, scale.toPixels(constants.maxDashShift)),
                    scale.toPixels(constants.maxEndShift),
                    Math.max(2, scale.toPixels(constants.maxDashThickness)),
                    Math.max(2, scale.toPixels(constants.minDashLength)),
                    scale.toPixels(constants.maxDashLength),
                    scale.toPixels(constants.maxHookGap),
                    Math.max(1, scale.toPixels(constants.maxHookShift)),
                    scale.toPixels(constants.maxHookThickness),
                    scale.toPixels(constants.maxHookLength),
                    scale.toPixelsDouble(constants.maxDensePitch),
                    scale.toPixels(constants.maxHeadDx),
                    scale.toPixels(constants.maxHeadDy),
                    constants.minDashCount.getValue());
        }
    }
}
