//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                       O p e n B e a m s                                        //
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
package org.audiveris.omr.sheet.beam;

import org.audiveris.omr.constant.Constant;
import org.audiveris.omr.constant.ConstantSet;
import org.audiveris.omr.math.LineUtil;
import org.audiveris.omr.sheet.Picture;
import org.audiveris.omr.sheet.Profiles;
import org.audiveris.omr.sheet.Scale;
import org.audiveris.omr.sheet.SystemInfo;
import org.audiveris.omr.sheet.note.LostHeads;
import org.audiveris.omr.sig.SIGraph;
import org.audiveris.omr.sig.inter.AbstractBeamInter;
import org.audiveris.omr.sig.inter.BeamGroupInter;
import org.audiveris.omr.sig.inter.BeamHookInter;
import org.audiveris.omr.sig.inter.BeamInter;
import org.audiveris.omr.sig.inter.HeadInter;
import org.audiveris.omr.sig.inter.Inter;
import org.audiveris.omr.sig.inter.StemInter;
import org.audiveris.omr.sig.relation.BeamPortion;
import org.audiveris.omr.sig.relation.BeamStemRelation;
import org.audiveris.omr.sig.relation.Relation;
import org.audiveris.omr.util.HorizontalSide;
import static org.audiveris.omr.util.HorizontalSide.LEFT;
import static org.audiveris.omr.util.HorizontalSide.RIGHT;
import org.audiveris.omr.util.VerticalSide;
import static org.audiveris.omr.util.VerticalSide.BOTTOM;
import static org.audiveris.omr.util.VerticalSide.TOP;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import ij.process.ByteProcessor;

import java.awt.Point;
import java.awt.geom.Line2D;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;

/**
 * Class <code>OpenBeams</code> handles the good beams which have no stem at one of their ends.
 * <p>
 * Every beam goes from one stem to another one. But the first or the last stem may be missing for a
 * reason which has nothing to do with the beam: the stem is broken, its head was not recognized, or
 * the beam runs into a fingering digit. If such a beam is removed, all its other notes are read much
 * too long.
 * <p>
 * So a good beam with several stems is kept open during the reduction. Once the lost heads have been
 * brought back, it is closed by the stem found at its open end, perhaps with a poorer head which was
 * lost right there. Otherwise, it is extended to the next stem if its ink goes on up to there, or it
 * is cut at its last stem.
 * <p>
 * A good beam with fewer stems is removed by the reduction. But it is brought back if there is
 * finally a stem at each of its ends. So is a fair beam, along another beam.
 */
public class OpenBeams
{
    //~ Static fields/initializers -----------------------------------------------------------------

    private static final Constants constants = new Constants();

    private static final Logger logger = LoggerFactory.getLogger(OpenBeams.class);

    //~ Instance fields ----------------------------------------------------------------------------

    private final SystemInfo system;

    private final SIGraph sig;

    private final Scale scale;

    /** The good or fair beams before the reduction, best ones first, with their group. */
    private final Map<BeamInter, BeamGroupInter> candidates = new LinkedHashMap<>();

    //~ Constructors -------------------------------------------------------------------------------

    /**
     * Creates a new <code>OpenBeams</code> object, to be called before the reduction.
     *
     * @param system the system to process
     */
    public OpenBeams (SystemInfo system)
    {
        this.system = system;
        sig = system.getSig();
        scale = system.getSheet().getScale();

        sig.inters(BeamInter.class).stream() //
                .filter(beam -> beam.getGrade() >= constants.minPileGrade.getValue()) //
                .sorted(
                        Comparator.comparingDouble(Inter::getGrade).reversed() //
                                .thenComparing(Inter::getId)) //
                .map(BeamInter.class::cast) //
                .forEach(beam -> candidates.put(beam, beam.getGroup()));
    }

    //~ Methods ------------------------------------------------------------------------------------

