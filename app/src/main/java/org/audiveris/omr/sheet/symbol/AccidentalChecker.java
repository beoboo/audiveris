//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                               A c c i d e n t a l C h e c k e r                                //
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
import org.audiveris.omr.glyph.Grades;
import org.audiveris.omr.glyph.Shape;
import org.audiveris.omr.math.LineUtil;
import static org.audiveris.omr.run.Orientation.VERTICAL;
import org.audiveris.omr.run.RunTable;
import org.audiveris.omr.run.RunTableFactory;
import org.audiveris.omr.sheet.Picture;
import org.audiveris.omr.sheet.Scale;
import org.audiveris.omr.sheet.Scale.InterlineScale;
import org.audiveris.omr.sheet.Sheet;
import org.audiveris.omr.sheet.Staff;
import org.audiveris.omr.sheet.SystemInfo;
import org.audiveris.omr.sig.SIGraph;
import org.audiveris.omr.sig.inter.AbstractBeamInter;
import org.audiveris.omr.sig.inter.AbstractVerticalInter;
import org.audiveris.omr.sig.inter.AlterInter;
import org.audiveris.omr.sig.inter.ArpeggiatoInter;
import org.audiveris.omr.sig.inter.BarConnectorInter;
import org.audiveris.omr.sig.inter.BarlineInter;
import org.audiveris.omr.sig.inter.BreathMarkInter;
import org.audiveris.omr.sig.inter.ClefInter;
import org.audiveris.omr.sig.inter.HeadInter;
import org.audiveris.omr.sig.inter.Inter;
import org.audiveris.omr.sig.inter.Inters;
import org.audiveris.omr.sig.inter.RestInter;
import org.audiveris.omr.sig.inter.StemInter;
import org.audiveris.omr.sig.relation.AlterHeadRelation;
import org.audiveris.omr.sig.relation.Relation;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import ij.process.ByteProcessor;

import java.awt.Point;
import java.awt.Rectangle;
import java.awt.geom.Line2D;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.Predicate;

/**
 * Class <code>AccidentalChecker</code> looks at the left side of every note head, to avoid the
 * usual errors on accidentals:
 * <ul>
 * <li>At the end of the HEADS step, {@link #replaceFalseHeads()} removes the heads which are in fact
 * a part of an accidental, and adds the accidental.
 * <li>Once all symbols are known, {@link #process()} adds the accidentals that were missed and
 * corrects those that were taken for another accidental.
 * </ul>
 * The SYMBOLS step works on glyphs. An accidental that touches another sign is not a glyph by
 * itself, and it is often missed. A natural sign with its hole filled with ink looks like a sharp.
 * In both cases, all the following notes at the same height are wrong until the end of the measure.
 * <p>
 * On 100 pages of piano music, the grade reported by {@link AccidentalFinder} was above 0.72 for
 * nearly all the real accidentals, and below for fingering digits, notes and beams.
 * For double sharps, it was above 0.8.
 */
public class AccidentalChecker
{
    //~ Static fields/initializers -----------------------------------------------------------------

    private static final Constants constants = new Constants();

    private static final Logger logger = LoggerFactory.getLogger(AccidentalChecker.class);

    //~ Instance fields ----------------------------------------------------------------------------

    /** The related sheet. */
    private final Sheet sheet;

    /** To find the accidentals. */
    private final AccidentalFinder finder;

    //~ Constructors -------------------------------------------------------------------------------

    /**
     * Creates a new <code>AccidentalChecker</code> object.
     *
     * @param sheet the sheet to process
     */
    public AccidentalChecker (Sheet sheet)
    {
        this.sheet = sheet;
        finder = new AccidentalFinder(sheet);
    }

    //~ Methods ------------------------------------------------------------------------------------

    //---------//
    // process //
    //---------//
    /**
     * Check the accidentals of all heads in the sheet.
     */
    public void process ()
    {
        for (SystemInfo system : sheet.getSystems()) {
            processSystem(system);
        }
    }

