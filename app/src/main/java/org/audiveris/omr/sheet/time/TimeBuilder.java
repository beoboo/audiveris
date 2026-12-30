//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                      T i m e B u i l d e r                                     //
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

import org.audiveris.omr.constant.Constant;
import org.audiveris.omr.constant.ConstantSet;
import org.audiveris.omr.glyph.GlyphIndex;
import org.audiveris.omr.glyph.Shape;
import org.audiveris.omr.glyph.ShapeSet;
import org.audiveris.omr.score.TimeRational;
import org.audiveris.omr.sheet.Scale;
import org.audiveris.omr.sheet.Scale.InterlineScale;
import org.audiveris.omr.sheet.Staff;
import org.audiveris.omr.sheet.SystemInfo;
import org.audiveris.omr.sig.SIGraph;
import org.audiveris.omr.sig.inter.AbstractTimeInter;
import org.audiveris.omr.sig.inter.Inter;
import org.audiveris.omr.sig.inter.InterEnsemble;
import org.audiveris.omr.sig.inter.TimeNumberInter;
import org.audiveris.omr.sig.inter.TimePairInter;
import org.audiveris.omr.sig.relation.Exclusion;
import org.audiveris.omr.sig.relation.TimeTopBottomRelation;
import org.audiveris.omr.util.Navigable;
import org.audiveris.omr.util.VerticalSide;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Iterator;
import java.util.List;

/**
 * Class <code>TimeBuilder</code> is the abstract basis for handling a time signature (such
 * as 4/4 or C) from a staff.
 * <p>
 * Subclass {@link HeaderTimeBuilder} is used at the beginning of a staff (in staff header) while
 * subclass {@link BasicTimeBuilder} is used farther down the staff.
 * <p>
 * <img src="doc-files/TimeBuilder.png" alt="TimeBuilder UML">
 *
 * @author Hervé Bitteur
 */
public abstract class TimeBuilder
{
    //~ Static fields/initializers -----------------------------------------------------------------

    private static final Constants constants = new Constants();

    private static final Logger logger = LoggerFactory.getLogger(TimeBuilder.class);

    /** Possible shapes for whole time signatures. */
    protected static final EnumSet<Shape> wholeShapes = ShapeSet.WholeTimes;

    /** Possible shapes for top or bottom half of time signatures. */
    protected static final EnumSet<Shape> halfShapes = EnumSet.copyOf(ShapeSet.PartialTimes);

    //~ Instance fields ----------------------------------------------------------------------------

    /** Dedicated staff to analyze. */
    protected final Staff staff;

    /** The column manager. */
    protected final TimeColumn column;

    /** The containing system. */
    @Navigable(false)
    protected final SystemInfo system;

    /** The related SIG. */
    protected final SIGraph sig;

    /** Related scale. */
    protected final Scale scale;

    /** Scale-dependent parameters. */
    protected final Parameters params;

    /** whole candidates. (common or cut or combo like 6/8 ...) */
    protected final List<Inter> wholes = new ArrayList<>();

    /** Top half candidates. (6/ ...) */
    protected final List<Inter> nums = new ArrayList<>();

    /** Bottom half candidates. (/8 ...) */
    protected final List<Inter> dens = new ArrayList<>();

    /** The time inter instance chosen for the staff. */
    protected AbstractTimeInter timeInter;

    //~ Constructors -------------------------------------------------------------------------------

    /**
     * Creates a new <code>TimeBuilder</code> object.
     *
     * @param staff  the underlying staff
     * @param column the column manager
     */
    public TimeBuilder (Staff staff,
                        TimeColumn column)
    {
        this.staff = staff;
        this.column = column;

        system = staff.getSystem();
        sig = system.getSig();
        scale = system.getSheet().getScale();

        params = new Parameters(scale, staff.getSpecificInterline());
    }

    //~ Methods ------------------------------------------------------------------------------------

    /**
     * This is called when we discover that a candidate is wrong,
     * so that all related data inserted in sig is removed.
     */
    public abstract void cleanup ();

    //---------------//
    // createTimeSig //
    //---------------//
    /**
     * Actually assign the time signature to the staff.
     *
     * @param bestTimeInter the time inter instance for this staff
     */
    protected void createTimeSig (AbstractTimeInter bestTimeInter)
    {
        timeInter = bestTimeInter;

        if (bestTimeInter != null) {
            bestTimeInter.setStaff(staff);

            final GlyphIndex index = system.getSheet().getGlyphIndex();

            if (bestTimeInter instanceof TimePairInter) {
                TimePairInter pair = (TimePairInter) bestTimeInter;

                for (Inter inter : pair.getMembers()) {
                    if (inter.getGlyph() != null) {
                        inter.setGlyph(index.registerOriginal(inter.getGlyph()));
                    }
                }
            } else {
                if (bestTimeInter.getGlyph() != null) {
                    bestTimeInter.setGlyph(index.registerOriginal(bestTimeInter.getGlyph()));
                }
            }
        }
    }

