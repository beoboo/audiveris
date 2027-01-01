//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                    S t e m R e p a i r e r                                     //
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
package org.audiveris.omr.sheet.stem;

import org.audiveris.omr.constant.Constant;
import org.audiveris.omr.constant.ConstantSet;
import org.audiveris.omr.glyph.Shape;
import org.audiveris.omr.math.LineUtil;
import org.audiveris.omr.sheet.Picture;
import org.audiveris.omr.sheet.Profiles;
import org.audiveris.omr.sheet.Scale;
import org.audiveris.omr.sheet.note.LostHeads;
import org.audiveris.omr.sheet.stem.HeadLinker.SLinker.CLinker;
import org.audiveris.omr.sig.SIGraph;
import org.audiveris.omr.sig.inter.AbstractBeamInter;
import org.audiveris.omr.sig.inter.HeadInter;
import org.audiveris.omr.sig.inter.Inter;
import org.audiveris.omr.sig.inter.StemInter;
import org.audiveris.omr.sig.relation.BeamPortion;
import org.audiveris.omr.sig.relation.BeamStemRelation;
import org.audiveris.omr.sig.relation.HeadStemRelation;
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

import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.geom.Line2D;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Class <code>StemRepairer</code> handles the good heads that the standard linking has left aside,
 * because their stem is printed with cuts.
 * <p>
 * A thin stem often stops at the first head of its chord, or is cut next to a head. A head without
 * stem gets discarded in the REDUCTION step, however good it is, so here we look for:
 * <ol>
 * <li>Twin stems: the same stem found once from each of two heads of a chord. As they compete, all
 * the heads of the loser would be lost.
 * <li>The stem of the chord a bare head belongs to, unless the ink shows a stem of its own in the
 * other direction: two voices may start together.
 * <li>A stem behind a gap, at the normal corner of a bare head (or of a head linked only to a
 * "stem" on its wrong side, typically the thin curve of its flag).
 * </ol>
 *
 * @author Hervé Bitteur
 */
class StemRepairer
{
    //~ Static fields/initializers -----------------------------------------------------------------

    private static final Constants constants = new Constants();

    private static final Logger logger = LoggerFactory.getLogger(StemRepairer.class);

    //~ Instance fields ----------------------------------------------------------------------------

    private final StemsRetriever retriever;

    private final SIGraph sig;

    private final Scale scale;

    /** Heads next to a chord, with a stem of their own in the other direction. */
    private final Set<HeadInter> ownStemHeads = new LinkedHashSet<>();

    //~ Constructors -------------------------------------------------------------------------------

    /**
     * Creates a new <code>StemRepairer</code> object.
     *
     * @param retriever the stems retriever of the system, once the standard linking is done
     */
    StemRepairer (StemsRetriever retriever)
    {
        this.retriever = retriever;
        sig = retriever.getSystem().getSig();
        scale = retriever.getSystem().getSheet().getScale();
    }

    //~ Methods ------------------------------------------------------------------------------------

    //---------//
    // process //
    //---------//
    /**
     * Repair the links.
     *
     * @param heads all the heads of the system, by decreasing grade
     */
    void process (Collection<HeadInter> heads)
    {
        mergeTwins();

        final List<HeadInter> candidates = new ArrayList<>();

        for (HeadInter head : heads) {
            if (isGoodEnough(head) && (!isBare(head) || !(isInAccidental(head)
                    || isFingerNumber(head)))) {
                candidates.add(head);
            }
        }

        linkToChords(candidates);

        for (HeadInter head : candidates) {
            if ((isBare(head) || isOnlyOnWrongSide(head)) && !hasLinkedCompetitor(head)) {
                linkBehindGap(head);
            }
        }

        // Once more, with the stems just found
        linkToChords(candidates);

        // No stem could be built for these heads of another voice, and nobody else would bring them
        // back: a head in the wrong chord is better than no head at all
        for (HeadInter head : ownStemHeads) {
            if (isBare(head) && !LostHeads.isGoodEnough(head) && !hasLinkedCompetitor(head)) {
                linkToChord(head, false);
            }
        }
    }

    //--------------//
    // isGoodEnough //
    //--------------//
    /**
     * Tell whether the head is good enough for having its stem link repaired.
     * <p>
     * A finger number may look like a black head, hence the higher limit for them.
     *
     * @param head the head to check
     * @return true if so
     */
    private static boolean isGoodEnough (HeadInter head)
    {
        final Constant.Ratio limit = (head.getShape() == Shape.NOTEHEAD_BLACK)
                ? constants.minBlackRepairGrade
                : constants.minRepairGrade;

        return head.getGrade() >= limit.getValue();
    }