    //---------------//
    // processSystem //
    //---------------//
    private void processSystem (SystemInfo system)
    {
        final SIGraph sig = system.getSig();
        final List<Inter> alters = sig.inters(AlterInter.class);
        final List<Inter> obstacles = sig.inters(
                inter -> (inter instanceof HeadInter) || (inter instanceof StemInter)
                        || (inter instanceof AbstractBeamInter) || (inter instanceof RestInter)
                        || (inter instanceof ClefInter) || (inter instanceof ArpeggiatoInter)
                        || isBarline(inter));
        final List<Missed> found = new ArrayList<>();

        for (Inter inter : sig.inters(HeadInter.class)) {
            final HeadInter head = (HeadInter) inter;
            final Staff staff = head.getStaff();

            if (!isSuitable(head)) {
                continue;
            }

            // Look on the left side of the head
            final int il = staff.getSpecificInterline();
            final Rectangle headBox = head.getBounds();
            final Rectangle zone = new Rectangle(
                    headBox.x - (3 * il),
                    headBox.y - (3 * il),
                    4 * il,
                    headBox.height + (6 * il));
            final List<Inter> near = new ArrayList<>();

            for (Inter obstacle : obstacles) {
                if ((obstacle != head) && obstacle.getBounds().intersects(zone)) {
                    near.add(obstacle);
                }
            }

            final Predicate<Rectangle> filter = box -> near.stream().noneMatch(
                    obstacle -> isWithin(obstacle, box));
            final List<AccidentalFinder.Candidate> candidates = finder.find(headBox, il, filter);
            final AccidentalFinder.Candidate cross = getDoubleSharp(
                    headBox,
                    il,
                    filter,
                    candidates);

            if (cross != null) {
                if ((getAlter(head) == null) //
                        && alters.stream().noneMatch(a -> isSamePlace(a.getBounds(), cross.box))) {
                    found.add(new Missed(head, cross));
                }

                continue;
            }

            if (candidates.isEmpty() || (candidates.get(0).grade < constants.minGrade.getValue())
                    || isPartOfSharp(candidates, il)) {
                continue;
            }

            final AccidentalFinder.Candidate best = candidates.get(0);
            final AlterInter alter = getAlter(head);

            if (alter != null) {
                checkShape(alter, head, candidates);
            } else if (alters.stream().noneMatch(a -> isSameArea(a.getBounds(), best.box))) {
                found.add(new Missed(head, best));
            }
        }

        // Several heads, a second apart, may be candidates for the same accidental
        found.sort( (m1,
                     m2) -> Double.compare(m2.candidate.grade, m1.candidate.grade));

        final List<AccidentalFinder.Candidate> added = new ArrayList<>();

        for (Missed missed : found) {
            final AccidentalFinder.Candidate candidate = missed.candidate;

            if (added.stream().noneMatch(other -> isSameSign(other, candidate))) {
                final Staff staff = missed.head.getStaff();
                final AlterInter alter = createAlter(missed.head, candidate);
                sig.addVertex(alter);
                alter.setLinks(List.of(missed.head));

                if (sig.hasRelation(alter, AlterHeadRelation.class)) {
                    logger.info("Staff#{} missed accidental {}", staff.getId(), alter);
                    added.add(candidate);

                    if (candidate.shape == Shape.DOUBLE_SHARP) {
                        // A part of its ink may have been taken for a small sign
                        sig.inters(BreathMarkInter.class).stream() //
                                .filter(i -> !i.isManual() && candidate.box.contains(i.getCenter()))
                                .forEach(Inter::remove);
                    }
                } else {
                    alter.remove();
                }
            }
        }
    }

