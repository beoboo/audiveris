//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                  C r o s s i n g S t e m s                                     //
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

import org.audiveris.omr.constant.ConstantSet;
import org.audiveris.omr.math.LineUtil;
import org.audiveris.omr.sheet.Picture;
import org.audiveris.omr.sheet.Scale;
import org.audiveris.omr.sheet.SystemInfo;
import org.audiveris.omr.sig.SIGraph;
import org.audiveris.omr.sig.inter.AbstractBeamInter;
import org.audiveris.omr.sig.inter.BeamGroupInter;
import org.audiveris.omr.sig.inter.HeadInter;
import org.audiveris.omr.sig.inter.Inter;
import org.audiveris.omr.sig.inter.StemInter;
import org.audiveris.omr.sig.relation.BeamPortion;
import org.audiveris.omr.sig.relation.BeamStemRelation;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import ij.process.ByteProcessor;

import java.awt.geom.Line2D;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Class <code>CrossingStems</code> handles the stems which are linked to the beams of two voices.
 * <p>
 * Where two voices are written close to each other, with their stems in the same direction, the
 * beams of one voice are found near the stems of the other one:
 * <ul>
 * <li>A stem ends at its own beam, and the beam of the other voice lies farther away, across some
 * white space.
 * <li>A stem crosses the beam of the other voice, on its way to its own beam.
 * </ul>
 * If such a stem is linked to both, its notes are read twice too short.
 * <p>
 * Some stems are rightly linked to beams of separate groups, because the short beam of a stack is
 * often tilted or a bit away. But within a stack, a beam never goes past the beam located farther
 * from the heads. This tells a stack from the beams of two voices.
 */
public class CrossingStems
{
    //~ Static fields/initializers -----------------------------------------------------------------

    private static final Constants constants = new Constants();

    private static final Logger logger = LoggerFactory.getLogger(CrossingStems.class);

    //~ Enumerations -------------------------------------------------------------------------------

    /** Which one of two successive beams along a stem belongs to another voice. */
    enum Alien
    {
        /** Both beams belong to the stem. */
        NONE,
        /** The beam closer to the heads, which is just crossed by the stem. */
        INNER,
        /** The beam farther from the heads, which is not reached by the stem. */
        OUTER
    }

    //~ Instance fields ----------------------------------------------------------------------------

    private final SystemInfo system;

    private final SIGraph sig;

    private final Scale scale;

    //~ Constructors -------------------------------------------------------------------------------

    /**
     * Creates a new <code>CrossingStems</code> object.
     *
     * @param system the system to process
     */
    public CrossingStems (SystemInfo system)
    {
        this.system = system;
        sig = system.getSig();
        scale = system.getSheet().getScale();
    }

    //~ Methods ------------------------------------------------------------------------------------

    //---------//
    // process //
    //---------//
    /**
     * Unlink the stems of the system from the beams of another voice, and separate the beam groups
     * of the two voices.
     */
    public void process ()
    {
        final Set<StemInter> modified = new LinkedHashSet<>();

        unlinkAliens(modified);
        BeamGroupInter.checkBeamGroups(system);
        unlinkAliens(modified); // Now that some groups have been separated

        for (StemInter stem : modified) {
            linkStacks(stem);
        }
    }

    //--------------//
    // unlinkAliens //
    //--------------//
    /**
     * Unlink the stems of the system from the beams of another voice.
     *
     * @param modified (output) the stems which have lost some beam
     */
    private void unlinkAliens (Set<StemInter> modified)
    {
        for (Inter inter : sig.inters(StemInter.class)) {
            final StemInter stem = (StemInter) inter;
            final Set<HeadInter> heads = stem.getHeads();

            if (heads.isEmpty() || (stem.getBeams().size() < 2)) {
                continue;
            }

            final double yMin = heads.stream().mapToInt(h -> h.getCenter().y).min().getAsInt();
            final double yMax = heads.stream().mapToInt(h -> h.getCenter().y).max().getAsInt();
            final List<AbstractBeamInter> above = new ArrayList<>();
            final List<AbstractBeamInter> below = new ArrayList<>();

            for (AbstractBeamInter beam : stem.getBeams()) {
                final double y = getY(beam, stem);

                if (y < yMin) {
                    above.add(beam);
                } else if (y > yMax) {
                    below.add(beam);
                }
            }

            above.sort(Comparator.comparingDouble(beam -> -getY(beam, stem)));
            below.sort(Comparator.comparingDouble(beam -> getY(beam, stem)));

            if (unlinkAliens(stem, above) | unlinkAliens(stem, below)) {
                modified.add(stem);
            }
        }
    }