    //--------------//
    // linkToChords //
    //--------------//
    private void linkToChords (List<HeadInter> heads)
    {
        for (HeadInter head : heads) {
            if (isBare(head) && !hasLinkedCompetitor(head)) {
                linkToChord(head, true);
            }
        }
    }

    //---------------------//
    // hasLinkedCompetitor //
    //---------------------//
    /**
     * Tell whether the ink of the provided head is already used by a better head with a stem.
     * <p>
     * A small head can also be found inside a normal one, perhaps with a better grade.
     *
     * @param head the head to check
     * @return true if so
     */
    private boolean hasLinkedCompetitor (HeadInter head)
    {
        for (Inter other : sig.getCompetingInters(head)) {
            if ((other instanceof HeadInter) && sig.hasRelation(other, HeadStemRelation.class)) {
                final double minGrade = (head.getShape().isSmallHead() && !other.getShape()
                        .isSmallHead()) ? constants.minNormalGrade.getValue() : head.getGrade();

                if (other.getGrade() >= minGrade) {
                    return true;
                }
            }
        }

        return false;
    }

    //--------//
    // isBare //
    //--------//
    private boolean isBare (HeadInter head)
    {
        return !sig.hasRelation(head, HeadStemRelation.class);
    }

    //----------------//
    // isInAccidental //
    //----------------//
    /**
     * Tell whether the provided bare head is one bar of the accidental of another head.
     * <p>
     * The two bars of a sharp or natural sign may look like two heads, one line apart. They stand
     * just before a true head, whose pitch is in between.
     *
     * @param head the bare head to check
     * @return true if so
     */
    private boolean isInAccidental (HeadInter head)
    {
        final Point center = head.getCenter();
        final int pitch = head.getIntegerPitch();
        final double maxDx = scale.toPixelsDouble(constants.maxChordDx);
        final double minNext = scale.toPixelsDouble(constants.minAccidentalDx);
        final double maxNext = scale.toPixelsDouble(constants.maxAccidentalDx);
        boolean above = false; // Other bar found above
        boolean below = false;
        boolean nextAbove = false;
        boolean nextBelow = false;

        for (Inter inter : retriever.getSystemHeads()) {
            final HeadInter other = (HeadInter) inter;

            if ((other == head) || (other.getStaff() != head.getStaff())) {
                continue;
            }

            final double dx = other.getCenter().x - center.x;
            final int delta = other.getIntegerPitch() - pitch; // Positive if the other is below us

            if ((Math.abs(delta) == 2) && (Math.abs(dx) <= maxDx) && isBare(other)) {
                above |= delta < 0;
                below |= delta > 0;
            } else if ((Math.abs(delta) == 1) && (dx >= minNext) && (dx <= maxNext)
                    && !isBare(other)) {
                nextAbove |= delta < 0;
                nextBelow |= delta > 0;
            }
        }

        return (above && nextAbove) || (below && nextBelow);
    }

    //----------------//
    // isFingerNumber //
    //----------------//
    /**
     * Tell whether the provided bare head is in fact a finger number, printed next to a chord.
     * <p>
     * A blotted finger number may look like a black head, but it is higher than wide and it stands
     * on the border of the staff or out of it.
     *
     * @param head the bare head to check
     * @return true if so
     */
    private boolean isFingerNumber (HeadInter head)
    {
        if ((head.getShape() != Shape.NOTEHEAD_BLACK) || (Math.abs(
                head.getIntegerPitch()) < constants.minDigitPitch.getValue())) {
            return false;
        }

        final Rectangle core = head.getBounds();
        core.grow(-core.width / 4, -core.height / 4);

        // Neighboring numbers often touch each other, so just look at a narrow strip
        final Point center = head.getCenter();
        final Rectangle strip = new Rectangle(center.x, center.y, 0, 0);
        strip.grow(scale.toPixels(constants.halfDigitWidth), scale.toPixels(
                constants.halfStripHeight));

        final Dimension size = inkSize(
                retriever.getSystem().getSheet().getPicture().getSource(
                        Picture.SourceKey.NO_STAFF),
                strip,
                core,
                scale.toPixels(constants.minDigitRow));

        return (size.height >= scale.toPixels(constants.minDigitHeight)) //
                && (size.height <= scale.toPixels(constants.maxDigitHeight)) //
                && (size.height > (size.width * constants.minDigitRatio.getValue()));
    }