    //-------------------//
    // replaceFalseHeads //
    //-------------------//
    /**
     * Replace by an accidental the poor heads found within its ink.
     * <p>
     * The accidental is added right now, so that its ink is not taken for something else, but it
     * will be linked to its head later, by {@link SymbolsLinker}.
     */
    public void replaceFalseHeads ()
    {
        for (SystemInfo system : sheet.getSystems()) {
            final List<Inter> heads = system.getSig().inters(HeadInter.class);
            heads.sort(Inters.byReverseGrade);

            final List<Inter> barlines = system.getSig().inters(AccidentalChecker::isBarline);
            final List<Inter> checked = new ArrayList<>();
            final List<Rectangle> added = new ArrayList<>();

            for (Inter head : heads) {
                final Staff staff = head.getStaff();

                if (head.isRemoved() || (head.getGrade() < constants.minHeadGrade.getValue())
                        || !isSuitable((HeadInter) head)) {
                    continue;
                }

                // There are often several candidates for one printed head
                final int il = staff.getSpecificInterline();
                final Rectangle headBox = head.getBounds();
                final Point center = head.getCenter();

                if (checked.stream().anyMatch(
                        other -> other.getCenter().distance(center) < (0.3 * il))) {
                    continue;
                }

                checked.add(head);

                final Rectangle zone = new Rectangle(
                        headBox.x - ((5 * il) / 2),
                        headBox.y - il,
                        (5 * il) / 2,
                        headBox.height + (2 * il));
                final List<Inter> near = new ArrayList<>();

                for (Inter other : heads) {
                    if ((other != head) && !other.isRemoved() && !other.isManual() //
                            && zone.contains(other.getCenter())) {
                        near.add(other);
                    }
                }

                if (near.isEmpty()) {
                    continue;
                }

                final Predicate<Rectangle> filter = box -> barlines.stream().noneMatch(
                        barline -> isWithin(barline, box));
                final List<AccidentalFinder.Candidate> candidates = finder.find(
                        headBox,
                        il,
                        filter);
                final AccidentalFinder.Candidate cross = getDoubleSharp(
                        headBox,
                        il,
                        filter,
                        candidates);

                if ((cross == null) && (candidates.isEmpty() //
                        || (candidates.get(0).grade < constants.minGradeForHeads.getValue())
                        || isPartOfSharp(candidates, il))) {
                    continue;
                }

                // In a heavy print, a real note may look a bit like a sharp, but its grade is good
                final AccidentalFinder.Candidate best = (cross != null) ? cross : candidates.get(0);
                near.removeIf(other -> !best.box.contains(other.getCenter()));

                if (near.isEmpty() || near.stream().anyMatch(
                        other -> other.getGrade() > (best.grade
                                - constants.minHeadGap.getValue()))) {
                    continue;
                }

                for (Inter other : near) {
                    logger.debug("Staff#{} {} is within {}", staff.getId(), other, best);
                    other.remove();
                }

                // If its ink may include the flag of a grace note, the accidental is added only once
                // flags are known, see process()
                if (added.stream().noneMatch(box -> isSameArea(box, best.box)) //
                        && !hasGraceBefore(best.box, il, heads)) {
                    final AlterInter alter = createAlter((HeadInter) head, best);
                    system.getSig().addVertex(alter);
                    logger.debug("Staff#{} accidental {}", staff.getId(), alter);
                    added.add(best.box);
                }
            }
        }
    }

    //------------//
    // checkShape //
    //------------//
    /**
     * Correct the shape of the provided accidental, if it clearly looks like another one.
     *
     * @param alter      the accidental to check
     * @param head       the altered head
     * @param candidates the candidates found at the same place, best first
     */
    private void checkShape (AlterInter alter,
                             HeadInter head,
                             List<AccidentalFinder.Candidate> candidates)
    {
        final AccidentalFinder.Candidate best = candidates.get(0);
        final Rectangle box = alter.getBounds();
        final Staff staff = head.getStaff();

        if (alter.isManual() || (best.shape == alter.getShape())
                || !isSameArea(box, best.box)) {
            return;
        }

        // There may be something that looks like a natural within a flat or within a double sharp
        if ((alter.getShape() == Shape.DOUBLE_SHARP) || (alter.getShape() == Shape.DOUBLE_FLAT)
                || (box.width > (best.box.width + (staff.getSpecificInterline()
                        * constants.maxExtraWidth.getValue())))) {
            return;
        }

        for (AccidentalFinder.Candidate candidate : candidates) {
            if ((candidate.shape == alter.getShape())
                    && (candidate.grade > (best.grade - constants.minGradeGap.getValue()))) {
                return;
            }
        }

        final SIGraph sig = alter.getSig();
        final AlterInter other = AlterInter.create(
                (alter.getGlyph() != null) ? alter.getGlyph()
                        : getGlyph(best.box, head.getBounds().x, staff.getSpecificInterline()),
                best.shape,
                Grades.intrinsicRatio * best.grade,
                staff);
        sig.addVertex(other);
        other.setLinks(List.of(head));

        if (sig.hasRelation(other, AlterHeadRelation.class)) {
            logger.info("Staff#{} {} corrected to {}", staff.getId(), alter, other);
            alter.remove();
        } else {
            other.remove();
        }
    }

