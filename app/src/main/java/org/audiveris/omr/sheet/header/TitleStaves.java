//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                     T i t l e S t a v e s                                      //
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
package org.audiveris.omr.sheet.header;

import org.audiveris.omr.constant.Constant;
import org.audiveris.omr.constant.ConstantSet;
import static org.audiveris.omr.image.PixelSource.BACKGROUND;
import org.audiveris.omr.sheet.Picture;
import org.audiveris.omr.sheet.Scale;
import org.audiveris.omr.sheet.Sheet;
import org.audiveris.omr.sheet.Staff;
import org.audiveris.omr.sheet.SystemInfo;
import org.audiveris.omr.sig.inter.BarlineInter;
import static org.audiveris.omr.util.HorizontalSide.LEFT;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;

import ij.process.ByteProcessor;

/**
 * Class <code>TitleStaves</code> removes from a sheet the staves which hold only the title of the
 * piece.
 * <p>
 * Handwritten music is often written on preprinted staves, and its title takes the first one.
 * This staff holds no music, but the thick strokes of the letters would be read as many notes.
 * <p>
 * A title staff is the first one on the sheet, stands alone in its system, and has no good bar line
 * except perhaps on its left end.
 * A true staff may be read this way as well, when its bar lines were missed.
 * So the staff must also show several thick upright strokes: the strokes of large letters are
 * thick, whereas stems are thin and heads are not that high.
 * <p>
 * Some letters can be taken for a clef or for a time signature.
 * A staff with such a sign is a title staff only if the title is underlined, by a thick line which
 * is longer than most beams.
 * <p>
 * A title also tells that a new piece starts on this sheet.
 */
public class TitleStaves
{
    //~ Static fields/initializers -----------------------------------------------------------------

    private static final Constants constants = new Constants();

    private static final Logger logger = LoggerFactory.getLogger(TitleStaves.class);

    //~ Instance fields ----------------------------------------------------------------------------

    /** The containing sheet. */
    private final Sheet sheet;

    //~ Constructors -------------------------------------------------------------------------------

    /**
     * Creates a new <code>TitleStaves</code> object.
     *
     * @param sheet the containing sheet, with the staff headers already processed
     */
    public TitleStaves (Sheet sheet)
    {
        this.sheet = sheet;
    }

    //~ Methods ------------------------------------------------------------------------------------

    //---------//
    // process //
    //---------//
    /**
     * Remove the title staves, with their systems.
     *
     * @return the number of staves removed
     */
    public int process ()
    {
        final List<SystemInfo> titles = new ArrayList<>();

        for (SystemInfo system : sheet.getSystems()) {
            if (!isTitle(system)) {
                break;
            }

            titles.add(system);
        }

        // Some music must be left
        if (titles.isEmpty() || sheet.getSystems().stream().noneMatch(
                s -> hasBarline(s) || hasHeaderSign(s))) {
            return 0;
        }

        for (SystemInfo system : titles) {
            logger.info("Staff#{} holds a title, no music", system.getFirstStaff().getId());
        }

        sheet.getSystemManager().removeTitles(titles);

        return titles.size();
    }

    //---------//
    // isTitle //
    //---------//
    /**
     * Check whether the system is made of just a title staff.
     *
     * @param system the system to check
     * @return true if so
     */
    private boolean isTitle (SystemInfo system)
    {
        final Staff staff = system.getFirstStaff();

        if ((system.getStaves().size() > 1) || staff.isTablature() || staff.isOneLineStaff()
                || hasBarline(system)) {
            return false;
        }

        final ByteProcessor buffer = sheet.getPicture().getSource(Picture.SourceKey.BINARY);

        final int interline = staff.getSpecificInterline();
        final Rectangle box = staff.getFirstLine().getBounds().union(
                staff.getLastLine().getBounds());
        box.grow(0, interline);

        final int count = countStrokes(
                buffer,
                box,
                (int) Math.rint(constants.minStrokeHeight.getValue() * interline),
                (int) Math.rint(constants.minStrokeWidth.getValue() * interline));

        if (count < constants.minStrokeCount.getValue()) {
            return false;
        }

        if (!hasHeaderSign(system)) {
            return true;
        }

        final int length = longestLine(
                buffer,
                box,
                (int) Math.rint(constants.minLineThickness.getValue() * interline));
        logger.debug("Staff#{} strokes:{} line:{}", staff.getId(), count, length);

        return length >= constants.minLineLength.getValue() * interline;
    }

    //~ Static Methods -----------------------------------------------------------------------------