    //---------//
    // inkSize //
    //---------//
    /**
     * Report the size of the ink connected to the provided core, with no attention paid to the
     * narrow rows at its top and bottom, such as pieces of a stem.
     *
     * @param source the image without the staff lines
     * @param limits where to look at
     * @param core   where to start from
     * @param minRow minimum number of pixels for a row to be taken into account
     * @return the size of the connected ink
     */
    static Dimension inkSize (ByteProcessor source,
                              Rectangle limits,
                              Rectangle core,
                              int minRow)
    {
        final Map<Integer, Integer> rows = new HashMap<>();
        final Rectangle ink = StemsRetriever.connectedInk(
                source,
                limits,
                core,
                limits.width,
                limits.height,
                p -> rows.merge(p.y, 1, Integer::sum));

        rows.values().removeIf(count -> count < minRow);

        if ((ink == null) || rows.isEmpty()) {
            return new Dimension(0, 0);
        }

        return new Dimension(
                ink.width,
                Collections.max(rows.keySet()) - Collections.min(rows.keySet()) + 1);
    }

    //-------------------//
    // isOnlyOnWrongSide //
    //-------------------//
    /**
     * Tell whether all the stems of the head start at this head, and go down from its right side
     * or up from its left side, with no other good head on the normal side of the stem.
     *
     * @param head the head to check
     * @return true if so
     */
    private boolean isOnlyOnWrongSide (HeadInter head)
    {
        for (Relation rel : sig.getRelations(head, HeadStemRelation.class)) {
            final StemInter stem = (StemInter) sig.getOppositeInter(head, rel);
            final HorizontalSide hSide = ((HeadStemRelation) rel).getHeadSide();
            final Line2D median = stem.getMedian();
            final int y = head.getCenter().y;

            // Length of the stem on the normal side of the head
            final double length = (hSide == RIGHT) ? (y - median.getY1()) : (median.getY2() - y);

            if (length > scale.toPixelsDouble(constants.maxNormalLength)) {
                return false;
            }

            for (Relation r : sig.getRelations(stem, HeadStemRelation.class)) {
                final HeadInter h = (HeadInter) sig.getOppositeInter(stem, r);

                if ((h != head) && (h.getGrade() >= constants.minHeadGrade.getValue())
                        && isNormal(h, (HeadStemRelation) r, stem)) {
                    return false;
                }
            }
        }

        return true;
    }

    //----------//
    // isNormal //
    //----------//
    private static boolean isNormal (HeadInter head,
                                     HeadStemRelation rel,
                                     StemInter stem)
    {
        final Line2D median = stem.getMedian();
        final double dy = ((median.getY1() + median.getY2()) / 2) - head.getCenter().y;

        return (rel.getHeadSide() == RIGHT) == (dy < 0);
    }

    //---------------//
    // linkBehindGap //
    //---------------//
    /**
     * Look for a stem at the normal corners of the head, even behind a rather large gap.
     *
     * @param head the head to link
     */
    private void linkBehindGap (HeadInter head)
    {
        final Collection<Relation> wrongs = new ArrayList<>(
                sig.getRelations(head, HeadStemRelation.class));
        final HeadLinker linker = head.getLinker();
        final int linkProfile = retriever.getSystem().getProfile();
        final int profile = Profiles.RATHER_GOOD_HEAD;
        CLinker best = null;
        int bestLength = scale.toPixels(constants.minStemLength) - 1;

        for (VerticalSide vSide : VerticalSide.values()) {
            if (hasStemOnOtherSide(head, vSide, false)) {
                continue; // Perhaps the stem of another voice
            }

            final CLinker cl = linker.getCornerLinker((vSide == TOP) ? RIGHT : LEFT, vSide);
            cl.inspect(profile);

            if (cl.canLink(profile, true) && (cl.getLength(profile) > bestLength)) {
                best = cl;
                bestLength = cl.getLength(profile);
            }
        }

        if (best == null) {
            return;
        }

        final Set<Inter> stems = new HashSet<>(sig.inters(StemInter.class));
        final Set<Relation> oldLinks = getStemLinks();

        if (best.link(profile, linkProfile, true) && !undoWrongStem(head, oldLinks, stems)) {
            logger.debug("{} linked behind a gap, length:{}", best, bestLength);
            sig.removeAllEdges(wrongs);
            unlinkOtherBeams(head, oldLinks);
        }
    }