    //-------//
    // close //
    //-------//
    /**
     * Close all the open beams of the system, to be called once all the heads are known.
     *
     * @param lostHeads the heads lost during the reduction
     */
    public void close (LostHeads lostHeads)
    {
        restore(); // Before their ink is used to extend other beams

        for (Inter inter : sig.inters(BeamInter.class)) {
            final BeamInter beam = (BeamInter) inter;

            for (HorizontalSide side : HorizontalSide.values()) {
                if (beam.getStemOn(portionOf(side)) != null) {
                    continue;
                }

                if (link(beam, side) || lostHeads.restoreAtEnd(
                        beam,
                        side,
                        () -> (beam.getStemOn(portionOf(side)) != null) || link(beam, side))) {
                    continue;
                }

                if (extend(beam, side)) {
                    while (extend(beam, side)) {
                        // The ink may go on over several stems
                    }
                } else if (!cut(beam, side)) {
                    beam.remove();

                    break;
                }
            }
        }

        mergeHooks();
        restore(); // Now that some beams have been cut or removed
    }

    //-----//
    // cut //
    //-----//
    /**
     * Cut a beam at its last stem on the provided side.
     *
     * @param beam the open beam
     * @param side its open side
     * @return true if successful
     */
    private boolean cut (BeamInter beam,
                         HorizontalSide side)
    {
        if (beam.getStems().size() < 2) {
            return false;
        }

        final BeamStemRelation last = getLastRelation(beam, side);
        final double x = getX(beam, (StemInter) sig.getOppositeInter(beam, last));

        logger.debug("S#{} {} cut on {} at {}", system.getId(), beam, side, x);
        beam.moveEnd(side, LineUtil.intersectionAtX(beam.getMedian(), getEnd(x, side)));
        last.setBeamPortion(portionOf(side));
        beam.checkAbnormal();

        return true;
    }

    //--------//
    // extend //
    //--------//
    /**
     * Try to extend a beam to the next stem on the provided side, if the ink of the beam goes on up
     * to there and is not already read as another beam.
     *
     * @param beam the open beam
     * @param side its open side
     * @return true if successful
     */
    private boolean extend (BeamInter beam,
                            HorizontalSide side)
    {
        final BeamStemRelation last = getLastRelation(beam, side);

        if (last == null) {
            return false;
        }

        final int dir = side.direction();
        final double xLast = getX(beam, (StemInter) sig.getOppositeInter(beam, last));
        final double minGap = scale.toPixelsDouble(constants.minStemGap);
        final double maxGap = scale.toPixelsDouble(constants.maxStemGap);
        StemInter next = null;
        double xNext = 0;

        for (Inter inter : sig.inters(StemInter.class)) {
            final StemInter stem = (StemInter) inter;
            final double x = getX(beam, stem);
            final double gap = (x - xLast) * dir;

            if ((gap >= minGap) && (gap <= maxGap) //
                    && ((next == null) || (((xNext - x) * dir) > 0)) //
                    && isNearStem(beam, x, stem) && !stem.getHeads().isEmpty()) {
                next = stem;
                xNext = x;
            }
        }

        if ((next == null) || next.getBeams().stream().anyMatch(
                other -> other.getGroup() != beam.getGroup())) {
            return false;
        }

        final Line2D median = beam.getMedian();
        final Double yEnd = followInk(
                system.getSheet().getPicture().getSource(Picture.SourceKey.BINARY),
                LineUtil.intersectionAtX(median, xLast),
                LineUtil.getSlope(median),
                beam.getHeight(),
                (int) Math.rint(xNext));

        if (yEnd == null) {
            return false;
        }

        beam.moveEnd(side, new Point2D.Double(getEnd(xNext, side), yEnd));

        if (!isInkShared(beam) && link(beam, side)) {
            last.setBeamPortion(BeamPortion.CENTER);
            sig.inters(BeamHookInter.class).stream() //
                    .filter(hook -> isSameInk(beam, (BeamHookInter) hook, 0)) //
                    .forEach(Inter::remove);
            logger.debug("S#{} {} extended on {} to {}", system.getId(), beam, side, next);

            return true;
        }

        beam.moveEnd(side, (side == LEFT) ? median.getP1() : median.getP2());

        return false;
    }

    //----------//
    // findLink //
    //----------//
    /**
     * Look for a stem which stands at the provided side of a beam.
     *
     * @param beam the beam
     * @param side the side to look at
     * @return the best stem link, or null
     */
    private StemLink findLink (BeamInter beam,
                               HorizontalSide side)
    {
        return getLinks(beam).stream() //
                .filter(link -> link.relation.getBeamPortion() == portionOf(side)) //
                .max(Comparator.comparingDouble(link -> link.relation.getGrade())).orElse(null);
    }

