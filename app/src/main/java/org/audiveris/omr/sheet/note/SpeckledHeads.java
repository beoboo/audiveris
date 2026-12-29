//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                   S p e c k l e d H e a d s                                    //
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

import org.audiveris.omr.constant.Constant;
import org.audiveris.omr.constant.ConstantSet;
import org.audiveris.omr.glyph.Shape;
import org.audiveris.omr.image.ChamferDistance;
import org.audiveris.omr.image.DistanceTable;
import org.audiveris.omr.image.PixelDistance;
import org.audiveris.omr.image.Template;
import org.audiveris.omr.sheet.Sheet;
import org.audiveris.omr.sheet.SystemInfo;
import org.audiveris.omr.sig.inter.HeadInter;
import org.audiveris.omr.sig.inter.Inter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.Point;
import java.awt.Rectangle;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntSupplier;

/**
 * Class <code>SpeckledHeads</code> turns back into black the void heads which are just black heads
 * with white specks in their ink.
 * <p>
 * In a pale print, some black heads are not completely filled with ink, and match a void head.
 * <p>
 * The part of the hole which is really white depends on the engraving: the hole may be wide open or
 * a mere slit. But it is nearly the same for all the half notes of a page.
 * So, a head is compared with the usual void heads of the page, and is a black one if there is much
 * less white in it.
 * <p>
 * Some half notes, drawn with a thick pen, also have much less white than the other ones of the
 * page. But their white is in one place, perhaps cut by a staff line, and the specks are scattered.
 * <p>
 * A head on a beam is normally a black one, but it can also be a half note sharing its head with a
 * beamed voice, so the ink must decide as well, just with a higher limit.
 */
public class SpeckledHeads
{
    //~ Static fields/initializers -----------------------------------------------------------------

    private static final Constants constants = new Constants();

    private static final Logger logger = LoggerFactory.getLogger(SpeckledHeads.class);

    //~ Instance fields ----------------------------------------------------------------------------

    private final Sheet sheet;

    //~ Constructors -------------------------------------------------------------------------------

    /**
     * Creates a new <code>SpeckledHeads</code> object.
     *
     * @param sheet the sheet to process
     */
    public SpeckledHeads (Sheet sheet)
    {
        this.sheet = sheet;
    }

    //~ Methods ------------------------------------------------------------------------------------

    //---------//
    // process //
    //---------//
    /**
     * Process all the void heads of the sheet.
     */
    public void process ()
    {
        final List<HeadInter> beamed = new ArrayList<>();
        final List<HeadInter> others = new ArrayList<>();
        final List<HeadInter> usuals = new ArrayList<>();

        for (SystemInfo system : sheet.getSystems()) {
            for (Inter inter : system.getSig().inters(Shape.NOTEHEAD_VOID)) {
                final HeadInter head = (HeadInter) inter;

                if (head.getStems().stream().anyMatch(stem -> !stem.getBeams().isEmpty())) {
                    beamed.add(head);
                } else {
                    others.add(head);

                    if (head.getGrade() >= constants.minUsualGrade.getValue()) {
                        usuals.add(head);
                    }
                }
            }
        }

        if (usuals.size() < constants.minUsualCount.getValue()) {
            return;
        }

        final DistanceTable distances = new DistancesBuilder(sheet).buildDistances();
        final double usual = usualRatio(
                usuals.stream().map(head -> whiteRatio(head, distances)).toList());

        blacken(beamed, true, usual, distances);
        blacken(others, false, usual, distances);
    }

    //---------//
    // blacken //
    //---------//
    /**
     * Turn into black the speckled ones among the provided heads.
     *
     * @param heads     the void heads to check
     * @param onBeam    true if these heads are on a beam
     * @param usual     the usual ratio of white in the page
     * @param distances table of distances to ink
     */
    private void blacken (List<HeadInter> heads,
                          boolean onBeam,
                          double usual,
                          DistanceTable distances)
    {
        for (HeadInter head : heads) {
            final double ratio = whiteRatio(head, distances);

            if (isSpeckled(ratio, usual, onBeam, () -> countSpots(head, distances))) {
                if (head.isVip()) {
                    logger.info("VIP {} is speckled, white:{} usual:{}", head, ratio, usual);
                }

                head.renameShapeAs(Shape.NOTEHEAD_BLACK);
            }
        }
    }

