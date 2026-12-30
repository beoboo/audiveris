//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                   E n d i n g s B u i l d e r                                  //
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
package org.audiveris.omr.sheet.curve;

import org.audiveris.omr.constant.Constant;
import org.audiveris.omr.constant.ConstantSet;
import org.audiveris.omr.glyph.Glyph;
import org.audiveris.omr.glyph.GlyphFactory;
import org.audiveris.omr.glyph.dynamic.Filament;
import org.audiveris.omr.math.LineUtil;
import org.audiveris.omr.math.PointUtil;
import org.audiveris.omr.run.Orientation;
import org.audiveris.omr.run.Run;
import org.audiveris.omr.run.RunTable;
import org.audiveris.omr.sheet.Picture;
import org.audiveris.omr.sheet.Profiles;
import org.audiveris.omr.sheet.Scale;
import org.audiveris.omr.sheet.Staff;
import org.audiveris.omr.sheet.SystemInfo;
import org.audiveris.omr.sheet.rhythm.Measure;
import org.audiveris.omr.sig.GradeImpacts;
import org.audiveris.omr.sig.SIGraph;
import org.audiveris.omr.sig.inter.BarlineInter;
import org.audiveris.omr.sig.inter.EndingInter;
import org.audiveris.omr.sig.inter.Inter;
import org.audiveris.omr.sig.inter.Inters;
import org.audiveris.omr.sig.inter.SegmentInter;
import org.audiveris.omr.sig.inter.SentenceInter;
import org.audiveris.omr.sig.inter.StaffBarlineInter;
import org.audiveris.omr.sig.relation.EndingBarRelation;
import org.audiveris.omr.sig.relation.Link;
import org.audiveris.omr.sig.relation.NoExclusion;
import org.audiveris.omr.text.TextRole;
import org.audiveris.omr.util.HorizontalSide;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.Point;
import java.awt.Rectangle;
import java.awt.geom.Line2D;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Class <code>EndingsBuilder</code> retrieves the endings out of segments found in sheet
 * skeleton.
 *
 * @author Hervé Bitteur
 */
