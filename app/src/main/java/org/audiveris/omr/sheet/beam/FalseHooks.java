//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                      F a l s e H o o k s                                       //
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
import org.audiveris.omr.sheet.Scale;
import org.audiveris.omr.sheet.SystemInfo;
import org.audiveris.omr.sig.SIGraph;
import org.audiveris.omr.sig.inter.AbstractBeamInter;
import org.audiveris.omr.sig.inter.BeamHookInter;
import org.audiveris.omr.sig.inter.HeadInter;
import org.audiveris.omr.sig.inter.Inter;
import org.audiveris.omr.sig.inter.StemInter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import ij.process.ByteProcessor;

import java.awt.geom.Line2D;
import java.util.Set;

/**
 * Class <code>FalseHooks</code> discards the beam hooks which are just a part of another sign.
 * <p>
 * The belly of a flat, the head of a bass clef, a slur, a note head or a fingering digit can be as
 * thick as a beam. When such a sign touches a stem, it is read as a beam hook, and the notes of the
 * stem are read twice too short.
 * <p>
 * A true hook belongs to a stack of beams: it is located on the heads side of a full beam, one beam
 * step away. So a hook is false when:
 * <ul>
 * <li>It is beyond all the beams of its stem, and it is not the visible part of a longer beam.
 * <li>It is too far from the next beam, with no ink in between that could be a missed beam.
 * </ul>
 * Nothing is decided for a hook whose stem has no other beam, since that beam may be missing.
 */
public class FalseHooks
{
    //~ Static fields/initializers -----------------------------------------------------------------

    private static final Constants constants = new Constants();

    private static final Logger logger = LoggerFactory.getLogger(FalseHooks.class);

    //~ Instance fields ----------------------------------------------------------------------------

    private final SystemInfo system;

    private final SIGraph sig;

    private final Scale scale;

    //~ Constructors -------------------------------------------------------------------------------

    /**
     * Creates a new <code>FalseHooks</code> object.
     *
     * @param system the system to process
     */
    public FalseHooks (SystemInfo system)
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
     * Discard the false hooks of the system.
     *
     * @return the count of hooks discarded
     */
    public int process ()
    {
        int modifs = 0;

        for (Inter inter : sig.inters(BeamHookInter.class)) {
            final BeamHookInter hook = (BeamHookInter) inter;
            final Set<StemInter> stems = hook.getStems();

            if (!hook.isManual() && !stems.isEmpty() //
                    && stems.stream().allMatch(stem -> isFalse(hook, stem))) {
                if (hook.isVip()) {
                    logger.info("VIP {} is not a hook of its stem", hook);
                }

                logger.debug("False {}", hook);
                hook.remove();
                modifs++;
            }
        }

        return modifs;
    }

    //---------//
    // isFalse //
    //---------//
    /**
     * Tell whether a hook cannot belong to the stack of beams of its stem.
     *
     * @param hook the hook
     * @param stem a stem linked to the hook
     * @return true if so
     */
    private boolean isFalse (BeamHookInter hook,
                             StemInter stem)
    {
        final Set<HeadInter> heads = stem.getHeads();

        if (heads.isEmpty()) {
            return false;
        }

        final double yHeads = heads.stream().mapToInt(h -> h.getCenter().y).average().getAsDouble();
        final double yHook = getY(hook, stem);
        final int dir = (yHook > yHeads) ? 1 : -1; // From the heads to the end of the stem
        final double minStep = scale.toPixelsDouble(constants.minStep);

        boolean innerBeam = false;
        AbstractBeamInter outer = null;
        double outerDist = Double.MAX_VALUE;

        for (AbstractBeamInter beam : stem.getBeams()) {
            final double dist = dir * (getY(beam, stem) - yHook);

            if ((beam == hook) || (Math.abs(dist) < minStep)) {
                continue; // Same ink
            }

            if (dist < 0) {
                innerBeam |= !beam.isHook();
            } else if (dist < outerDist) {
                outer = beam;
                outerDist = dist;
            }
        }

        if (outer == null) {
            return innerBeam && isBeyond(
                    scale.pixelsToFrac(hook.getMedian().getX2() - hook.getMedian().getX1()),
                    getExtension(hook, stem));
        }

        final double gap = outerDist - ((hook.getHeight() + outer.getHeight()) / 2);

        return isApart(scale.pixelsToFrac(outerDist), scale.pixelsToFrac(gap)) //
                && !hasBeamInk(hook, stem, dir);
    }

