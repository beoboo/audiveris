//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                       F l a g S h a p e                                        //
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
import org.audiveris.omr.glyph.Shape;
import org.audiveris.omr.run.RunTable;

/**
 * Class <code>FlagShape</code> checks the shape of a single flag, when the classifier hesitates.
 * <p>
 * Where a staff line crosses the root of a flag, the removal of this line may cut the flag in two
 * pieces. The classifier then gives a poor grade to a flag which is otherwise quite clear:
 * it starts on the stem, leaves it once for all, and goes on as one thin curve.
 *
 * @author Hervé Bitteur
 */
public abstract class FlagShape
{
    //~ Static fields/initializers -----------------------------------------------------------------

    private static final Constants constants = new Constants();

    //~ Constructors -------------------------------------------------------------------------------

    /** Not meant to be instantiated. */
    private FlagShape ()
    {
    }

    //~ Static Methods -----------------------------------------------------------------------------

    //--------------//
    // improveGrade //
    //--------------//
    /**
     * Report the grade to be used for a flag candidate, located on the right side of a stem.
     *
     * @param glyph     the candidate glyph
     * @param shape     the shape found by the classifier
     * @param grade     the grade given by the classifier
     * @param interline the staff interline
     * @return the grade, perhaps improved
     */
    public static double improveGrade (Glyph glyph,
                                       Shape shape,
                                       double grade,
                                       int interline)
    {
        final double shapeGrade = constants.shapeGrade.getValue();

        if ((glyph == null) || (grade >= shapeGrade) //
                || ((shape != Shape.FLAG_1) && (shape != Shape.FLAG_1_DOWN))) {
            return grade;
        }

        final RunTable table = glyph.getRunTable();
        final boolean[][] rows = new boolean[table.getHeight()][table.getWidth()];

        for (int y = 0; y < rows.length; y++) {
            for (int x = 0; x < rows[y].length; x++) {
                rows[y][x] = table.get(x, y) == 0;
            }
        }

        return isSingleFlag(rows, shape == Shape.FLAG_1, interline) ? shapeGrade : grade;
    }

    //--------------//
    // isSingleFlag //
    //--------------//
    /**
     * Tell whether the pixels draw one flag.
     *
     * @param rows      the pixels, row by row, true for ink
     * @param stemUp    true for the flag of a stem up
     * @param interline the staff interline
     * @return true if so
     */
    static boolean isSingleFlag (boolean[][] rows,
                                 boolean stemUp,
                                 double interline)
    {
        final int height = rows.length;
        final int width = (height == 0) ? 0 : rows[0].length;

        if ((height < (constants.minHeight.getValue() * interline)) //
                || (height > (constants.maxHeight.getValue() * interline)) //
                || (width < (constants.minWidth.getValue() * interline)) //
                || (width > (constants.maxWidth.getValue() * interline))) {
            return false;
        }

        final double nearStem = constants.nearStem.getValue() * interline;
        final double maxHole = constants.maxHole.getValue() * interline;
        final double maxShift = constants.maxShift.getValue() * interline;
        final double maxThickness = constants.maxThickness.getValue() * interline;
        int leaving = -1; // Last row where the flag touches the stem
        int hole = 0; // Count of consecutive rows without ink
        int lastRight = -1;
        int thinRows = 0;
        int freeRows = 0;

        // Rows are browsed from the stem end
        for (int i = 0; i < height; i++) {
            final boolean[] row = rows[stemUp ? i : (height - 1 - i)];
            int left = -1;
            int right = -1;

            for (int x = 0; x < width; x++) {
                if (row[x]) {
                    left = (left == -1) ? x : left;
                    right = x;
                }
            }

            if (left == -1) {
                if (++hole > maxHole) {
                    return false;
                }

                continue;
            }

            hole = 0;

            if ((lastRight != -1) && (Math.abs(right - lastRight) > maxShift)) {
                return false; // This is not a continuous curve
            }

            lastRight = right;

            if (left <= nearStem) {
                leaving = i;
                thinRows = 0;
                freeRows = 0;
            } else {
                freeRows++;

                if ((right - left + 1) <= maxThickness) {
                    thinRows++;
                }
            }
        }

        return (leaving != -1) //
                && (leaving <= (constants.maxLeaving.getValue() * height)) //
                && (thinRows >= (constants.minThinRows.getValue() * freeRows));
    }

    //~ Inner Classes ------------------------------------------------------------------------------

    //-----------//
    // Constants //
    //-----------//
    private static class Constants
            extends ConstantSet
    {
        private final Constant.Ratio shapeGrade = new Constant.Ratio(
                0.5,
                "Grade of a flag recognized by its shape");

        private final Constant.Ratio minHeight = new Constant.Ratio(
                2.0,
                "Minimum flag height, in interlines");

        private final Constant.Ratio maxHeight = new Constant.Ratio(
                4.0,
                "Maximum flag height, in interlines");

        private final Constant.Ratio minWidth = new Constant.Ratio(
                0.7,
                "Minimum flag width, in interlines");

        private final Constant.Ratio maxWidth = new Constant.Ratio(
                1.4,
                "Maximum flag width, in interlines");

        private final Constant.Ratio nearStem = new Constant.Ratio(
                0.15,
                "Maximum distance to the stem for a flag root, in interlines");

        private final Constant.Ratio maxHole = new Constant.Ratio(
                0.3,
                "Maximum hole left by a staff line, in interlines");

        private final Constant.Ratio maxShift = new Constant.Ratio(
                0.4,
                "Maximum shift of the curve between two rows, in interlines");

        private final Constant.Ratio maxThickness = new Constant.Ratio(
                0.4,
                "Maximum thickness of the curve away from the stem, in interlines");

        private final Constant.Ratio maxLeaving = new Constant.Ratio(
                0.4,
                "Maximum part of the height where the flag still touches the stem");

        private final Constant.Ratio minThinRows = new Constant.Ratio(
                0.8,
                "Minimum part of thin rows away from the stem");
    }
}
