//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                       S t e m T r a c e                                        //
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
package org.audiveris.omr.sheet.note;

import org.audiveris.omr.math.BasicLine;

import ij.process.ByteProcessor;

import java.awt.Rectangle;
import java.awt.geom.Line2D;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.List;

/**
 * Class <code>StemTrace</code> follows the ink of a stem, row by row, from a black head.
 * <p>
 * It works on the binary image, staff lines included, and accepts holes in the stem.
 * A row where the ink extends far on both sides is a staff line, a ledger or a beam which crosses
 * the stem: it says nothing about the stem.
 */
class StemTrace
{
    //~ Static fields/initializers -----------------------------------------------------------------

    /** Maximum height of a hole, as ratio of interline. */
    private static final double MAX_HOLE = 0.6;

    /** Maximum abscissa shift between the head side and the stem, as ratio of interline. */
    private static final double MAX_DX = 0.22;

    /** Maximum length, as ratio of interline. */
    private static final double MAX_LENGTH = 9;

    /** Minimum width of ink on one side of a stem to be a beam, as ratio of interline. */
    private static final double MIN_BEAM_WIDTH = 1.2;

    /** Speed at which the trace follows the stem ink. */
    private static final double FOLLOW_RATIO = 0.25;

    //~ Instance fields ----------------------------------------------------------------------------

    /** The binary image. */
    private final ByteProcessor ink;

    /** The box of the head. */
    private final Rectangle head;

    /** From head to tail: -1 for stem up, +1 for stem down. */
    final int dir;

    private final int interline;

    private final int maxStem;

    /** Abscissa in rows, starting right after the head. */
    private final List<Double> abscissae = new ArrayList<>();

    /** Middle of the stem runs. */
    private final List<Point2D> points = new ArrayList<>();

    /** Current abscissa. */
    private double x;

    /** Ordinate of the last ink. */
    private int yLast;

    /** Number of rows with ink. */
    private int inked;

    /** Number of rows with ink as wide as a stem. */
    private int narrow;

    /** Number of white rows, before the last ink. */
    private int white;

    /** Height of the largest hole. */
    private int maxHole;

    /** Height of the thickest ink beside the stem, a beam generally. */
    private int maxThick;

    private double quality;

    //~ Constructors -------------------------------------------------------------------------------

    private StemTrace (ByteProcessor ink,
                       Rectangle head,
                       int dir,
                       int dx,
                       int interline,
                       int maxStem)
    {
        this.ink = ink;
        this.head = head;
        this.dir = dir;
        this.interline = interline;
        this.maxStem = maxStem;

        // The stem goes up from the right side of the head, or down from its left side
        x = dx + ((dir < 0) ? ((head.x + head.width) - (maxStem / 2.0))
                : (head.x + (maxStem / 2.0)));
        follow();
        quality = inked - white - (0.5 * Math.abs(dx));
    }

    //~ Methods ------------------------------------------------------------------------------------

    //--------//
    // follow //
    //--------//
    private void follow ()
    {
        final double beamWidth = MIN_BEAM_WIDTH * interline;
        int hole = 0;
        int thick = 0;
        int y = getStart();
        yLast = y - dir;

        for (; (y >= 0) && (y < ink.getHeight()); y += dir) {
            if (Math.abs(y - getHeadOrdinate()) >= (MAX_LENGTH * interline)) {
                break;
            }

            abscissae.add(x);

            final int xi = (int) Math.rint(x);
            final int xInk = findInk(ink, xi, y, 1);

            if (xInk == -1) {
                thick = 0;

                if (++hole > (MAX_HOLE * interline)) {
                    break;
                }

                continue;
            }

            final int left = extent(xInk, y, -1);
            final int right = extent(xInk, y, 1);
            thick = (Math.max(left, right) >= beamWidth) ? (thick + 1) : 0;
            maxThick = Math.max(maxThick, thick);

            if ((left >= (2 * maxStem)) && (right >= (2 * maxStem))) {
                continue; // Crossing line
            }

            if ((left + right + 1) <= (maxStem + 2)) {
                final double xMid = xInk + ((right - left) / 2.0);
                points.add(new Point2D.Double(xMid, y));
                x += FOLLOW_RATIO * (xMid - x);
                narrow++;
            }

            inked++;
            white += hole;
            maxHole = Math.max(maxHole, hole);
            hole = 0;
            yLast = y;
        }
    }