    //--------//
    // getEnd //
    //--------//
    /**
     * Report the abscissa of the end of a beam, on the outer side of its last stem.
     */
    private double getEnd (double xStem,
                           HorizontalSide side)
    {
        return xStem + ((side.direction() * scale.getStemThickness()) / 2.0);
    }

    //-----------------//
    // getLastRelation //
    //-----------------//
    /**
     * Report the relation of a beam with its outermost stem on the provided side.
     *
     * @param beam the beam
     * @param side the side
     * @return the relation, or null if the beam has no stem
     */
    private BeamStemRelation getLastRelation (BeamInter beam,
                                              HorizontalSide side)
    {
        return sig.getRelations(beam, BeamStemRelation.class).stream() //
                .map(BeamStemRelation.class::cast) //
                .max(
                        Comparator.comparingDouble(
                                rel -> side.direction() * getX(
                                        beam,
                                        (StemInter) sig.getOppositeInter(beam, rel)))) //
                .orElse(null);
    }

    //----------//
    // getLinks //
    //----------//
    /**
     * Report the possible links of a beam with the stems which have some head.
     *
     * @param beam the beam
     * @return the possible links, except the ones which already exist
     */
    private List<StemLink> getLinks (BeamInter beam)
    {
        final List<StemLink> links = new ArrayList<>();

        for (Inter inter : sig.inters(StemInter.class)) {
            final StemInter stem = (StemInter) inter;

            if (beam.isRemoved() || (sig.getRelation(
                    beam,
                    stem,
                    BeamStemRelation.class) == null)) {
                final BeamStemRelation rel = getLink(beam, stem, scale);

                if (rel != null) {
                    links.add(new StemLink(stem, rel));
                }
            }
        }

        return links;
    }

    //---------//
    // getLink //
    //---------//
    /**
     * Report the possible link of a beam with a stem which has some head.
     *
     * @param beam  the beam
     * @param stem  the stem
     * @param scale the sheet scale
     * @return the possible link, or null
     */
    private static BeamStemRelation getLink (BeamInter beam,
                                             StemInter stem,
                                             Scale scale)
    {
        final Set<HeadInter> heads = stem.getHeads();

        if (heads.isEmpty()) {
            return null;
        }

        final double minHeadDy = scale.toPixelsDouble(constants.minHeadDy);
        final Line2D stemLine = stem.getMedian();
        final double yCross = LineUtil.intersection(stemLine, beam.getMedian()).getY();

        if (heads.stream().anyMatch(head -> Math.abs(head.getCenter().y - yCross) < minHeadDy)) {
            return null; // The beam runs through the heads
        }

        return BeamStemRelation.checkRelation(
                beam,
                stemLine,
                (yCross < stem.getCenter().y) ? TOP : BOTTOM,
                scale,
                Profiles.STANDARD);
    }

    //------//
    // getX //
    //------//
    /**
     * Report the abscissa where a stem crosses the line of a beam.
     */
    private static double getX (BeamInter beam,
                                StemInter stem)
    {
        return LineUtil.intersection(stem.getMedian(), beam.getMedian()).getX();
    }

    //-------------//
    // isInkShared //
    //-------------//
    /**
     * Tell whether another beam uses the ink of a beam, or goes on from the stem where it ends.
     * A hook does not count: it was just the best reading for the end of a beam.
     *
     * @param beam the beam
     * @return true if so
     */
    private boolean isInkShared (BeamInter beam)
    {
        final double margin = 2.0 * scale.getStemThickness();

        return sig.inters(AbstractBeamInter.class).stream().anyMatch(
                other -> (other != beam) && !(other instanceof BeamHookInter) //
                        && isSameInk(beam, (AbstractBeamInter) other, margin));
    }