    //---------//
    // isApart //
    //---------//
    /**
     * Tell whether a hook is too far from the next beam to be in the same stack.
     *
     * @param dist vertical distance between their axes, in interlines
     * @param gap  vertical white gap between them, in interlines
     * @return true if so
     */
    static boolean isApart (double dist,
                            double gap)
    {
        return (dist > constants.maxStep.getValue()) && (gap > constants.maxGap.getValue());
    }

    //----------//
    // isBeyond //
    //----------//
    /**
     * Tell whether a hook found beyond all the full beams of its stem is something else.
     * <p>
     * A true one is the visible part of a full beam, so it is long or some ink prolongs it.
     *
     * @param length    length of the hook, in interlines
     * @param extension ratio of ink found next to the free end of the hook
     * @return true if so
     */
    static boolean isBeyond (double length,
                             double extension)
    {
        return (length <= constants.maxOuterLength.getValue()) //
                && (extension < constants.minExtension.getValue());
    }

    //--------------//
    // getExtension //
    //--------------//
    /**
     * Measure the ink which prolongs a hook past its free end.
     * <p>
     * It is measured both without and with the staff lines: a line behind a digit must not count as
     * a beam, but the removal of a line can take away most of a beam stuck to it.
     *
     * @param hook the hook
     * @param stem the stem of the hook
     * @return the ratio of abscissae with enough ink
     */
    private double getExtension (BeamHookInter hook,
                                 StemInter stem)
    {
        return Math.max(
                getExtension(
                        hook,
                        stem,
                        Picture.SourceKey.NO_STAFF,
                        constants.minExtensionInk.getValue()),
                getExtension(
                        hook,
                        stem,
                        Picture.SourceKey.BINARY,
                        constants.minExtensionStaffInk.getValue()));
    }

    //--------------//
    // getExtension //
    //--------------//
    /**
     * Measure the ink which prolongs a hook past its free end, in a given picture.
     *
     * @param hook   the hook
     * @param stem   the stem of the hook
     * @param key    the picture to use
     * @param minInk minimum part of the hook height filled with ink
     * @return the ratio of abscissae with enough ink
     */
    private double getExtension (BeamHookInter hook,
                                 StemInter stem,
                                 Picture.SourceKey key,
                                 double minInk)
    {
        final ByteProcessor ink = system.getSheet().getPicture().getSource(key);
        final Line2D median = hook.getMedian();
        final int dir = getSide(hook, stem);
        final double xEnd = (dir > 0) ? median.getX2() : median.getX1();
        final int length = Math.max(1, scale.toPixels(constants.extensionLength));
        final double half = hook.getHeight() / 2;
        int count = 0;

        for (int i = 2; i < (length + 2); i++) {
            final int x = (int) Math.rint(xEnd + (dir * i));
            final double y = LineUtil.yAtX(median, x);
            final int y1 = (int) Math.rint(y - half);
            final int y2 = (int) Math.rint(y + half);
            int black = 0;

            for (int iy = y1; iy <= y2; iy++) {
                if (isInk(ink, x, iy)) {
                    black++;
                }
            }

            if (black >= (minInk * (y2 - y1 + 1))) {
                count++;
            }
        }

        return (double) count / length;
    }