    /**
     * Discard all inters that do not pertain to precise chosen timeInter instance.
     */
    protected void discardOthers ()
    {
        // Chosen timeInter is either a TimePairInter (gathering two separate number inters) or
        // a single whole inter (TimeWholeInter or TimeCustomInter)
        if (timeInter instanceof TimePairInter) {
            final TimePairInter chosenPair = (TimePairInter) timeInter;

            // Discard all wholes
            for (Inter inter : wholes) {
                inter.remove();
            }

            // Check numbers
            for (VerticalSide side : VerticalSide.values()) {
                final List<Inter> members = (side == VerticalSide.TOP) ? nums : dens;
                final TimeNumberInter chosenNumber = chosenPair.getMember(side);

                for (Inter inter : members) {
                    if (inter != chosenNumber) {
                        // Remove the pair this number is part of, if any
                        for (Inter ensemble : inter.getAllEnsembles()) {
                            if (inter instanceof TimePairInter) {
                                ensemble.remove();
                            }
                        }

                        // Remove this member as well (if not yet done)
                        inter.remove();
                    }
                }
            }
        } else {
            // Check wholes
            for (Inter inter : wholes) {
                if (inter != timeInter) {
                    inter.remove();
                }
            }

            // Discard all numbers
            for (List<Inter> members : Arrays.asList(nums, dens)) {
                for (Inter inter : members) {
                    inter.remove();
                }
            }
        }
    }

    //------------------//
    // filterCandidates //
    //------------------//
    /**
     * Filter the candidates found for this staff.
     * <p>
     * Some basic tests are run at staff level to purge candidates
     * (every 'num' item must have a compatible 'den' item and vice versa).
     *
     * @return true if success, false otherwise (when no suitable candidate at all has been left)
     */
    protected boolean filterCandidates ()
    {
        // Establish all possible num/den pairs
        for (Inter topInter : nums) {
            TimeNumberInter top = (TimeNumberInter) topInter;
            final int topX = top.getCenter().x;

            for (Inter bottomInter : dens) {
                TimeNumberInter bottom = (TimeNumberInter) bottomInter;

                // Make sure top & bottom are abscissa-wise compatible
                int dx = bottom.getCenter().x - topX;

                if (Math.abs(dx) <= params.maxHalvesDx) {
                    // Restrict num/den pairs to supported combinations
                    TimeRational nd = new TimeRational(top.getValue(), bottom.getValue());

                    if (isSupported(nd, top, bottom)) {
                        // Halves support each other
                        sig.addEdge(top, bottom, new TimeTopBottomRelation());
                    } else {
                        sig.insertExclusion(top, bottom, Exclusion.ExclusionCause.INCOMPATIBLE);
                    }
                }
            }
        }

        // Make sure each half has a compatible partnering half
        for (List<Inter> list : Arrays.asList(nums, dens)) {
            for (Iterator<Inter> it = list.iterator(); it.hasNext();) {
                Inter inter = it.next();

                if (!sig.hasRelation(inter, TimeTopBottomRelation.class)) {
                    inter.remove();
                    it.remove();
                }
            }
        }

        // Compute contextual grades of nums & dens
        for (List<Inter> list : Arrays.asList(nums, dens)) {
            for (Inter inter : list) {
                sig.computeContextualGrade(inter);
            }
        }

        // Conflicts with existing inters?
        final List<Inter> all = new ArrayList<>();
        all.addAll(wholes);
        all.addAll(nums);
        all.addAll(dens);
        settleConflicts(all);
        wholes.retainAll(all);
        nums.retainAll(all);
        dens.retainAll(all);

        return !wholes.isEmpty() || !nums.isEmpty();
    }

    /**
     * Retrieve all acceptable candidates (whole or half) for this staff.
     * <p>
     * All candidates are stored as Inter instances in system sig, and in dedicated builder lists
     * (wholes, nums or dens).
     */
    protected abstract void findCandidates ();

    //--------------//
    // getTimeInter //
    //--------------//
    /**
     * Report the time sig instance, if any, for the staff.
     *
     * @return the timeInter or null
     */
    public AbstractTimeInter getTimeInter ()
    {
        return timeInter;
    }

    //---------//
    // canVeto // Copied from PR #1013 of manolo
    //---------//
    /**
     * Report whether an overlapping neighbor is entitled to discard a time candidate.
     *
     * @param neighbor the overlapping inter
     * @return true if the neighbor may win over the time candidate
     */
    protected boolean canVeto (Inter neighbor)
    {
        return true;
    }