    //------------------//
    // unlinkOtherBeams //
    //------------------//
    /**
     * Unlink the new stem of the head from the beams of another voice.
     * <p>
     * The stem ends near the middle of such a beam, without touching it, and all the other stems of
     * the beam are on the other side.
     *
     * @param head     the head just linked
     * @param oldLinks the previous links of all stems
     */
    private void unlinkOtherBeams (HeadInter head,
                                   Set<Relation> oldLinks)
    {
        for (Relation rel : sig.getRelations(head, HeadStemRelation.class)) {
            final StemInter stem = (StemInter) sig.getOppositeInter(head, rel);

            for (Relation r : new ArrayList<>(sig.getRelations(stem, BeamStemRelation.class))) {
                final AbstractBeamInter beam = (AbstractBeamInter) sig.getOppositeInter(stem, r);

                if (!oldLinks.contains(r) //
                        && (((BeamStemRelation) r).getBeamPortion() == BeamPortion.CENTER)
                        && isOtherBeam(
                                stem.getMedian(),
                                beam.getMedian(),
                                beam.getHeight(),
                                beam.getStems().stream().filter(other -> other != stem).map(
                                        StemInter::getMedian).toList(),
                                scale.toPixelsDouble(constants.minBeamGap))) {
                    logger.debug("{} not linked to {}", stem, beam);
                    sig.removeEdge(r);
                }
            }
        }
    }

    //-------------//
    // isOtherBeam //
    //-------------//
    /**
     * Tell whether a stem does not touch a beam whose other stems are all on the other side.
     *
     * @param stem   the stem line, from top to bottom
     * @param beam   the middle line of the beam
     * @param height the height of the beam
     * @param others the lines of the other stems of the beam
     * @param minGap minimum distance between the stem end and the beam border
     * @return true if so
     */
    static boolean isOtherBeam (Line2D stem,
                                Line2D beam,
                                double height,
                                List<Line2D> others,
                                double minGap)
    {
        final double yBeam = LineUtil.yAtX(beam, stem.getX1());
        final boolean below = (stem.getY1() + stem.getY2()) > (2 * yBeam);
        final double gap = (below ? (stem.getY1() - yBeam) : (yBeam - stem.getY2())) - (height / 2);

        return (gap >= minGap) && !others.isEmpty() && others.stream().allMatch(
                other -> ((other.getY1() + other.getY2()) > (2 * LineUtil.yAtX(
                        beam,
                        other.getX1()))) != below);
    }

    //---------------//
    // undoWrongStem //
    //---------------//
    /**
     * Undo the link of the head, if it failed, if its new stem is not as long as expected, if
     * this stem belongs to heads of another duration, if it is just a part of a previous stem, if
     * it goes the other way or if it brings a hollow head to a beam.
     *
     * @param head     the head just linked
     * @param oldLinks the previous links of all stems
     * @param oldStems the previous stems
     * @return true if the link was undone
     */
    private boolean undoWrongStem (HeadInter head,
                                   Set<Relation> oldLinks,
                                   Set<Inter> oldStems)
    {
        final List<Relation> links = new ArrayList<>(
                sig.getRelations(head, HeadStemRelation.class));
        links.removeAll(oldLinks);

        for (Relation rel : links) {
            final StemInter stem = (StemInter) sig.getOppositeInter(head, rel);
            final Line2D median = stem.getMedian();
            final int y = head.getCenter().y;
            final boolean onBeam = sig.hasRelation(stem, BeamStemRelation.class);

            if (!isMixed(getGoodHeads(stem), Collections.singletonList(head)) //
                    && !(onBeam && (head.getShape() == Shape.NOTEHEAD_VOID)) //
                    && !isPartOfStem(stem, oldStems) //
                    && !isReversed(stem, head, ((HeadStemRelation) rel).getHeadSide()) //
                    && (onBeam || (Math.max(
                            y - median.getY1(),
                            median.getY2() - y) >= scale.toPixelsDouble(
                                    constants.minStemLength)))) {
                return false;
            }
        }

        // Undo everything, including the links just made between previous stems and heads or beams
        final Set<Relation> newLinks = getStemLinks();
        newLinks.removeAll(oldLinks);
        sig.removeAllEdges(newLinks);

        for (Inter stem : sig.inters(StemInter.class)) {
            if (!oldStems.contains(stem)) {
                stem.remove();
            }
        }

        for (HorizontalSide hSide : HorizontalSide.values()) {
            head.getLinker().getSLinkers().get(hSide).setLinked(
                    sig.getRelations(head, HeadStemRelation.class).stream().anyMatch(
                            rel -> ((HeadStemRelation) rel).getHeadSide() == hSide));
        }

        return true;
    }