    //----------//
    // isInPile //
    //----------//
    /**
     * Tell whether another beam runs along a removed beam, and is linked to the same end stems.
     *
     * @param beam  the removed beam
     * @param left  the stem at its left end
     * @param right the stem at its right end
     * @return true if so
     */
    private boolean isInPile (BeamInter beam,
                              StemInter left,
                              StemInter right)
    {
        final Line2D median = beam.getMedian();
        final double x = (median.getX1() + median.getX2()) / 2;
        final double maxDy = scale.toPixelsDouble(BeamGroupInter.getMaxYDistance());

        return sig.inters(BeamInter.class).stream().map(BeamInter.class::cast).anyMatch(
                other -> (sig.getRelation(other, left, BeamStemRelation.class) != null)
                        && (sig.getRelation(other, right, BeamStemRelation.class) != null)
                        && (Math.abs(
                                LineUtil.yAtX(other.getMedian(), x) - LineUtil.yAtX(median, x)) //
                                <= maxDy));
    }

    //------------//
    // isInkTaken //
    //------------//
    /**
     * Tell whether the ink of a removed beam is used by another beam or by a head.
     *
     * @param beam the removed beam
     * @return true if so
     */
    private boolean isInkTaken (BeamInter beam)
    {
        return sig.inters(AbstractBeamInter.class).stream().anyMatch(
                other -> isSameInk(beam, (AbstractBeamInter) other, 0)) //
                || sig.inters(HeadInter.class).stream().anyMatch(
                        head -> isCrossing(beam, head.getCenter()));
    }

    //------------//
    // isNearStem //
    //------------//
    /**
     * Tell whether the line of a beam passes over a stem, or close to its end.
     */
    private boolean isNearStem (BeamInter beam,
                                double x,
                                StemInter stem)
    {
        final Line2D line = stem.getMedian();
        final double y = LineUtil.yAtX(beam.getMedian(), x);

        return (y >= (line.getY1() - (2 * beam.getHeight()))) //
                && (y <= (line.getY2() + (2 * beam.getHeight())));
    }

    //------//
    // link //
    //------//
    /**
     * Try to link a beam to a stem which stands at the provided side.
     *
     * @param beam the open beam
     * @param side its open side
     * @return true if successful
     */
    private boolean link (BeamInter beam,
                          HorizontalSide side)
    {
        final StemLink link = findLink(beam, side);

        if (link == null) {
            return false;
        }

        logger.debug("{} closed on {} by {}", beam, side, link.stem);
        sig.addEdge(beam, link.stem, link.relation);

        return true;
    }

    //------------//
    // mergeHooks //
    //------------//
    /**
     * Merge each hook which goes on from the end of a beam up to the next stem: it is not a hook, but
     * the last piece of this beam.
     */
    private void mergeHooks ()
    {
        final double margin = 2.0 * scale.getStemThickness();

        for (Inter hook : sig.inters(BeamHookInter.class)) {
            for (Inter inter : sig.inters(BeamInter.class)) {
                final BeamInter beam = (BeamInter) inter;

                if (!hook.isRemoved() && isSameInk(beam, (BeamHookInter) hook, margin)) {
                    extend(beam, (hook.getCenter().x < beam.getCenter().x) ? LEFT : RIGHT);
                }
            }
        }
    }

    //---------//
    // restore //
    //---------//
    /**
     * Bring back the good beams which have been removed by the reduction, but which finally have a
     * stem at each end.
     * <p>
     * A fair beam comes back too, if another beam runs along it between the same stems.
     */
    private void restore ()
    {
        boolean restored = false;

        for (Entry<BeamInter, BeamGroupInter> entry : candidates.entrySet()) {
            final BeamInter beam = entry.getKey();

            if (!beam.isRemoved() || isInkTaken(beam)) {
                continue;
            }

            final StemLink left = findLink(beam, LEFT);
            final StemLink right = findLink(beam, RIGHT);

            if ((left == null) || (right == null) || (left.stem == right.stem) //
                    || ((beam.getGrade() < constants.minGrade.getValue()) //
                            && !isInPile(beam, left.stem, right.stem))) {
                continue;
            }

            final List<StemLink> links = getLinks(beam);
            links.removeIf(link -> link.relation.getBeamPortion() != BeamPortion.CENTER);
            links.add(left);
            links.add(right);

            sig.addVertex(beam);
            links.forEach(link -> sig.addEdge(beam, link.stem, link.relation));
            getGroup(beam, entry.getValue()).addMember(beam);
            restored = true;
            logger.debug("S#{} {} restored", system.getId(), beam);
        }

        if (restored) {
            sig.contextualize();
        }
    }