    /**
     * Unlink a stem from the beams of another voice, on one side of its heads.
     *
     * @param stem  the stem
     * @param beams the beams linked to the stem, starting from the heads
     * @return true if some beam was unlinked
     */
    private boolean unlinkAliens (StemInter stem,
                                  List<AbstractBeamInter> beams)
    {
        final Set<AbstractBeamInter> aliens = new LinkedHashSet<>();

        for (int i = 1; i < beams.size(); i++) {
            final AbstractBeamInter inner = beams.get(i - 1);
            final AbstractBeamInter outer = beams.get(i);
            final Alien alien = findAlien(stem, inner, outer);

            if (alien == Alien.OUTER) {
                aliens.addAll(beams.subList(i, beams.size()));

                break;
            } else if (alien == Alien.INNER) {
                aliens.addAll(beams.subList(0, i));
            }
        }

        for (AbstractBeamInter alien : aliens) {
            logger.debug("{} unlinked from {} of another voice", stem, alien);
            sig.removeEdge(sig.getRelation(alien, stem, BeamStemRelation.class));

            if (alien.getStems().isEmpty() //
                    || (alien.isHook() && (alien.getStemOn(BeamPortion.LEFT) == null)
                            && (alien.getStemOn(BeamPortion.RIGHT) == null))) {
                alien.remove();
            }
        }

        return !aliens.isEmpty();
    }

    //-----------//
    // findAlien //
    //-----------//
    /**
     * Tell which one of two successive beams along a stem, if any, belongs to another voice.
     *
     * @param stem  the stem
     * @param inner the beam closer to the heads
     * @param outer the beam farther from the heads
     * @return the beam of another voice
     */
    private Alien findAlien (StemInter stem,
                             AbstractBeamInter inner,
                             AbstractBeamInter outer)
    {
        final Line2D in = inner.getMedian();
        final Line2D out = outer.getMedian();
        final double overhang = Math.max(out.getX1() - in.getX1(), in.getX2() - out.getX2());

        final double yIn = getY(inner, stem);
        final double yOut = getY(outer, stem);
        final int dir = (yOut > yIn) ? 1 : -1;
        final double y1 = yIn + (dir * inner.getHeight() / 2);
        final double y2 = yOut - (dir * outer.getHeight() / 2);

        final Line2D median = stem.getMedian();
        final double yEnd = (dir > 0) ? Math.max(median.getY1(), median.getY2())
                : Math.min(median.getY1(), median.getY2());

        final double gap = dir * (y2 - y1);

        return findAlien(
                (inner.getGroup() == outer.getGroup()) || isStack(
                        scale.pixelsToFrac(in.getX1() - out.getX1()),
                        scale.pixelsToFrac(in.getX2() - out.getX2()),
                        scale.pixelsToFrac(gap)),
                !inner.isHook() && (getPortion(inner, stem) == BeamPortion.CENTER),
                scale.pixelsToFrac(overhang),
                scale.pixelsToFrac(gap),
                scale.pixelsToFrac(dir * (yEnd - y1)),
                scale.pixelsToFrac(getWhite(median, y1, y2)));
    }

    /**
     * Tell which one of two successive beams along a stem, if any, belongs to another voice.
     * <p>
     * All distances are in interlines.
     * <p>
     * In some editions, the stems of a stack stop at the beam closer to their head. So, within a
     * stack, some white space tells nothing.
     *
     * @param stacked   true if both beams are in the same beam group, or look like a stack
     * @param amidInner true if the stem meets the inner beam away from the beam ends
     * @param overhang  how far the inner beam goes past the outer beam
     * @param gap       vertical distance between the two beams, along the stem
     * @param reach     how far the stem goes past the inner beam
     * @param white     longest white part of the stem line between the two beams
     * @return the beam of another voice
     */
    static Alien findAlien (boolean stacked,
                            boolean amidInner,
                            double overhang,
                            double gap,
                            double reach,
                            double white)
    {
        final boolean separate = overhang > constants.minOverhang.getValue();

        if (separate && amidInner && (gap > constants.minGap.getValue()) && (reach > (gap / 2))) {
            return Alien.INNER;
        }

        if (stacked) {
            return Alien.NONE;
        }

        final double minWhite = separate ? constants.minSeparateWhite.getValue()
                : constants.minWhite.getValue();

        return (white >= minWhite) ? Alien.OUTER : Alien.NONE;
    }

    //------------//
    // getPortion //
    //------------//
    private BeamPortion getPortion (AbstractBeamInter beam,
                                    StemInter stem)
    {
        return sig.getRelation(beam, stem, BeamStemRelation.class) instanceof BeamStemRelation rel
                ? rel.getBeamPortion()
                : null;
    }