    //--------------//
    // getStemLinks //
    //--------------//
    private Set<Relation> getStemLinks ()
    {
        final Set<Relation> links = new HashSet<>(sig.relations(HeadStemRelation.class));
        links.addAll(sig.relations(BeamStemRelation.class));

        return links;
    }

    //-------------//
    // linkToChord //
    //-------------//
    /**
     * Link the head to the stem of the closest aligned head, if it goes away from our head.
     * <p>
     * Two voices may start together, each one with its own stem: up for the upper head, down for
     * the lower one. So we check that the head has no stem of its own in the other direction.
     *
     * @param head     the head to link
     * @param checkInk true to check that the head has no stem of its own
     */
    private void linkToChord (HeadInter head,
                              boolean checkInk)
    {
        final ChordLink up = findChordLink(head, TOP);
        final ChordLink down = findChordLink(head, BOTTOM);

        if ((up == null) && (down == null)) {
            return;
        }

        final boolean isUp = (down == null) || ((up != null) && (up.dy <= down.dy));
        final ChordLink other = isUp ? down : up;
        final boolean onOtherSide = checkInk && hasStemOnOtherSide(
                head,
                isUp ? TOP : BOTTOM,
                other != null);
        final ChordLink link = onOtherSide ? other : (isUp ? up : down);

        if (link != null) {
            logger.debug("{} linked to the stem of its chord {}", head, link.stem);
            sig.addEdge(head, link.stem, link.rel);
            head.getLinker().getSLinkers().get(link.rel.getHeadSide()).setLinked(true);
        } else {
            logger.debug("{} has a stem of its own", head);
            ownStemHeads.add(head);
        }
    }

    //---------------//
    // findChordLink //
    //---------------//
    /**
     * Look for the closest aligned head with a stem which goes away from our head.
     *
     * @param head  the head to link
     * @param vSide where to look at: TOP for a stem up, BOTTOM for a stem down
     * @return the possible link, or null
     */
    private ChordLink findChordLink (HeadInter head,
                                     VerticalSide vSide)
    {
        final Rectangle box = head.getBounds();
        final Point center = head.getCenter();
        final double maxDx = scale.toPixelsDouble(constants.maxChordDx);
        final double minDy = scale.toPixelsDouble(constants.minChordDy);
        final double maxDy = scale.toPixelsDouble(constants.maxChordDy);
        final HorizontalSide hSide = (vSide == TOP) ? RIGHT : LEFT;
        ChordLink best = null;

        for (Inter inter : retriever.getSystemHeads()) {
            final HeadInter other = (HeadInter) inter;
            final double dy = (other.getCenter().y - center.y) * ((vSide == TOP) ? -1 : 1);

            if ((other == head) || (other.getStaff() != head.getStaff())
                    || (Math.abs(other.getBounds().x - box.x) > maxDx) || (dy < minDy)
                    || (dy >= ((best != null) ? best.dy : maxDy)) || !other.getShape()
                            .getNoteDuration().equals(head.getShape().getNoteDuration())) {
                continue;
            }

            for (Relation r : sig.getRelations(other, HeadStemRelation.class)) {
                final StemInter stem = (StemInter) sig.getOppositeInter(other, r);

                if ((((HeadStemRelation) r).getHeadSide() != hSide) //
                        || !isNormal(other, (HeadStemRelation) r, stem)) {
                    continue;
                }

                final HeadStemRelation rel = extendedRelation(head, stem, hSide, vSide);

                if (rel != null) {
                    best = new ChordLink(stem, rel, dy);
                }
            }
        }

        return best;
    }

    //--------------------//
    // hasStemOnOtherSide //
    //--------------------//
    private boolean hasStemOnOtherSide (HeadInter head,
                                        VerticalSide vSide,
                                        boolean betweenChords)
    {
        return hasStemOnOtherSide(
                retriever.getSystem().getSheet().getPicture().getSource(Picture.SourceKey.BINARY),
                head.getBounds(),
                vSide,
                betweenChords,
                scale.getInterline(),
                scale.getMaxStem());
    }