    //-------------//
    // createAlter //
    //-------------//
    /**
     * Create the accidental that corresponds to the provided candidate.
     *
     * @param head      the altered head
     * @param candidate the accepted candidate
     * @return the accidental, neither added to the SIG nor linked to the head
     */
    private AlterInter createAlter (HeadInter head,
                                    AccidentalFinder.Candidate candidate)
    {
        final Staff staff = head.getStaff();
        final int il = staff.getSpecificInterline();
        final Rectangle headBox = head.getBounds();
        final Rectangle box = new Rectangle(candidate.box);
        Shape shape = candidate.shape;

        if (shape == Shape.FLAT) {
            // This may be the right half of a double flat
            for (AccidentalFinder.Candidate other : finder.find(
                    new Rectangle(box.x, headBox.y, headBox.width, headBox.height),
                    il,
                    area -> true)) {
                if ((other.shape == Shape.FLAT) //
                        && (other.grade >= constants.minDoubleGrade.getValue())
                        && ((other.box.x + other.box.width) >= (box.x - (0.2 * il)))) {
                    shape = Shape.DOUBLE_FLAT;
                    box.add(other.box);
                }
            }
        }

        return AlterInter.create(
                getGlyph(box, headBox.x, il),
                shape,
                Grades.intrinsicRatio * candidate.grade,
                staff);
    }

    //----------//
    // getAlter //
    //----------//
    /**
     * Report the accidental linked to the provided head.
     *
     * @param head the provided head
     * @return the accidental, or null if none
     */
    private AlterInter getAlter (HeadInter head)
    {
        final SIGraph sig = head.getSig();

        for (Relation rel : sig.getRelations(head, AlterHeadRelation.class)) {
            return (AlterInter) sig.getOppositeInter(head, rel);
        }

        return null;
    }

    //----------------//
    // getDoubleSharp //
    //----------------//
    /**
     * Report the double sharp on the left side of the provided head.
     *
     * @param headBox    bounds of the head
     * @param interline  the interline value of the staff
     * @param filter     to tell which areas are acceptable
     * @param candidates the other accidentals found at the same place, best first
     * @return the double sharp, or null if there is none or if another accidental looks better
     */
    private AccidentalFinder.Candidate getDoubleSharp (Rectangle headBox,
                                                       int interline,
                                                       Predicate<Rectangle> filter,
                                                       List<AccidentalFinder.Candidate> candidates)
    {
        final AccidentalFinder.Candidate cross = finder.findDoubleSharp(
                headBox,
                interline,
                constants.minDoubleSharpGrade.getValue(),
                filter);

        // The middle of a heavy natural looks a bit like a double sharp
        if ((cross != null) && !candidates.isEmpty() && (candidates.get(0).grade > cross.grade)) {
            return null;
        }

        return cross;
    }

    //----------//
    // getGlyph //
    //----------//
    /**
     * Build a glyph with the ink of an accidental, without the staff lines.
     * <p>
     * It contains the ink found in the provided area, and the ink connected to it in a small margin
     * around, because the accidental may be a bit larger than the area.
     *
     * @param box       the area
     * @param right     abscissa of the head, which is not part of the glyph
     * @param interline the interline value of the staff
     * @return the registered glyph
     */
    private Glyph getGlyph (Rectangle box,
                            int right,
                            int interline)
    {
        final ByteProcessor source = sheet.getPicture().getSource(Picture.SourceKey.NO_STAFF);
        final int margin = InterlineScale.toPixels(interline, constants.glyphMargin);
        final Rectangle limits = new Rectangle(box);
        limits.grow(margin, margin);
        limits.width = Math.min(limits.width, right - limits.x);

        final Rectangle area = limits.intersection(
                new Rectangle(0, 0, source.getWidth(), source.getHeight()));
        final ByteProcessor buffer = new ByteProcessor(area.width, area.height);
        buffer.setValue(255);
        buffer.fill();

        final Deque<Point> toVisit = new ArrayDeque<>();

        for (int y = box.y; y < (box.y + box.height); y++) {
            for (int x = box.x; x < (box.x + box.width); x++) {
                toVisit.add(new Point(x, y));
            }
        }

        while (!toVisit.isEmpty()) {
            final Point p = toVisit.remove();

            if (area.contains(p) && (source.get(p.x, p.y) == 0) //
                    && (buffer.get(p.x - area.x, p.y - area.y) != 0)) {
                buffer.set(p.x - area.x, p.y - area.y, 0);

                for (int iy = -1; iy <= 1; iy++) {
                    for (int ix = -1; ix <= 1; ix++) {
                        toVisit.add(new Point(p.x + ix, p.y + iy));
                    }
                }
            }
        }

        final Point offset = new Point();
        final RunTable table = new RunTableFactory(VERTICAL).createTable(buffer).trim(offset);

        return sheet.getGlyphIndex().registerOriginal(
                new Glyph(area.x + offset.x, area.y + offset.y, table));
    }