    //--------//
    // extent //
    //--------//
    /**
     * Report the number of ink pixels beside the provided one.
     */
    private int extent (int xInk,
                        int y,
                        int xDir)
    {
        final double max = Math.max(3 * maxStem, MIN_BEAM_WIDTH * interline);
        int count = 0;

        while ((count < max) && isInk(ink, xInk + (xDir * (count + 1)), y)) {
            count++;
        }

        return count;
    }

    //-----------------//
    // getHeadOrdinate //
    //-----------------//
    double getHeadOrdinate ()
    {
        return head.y + (head.height / 2.0);
    }

    //---------//
    // getLine //
    //---------//
    /**
     * Report the stem line, top down, from the middle of the head to the provided ordinate.
     *
     * @param yTail ordinate at tail
     * @return the line
     */
    Line2D getLine (double yTail)
    {
        final double yHead = getHeadOrdinate();
        double xHead = x;
        double xTail = x;

        if (points.size() >= interline) {
            final BasicLine line = new BasicLine(points);
            xHead = line.xAtY(yHead);
            xTail = line.xAtY(yTail);
        }

        return (dir < 0) ? new Line2D.Double(xTail, yTail, xHead, yHead)
                : new Line2D.Double(xHead, yHead, xTail, yTail);
    }

    //-----------//
    // getLength //
    //-----------//
    /**
     * Report the length from the middle of the head, as ratio of interline.
     */
    double getLength ()
    {
        return Math.abs(yLast - getHeadOrdinate()) / interline;
    }

    //------------//
    // getMaxHole //
    //------------//
    /**
     * Report the height of the largest hole, as ratio of interline.
     */
    double getMaxHole ()
    {
        return (double) maxHole / interline;
    }

    //-------------//
    // getMaxThick //
    //-------------//
    /**
     * Report the height of the thickest ink beside the stem, as ratio of interline.
     * <p>
     * It is thin for a staff line and thick for a beam.
     */
    double getMaxThick ()
    {
        return (double) maxThick / interline;
    }

    //-----------------//
    // getNarrowLength //
    //-----------------//
    /**
     * Report the height of ink as wide as a stem, as ratio of interline.
     */
    double getNarrowLength ()
    {
        return (double) narrow / interline;
    }

    //----------//
    // getRatio //
    //----------//
    /**
     * Report the ratio of ink along the stem.
     */
    double getRatio ()
    {
        return inked / Math.max(1.0, inked + white);
    }

    //----------//
    // getStart //
    //----------//
    /**
     * Report the ordinate of the first row beyond the head.
     */
    private int getStart ()
    {
        return (dir < 0) ? (head.y - 1) : (head.y + head.height);
    }

    //---------//
    // getTail //
    //---------//
    int getTail ()
    {
        return yLast;
    }

    //------//
    // getX //
    //------//
    double getX ()
    {
        return x;
    }

    //--------------//
    // getPartRatio //
    //--------------//
    /**
     * Report the ratio of ink between the head and the provided ordinate, whatever the holes.
     *
     * @param yEnd the provided ordinate
     * @return the ratio, or 0 if there are too few rows
     */
    double getPartRatio (double yEnd)
    {
        final int xi = (int) Math.rint(x);
        final int count = (int) Math.rint((yEnd - getStart()) * dir);
        int rows = 0;
        int black = 0;

        for (int i = 0; i < count; i++) {
            final int y = getStart() + (i * dir);

            if (findInk(ink, xi, y, 2) == -1) {
                rows++;
            } else if (!isInk(ink, xi - (2 * maxStem), y) || !isInk(ink, xi + (2 * maxStem), y)) {
                rows++;
                black++;
            }
        }

        return (rows > (0.8 * interline)) ? ((double) black / rows) : 0;
    }

    //-----------------//
    // getOppositeInk //
    //-----------------//
    /**
     * Report the length of ink found on the stem line on the other side of the head,
     * as ratio of interline.
     * <p>
     * There is nothing for a head at the end of its stem, but the bars of a sharp stick out of it
     * on both sides.
     */
    double getOppositeInk ()
    {
        final int xi = (int) Math.rint(
                (dir < 0) ? ((head.x + head.width) - (maxStem / 2.0)) : (head.x + (maxStem / 2.0)));
        int y = (dir < 0) ? (head.y + head.height) : (head.y - 1);
        int count = 0;

        while (findInk(ink, xi, y, (int) Math.rint(MAX_DX * interline)) != -1) {
            count++;
            y -= dir;
        }

        return (double) count / interline;
    }