    //--------------------//
    // hasStemOnOtherSide //
    //--------------------//
    /**
     * Tell whether the ink shows that the stem of a head does not go towards the head next to it,
     * but in the other direction.
     *
     * @param ink           the binary image
     * @param box           the bounds of the head
     * @param vSide         the direction of the stem of the next head
     * @param betweenChords true if there is also a head with such a stem in the other direction
     * @param interline     the staff interline
     * @param maxStem       the maximum stem thickness
     * @return true if so
     */
    static boolean hasStemOnOtherSide (ByteProcessor ink,
                                       Rectangle box,
                                       VerticalSide vSide,
                                       boolean betweenChords,
                                       int interline,
                                       int maxStem)
    {
        final double opposite = LostHeads.getStemInk(
                ink,
                box,
                (vSide == TOP) ? BOTTOM : TOP,
                interline,
                maxStem);

        if (opposite == 0) {
            return false;
        }

        final double same = LostHeads.getStemInk(ink, box, vSide, interline, maxStem);

        // With ink on both sides, a finger number or an accent is not as black as a stem.
        // Between two chords, both stems are true ones, so this says nothing.
        return (same == 0) || (!betweenChords && (opposite > same));
    }

    //------------------//
    // extendedRelation //
    //------------------//
    /**
     * Report the relation between the head and the stem, once this stem is extended to the head.
     *
     * @param head  the head
     * @param stem  the stem
     * @param hSide horizontal side of the head where the stem is expected
     * @param vSide vertical direction from the head to the stem tail
     * @return the relation, or null if the head is not aligned with the stem
     */
    private HeadStemRelation extendedRelation (HeadInter head,
                                               StemInter stem,
                                               HorizontalSide hSide,
                                               VerticalSide vSide)
    {
        final Line2D median = stem.getMedian();
        final Point2D ref = head.getStemReferencePoint(hSide, vSide);
        final Point2D ext = new Point2D.Double(
                LineUtil.xAtY(median, ref.getY()),
                ref.getY());
        final Line2D line = (ref.getY() < median.getY1()) ? new Line2D.Double(ext, median.getP2())
                : (ref.getY() > median.getY2()) ? new Line2D.Double(median.getP1(), ext) : median;
        final HeadStemRelation rel = HeadStemRelation.checkRelation(
                head,
                line,
                null,
                vSide,
                scale,
                retriever.getSystem().getProfile());

        return ((rel != null) && (rel.getHeadSide() == hSide)) ? rel : null;
    }

    //--------------//
    // getGoodHeads //
    //--------------//
    private List<HeadInter> getGoodHeads (StemInter stem)
    {
        final List<HeadInter> heads = new ArrayList<>();

        for (Relation r : sig.getRelations(stem, HeadStemRelation.class)) {
            final HeadInter head = (HeadInter) sig.getOppositeInter(stem, r);

            if (head.getGrade() >= constants.minHeadGrade.getValue()) {
                heads.add(head);
            }
        }

        return heads;
    }

    //--------------//
    // isPartOfStem //
    //--------------//
    /**
     * Tell whether a new stem lies on a longer stem.
     *
     * @param stem     the stem to check
     * @param oldStems the previous stems
     * @return true if so, false if the stem is itself a previous one
     */
    private boolean isPartOfStem (StemInter stem,
                                  Set<Inter> oldStems)
    {
        if (oldStems.contains(stem)) {
            return false;
        }

        final Line2D median = stem.getMedian();
        final double maxDx = scale.toPixelsDouble(constants.maxTwinDx);

        for (Inter inter : oldStems) {
            final Line2D old = ((StemInter) inter).getMedian();

            if (!inter.isRemoved() //
                    && ((old.getY2() - old.getY1()) > (median.getY2() - median.getY1())) //
                    && areTwins(old, median, maxDx, constants.minTwinOverlap.getValue())) {
                return true;
            }
        }

        return false;
    }

    //------------//
    // isReversed //
    //------------//
    /**
     * Tell whether the tail of the stem is not on the expected side of the chord: below the heads
     * for a stem on their left side, above them for a stem on their right side.
     *
     * @param stem  the stem of the chord
     * @param head  a head of the chord
     * @param hSide the side of the head where the stem is
     * @return true if so
     */
    private boolean isReversed (StemInter stem,
                                HeadInter head,
                                HorizontalSide hSide)
    {
        final Line2D median = stem.getMedian();
        double above = head.getCenter().y - median.getY1();
        double below = median.getY2() - head.getCenter().y;

        for (HeadInter h : getGoodHeads(stem)) {
            above = Math.min(above, h.getCenter().y - median.getY1());
            below = Math.min(below, median.getY2() - h.getCenter().y);
        }

        return ((hSide == RIGHT) ? (below - above) : (above - below)) > scale.toPixelsDouble(
                constants.maxSecondTail);
    }