    //----------------//
    // hasGraceBefore //
    //----------------//
    /**
     * Report whether the flag of a grace note may touch the provided area.
     *
     * @param box       the area of an accidental
     * @param interline the interline value of the staff
     * @param heads     the heads of the system
     * @return true if there is a small head right before the area
     */
    private static boolean hasGraceBefore (Rectangle box,
                                           int interline,
                                           List<Inter> heads)
    {
        final Rectangle before = new Rectangle(
                box.x - interline,
                box.y - interline,
                interline,
                box.height + (3 * interline));

        return heads.stream().anyMatch(
                head -> !head.isRemoved() && head.getShape().isSmallHead() //
                        && before.contains(head.getCenter()));
    }

    //-----------//
    // isBarline //
    //-----------//
    /**
     * Report whether the provided inter is a bar line, within a staff or between two staves.
     *
     * @param inter the inter to check
     * @return true if so
     */
    private static boolean isBarline (Inter inter)
    {
        return (inter instanceof BarlineInter) || (inter instanceof BarConnectorInter);
    }

    //---------------//
    // isPartOfSharp //
    //---------------//
    /**
     * Report whether the best candidate is a natural which may be only the right part of a sharp.
     * <p>
     * When a sharp is printed between parentheses, its right part and the closing parenthesis look
     * like a natural.
     *
     * @param candidates the candidates found at the same place, best first
     * @param interline  the interline value of the staff
     * @return true if there is a likely sharp which starts clearly before the natural
     */
    private static boolean isPartOfSharp (List<AccidentalFinder.Candidate> candidates,
                                          int interline)
    {
        final AccidentalFinder.Candidate best = candidates.get(0);
        final double minShift = interline * constants.minSharpShift.getValue();

        return (best.shape == Shape.NATURAL) && candidates.stream().anyMatch(
                c -> (c.shape == Shape.SHARP) && (c.grade >= constants.minPartGrade.getValue())
                        && c.box.intersects(best.box) && ((best.box.x - c.box.x) >= minShift));
    }

    //------------//
    // isSameArea //
    //------------//
    /**
     * Report whether the two areas share a good part of the smaller one.
     *
     * @param one an area
     * @param two another area
     * @return true if so
     */
    private static boolean isSameArea (Rectangle one,
                                       Rectangle two)
    {
        final Rectangle common = one.intersection(two);

        return !common.isEmpty() && ((common.width * common.height) > (0.25 * Math.min(
                one.width * one.height,
                two.width * two.height)));
    }

    //-------------//
    // isSamePlace //
    //-------------//
    /**
     * Report whether the center of an area lies within the other area.
     * <p>
     * In a chord, a double sharp may be printed under the end of a sharp, so their areas overlap.
     *
     * @param one an area
     * @param two another area
     * @return true if so
     */
    private static boolean isSamePlace (Rectangle one,
                                        Rectangle two)
    {
        return one.contains(two.getCenterX(), two.getCenterY()) //
                || two.contains(one.getCenterX(), one.getCenterY());
    }