    //----------//
    // getGroup //
    //----------//
    /**
     * Report the group for a beam to be restored.
     *
     * @param beam  the beam
     * @param group its group before the reduction, perhaps null
     * @return the former group if it still exists, or a suitable one
     */
    private BeamGroupInter getGroup (BeamInter beam,
                                     BeamGroupInter group)
    {
        if ((group != null) && !group.isRemoved()) {
            return group;
        }

        final BeamGroupInter other = BeamGroupInter.findBeamGroup(beam, system, null);

        if (other != null) {
            return other;
        }

        final BeamGroupInter created = new BeamGroupInter();
        sig.addVertex(created);

        return created;
    }

    //~ Static Methods -----------------------------------------------------------------------------

    //-------------//
    // canStayOpen //
    //-------------//
    /**
     * Tell whether a beam which lacks a stem at one end, or at both ends, is worth being kept open.
     *
     * @param beam the beam to check
     * @return true if so
     */
    public static boolean canStayOpen (BeamInter beam)
    {
        final boolean bothOpen = (beam.getStemOn(BeamPortion.LEFT) == null) //
                && (beam.getStemOn(BeamPortion.RIGHT) == null);

        if ((beam.getGrade() < constants.minGrade.getValue()) //
                || (countStems(beam) < (bothOpen ? 3 : 2))) {
            return false;
        }

        // Another reading of the same ink, with its two stems, is better
        final SIGraph sig = beam.getSig();

        for (Relation exc : sig.getExclusions(beam)) {
            if ((sig.getOppositeInter(beam, exc) instanceof BeamInter other) //
                    && (other.getStemOn(BeamPortion.LEFT) != null) //
                    && (other.getStemOn(BeamPortion.RIGHT) != null)) {
                return false;
            }
        }

        return true;
    }

    //------------//
    // countStems //
    //------------//
    /**
     * Count the stems of a beam, where several readings of the same stem count for one.
     */
    private static int countStems (BeamInter beam)
    {
        final double minGap = beam.getSig().getSystem().getSheet().getScale().toPixelsDouble(
                constants.minStemGap);
        final double[] abscissae = beam.getStems().stream() //
                .mapToDouble(stem -> getX(beam, stem)).sorted().toArray();
        int count = 0;
        double last = 0;

        for (double x : abscissae) {
            if ((count == 0) || ((x - last) >= minGap)) {
                count++;
                last = x;
            }
        }

        return count;
    }

    //-----------//
    // followInk //
    //-----------//
    /**
     * Follow the ink of a beam, beyond the part which is known. It may have small holes.
     *
     * @param ink    the binary image
     * @param start  the last known point of the median line of the beam
     * @param slope  the slope of the beam
     * @param height the height of the beam
     * @param xEnd   the abscissa to be reached
     * @return the ordinate of the median line at this abscissa, or null if the ink stops before
     */
    static Double followInk (ByteProcessor ink,
                             Point2D start,
                             double slope,
                             double height,
                             int xEnd)
    {
        final int x0 = (int) Math.rint(start.getX());
        final int dir = Integer.signum(xEnd - x0);
        final int reach = (int) Math.rint(constants.maxShift.getValue() * height);
        double y = start.getY();
        int known = 0;

        for (int x = x0 + dir; x != (xEnd + dir); x += dir) {
            y += dir * slope;

            final int yInk = findInk(ink, x, (int) Math.rint(y), reach);

            if (yInk == -1) {
                continue;
            }

            int top = yInk;
            int bottom = yInk;

            while (((bottom - top) < (3 * height)) && isInk(ink, x, top - 1)) {
                top--;
            }

            while (((bottom - top) < (3 * height)) && isInk(ink, x, bottom + 1)) {
                bottom++;
            }

            final int length = (bottom - top) + 1;

            if (length >= (constants.minThickness.getValue() * height)) {
                known++;

                if (length <= (constants.maxThickness.getValue() * height)) {
                    final double shift = ((top + bottom) / 2.0) - y; // A beam may be bent
                    y += Math.max(-0.5, Math.min(0.5, shift));
                }
            }
        }

        return (known >= (constants.minInkRatio.getValue() * Math.abs(xEnd - x0))) ? y : null;
    }