    //-------------//
    // isSupported //
    //-------------//
    /**
     * Report whether the provided time value can be built.
     *
     * @param value  the time value, made of a top and a bottom number
     * @param top    the top number
     * @param bottom the bottom number
     * @return true if so
     */
    protected boolean isSupported (TimeRational value,
                                   TimeNumberInter top,
                                   TimeNumberInter bottom)
    {
        return AbstractTimeInter.isSupported(value);
    }

    //-----------------//
    // settleConflicts //
    //-----------------//
    /**
     * Resolve conflicts with other inters.
     *
     * @param times time (whole or part) candidates
     */
    private void settleConflicts (List<Inter> times)
    {
        TimeLoop:
        for (Iterator<Inter> itt = times.iterator(); itt.hasNext();) {
            final Inter time = itt.next();
            final double timeGrade = time.getGrade();
            final Rectangle box = time.getBounds();
            final List<Inter> neighbors = sig.inters(
                    (inter) -> inter.getBounds().intersects(box)
                            && !(inter instanceof InterEnsemble));
            neighbors.removeAll(times);

            for (Iterator<Inter> itn = neighbors.iterator(); itn.hasNext();) {
                final Inter neighbor = itn.next();

                if (neighbor.overlaps(time)) {
                    if (!canVeto(neighbor)) {
                        itn.remove();
                    } else if (neighbor.getGrade() <= timeGrade) {
                        if (neighbor.isVip()) {
                            logger.info("VIP Deleting {} overlapping {}", neighbor, time);
                        }
                        neighbor.remove();
                        itn.remove();
                    } else {
                        if (time.isVip()) {
                            logger.info("VIP Deleting {} overlapping {}", time, neighbor);
                        }
                        time.remove();
                        itt.remove();
                        continue TimeLoop;
                    }
                }
            }
        }
    }

    //----------//
    // toString //
    //----------//
    @Override
    public String toString ()
    {
        return getClass().getSimpleName() + "#" + staff.getId();
    }

    //~ Inner Classes ------------------------------------------------------------------------------

    //-----------//
    // Constants //
    //-----------//
    private static class Constants
            extends ConstantSet
    {
        private final Constant.Integer maxEvalRank = new Constant.Integer(
                "none",
                3,
                "Maximum acceptable rank in time evaluation");

        private final Scale.Fraction roiWidth = new Scale.Fraction(
                4.0,
                "Width of region of interest for time signature");

        private final Scale.Fraction wideRoiWidth = new Scale.Fraction(
                5.5,
                "Width of region of interest for a wide time signature, such as 12/8");

        private final Scale.Fraction farRoiWidth = new Scale.Fraction(
                14.0,
                "Width of region of interest for a time signature far from what precedes it");

        private final Scale.Fraction yMargin = new Scale.Fraction(
                0.10,
                "Vertical white margin on raw rectangle");

        private final Scale.Fraction minTimeWidth = new Scale.Fraction(
                1.0,
                "Minimum width for a time signature");

        private final Scale.Fraction maxTimeWidth = new Scale.Fraction(
                2.0,
                "Maximum width for a time signature");

        private final Scale.Fraction minDigitWidth = new Scale.Fraction(
                1.1,
                "Minimum width for a time digit");

        private final Scale.Fraction maxPlainStart = new Scale.Fraction(
                1.5,
                "Maximum space before a time signature on a line with no clef and no key");

        private final Scale.Fraction maxHalvesDx = new Scale.Fraction(
                1,
                "Maximum abscissa shift between top & bottom halves of a time signature");

        private final Scale.Fraction maxOneGap = new Scale.Fraction(
                0.75,
                "Maximum abscissa gap between both digits of numbers 12 and 16");

        private final Scale.Fraction maxOneOverlap = new Scale.Fraction(
                0.25,
                "Maximum abscissa overlap between both digits of numbers 12 and 16");

        private final Scale.Fraction maxTwoShift = new Scale.Fraction(
                0.35,
                "Maximum space between the start of a time signature and its top digit 2 or 3");

        private final Scale.AreaFraction minPartWeight = new Scale.AreaFraction(
                0.01,
                "Minimum weight for a glyph part");

        private final Scale.Fraction maxPartGap = new Scale.Fraction(
                1.0,
                "Maximum distance between two glyph parts of a single time symbol");

        private final Scale.AreaFraction minWholeTimeWeight = new Scale.AreaFraction(
                1.0,
                "Minimum weight for a whole time signature");

        private final Scale.AreaFraction minHalfTimeWeight = new Scale.AreaFraction(
                0.75,
                "Minimum weight for a half time signature");

        private final Scale.Fraction maxSpaceCumul = new Scale.Fraction(
                0.4,
                "Maximum cumul value in space");

        private final Scale.Fraction maxTrimCumul = new Scale.Fraction(
                0.15,
                "Maximum cumul value in a side column to be trimmed");

        // Beware: A too small value might miss the whole time-sig
        private final Scale.Fraction maxFirstSpaceWidth = new Scale.Fraction(
                2.5,
                "Maximum initial space before time signature");

        private final Scale.Fraction maxFarSpaceWidth = new Scale.Fraction(
                3.7,
                "Maximum initial space before a time signature that is well read");

        private final Scale.Fraction minFarStopWidth = new Scale.Fraction(
                0.5,
                "Minimum space after such a time signature");

        private final Scale.Fraction maxFarWidth = new Scale.Fraction(
                2.3,
                "Maximum width of the ink of such a time signature");

        // Beware: A too small value might miss some time-sig items
        private final Scale.Fraction maxInnerSpace = new Scale.Fraction(
                0.5,
                "Maximum inner space within time signature");

        private final Scale.Fraction minWholeStraddle = new Scale.Fraction(
                0.5,
                "Minimum extension on both sides of staff middle line to rule out a half digit");
    }