    //-----------//
    // getPixels //
    //-----------//
    /**
     * Report the pixels of the stem, from the head to the provided ordinate.
     *
     * @param yEnd the provided ordinate
     * @return the box and its pixels
     */
    Pixels getPixels (double yEnd)
    {
        final int half = (maxStem / 2) + 1;
        final int count = (int) Math.rint((yEnd - getStart()) * dir) + 1;
        double xMin = x;
        double xMax = x;

        for (double v : abscissae) {
            xMin = Math.min(xMin, v);
            xMax = Math.max(xMax, v);
        }

        final int left = (int) Math.rint(xMin) - half;
        final int width = ((int) Math.rint(xMax) + half + 1) - left;
        final int top = (dir < 0) ? ((getStart() - count) + 1) : getStart();
        final ByteProcessor buffer = new ByteProcessor(width, count);
        buffer.invert(); // White

        for (int i = 0; i < count; i++) {
            final int y = getStart() + (i * dir);
            final int xi = (int) Math.rint((i < abscissae.size()) ? abscissae.get(i) : x);

            for (int px = xi - half; px <= (xi + half); px++) {
                if (isInk(ink, px, y)) {
                    buffer.set(px - left, y - top, 0);
                }
            }
        }

        return new Pixels(left, top, buffer);
    }

    @Override
    public String toString ()
    {
        return String.format(
                "StemTrace{dir:%d x:%.1f tail:%d length:%.1f ratio:%.2f narrow:%.1f hole:%.2f thick:%.2f}",
                dir,
                x,
                yLast,
                getLength(),
                getRatio(),
                getNarrowLength(),
                getMaxHole(),
                getMaxThick());
    }

    //~ Static Methods -----------------------------------------------------------------------------

    //---------//
    // findInk //
    //---------//
    /**
     * Look for the ink pixel closest to the provided location in the same row.
     *
     * @param ink    the binary image
     * @param x      provided abscissa
     * @param y      provided ordinate
     * @param margin maximum abscissa distance
     * @return the abscissa found, or -1
     */
    static int findInk (ByteProcessor ink,
                        int x,
                        int y,
                        int margin)
    {
        for (int dx = 0; dx <= margin; dx++) {
            if (isInk(ink, x - dx, y)) {
                return x - dx;
            }

            if (isInk(ink, x + dx, y)) {
                return x + dx;
            }
        }

        return -1;
    }

    //-------//
    // isInk //
    //-------//
    private static boolean isInk (ByteProcessor ink,
                                  int x,
                                  int y)
    {
        return (x >= 0) && (y >= 0) && (x < ink.getWidth()) && (y < ink.getHeight())
                && (ink.get(x, y) == 0);
    }

    //-------//
    // trace //
    //-------//
    /**
     * Follow the best stem ink from the provided head.
     *
     * @param ink       the binary image
     * @param head      the bounds of the head
     * @param dir       from head to tail: -1 for stem up, +1 for stem down
     * @param interline the staff interline
     * @param maxStem   the maximum stem thickness
     * @return the best trace
     */
    static StemTrace trace (ByteProcessor ink,
                            Rectangle head,
                            int dir,
                            int interline,
                            int maxStem)
    {
        final int maxDx = (int) (MAX_DX * interline);
        StemTrace best = null;
        StemTrace most = null; // The one with most ink, for a stem which is mostly white

        for (int dx = -maxDx; dx <= maxDx; dx++) {
            final StemTrace trace = new StemTrace(ink, head, dir, dx, interline, maxStem);

            if ((best == null) || (trace.quality > best.quality)) {
                best = trace;
            }

            if ((most == null) || ((trace.quality + trace.white) > (most.quality + most.white))) {
                most = trace;
            }
        }

        return (best.inked > 0) ? best : most;
    }

    //~ Inner Classes ------------------------------------------------------------------------------

    //--------//
    // Pixels //
    //--------//
    /**
     * Some pixels, with their location in the sheet.
     */
    static record Pixels(int left, int top, ByteProcessor buffer)
    {
    }
}