public class EndingsBuilder
        extends LeggedIntersBuilder
{
    //~ Static fields/initializers -----------------------------------------------------------------

    private static final Constants constants = new Constants();

    private static final Logger logger = LoggerFactory.getLogger(EndingsBuilder.class);

    /**
     * One digit or several, each perhaps followed by a dot.
     * Two digits in a row would be a bar number.
     */
    private static final Pattern ENDING_NUMBER = Pattern.compile(
            "[1-9](\\.[ ,\\-\u2013&]*[1-9]|[ ,\\-\u2013&]+[1-9])*\\.?");

    //~ Instance fields ----------------------------------------------------------------------------

    /** Scale-dependent parameters. */
    private final Parameters params;

    //~ Constructors -------------------------------------------------------------------------------

    /**
     * Creates a new EndingsBuilder object.
     *
     * @param curves curves environment
     */
    public EndingsBuilder (Curves curves)
    {
        super(curves);

        params = new Parameters(sheet.getScale());
    }

    //~ Methods ------------------------------------------------------------------------------------

    //--------------//
    // buildEndings //
    //--------------//
    /**
     * Retrieve the endings among the sheet segment curves.
     * <p>
     * Each side is related to a distinct barline.
     */
    public void buildEndings ()
    {
        curves.getSegments().forEach(segment -> processSegment(segment));
    }

    //------------//
    // buildGlyph //
    //------------//
    /**
     * Build the underlying glyph for the ending defined by segment and legs.
     *
     * @param segment  ending horizontal segment
     * @param leftLeg  left vertical filament, perhaps null
     * @param rightLeg right vertical filament, perhaps null
     * @return the glyph built
     */
    private Glyph buildGlyph (Glyph baseGlyph,
                              Filament leftLeg,
                              Filament rightLeg)
    {
        final List<Glyph> parts = new ArrayList<>(3);
        parts.add(baseGlyph);

        if (leftLeg != null) {
            parts.add(leftLeg.toGlyph(null));
        }

        if (rightLeg != null) {
            parts.add(rightLeg.toGlyph(null));
        }

        return sheet.getGlyphIndex().registerOriginal(GlyphFactory.buildGlyph(parts));
    }

    //-------------//
    // createInter //
    //-------------//
    private EndingInter createInter (Staff staff,
                                     boolean split,
                                     SegmentInter segment,
                                     Line2D line,
                                     Filament leftLeg,
                                     Filament rightLeg,
                                     GradeImpacts impacts)
    {
        // Create ending inter
        final Line2D leftLine = (leftLeg == null) ? null
                : new Line2D.Double(leftLeg.getStartPoint(), leftLeg.getStopPoint());
        final Line2D rightLine = (rightLeg == null) ? null
                : new Line2D.Double(rightLeg.getStartPoint(), rightLeg.getStopPoint());
        final EndingInter endingInter = new EndingInter(
                line,
                leftLine,
                rightLine,
                line.getBounds(),
                impacts);
        endingInter.setStaff(staff);

        // Underlying glyph
        final Glyph lineGlyph = split ? subGlyph(segment, line) : segment.getGlyph();
        endingInter.setGlyph(buildGlyph(lineGlyph, leftLeg, rightLeg));

        final SIGraph sig = staff.getSystem().getSig();
        sig.addVertex(endingInter);

        // Ending text?
        grabSentences(endingInter);

        return endingInter;
    }

    //--------------//
    // createInters //
    //--------------//
    /**
     * Try to create ending inter(s) from the provided segment, but with yet no link
     * attempt for left or right barline.
     * <p>
     * Each ending is created perhaps with left leg and perhaps with right leg.
     * Sentence number is searched for also.
     *
     * @param segment the horizontal segment
     * @param system  the containing system
     * @return null or the list of created ending inters inserted to SIG,
     *         with sentence link if possible
     */
    private List<EndingInter> createInters (SegmentInter segment,
                                            SystemInfo system)
    {
        final SegmentInfo seg = segment.getInfo();

        // Length
        final double length = seg.getXLength();
        if (length < params.minLengthLow) {
            return null;
        }

        final Point leftEnd = seg.getEnd(true);
        final Point rightEnd = seg.getEnd(false);

        // Slope
        final Line2D line = new Line2D.Double(leftEnd, rightEnd);
        final double slope = Math.abs(LineUtil.getSlope(line) - sheet.getSkew().getSlope());

        if (slope > params.maxSlope) {
            return null;
        }

        // Consider the staff just below the segment
        final Staff staff = system.getStaffAtOrBelow(leftEnd);

        if (staff == null) {
            return null;
        }

        // Check minimum vertical gap with staff below
        // (this is relaxed, further down, if a leg prolongs a barline of the staff)
        final Point center = segment.getCenter();
        final double yGap = staff.distanceTo(center);

        if (yGap < params.minGapFromStaffLow) {
            // Whatever its legs, a line that close is no ending (it can be a line of the staff
            // itself, when the staff lines were not all recognized)
            logger.debug("Ending {} much too close to staff#{}", segment, staff.getId());

            return null;
        }

        final boolean closeToStaff = yGap < params.minGapFromStaff;

        // Check with related measure length
        final Measure measure = staff.getPart().getMeasureAt(center, staff);

        if (measure == null) {
            return null;
        }

        // Accept a lower ratio for first measure in system (due to room for clef + key? + time?)
        final Constant.Ratio minRatio = (measure.getStack() == system.getFirstStack())
                ? constants.minFirstMeasureRatio
                : constants.minMeasureRatio;

        // (this is waived, further down, for a bracket with a left leg and its number)
        final boolean shortForMeasure = length < (measure.getWidth() * minRatio.getValue());

        final GradeImpacts segImp = segment.getImpacts();
        final double straight = segImp.getGrade() / segImp.getIntrinsicRatio();
        final GradeImpacts impacts = new EndingInter.Impacts(
                straight,
                1 - (slope / params.maxSlope),
                (length - params.minLengthLow) / (params.minLengthHigh - params.minLengthLow));

        if (impacts.getGrade() < EndingInter.getMinGrade()) {
            return null;
        }

        // Left leg (optional)
        final Point leftPt = seg.getEnd(true);
        final int leftStaffY = staff.getFirstLine().yAt(leftPt.x);
        final Filament leftLeg = lookupEndLeg(seg, leftPt, leftStaffY, system);

        // Right leg (optional)
        final Point rightPt = seg.getEnd(false);
        final int rightStaffY = staff.getFirstLine().yAt(rightPt.x);
        final Filament rightLeg = lookupEndLeg(seg, rightPt, rightStaffY, system);

        // A bracket with a left leg and its number is an ending, whatever its length and height
        final boolean hasNumber = hasNumber(line, leftStaffY, system);
        final boolean numbered = (leftLeg != null) && hasNumber;

        // An ending starts with a leg or a number, unless it continues one of the previous system.
        // Otherwise, this is a flat slur, a dashed line, a pedal line...
        if ((leftLeg == null) && !hasNumber && ((rightLeg == null) || (measure.getStack() != system
                .getFirstStack()))) {
            logger.debug("Ending {} without start", segment);

            return null;
        }

        if (shortForMeasure && !numbered) {
            logger.debug("Ending {} too short compared with related {}", segment, measure);

            return null;
        }

        if (closeToStaff && !numbered && !prolongsBarline(leftLeg, staff) && !prolongsBarline(
                rightLeg,
                staff)) {
            logger.debug("Ending {} too close to staff#{}", segment, staff.getId());

            return null;
        }

        if (closesBox(seg, leftLeg, rightLeg, leftStaffY, system)) {
            logger.debug("Ending {} is a side of a box", segment);

            return null;
        }

        // Middle legs if any (each would split segment line into separate endings)
        final List<Filament> middleLegs = getMiddleLegs(segment, staff);

        if (middleLegs.isEmpty()) {
            final EndingInter endingInter = createInter(
                    staff,
                    false,
                    segment,
                    line,
                    leftLeg,
                    rightLeg,
                    impacts);
            return Arrays.asList(endingInter);
        } else {
            final SIGraph sig = staff.getSystem().getSig();
            final List<EndingInter> created = new ArrayList<>();
            Point2D lastPoint = leftEnd;
            Filament lastLeg = leftLeg;
            Inter lastCreated = null;

            for (Filament midLeg : middleLegs) {
                // Define an ending from lastPoint to midLeg
                final Line2D l = new Line2D.Double(lastPoint, midLeg.getStartPoint());
                final EndingInter ending = createInter(
                        staff,
                        true,
                        segment,
                        l,
                        lastLeg,
                        midLeg,
                        impacts);
                created.add(ending);

                lastPoint = midLeg.getStartPoint();
                lastLeg = midLeg;

                if (lastCreated != null)
                    sig.addEdge(lastCreated, ending, new NoExclusion());

                lastCreated = ending;
            }

            // Terminating one
            final Line2D l = new Line2D.Double(lastPoint, rightEnd);
            final EndingInter ending = createInter(
                    staff,
                    true,
                    segment,
                    l,
                    lastLeg,
                    rightLeg,
                    impacts);
            created.add(ending);
            if (lastCreated != null)
                sig.addEdge(lastCreated, ending, new NoExclusion());

            return created;
        }
    }

    //-----------//
    // closesBox //
    //-----------//
    /**
     * Report whether the segment is a side of a box rather than the line of an ending.
     * <p>
     * An ending is open at the bottom. A box drawn around a label is closed: the legs of its top
     * edge are joined by another horizontal, and its bottom edge has sides rising from both ends.
     *
     * @param seg      the horizontal segment
     * @param leftLeg  left leg, perhaps null
     * @param rightLeg right leg, perhaps null
     * @param staffY   ordinate of the staff top line below the segment
     * @param system   related system
     * @return true for a side of a box
     */
    private boolean closesBox (SegmentInfo seg,
                               Filament leftLeg,
                               Filament rightLeg,
                               int staffY,
                               SystemInfo system)
    {
        if ((leftLeg != null) && (rightLeg != null)) {
            final Point p1 = PointUtil.rounded(leftLeg.getStopPoint());
            final Point p2 = PointUtil.rounded(rightLeg.getStopPoint());
            final CurveGap gap = CurveGap.create(p1, p2);
            gap.computeVector(sheet.getPicture().getSource(Picture.SourceKey.BINARY));

            if (gap.getLargestGap() <= params.maxBoxGap) {
                return true;
            }
        }

        // The sides of a box may rise as high as the legs of an ending may drop
        final Point leftPt = seg.getEnd(true);
        final Point rightPt = seg.getEnd(false);
        final int reach = staffY - leftPt.y;

        return (lookupRisingLeg(leftPt, leftPt.y - reach, system) != null)
                && (lookupRisingLeg(rightPt, rightPt.y - reach, system) != null);
    }

    //---------------//
    // getMiddleBars //
    //---------------//
    /**
     * Report the abscissa-ordered sequence of StaffBarlineInter located within segment.
     *
     * @param segment the candidate segment
     * @param staff   the related staff
     * @return the list of middle bars, perhaps empty
     */
    private List<StaffBarlineInter> getMiddleBars (SegmentInter segment,
                                                   Staff staff)
    {
        final List<StaffBarlineInter> found = new ArrayList<>();
        final SegmentInfo seg = segment.getInfo();
        final Point leftEnd = seg.getEnd(true);
        final Point rightEnd = seg.getEnd(false);
        final SystemInfo system = staff.getSystem();
        final List<Inter> systemBars = system.getSig().inters(StaffBarlineInter.class);

        for (Inter ib : systemBars) {
            final StaffBarlineInter sBar = (StaffBarlineInter) ib;
            final Point2D center = sBar.getReferenceCenter();

            if ((center.getX() > leftEnd.x + params.maxBarShift) && (center.getX() < rightEnd.x
                    - params.maxBarShift)) {
                found.add(sBar);
            }
        }

        Collections.sort(found, Inters.byCenterAbscissa);

        return found;
    }

    //---------------//
    // getMiddleLegs //
    //---------------//
    private List<Filament> getMiddleLegs (SegmentInter segment,
                                          Staff staff)
    {
        final List<Filament> found = new ArrayList<>();
        final SegmentInfo seg = segment.getInfo();
        final Point leftEnd = seg.getEnd(true);
        final Point rightEnd = seg.getEnd(false);

        for (StaffBarlineInter sBar : getMiddleBars(segment, staff)) {
            final Point center = PointUtil.rounded(sBar.getReferenceCenter());
            final double ratio = (center.x - leftEnd.x) / (double) (rightEnd.x - leftEnd.x);
            final Point segPt = new Point(
                    center.x,
                    (int) Math.rint(leftEnd.y + ratio * (rightEnd.y - leftEnd.y)));

            final int staffY = staff.getFirstLine().yAt(center.x);
            final Filament leg = lookupLeg(seg, segPt, staffY, staff.getSystem());

            if (leg != null)
                found.add(leg);
        }

        return found;

    }
    //~ Inner Classes ------------------------------------------------------------------------------

    //---------------//
    // grabSentences //
    //---------------//
    /**
     * Try to retrieve the sentence(s) that should lie in left corner of provided ending.
     *
     * @param ending provided ending
     */
    private void grabSentences (EndingInter ending)
    {
        for (Link link : ending.lookupSentenceLinks()) {
            final SentenceInter sentence = (SentenceInter) link.partner;
            ending.getSig().addEdge(ending, sentence, link.relation);

            final String number = ending.getNumber();

            if (sentence.getValue().equals(number)) {
                sentence.setRole(TextRole.EndingNumber);
            } else {
                sentence.setRole(TextRole.EndingText);
            }
        }
    }

    //-----------//
    // hasNumber //
    //-----------//
    /**
     * Report whether an ending number is printed in the left corner of the bracket, between
     * the provided line and the staff below.
     * <p>
     * The last ending of a series is often drawn open and much shorter than its measure,
     * especially when it opens a system. What tells such a stub from any other horizontal line
     * is its left leg and the number printed in its corner.
     *
     * @param line   the ending line
     * @param staffY ordinate of the staff first line, below the left end of the line
     * @param system the containing system
     * @return true if an ending number is found
     */
    private boolean hasNumber (Line2D line,
                               int staffY,
                               SystemInfo system)
    {
        final Rectangle corner = new Rectangle(
                (int) Math.rint(line.getX1()) - params.maxLegXGap,
                (int) Math.rint(line.getY1()),
                params.maxNumberShift + params.maxLegXGap,
                staffY - (int) Math.rint(line.getY1()));

        for (Inter inter : system.getSig().inters(SentenceInter.class)) {
            final Rectangle box = inter.getBounds();

            if (corner.contains(box.x, box.y + (box.height / 2)) && isEndingNumber(
                    ((SentenceInter) inter).getValue())) {
                return true;
            }
        }

        return false;
    }

    //----------------//
    // isEndingNumber //
    //----------------//
    /**
     * Report whether the provided text is the number clause of an ending, such as "1.", "2",
     * "1.-3." or "1, 2.".
     *
     * @param text the text to check, perhaps null
     * @return true if so
     */
    static boolean isEndingNumber (String text)
    {
        return (text != null) && ENDING_NUMBER.matcher(text.trim()).matches();
    }

    //--------------//
    // lookupEndLeg //
    //--------------//
    /**
     * Look for the leg at one end of the ending line.
     * <p>
     * A leg starts from the line. A vertical which also goes on above the line just crosses it:
     * this is the case of a bar line which joins two staves, with a flat slur between them.
     *
     * @param seg    the horizontal segment
     * @param endPt  end point of the segment
     * @param staffY ordinate of the staff first line, below the end point
     * @param system the containing system
     * @return the leg found, or null if none
     */
    private Filament lookupEndLeg (SegmentInfo seg,
                                   Point endPt,
                                   int staffY,
                                   SystemInfo system)
    {
        final Filament leg = lookupLeg(seg, endPt, staffY, system);

        if ((leg != null) && (lookupRisingLeg(
                endPt,
                endPt.y - params.minCrossing,
                system) != null)) {
            logger.debug("Ending {} crossed by {}", seg, leg);

            return null;
        }

        return leg;
    }

    //-----------------//
    // prolongsBarline //
    //-----------------//
    /**
     * Report whether the provided leg comes down onto a barline of the staff.
     * <p>
     * Some engravers (LilyPond for one) draw the leg of an ending right on the barline below,
     * and the ending line rather close to the staff. A leg which reaches the staff exactly where
     * a barline stands is the best evidence for an ending, whatever its distance to the staff.
     *
     * @param leg   the leg to check, perhaps null
     * @param staff the staff below the ending
     * @return true if so
     */
    private boolean prolongsBarline (Filament leg,
                                     Staff staff)
    {
        if (leg == null) {
            return false;
        }

        final Point2D legEnd = leg.getStopPoint();
        final int staffY = staff.getFirstLine().yAt((int) Math.rint(legEnd.getX()));

        if ((staffY - legEnd.getY()) > params.maxLegYGap) {
            return false; // The leg does not reach the staff
        }

        for (Inter inter : staff.getSystem().getSig().inters(BarlineInter.class)) {
            if (inter.getStaff() == staff) {
                final Rectangle barBox = inter.getBounds();

                if ((legEnd.getX() >= (barBox.x - params.maxLegBarShift))
                        && (legEnd.getX() <= (barBox.x + barBox.width + params.maxLegBarShift))) {
                    return true;
                }
            }
        }

        return false;
    }

    //----------------//
    // processSegment //
    //----------------//
    /**
     * Check the horizontal segment for being an ending.
     * <p>
     * We first create an ending inter with perhaps left leg and perhaps right leg.
     * We then try to link left and right ends with a barline.
     * <p>
     * TODO: Grab text (such as '1.' or '1,2' etc) located in left corner of the ending.
     * Perhaps force local OCR processing there (or symbol extraction/recognition)?
     *
     * @param segment the horizontal segment
     */
    private void processSegment (SegmentInter segment)
    {
        final SegmentInfo seg = segment.getInfo();
        final Point leftEnd = seg.getEnd(true);
        final Point rightEnd = seg.getEnd(false);

        // Relevant system(s)
        final List<SystemInfo> systems = sheet.getSystemManager().getSystemsOf(leftEnd, null);
        systems.retainAll(sheet.getSystemManager().getSystemsOf(rightEnd, null));

        for (SystemInfo system : systems) {
            final List<EndingInter> endings = createInters(segment, system);

            if (endings != null) {
                for (EndingInter ending : endings) {
                    final Collection<Link> links = ending.searchLinks(system);
                    boolean abnormal = true;

                    for (Link link : links) {
                        final EndingBarRelation ebRel = (EndingBarRelation) link.relation;
                        final HorizontalSide side = ebRel.getEndingSide();

                        if (side == HorizontalSide.LEFT) {
                            abnormal = false;
                        }

                        link.applyTo(ending);
                    }

                    ending.setAbnormal(abnormal);
                }
            }
        }
    }

    //----------//
    // subGlyph //
    //----------//
    private Glyph subGlyph (SegmentInter segment,
                            Line2D line)
    {
        final RunTable table = segment.getGlyph().getRunTable();
        final Rectangle bounds = segment.getGlyph().getBounds();
        final int x1 = (int) Math.ceil(line.getX1());
        // A line shorter than a pixel would give x2 < x1: keep at least one column
        final int x2 = Math.max(x1, (int) Math.floor(line.getX2()));
        final int i1 = x1 - bounds.x;
        final int i2 = x2 - bounds.x;

        final RunTable t = new RunTable(Orientation.VERTICAL, x2 - x1 + 1, table.getHeight());
        for (int i = Math.max(i1, 0); i <= Math.min(i2, table.getWidth() - 1); i++) {
            final Iterator<Run> it = table.iterator(i);
            if (it.hasNext()) {
                t.addRun(i - i1, it.next());
            }
        }

        final Glyph sg = sheet.getGlyphIndex().registerOriginal(new Glyph(x1, bounds.y, t));
        return sg;
    }

    //-----------//
    // Constants //
    //-----------//
    private static class Constants
            extends ConstantSet
    {
        private final Constant.Ratio minMeasureRatio = new Constant.Ratio(
                0.8,
                "Minimum ending length as ratio of related measure length");

        private final Constant.Ratio minFirstMeasureRatio = new Constant.Ratio(
                0.6,
                "Minimum ending length as ratio of related measure length, for first in system");

        private final Scale.Fraction maxLegBarShift = new Scale.Fraction(
                0.2,
                "Maximum abscissa shift between a leg and the barline it prolongs");

        private final Scale.Fraction minGapFromStaffLow = new Scale.Fraction(
                1.5,
                "Minimum vertical gap between ending line and staff below, in any case");

        private final Scale.Fraction maxNumberShift = new Scale.Fraction(
                3.0,
                "Maximum abscissa shift between the ending left end and its number");

        private final Scale.Fraction minCrossing = new Scale.Fraction(
                2.0,
                "Height above the ending line where nothing should prolong a leg");

        private final Scale.Fraction maxBoxGap = new Scale.Fraction(
                0.25,
                "Maximum hole in the horizontal joining the legs of a box");
    }

    //------------//
    // Parameters //
    //------------//
    /**
     * All pre-scaled constants.
     */
    private static class Parameters
            extends LeggedIntersBuilder.Parameters
    {
        final int maxBarShift;

        final int maxBoxGap;

        final int maxLegBarShift;

        final int minGapFromStaffLow;

        final int maxNumberShift;

        final int minCrossing;

        Parameters (Scale scale)
        {
            super(scale);

            maxBarShift = scale.toPixels(EndingBarRelation.getXGapMaximum(Profiles.STRICT));
            maxBoxGap = scale.toPixels(constants.maxBoxGap);
            maxLegBarShift = scale.toPixels(constants.maxLegBarShift);
            minGapFromStaffLow = scale.toPixels(constants.minGapFromStaffLow);
            maxNumberShift = scale.toPixels(constants.maxNumberShift);
            minCrossing = scale.toPixels(constants.minCrossing);
        }
    }
}