    //------------//
    // Parameters //
    //------------//
    /**
     * Some parameters depend on global sheet scale but some depend on staff specific
     * scale when the sheet contains staves on different sizes (small and large).
     */
    protected static class Parameters
    {
        final int maxEvalRank;

        // Sheet scale dependent
        //----------------------
        //
        final int roiWidth;

        final int wideRoiWidth;

        final int farRoiWidth;

        final int maxFirstSpaceWidth;

        final int maxFarSpaceWidth;

        final int maxInnerSpace;

        // Staff scale dependent
        //----------------------
        //
        final int yMargin;

        final int minTimeWidth;

        final int maxTimeWidth;

        final int maxFarWidth;

        final int minFarStopWidth;

        final int minDigitWidth;

        final int maxPlainStart;

        final int maxHalvesDx;

        final int maxOneGap;

        final int maxOneOverlap;

        final int maxTwoShift;

        final int minPartWeight;

        final double maxPartGap;

        final int minWholeTimeWeight;

        final int minHalfTimeWeight;

        final int maxSpaceCumul;

        final int maxTrimCumul;

        /** Minimum extension on each side of staff middle line, as an interline fraction. */
        final double minWholeStraddle;

        /**
         * @param scale
         * @param staffSpecific
         */
        Parameters (Scale scale,
                    int staffSpecific)
        {
            maxEvalRank = constants.maxEvalRank.getValue();
            minWholeStraddle = constants.minWholeStraddle.getValue();

            {
                // Use sheet large interline scale
                final InterlineScale large = scale.getInterlineScale();
                roiWidth = large.toPixels(constants.roiWidth);
                wideRoiWidth = large.toPixels(constants.wideRoiWidth);
                farRoiWidth = large.toPixels(constants.farRoiWidth);
                maxFirstSpaceWidth = large.toPixels(constants.maxFirstSpaceWidth);
                maxFarSpaceWidth = large.toPixels(constants.maxFarSpaceWidth);
                maxInnerSpace = large.toPixels(constants.maxInnerSpace);
            }

            {
                // Use staff specific interline value
                final InterlineScale specific = scale.getInterlineScale(staffSpecific);
                yMargin = specific.toPixels(constants.yMargin);
                minTimeWidth = specific.toPixels(constants.minTimeWidth);
                maxTimeWidth = specific.toPixels(constants.maxTimeWidth);
                maxFarWidth = specific.toPixels(constants.maxFarWidth);
                minFarStopWidth = specific.toPixels(constants.minFarStopWidth);
                minDigitWidth = specific.toPixels(constants.minDigitWidth);
                maxPlainStart = specific.toPixels(constants.maxPlainStart);
                maxHalvesDx = specific.toPixels(constants.maxHalvesDx);
                maxOneGap = specific.toPixels(constants.maxOneGap);
                maxOneOverlap = specific.toPixels(constants.maxOneOverlap);
                maxTwoShift = specific.toPixels(constants.maxTwoShift);
                minPartWeight = specific.toPixels(constants.minPartWeight);
                maxPartGap = specific.toPixels(constants.maxPartGap);
                minWholeTimeWeight = specific.toPixels(constants.minWholeTimeWeight);
                minHalfTimeWeight = specific.toPixels(constants.minHalfTimeWeight);
                maxSpaceCumul = specific.toPixels(constants.maxSpaceCumul);
                maxTrimCumul = specific.toPixels(constants.maxTrimCumul);
            }
        }
    }

    //~ Enumerations -------------------------------------------------------------------------------

    /**
     * The different parts of a time signature.
     */
    public static enum TimeKind
    {
        /** Whole signature (common or cut or combo). */
        WHOLE,
        /** Upper half (numerator number). */
        NUM,
        /** Lower half (denominator number). */
        DEN;
    }
}