    //---------//
    // isMixed //
    //---------//
    /**
     * Tell whether some heads have different durations, so that they cannot share a stem.
     *
     * @param some   some heads
     * @param others other heads
     * @return true if so
     */
    private static boolean isMixed (Collection<HeadInter> some,
                                    Collection<HeadInter> others)
    {
        for (HeadInter head : some) {
            for (HeadInter other : others) {
                if (!head.getShape().getNoteDuration().equals(other.getShape().getNoteDuration())) {
                    return true;
                }
            }
        }

        return false;
    }

    //-------------//
    // hasTwoTails //
    //-------------//
    /**
     * Tell whether the stem goes far away from all the heads in both directions.
     * <p>
     * Such a stem is made of the stems of two voices, one above the other.
     *
     * @param stem the stem to check
     * @param twin its twin stem
     * @return true if so
     */
    private boolean hasTwoTails (StemInter stem,
                                 StemInter twin)
    {
        final Line2D median = stem.getMedian();
        double above = Double.MAX_VALUE;
        double below = Double.MAX_VALUE;

        for (StemInter s : new StemInter[] { stem, twin }) {
            for (Relation r : sig.getRelations(s, HeadStemRelation.class)) {
                final int y = sig.getOppositeInter(s, r).getCenter().y;
                above = Math.min(above, y - median.getY1());
                below = Math.min(below, median.getY2() - y);
            }
        }

        return Math.min(above, below) > scale.toPixelsDouble(constants.maxSecondTail);
    }

    //------------//
    // mergeTwins //
    //------------//
    /**
     * Merge the stems that are the same ink, found from different heads of the same chord.
     */
    private void mergeTwins ()
    {
        final List<Inter> stems = new ArrayList<>(sig.inters(StemInter.class));
        stems.sort( (s1,
                     s2) -> {
            final boolean b1 = sig.hasRelation(s1, BeamStemRelation.class);
            final boolean b2 = sig.hasRelation(s2, BeamStemRelation.class);

            return (b1 != b2) ? (b1 ? -1 : 1)
                    : Integer.compare(s2.getBounds().height, s1.getBounds().height);
        });

        for (int i = 0; i < stems.size(); i++) {
            final StemInter stem = (StemInter) stems.get(i);

            for (int j = stems.size() - 1; j > i; j--) {
                final StemInter twin = (StemInter) stems.get(j);

                if (!areTwins(stem.getMedian(), twin.getMedian(), scale.toPixelsDouble(
                        constants.maxTwinDx), constants.minTwinOverlap.getValue())
                        || sig.hasRelation(twin, BeamStemRelation.class)
                        || (stem.getGrade() < (twin.getGrade() - constants.maxTwinLoss
                                .getValue())) || hasTwoTails(stem, twin) //
                        || isMixed(getGoodHeads(stem), getGoodHeads(twin))) {
                    continue;
                }

                boolean moved = true;

                for (Relation r : sig.getRelations(twin, HeadStemRelation.class)) {
                    final HeadInter head = (HeadInter) sig.getOppositeInter(twin, r);

                    if (sig.getRelation(head, stem, HeadStemRelation.class) == null) {
                        final HorizontalSide hSide = ((HeadStemRelation) r).getHeadSide();
                        final double dy = stem.getCenter().y - head.getCenter().y;
                        final HeadStemRelation rel = extendedRelation(
                                head,
                                stem,
                                hSide,
                                (dy > 0) ? BOTTOM : TOP);

                        if (rel != null) {
                            sig.addEdge(head, stem, rel);
                        } else {
                            moved = false;
                        }
                    }
                }

                if (moved) {
                    logger.debug("{} merged into {}", twin, stem);
                    retriever.replaceStemInter(twin, stem);
                    twin.remove();
                    stems.remove(j);
                }
            }
        }
    }