    //---------//
    // findInk //
    //---------//
    /**
     * Report the ordinate of the ink which is the closest to the provided one, or -1.
     */
    private static int findInk (ByteProcessor ink,
                                int x,
                                int y,
                                int reach)
    {
        for (int d = 0; d <= reach; d++) {
            if (isInk(ink, x, y - d)) {
                return y - d;
            }

            if (isInk(ink, x, y + d)) {
                return y + d;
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
        return (x >= 0) && (y >= 0) && (x < ink.getWidth()) && (y < ink.getHeight()) //
                && (ink.get(x, y) == 0);
    }

    //------------//
    // isCrossing //
    //------------//
    /**
     * Tell whether a beam crosses, or nearly touches, a head.
     *
     * @param beam   the beam
     * @param center the center of the head
     * @return true if so
     */
    static boolean isCrossing (AbstractBeamInter beam,
                               Point center)
    {
        final Line2D median = beam.getMedian();

        return (center.x > median.getX1()) && (center.x < median.getX2()) //
                && (Math.abs(LineUtil.yAtX(median, center.x) - center.y) < beam.getHeight());
    }

    //-----------//
    // isSameInk //
    //-----------//
    /**
     * Tell whether two beams are made of the same ink, rather than piled up.
     *
     * @param one    a beam
     * @param two    another beam
     * @param margin the maximum horizontal gap between them
     * @return true if so
     */
    static boolean isSameInk (AbstractBeamInter one,
                              AbstractBeamInter two,
                              double margin)
    {
        final Line2D line1 = one.getMedian();
        final Line2D line2 = two.getMedian();
        final double x1 = Math.max(line1.getX1(), line2.getX1());
        final double x2 = Math.min(line1.getX2(), line2.getX2());

        if (x1 >= (x2 + margin)) {
            return false;
        }

        final double x = (x1 + x2) / 2;
        final double dy = Math.abs(LineUtil.yAtX(line1, x) - LineUtil.yAtX(line2, x));

        return dy < ((one.getHeight() + two.getHeight()) / 4);
    }

    //-----------//
    // portionOf //
    //-----------//
    private static BeamPortion portionOf (HorizontalSide side)
    {
        return (side == LEFT) ? BeamPortion.LEFT : BeamPortion.RIGHT;
    }

    //~ Inner Classes ------------------------------------------------------------------------------

    //-----------//
    // Constants //
    //-----------//
    private static class Constants
            extends ConstantSet
    {
        private final Constant.Ratio minGrade = new Constant.Ratio(
                0.5,
                "Minimum grade of a beam to be kept without a stem at its end");

        private final Constant.Ratio minPileGrade = new Constant.Ratio(
                0.4,
                "Minimum grade of a beam to be brought back along another beam");

        private final Scale.Fraction minStemGap = new Scale.Fraction(
                0.5,
                "Minimum distance from the last stem of a beam to the next one");

        private final Scale.Fraction maxStemGap = new Scale.Fraction(
                6.0,
                "Maximum distance from the last stem of a beam to the next one");

        private final Constant.Ratio maxShift = new Constant.Ratio(
                0.4,
                "Maximum shift of the ink from the line of a beam, as ratio of beam height");

        private final Constant.Ratio minThickness = new Constant.Ratio(
                0.6,
                "Minimum thickness of the ink of a beam, as ratio of beam height");

        private final Constant.Ratio maxThickness = new Constant.Ratio(
                1.5,
                "Maximum thickness of the ink to adjust the line of a beam, as ratio of beam height");

        private final Constant.Ratio minInkRatio = new Constant.Ratio(
                0.8,
                "Minimum ratio of thick ink to extend a beam to the next stem");

        private final Scale.Fraction minHeadDy = new Scale.Fraction(
                1.0,
                "Minimum vertical distance between a beam and the heads of its stems");
    }

    //----------//
    // StemLink //
    //----------//
    /** A possible link with a stem. */
    private record StemLink (StemInter stem,
                             BeamStemRelation relation)
    {
    }
}
