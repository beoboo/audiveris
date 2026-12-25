//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                      T i m e D i g i t s                                       //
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
package org.audiveris.omr.sheet.time;

import org.audiveris.omr.glyph.Shape;
import static org.audiveris.omr.glyph.Shape.TIME_NINE;
import static org.audiveris.omr.glyph.Shape.TIME_SIX;

import ij.process.ByteProcessor;

import java.awt.Point;
import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Class <code>TimeDigits</code> gathers geometrical checks on the digits of a time signature,
 * meant to complement the shape classifier which can fail on some engraving fonts.
 */
abstract class TimeDigits
{
    //~ Static fields/initializers -----------------------------------------------------------------

    /** Minimum area of a digit cavity, as a ratio of digit box area. */
    private static final double MIN_CAVITY_AREA = 0.03;

    /** Minimum distance of a digit cavity from digit middle, as a ratio of digit height. */
    private static final double MIN_CAVITY_SHIFT = 0.05;

    /** Minimum height of a digit one, as a ratio of the height of the digit next to it. */
    private static final double MIN_ONE_HEIGHT = 0.8;

    /** Maximum width of a digit one, as a ratio of its height. */
    private static final double MAX_ONE_WIDTH = 0.75;

    /** Minimum length of the vertical stroke in a digit one, as a ratio of its height. */
    private static final double MIN_ONE_STROKE = 0.8;

    //~ Constructors -------------------------------------------------------------------------------

    /** Not meant to be instantiated. */
    private TimeDigits ()
    {
    }

    //~ Static Methods -----------------------------------------------------------------------------

    //----------------//
    // cavityPosition //
    //----------------//
    /**
     * Report the vertical position of the largest cavity in the provided digit.
     * <p>
     * A cavity is a background region which reaches neither the left nor the right side.
     * It may reach the top or the bottom side, because the top and the bottom of a time digit
     * lie on staff lines, and thus can be erased with them.
     *
     * @param buffer digit pixels
     * @param height number of buffer rows to consider, from the top
     * @return the cavity center ordinate, between 0 (top) and 1 (bottom), or null if there is no
     *         significant cavity
     */
    static Double cavityPosition (ByteProcessor buffer,
                                  int height)
    {
        final int width = buffer.getWidth();
        final boolean[][] seen = new boolean[width][height];
        int bestArea = 0;
        double bestPosition = 0;

        for (int x0 = 0; x0 < width; x0++) {
            for (int y0 = 0; y0 < height; y0++) {
                if (seen[x0][y0] || (buffer.get(x0, y0) == 0)) {
                    continue;
                }

                // Retrieve the whole background region
                final Deque<Point> stack = new ArrayDeque<>();
                stack.push(new Point(x0, y0));
                seen[x0][y0] = true;

                boolean open = false;
                int area = 0;
                double sum = 0;

                while (!stack.isEmpty()) {
                    final Point p = stack.pop();
                    area++;
                    sum += p.y + 0.5;
                    open |= (p.x == 0) || (p.x == (width - 1));

                    for (int[] d : new int[][] { { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 } }) {
                        final int x = p.x + d[0];
                        final int y = p.y + d[1];

                        if ((x >= 0) && (x < width) && (y >= 0) && (y < height) && !seen[x][y]
                                && (buffer.get(x, y) != 0)) {
                            seen[x][y] = true;
                            stack.push(new Point(x, y));
                        }
                    }
                }

                if (!open && (area > bestArea)) {
                    bestArea = area;
                    bestPosition = sum / area / height;
                }
            }
        }

        return (bestArea >= (MIN_CAVITY_AREA * width * height)) ? bestPosition : null;
    }

    //--------------//
    // checkSixNine //
    //--------------//
    /**
     * Tell 6 from 9, by checking whether the cavity is in the lower or the upper part.
     *
     * @param shape  the shape found by the classifier
     * @param buffer digit pixels
     * @param height number of buffer rows to consider, from the top
     * @return the shape corrected if needed. It is not modified if it is neither a 6 nor a 9, or if
     *         the check is not conclusive.
     */
    static Shape checkSixNine (Shape shape,
                               ByteProcessor buffer,
                               int height)
    {
        if ((shape != TIME_SIX) && (shape != TIME_NINE)) {
            return shape;
        }

        final Double position = cavityPosition(buffer, height);

        if ((position == null) || (Math.abs(position - 0.5) < MIN_CAVITY_SHIFT)) {
            return shape;
        }

        return (position < 0.5) ? TIME_NINE : TIME_SIX;
    }

    //-------//
    // isOne //
    //-------//
    /**
     * Report whether the provided pixels look like a digit one: narrow and with a vertical stroke
     * over nearly its whole height.
     *
     * @param buffer      digit pixels
     * @param otherHeight height of the digit next to it
     * @return true if so
     */
    static boolean isOne (ByteProcessor buffer,
                          int otherHeight)
    {
        final int width = buffer.getWidth();
        final int height = buffer.getHeight();

        if ((height < (MIN_ONE_HEIGHT * otherHeight)) || (width > (MAX_ONE_WIDTH * height))) {
            return false;
        }

        for (int x = 0; x < width; x++) {
            int length = 0;

            for (int y = 0; y < height; y++) {
                length = (buffer.get(x, y) == 0) ? (length + 1) : 0;

                if (length >= (MIN_ONE_STROKE * height)) {
                    return true;
                }
            }
        }

        return false;
    }
}