    //----------//
    // areTwins //
    //----------//
    /**
     * Tell whether two stem lines are the same one.
     *
     * @param one        first line, from top to bottom
     * @param two        second line, from top to bottom
     * @param maxDx      maximum abscissa distance
     * @param minOverlap minimum part of the shorter line which is common to both
     * @return true if so
     */
    static boolean areTwins (Line2D one,
                             Line2D two,
                             double maxDx,
                             double minOverlap)
    {
        final double top = Math.max(one.getY1(), two.getY1());
        final double bottom = Math.min(one.getY2(), two.getY2());
        final double shorter = Math.min(one.getY2() - one.getY1(), two.getY2() - two.getY1());

        if ((bottom - top) < (minOverlap * shorter)) {
            return false;
        }

        final double y = (top + bottom) / 2;

        return Math.abs(
                LineUtil.xAtY(one, y) - LineUtil.xAtY(
                        two,
                        y)) <= maxDx;
    }

    //~ Inner Classes ------------------------------------------------------------------------------

    //-----------//
    // ChordLink //
    //-----------//
    /**
     * A possible link between a head and the stem of a head next to it, at the dy distance.
     */
    private static record ChordLink(StemInter stem, HeadStemRelation rel, double dy)
    {
    }

    //-----------//
    // Constants //
    //-----------//
    private static class Constants
            extends ConstantSet
    {
        private final Constant.Ratio minRepairGrade = new Constant.Ratio(
                0.5,
                "Minimum intrinsic grade of a head to repair its stem link");

        private final Constant.Integer minDigitPitch = new Constant.Integer(
                "pitch",
                4,
                "Minimum pitch position, above or below the middle line, of a finger number");

        private final Scale.Fraction halfDigitWidth = new Scale.Fraction(
                0.62,
                "Half of the maximum width of a finger number");

        private final Scale.Fraction halfStripHeight = new Scale.Fraction(
                2.2,
                "Where to look for the ink of a finger number, above and below its center");

        private final Scale.Fraction maxDigitHeight = new Scale.Fraction(
                1.9,
                "Maximum height of a finger number");

        private final Scale.Fraction minDigitHeight = new Scale.Fraction(
                1.1,
                "Minimum height of a finger number");

        private final Scale.Fraction minDigitRow = new Scale.Fraction(
                0.35,
                "Minimum ink in a row of a finger number (wider than a stem)");

        private final Constant.Ratio minDigitRatio = new Constant.Ratio(
                1.15,
                "Minimum height / width of a finger number (a head is wider than high)");

        private final Constant.Ratio minBlackRepairGrade = new Constant.Ratio(
                0.55,
                "Minimum intrinsic grade of a black head to repair its stem link");

        private final Constant.Ratio minHeadGrade = new Constant.Ratio(
                0.5,
                "Minimum intrinsic grade of a good head on a stem");

        private final Scale.Fraction minBeamGap = new Scale.Fraction(
                0.2,
                "Minimum distance between a stem and a beam of another voice");

        private final Constant.Ratio minNormalGrade = new Constant.Ratio(
                0.35,
                "Minimum intrinsic grade of a normal head to discard a small head inside it");

        private final Scale.Fraction maxChordDx = new Scale.Fraction(
                0.25,
                "Maximum abscissa shift between aligned heads of a chord");

        private final Scale.Fraction minChordDy = new Scale.Fraction(
                0.75,
                "Minimum ordinate distance between aligned heads of a chord");

        private final Scale.Fraction maxChordDy = new Scale.Fraction(
                3.75,
                "Maximum ordinate distance between a bare head and the closest head of its chord");

        private final Scale.Fraction minStemLength = new Scale.Fraction(
                2.25,
                "Minimum length of ink for a stem behind a gap");

        private final Scale.Fraction maxNormalLength = new Scale.Fraction(
                0.75,
                "Maximum length of a wrong side stem on the other side of the head center");

        private final Constant.Ratio maxTwinLoss = new Constant.Ratio(
                0.2,
                "Maximum loss of grade when a stem is merged into its twin");

        private final Scale.Fraction maxSecondTail = new Scale.Fraction(
                1.25,
                "Maximum length of a merged stem beyond the last head center");

        private final Scale.Fraction minAccidentalDx = new Scale.Fraction(
                0.9,
                "Minimum abscissa distance between an accidental and its head");

        private final Scale.Fraction maxAccidentalDx = new Scale.Fraction(
                2.25,
                "Maximum abscissa distance between an accidental and its head");

        private final Scale.Fraction maxTwinDx = new Scale.Fraction(
                0.2,
                "Maximum abscissa distance between twin stems");

        private final Constant.Ratio minTwinOverlap = new Constant.Ratio(
                0.75,
                "Minimum part of the shorter twin stem which is common to both");
    }
}