    //--------------//
    // countStrokes //
    //--------------//
    /**
     * Count the thick upright strokes in the provided zone.
     *
     * @param buffer    the binary image
     * @param zone      the zone to check
     * @param minHeight minimum height of a stroke, in pixels
     * @param minWidth  minimum width of a stroke, in pixels, along its height
     * @return the number of strokes, those which share some abscissa being counted once
     */
    static int countStrokes (ByteProcessor buffer,
                             Rectangle zone,
                             int minHeight,
                             int minWidth)
    {
        final Rectangle box = zone.intersection(
                new Rectangle(buffer.getWidth(), buffer.getHeight()));

        if (box.isEmpty()) {
            return 0;
        }

        // Pixels in a vertical run which is high enough
        final boolean[][] high = new boolean[box.height][box.width];

        for (int x = 0; x < box.width; x++) {
            int start = 0; // Beginning of the current run

            for (int y = 0; y <= box.height; y++) {
                if ((y == box.height) || (buffer.get(box.x + x, box.y + y) == BACKGROUND)) {
                    if ((y - start) >= minHeight) {
                        for (int iy = start; iy < y; iy++) {
                            high[iy][x] = true;
                        }
                    }

                    start = y + 1;
                }
            }
        }

        // Abscissae where these pixels are wide enough
        final boolean[] thick = new boolean[box.width];

        for (int y = 0; y < box.height; y++) {
            int start = 0; // Beginning of the current run

            for (int x = 0; x <= box.width; x++) {
                if ((x == box.width) || !high[y][x]) {
                    if ((x - start) >= minWidth) {
                        for (int ix = start; ix < x; ix++) {
                            thick[ix] = true;
                        }
                    }

                    start = x + 1;
                }
            }
        }

        int count = 0;

        for (int x = 0; x < box.width; x++) {
            if (thick[x] && ((x == 0) || !thick[x - 1])) {
                count++;
            }
        }

        return count;
    }

    //------------//
    // hasBarline //
    //------------//
    /**
     * Check whether the system has a good bar line after its left end.
     *
     * @param system the system to check
     * @return true if so
     */
    private static boolean hasBarline (SystemInfo system)
    {
        for (Staff staff : system.getStaves()) {
            final double xMin = staff.getAbscissa(LEFT) + (constants.maxLeftBarGap.getValue()
                    * staff.getSpecificInterline());

            for (BarlineInter bar : staff.getBarlines()) {
                final Double grade = bar.getGrade();

                if ((bar.getCenter().x > xMin) && (grade != null)
                        && (grade >= constants.minBarGrade.getValue())) {
                    return true;
                }
            }
        }

        return false;
    }

    //---------------//
    // hasHeaderSign //
    //---------------//
    /**
     * Check whether the system has a clef, a key or a time signature in some staff header.
     *
     * @param system the system to check
     * @return true if so
     */
    private static boolean hasHeaderSign (SystemInfo system)
    {
        for (Staff staff : system.getStaves()) {
            final StaffHeader header = staff.getHeader();

            if ((header != null) && ((header.clef != null) || (header.key != null)
                    || (header.time != null))) {
                return true;
            }
        }

        return false;
    }

    //-------------//
    // longestLine //
    //-------------//
    /**
     * Report the length of the longest thick horizontal line in the provided zone.
     *
     * @param buffer       the binary image
     * @param zone         the zone to check
     * @param minThickness minimum thickness of the line, in pixels, all along its length
     * @return the length found, in pixels
     */
    static int longestLine (ByteProcessor buffer,
                            Rectangle zone,
                            int minThickness)
    {
        final Rectangle box = zone.intersection(
                new Rectangle(buffer.getWidth(), buffer.getHeight()));
        final int[] lengths = new int[box.isEmpty() ? 0 : box.height]; // Per row, up to current x
        int longest = 0;

        for (int x = 0; x < box.width; x++) {
            int start = 0; // Beginning of the current vertical run

            for (int y = 0; y <= lengths.length; y++) {
                if ((y == lengths.length) || (buffer.get(box.x + x, box.y + y) == BACKGROUND)) {
                    final boolean thick = (y - start) >= minThickness;

                    for (int iy = start; iy < y; iy++) {
                        lengths[iy] = thick ? (lengths[iy] + 1) : 0;
                        longest = Math.max(longest, lengths[iy]);
                    }

                    if (y < lengths.length) {
                        lengths[y] = 0;
                    }

                    start = y + 1;
                }
            }
        }

        return longest;
    }

    //~ Inner Classes ------------------------------------------------------------------------------

    //-----------//
    // Constants //
    //-----------//
    private static class Constants
            extends ConstantSet
    {
        private final Scale.Fraction maxLeftBarGap = new Scale.Fraction(
                1.0,
                "Maximum gap between the left end of a staff and its left bar line");

        private final Constant.Ratio minBarGrade = new Constant.Ratio(
                0.6,
                "Minimum grade of a bar line which tells music from a title");

        private final Scale.Fraction minStrokeHeight = new Scale.Fraction(
                1.5,
                "Minimum height of the upright strokes of a title letter");

        private final Scale.Fraction minStrokeWidth = new Scale.Fraction(
                0.5,
                "Minimum width of the upright strokes of a title letter");

        private final Constant.Integer minStrokeCount = new Constant.Integer(
                "strokes",
                4,
                "Minimum number of thick upright strokes in a title");

        private final Scale.Fraction minLineThickness = new Scale.Fraction(
                0.35,
                "Minimum thickness of the line under a title");

        private final Scale.Fraction minLineLength = new Scale.Fraction(
                18.0,
                "Minimum length of the line under a title");
    }
}