    //----------//
    // getWhite //
    //----------//
    /**
     * Report the length of the longest white part of a stem line, between two ordinates.
     *
     * @param line the stem line
     * @param y1   first ordinate
     * @param y2   last ordinate
     * @return the length in pixels
     */
    private int getWhite (Line2D line,
                          double y1,
                          double y2)
    {
        final ByteProcessor ink = system.getSheet().getPicture().getSource(
                Picture.SourceKey.BINARY);
        final int margin = Math.max(1, scale.toPixels(constants.inkMargin));
        final int yLast = (int) Math.rint(Math.max(y1, y2));
        int run = 0;
        int longest = 0;

        for (int y = (int) Math.rint(Math.min(y1, y2)); y < yLast; y++) {
            final int x = (int) Math.rint(LineUtil.xAtY(line, y));
            boolean isWhite = true;

            for (int dx = -margin; dx <= margin; dx++) {
                if (ink.getPixel(x + dx, y) == 0 && (x + dx >= 0) && (x + dx < ink.getWidth())) {
                    isWhite = false;
                }
            }

            run = isWhite ? run + 1 : 0;
            longest = Math.max(longest, run);
        }

        return longest;
    }

    //------//
    // getY //
    //------//
    /**
     * Report the ordinate where a stem meets the line of a beam.
     */
    private static double getY (AbstractBeamInter beam,
                                StemInter stem)
    {
        return LineUtil.intersection(stem.getMedian(), beam.getMedian()).getY();
    }

    //---------//
    // isStack //
    //---------//
    /**
     * Tell whether two beams close to each other have the same ends, hence the same notes.
     * <p>
     * They can be in two beam groups, when the ink of their stems is broken.
     *
     * All distances are in interlines.
     *
     * @param dxLeft  abscissa difference between their left ends
     * @param dxRight abscissa difference between their right ends
     * @param gap     vertical distance between them
     * @return true if so
     */
    static boolean isStack (double dxLeft,
                            double dxRight,
                            double gap)
    {
        final double maxDx = constants.maxStackDx.getValue();

        return (gap <= constants.maxStackGap.getValue()) //
                && (Math.abs(dxLeft) <= maxDx) && (Math.abs(dxRight) <= maxDx);
    }

    //------------//
    // linkStacks //
    //------------//
    /**
     * Link a stem to all the beams of its own group.
     * <p>
     * Some of them may have been missed, when the stem was linked to the beams of another voice.
     *
     * @param stem the stem
     */
    private void linkStacks (StemInter stem)
    {
        for (AbstractBeamInter known : stem.getBeams()) {
            final BeamGroupInter group = known.getGroup();

            if (group == null) {
                continue;
            }

            final BeamStemRelation knownRel = (BeamStemRelation) sig.getRelation(
                    known,
                    stem,
                    BeamStemRelation.class);
            final int dir = (getY(known, stem) > stem.getCenter().y) ? 1 : -1;

            for (AbstractBeamInter beam : group.getBeams()) {
                final Line2D median = beam.getMedian();
                final Point2D cross = LineUtil.intersection(stem.getMedian(), median);

                if ((cross.getX() < median.getX1()) || (cross.getX() > median.getX2())
                        || (sig.getRelation(beam, stem, BeamStemRelation.class) != null)) {
                    continue;
                }

                final BeamStemRelation rel = new BeamStemRelation();
                rel.setExtensionPoint(
                        new Point2D.Double(
                                cross.getX(),
                                cross.getY() + (dir * (beam.getHeight() / 2.0))));
                rel.setBeamPortion(BeamStemRelation.computeBeamPortion(beam, cross.getX(), scale));
                rel.setGrade(knownRel.getGrade());
                sig.addEdge(beam, stem, rel);
                logger.debug("{} linked to {} of its own voice", stem, beam);
            }
        }
    }

    //~ Inner Classes ------------------------------------------------------------------------------

    //-----------//
    // Constants //
    //-----------//
    private static class Constants
            extends ConstantSet
    {
        private final Scale.Fraction minOverhang = new Scale.Fraction(
                0.35,
                "Minimum length of a beam past the next one, when they belong to two voices");

        private final Scale.Fraction minGap = new Scale.Fraction(
                0.5,
                "Minimum vertical gap between the beams of two voices, when crossed by a stem");

        private final Scale.Fraction minWhite = new Scale.Fraction(
                0.33,
                "Minimum white part between a stem and a beam of another voice");

        private final Scale.Fraction minSeparateWhite = new Scale.Fraction(
                0.1,
                "Minimum white part between a stem and a beam which is known to be separate");

        private final Scale.Fraction maxStackDx = new Scale.Fraction(
                0.3,
                "Maximum abscissa difference between the ends of two beams of a stack");

        private final Scale.Fraction maxStackGap = new Scale.Fraction(
                1.0,
                "Maximum vertical gap between two beams with the same ends, to be a stack");

        private final Scale.Fraction inkMargin = new Scale.Fraction(
                0.08,
                "Abscissa margin when looking for ink along a stem line");
    }
}