    //------------//
    // isSameSign //
    //------------//
    /**
     * Report whether the two candidates are the same printed sign.
     *
     * @param one a candidate
     * @param two another candidate
     * @return true if so
     */
    private static boolean isSameSign (AccidentalFinder.Candidate one,
                                       AccidentalFinder.Candidate two)
    {
        return ((one.shape == Shape.DOUBLE_SHARP) || (two.shape == Shape.DOUBLE_SHARP)) //
                ? isSamePlace(one.box, two.box)
                : isSameArea(one.box, two.box);
    }

    //------------//
    // isSuitable //
    //------------//
    /**
     * Report whether an accidental can be looked for on the left side of the provided head.
     *
     * @param head the provided head
     * @return true if so
     */
    private static boolean isSuitable (HeadInter head)
    {
        final Staff staff = head.getStaff();

        return (staff != null) && !staff.isDrum() && !staff.isTablature() && !staff.isOneLineStaff()
                && !head.getShape().isSmallHead();
    }

    //----------//
    // isWithin //
    //----------//
    /**
     * Report whether an area contains a sign which is known to be something else.
     *
     * @param inter the other sign
     * @param box   the area to check
     * @return true if so
     */
    private static boolean isWithin (Inter inter,
                                     Rectangle box)
    {
        final Rectangle bounds = inter.getBounds();

        if (inter instanceof AbstractVerticalInter vertical) {
            // Two stems with ledgers in between look like a natural sign,
            // and a bar line with an arpeggio on its right side may look like a flat sign
            final Line2D median = vertical.getMedian();
            final double top = Math.max(box.y, Math.min(median.getY1(), median.getY2()));
            final double bottom = Math.min(
                    box.y + box.height,
                    Math.max(median.getY1(), median.getY2()));

            if ((bottom - top) < (0.3 * box.height)) {
                return false;
            }

            final double x = LineUtil.xAtY(median, (top + bottom) / 2);

            return (x >= (box.x - 1)) && (x <= (box.x + box.width + 1));
        }

        if (inter instanceof AbstractBeamInter beam) {
            final double y = LineUtil.yAtX(beam.getMedian(), box.getCenterX());

            return bounds.intersects(box) && (y > box.y) && (y < (box.y + box.height));
        }

        return box.contains(bounds.getCenterX(), bounds.getCenterY());
    }

    //~ Inner Classes ------------------------------------------------------------------------------

    //-----------//
    // Constants //
    //-----------//
    private static class Constants
            extends ConstantSet
    {
        private final Constant.Ratio minGrade = new Constant.Ratio(
                0.72,
                "Minimum correlation between an accidental and the accidentals of a music font");

        private final Constant.Ratio minDoubleSharpGrade = new Constant.Ratio(
                0.8,
                "Idem, for a double sharp");

        private final Constant.Ratio minGradeForHeads = new Constant.Ratio(
                0.745,
                "Idem, to replace the heads found at the same place");

        private final Constant.Ratio minDoubleGrade = new Constant.Ratio(
                0.65,
                "Idem, for the left half of a double flat");

        private final Constant.Ratio minPartGrade = new Constant.Ratio(
                0.6,
                "Idem, for a sharp that a natural may be a part of");

        private final Scale.Fraction minSharpShift = new Scale.Fraction(
                0.4,
                "Minimum shift between a sharp and a natural that is its right part");

        private final Constant.Ratio minGradeGap = new Constant.Ratio(
                0.1,
                "Minimum gap in correlation to correct the shape of an accidental");

        private final Constant.Ratio minHeadGrade = new Constant.Ratio(
                0.5,
                "Minimum grade of a head, to look for false heads on its left side");

        private final Constant.Ratio minHeadGap = new Constant.Ratio(
                0.19,
                "Minimum gap between the correlation of an accidental and the grade of a false head");

        private final Scale.Fraction glyphMargin = new Scale.Fraction(
                0.25,
                "Margin around an accidental where the connected ink is taken as well");

        private final Scale.Fraction maxExtraWidth = new Scale.Fraction(
                0.35,
                "Maximum ink width beside the accidental, to correct its shape");
    }

    //--------//
    // Missed //
    //--------//
    /**
     * An accidental to be added.
     */
    private static record Missed (HeadInter head,
                                  AccidentalFinder.Candidate candidate)
    {
    }
}