    //------------//
    // countSpots //
    //------------//
    /**
     * Count the separate spots of white in the hole of a void head.
     * <p>
     * Two spots are the same one if they are on both sides of a staff line.
     *
     * @param head      the void head
     * @param distances table of distances to ink
     * @return the number of spots
     */
    private static int countSpots (HeadInter head,
                                   DistanceTable distances)
    {
        final Template template = head.getTemplate();
        final Rectangle box = template.getBounds(head.getBounds());
        final Rectangle image = new Rectangle(distances.getWidth(), distances.getHeight());
        final Set<Point> whites = new LinkedHashSet<>();
        final Set<Point> lines = new HashSet<>();

        for (PixelDistance pix : template.getKeyPoints()) {
            final Point point = new Point(box.x + pix.x, box.y + pix.y);

            if ((pix.d < 0) && image.contains(point)) {
                final int distance = distances.getValue(point.x, point.y);

                if (distance == ChamferDistance.VALUE_UNKNOWN) {
                    lines.add(point);
                } else if (distance != 0) {
                    whites.add(point);
                }
            }
        }

        return countSpots(whites, lines);
    }

    //------------//
    // countSpots //
    //------------//
    /**
     * Count the separate spots of white.
     *
     * @param whites the white pixels
     * @param lines  the pixels of staff lines, whatever they hide
     * @return the number of spots
     */
    static int countSpots (Set<Point> whites,
                           Set<Point> lines)
    {
        final Set<Point> seen = new HashSet<>();
        int count = 0;

        for (Point white : whites) {
            if (!seen.add(white)) {
                continue;
            }

            final Deque<Point> todo = new ArrayDeque<>();
            todo.add(white);
            count++;

            while (!todo.isEmpty()) {
                final Point p = todo.remove();

                for (Point next : List.of(
                        new Point(p.x + 1, p.y),
                        new Point(p.x - 1, p.y),
                        new Point(p.x, p.y + 1),
                        new Point(p.x, p.y - 1))) {
                    if ((whites.contains(next) || lines.contains(next)) && seen.add(next)) {
                        todo.add(next);
                    }
                }
            }
        }

        return count;
    }

    //------------//
    // isSpeckled //
    //------------//
    /**
     * Tell whether a void head is a black head with some specks.
     *
     * @param ratio  ratio of white in the hole of this head
     * @param usual  the usual ratio of white in the page
     * @param onBeam true if the head is on a beam
     * @param spots  to count the separate spots of white in the hole
     * @return true for a black head
     */
    static boolean isSpeckled (double ratio,
                               double usual,
                               boolean onBeam,
                               IntSupplier spots)
    {
        if (onBeam) {
            return ratio < (constants.maxBeamedRatio.getValue() * usual);
        }

        if (ratio < (constants.maxFullRatio.getValue() * usual)) {
            return true;
        }

        return (ratio < (constants.maxOtherRatio.getValue() * usual)) //
                && (spots.getAsInt() > constants.maxHoleSpots.getValue());
    }

    //------------//
    // usualRatio //
    //------------//
    /**
     * Report the usual ratio of white in the hole of void heads, as their median.
     *
     * @param ratios the ratios found
     * @return the usual ratio
     */
    static double usualRatio (List<Double> ratios)
    {
        final List<Double> sorted = new ArrayList<>(ratios);
        Collections.sort(sorted);

        return sorted.get(sorted.size() / 2);
    }

    //------------//
    // whiteRatio //
    //------------//
    /**
     * Report the ratio of white in the hole of a void head, staff lines being ignored.
     *
     * @param head      the void head
     * @param distances table of distances to ink
     * @return the ratio, between 0 and 1
     */
    private static double whiteRatio (HeadInter head,
                                      DistanceTable distances)
    {
        final Template template = head.getTemplate();
        final Rectangle box = template.getBounds(head.getBounds());

        return template.evaluateHole(box.x, box.y, null, distances);
    }

    //~ Inner Classes ------------------------------------------------------------------------------

    //-----------//
    // Constants //
    //-----------//
    private static class Constants
            extends ConstantSet
    {
        private final Constant.Ratio maxBeamedRatio = new Constant.Ratio(
                0.65,
                "Maximum white in a speckled black head on a beam, vs the usual one in the page");

        private final Constant.Ratio maxOtherRatio = new Constant.Ratio(
                0.35,
                "Maximum white in a speckled black head with no beam, vs the usual one in the page");

        private final Constant.Ratio maxFullRatio = new Constant.Ratio(
                0.1,
                "Maximum white in a full black head with no beam, vs the usual one in the page");

        private final Constant.Integer maxHoleSpots = new Constant.Integer(
                "spots",
                3,
                "Maximum number of separate spots of white in the hole of a half note");

        private final Constant.Ratio minUsualGrade = new Constant.Ratio(
                0.4,
                "Minimum grade of a void head to be used for the usual white ratio");

        private final Constant.Integer minUsualCount = new Constant.Integer(
                "heads",
                3,
                "Minimum number of void heads needed to know their usual white ratio");
    }
}