    //------------//
    // hasBeamInk //
    //------------//
    /**
     * Tell whether there is, next to the stem and one step away from the hook, some ink as thick as
     * a beam.
     *
     * @param hook the hook
     * @param stem the stem of the hook
     * @param dir  vertical direction from the heads to the end of the stem
     * @return true if so
     */
    private boolean hasBeamInk (BeamHookInter hook,
                                StemInter stem,
                                int dir)
    {
        final ByteProcessor ink = system.getSheet().getPicture().getSource(
                Picture.SourceKey.BINARY);
        final Line2D median = hook.getMedian();
        final int side = getSide(hook, stem);
        final double xStem = LineUtil.xAtY(stem.getMedian(), getY(hook, stem));
        final int dx1 = scale.toPixels(constants.minInkDx);
        final int dx2 = scale.toPixels(constants.maxInkDx);
        final double offset = (hook.getHeight() / 2) + scale.toPixelsDouble(constants.hookMargin);
        final double minThickness = scale.toPixelsDouble(constants.minThickness);
        final double maxThickness = scale.toPixelsDouble(constants.maxThickness);
        final double maxDist = scale.toPixelsDouble(constants.maxInkStep);
        int count = 0;

        for (int dx = dx1; dx <= dx2; dx++) {
            final int x = (int) Math.rint(xStem + (side * dx));
            final double y0 = LineUtil.yAtX(median, x);
            int run = 0;

            // Look for the first run as thick as a beam
            for (double d = offset; (d - (run / 2.0)) <= maxDist; d++) {
                if (isInk(ink, x, (int) Math.rint(y0 + (dir * d)))) {
                    run++;
                } else {
                    if ((run >= minThickness) && (run <= maxThickness)) {
                        count++;

                        break;
                    }

                    run = 0;
                }
            }
        }

        return count >= (constants.minInkRatio.getValue() * (dx2 - dx1 + 1));
    }

    //---------//
    // getSide //
    //---------//
    /**
     * Report on which side of the stem the hook is.
     *
     * @return 1 for right, -1 for left
     */
    private static int getSide (BeamHookInter hook,
                                StemInter stem)
    {
        final Line2D median = hook.getMedian();
        final double xStem = LineUtil.xAtY(stem.getMedian(), getY(hook, stem));

        return (((median.getX1() + median.getX2()) / 2) > xStem) ? 1 : -1;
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

    //~ Inner Classes ------------------------------------------------------------------------------

    //-----------//
    // Constants //
    //-----------//
    private static class Constants
            extends ConstantSet
    {
        private final Scale.Fraction minStep = new Scale.Fraction(
                0.2,
                "Minimum vertical distance between two beams of a stack");

        private final Scale.Fraction maxStep = new Scale.Fraction(
                1.22,
                "Maximum vertical distance between a hook and the next beam");

        private final Scale.Fraction maxGap = new Scale.Fraction(
                0.57,
                "Maximum white gap between a hook and the next beam");

        private final Scale.Fraction maxOuterLength = new Scale.Fraction(
                1.45,
                "Maximum length of a false hook beyond the beams of its stem");

        private final Scale.Fraction extensionLength = new Scale.Fraction(
                0.5,
                "Length checked past the free end of a hook");

        private final Constant.Ratio minExtension = new Constant.Ratio(
                0.5,
                "Minimum ratio of ink past the free end, for a part of a longer beam");

        private final Constant.Ratio minExtensionInk = new Constant.Ratio(
                0.33,
                "Minimum part of the hook height filled past its free end, without staff lines");

        private final Constant.Ratio minExtensionStaffInk = new Constant.Ratio(
                0.5,
                "Minimum part of the hook height filled past its free end, with staff lines");

        private final Scale.Fraction minInkDx = new Scale.Fraction(
                0.15,
                "Minimum distance from the stem when looking for a missed beam");

        private final Scale.Fraction maxInkDx = new Scale.Fraction(
                0.65,
                "Maximum distance from the stem when looking for a missed beam");

        private final Scale.Fraction hookMargin = new Scale.Fraction(
                0.12,
                "Vertical margin around a hook when looking for a missed beam");

        private final Scale.Fraction maxInkStep = new Scale.Fraction(
                1.1,
                "Maximum vertical distance between a hook and a missed beam");

        private final Scale.Fraction minThickness = new Scale.Fraction(
                0.28,
                "Minimum thickness of a missed beam");

        private final Scale.Fraction maxThickness = new Scale.Fraction(
                0.95,
                "Maximum thickness of a missed beam");

        private final Constant.Ratio minInkRatio = new Constant.Ratio(
                0.4,
                "Minimum ratio of abscissae with the ink of a missed beam");
    }
}
