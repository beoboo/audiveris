//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                       L o s t H e a d s                                        //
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
import org.audiveris.omr.glyph.Glyph;
import org.audiveris.omr.glyph.GlyphFactory;
import org.audiveris.omr.glyph.Shape;
import org.audiveris.omr.math.LineUtil;
import org.audiveris.omr.run.Orientation;
import org.audiveris.omr.run.RunTable;
import org.audiveris.omr.run.RunTableFactory;
import org.audiveris.omr.sheet.Picture;
import org.audiveris.omr.sheet.Profiles;
import org.audiveris.omr.sheet.Scale;
import org.audiveris.omr.sheet.Sheet;
import org.audiveris.omr.sheet.Staff;
import org.audiveris.omr.sheet.SystemInfo;
import org.audiveris.omr.sheet.stem.StemChecker;
import org.audiveris.omr.sig.GradeImpacts;
import org.audiveris.omr.sig.SIGraph;
import org.audiveris.omr.sig.inter.AbstractBeamInter;
import org.audiveris.omr.sig.inter.BarConnectorInter;
import org.audiveris.omr.sig.inter.BarlineInter;
import org.audiveris.omr.sig.inter.BeamGroupInter;
import org.audiveris.omr.sig.inter.HeadInter;
import org.audiveris.omr.sig.inter.Inter;
import org.audiveris.omr.sig.inter.LedgerInter;
import org.audiveris.omr.sig.inter.StemInter;
import org.audiveris.omr.sig.relation.HeadStemRelation;
import org.audiveris.omr.sig.relation.Link;
import org.audiveris.omr.sig.relation.Relation;
import org.audiveris.omr.util.HorizontalSide;
import static org.audiveris.omr.util.HorizontalSide.LEFT;
import static org.audiveris.omr.util.HorizontalSide.RIGHT;
import org.audiveris.omr.util.VerticalSide;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import ij.process.ByteProcessor;

import java.awt.Point;
import java.awt.Rectangle;
import java.awt.geom.Line2D;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * Class <code>LostHeads</code> brings back the good black heads which have been removed during the
 * reduction of a system, just because they had no stem.
 * <p>
 * A black head can't live without a stem, so all the heads with no stem are removed.
 * But a head which looks really like a black head may lack its stem for some other reason:
 * <ul>
 * <li>The stem is too faint, or broken in too many pieces, to be recognized.
 * <li>The stem was found, then removed together with another reading of the same ink.
 * <li>The head was linked to the stem of its neighbor, and got separated from it.
 * </ul>
 * Once the reduction is over, if the ink of such a head is still not used by another one, this
 * class looks for the ink of its stem in the image, and
 * <ul>
 * <li>either links the head to the stem already there,
 * <li>or creates the missing stem.
 * </ul>
 * Nothing else is removed or replaced, with one exception: when the ink of the head is used by just
 * one head, a much poorer reading of it at another pitch, the good head takes its place.
 * <p>
 * A poorer head can come back too, if its stem is missing at the end of a good beam: every beam ends
 * on a stem.
 * <p>
 * Finally, once the last beams have been retrieved, a head brought back is dropped if its stem
 * crosses the ink of a beam which is still unknown.
 */
public class LostHeads
{
    //~ Static fields/initializers -----------------------------------------------------------------

    private static final Constants constants = new Constants();

    private static final Logger logger = LoggerFactory.getLogger(LostHeads.class);

    //~ Instance fields ----------------------------------------------------------------------------

    private final SystemInfo system;

    private final SIGraph sig;

    private final Sheet sheet;

    private final Scale scale;

    /** The good black heads before the reduction, best ones first. */
    private final List<HeadInter> candidates = new ArrayList<>();

    /** The poorer black heads before the reduction, best ones first. */
    private final List<HeadInter> poorCandidates = new ArrayList<>();

    /** The ledgers before the reduction. */
    private final List<LedgerInter> ledgers = new ArrayList<>();

    /** The stems, with their direction. */
    private final List<DirectedStem> stems = new ArrayList<>();

    private final List<HeadInter> rescued = new ArrayList<>();

    /** The stems created, with their ink. */
    private final Map<StemInter, StemTrace> created = new LinkedHashMap<>();

    /** The ledgers brought back. */
    private final List<LedgerInter> restoredLedgers = new ArrayList<>();

    /** The bar lines, their ink is not a stem. */
    private List<Inter> bars;

    private ByteProcessor ink;

    //~ Constructors -------------------------------------------------------------------------------

    /**
     * Creates a new <code>LostHeads</code> object, to be called before the reduction.
     *
     * @param system the system to process
     */
    public LostHeads (SystemInfo system)
    {
        this.system = system;
        sig = system.getSig();
        sheet = system.getSheet();
        scale = sheet.getScale();

        for (Inter inter : sig.inters(Shape.NOTEHEAD_BLACK)) {
            if (isGoodEnough(inter)) {
                candidates.add((HeadInter) inter);
            } else if (inter.getGrade() >= constants.minEndHeadGrade.getValue()) {
                poorCandidates.add((HeadInter) inter);
            }
        }

        final Comparator<Inter> bestFirst = Comparator.comparingDouble(Inter::getGrade).reversed() //
                .thenComparing(Inter::getId);
        Collections.sort(candidates, bestFirst);
        Collections.sort(poorCandidates, bestFirst);

        for (Staff staff : system.getStaves()) {
            for (Entry<Integer, List<LedgerInter>> entry : staff.getLedgerMap().entrySet()) {
                ledgers.addAll(entry.getValue());
            }
        }
    }

    //~ Methods ------------------------------------------------------------------------------------

    //---------//
    // restore //
    //---------//
    /**
     * Bring back the lost heads, to be called after the reduction, once the stems have been
     * trimmed to their heads and beams.
     */
    public void restore ()
    {
        if (scale.getStemScale() == null) {
            return;
        }

        final List<LostHead> losts = new ArrayList<>();
        final List<LostHead> hiddens = new ArrayList<>();

        for (HeadInter head : candidates) {
            if (head.isRemoved() && isPossible(head)) {
                (isFree(head) ? losts : hiddens).add(new LostHead(head));
            }
        }

        if (losts.isEmpty() && hiddens.isEmpty()) {
            return;
        }

        lookupInk();

        for (LostHead lost : losts) {
            lost.lookAround();
        }

        // A rescued head may give a stem to the next one, so try them again
        boolean modified;

        do {
            modified = false;

            for (LostHead lost : losts) {
                if (lost.head.isRemoved() && isFree(lost.head) && lost.rescue()) {
                    rescued.add(lost.head);
                    modified = true;
                }
            }
        } while (modified);

        // Then the heads whose ink is held by a much poorer one
        for (LostHead hidden : hiddens) {
            final HeadInter holder = getPoorHolder(hidden.head);

            if (holder != null) {
                hidden.holder = holder;
                hidden.lookAround();

                if (hidden.rescue()) {
                    rescued.add(hidden.head);
                }
            }
        }

        if (!rescued.isEmpty()) {
            restoreLedgers();
            sig.contextualize();
            logger.debug("S#{} lost heads restored: {}", system.getId(), rescued);
        }
    }

    //--------------//
    // restoreAtEnd //
    //--------------//
    /**
     * Bring back a lost head, even a poorer one, whose stem is missing at the end of a good beam.
     * <p>
     * It stays out if the next note of the beam is lost as well: with a hole in the beam, the
     * durations would no longer match the other staff.
     *
     * @param beam   the beam
     * @param side   the side where the beam has no stem
     * @param closed tells whether the beam has now a stem on this side
     * @return true if a head was brought back
     */
    public boolean restoreAtEnd (AbstractBeamInter beam,
                                 HorizontalSide side,
                                 BooleanSupplier closed)
    {
        if (scale.getStemScale() == null) {
            return false;
        }

        final Line2D median = beam.getMedian();
        final Point2D end = (side == LEFT) ? median.getP1() : median.getP2();

        for (List<HeadInter> heads : List.of(candidates, poorCandidates)) {
            for (HeadInter head : heads) {
                if (!head.isRemoved() || !isAtEnd(head.getBounds(), end) || !isPossible(head)
                        || !isFree(head) || isNextLost(head, beam)) {
                    continue;
                }

                lookupInk();

                final LostHead lost = new LostHead(head);
                lost.lookAround();

                if (!lost.rescueToward(end)) {
                    continue;
                }

                if (closed.getAsBoolean()) {
                    rescued.add(head);
                    restoreLedgers();
                    sig.contextualize();
                    logger.debug("S#{} {} restored at end of {}", system.getId(), head, beam);

                    return true;
                }

                final Set<StemInter> headStems = head.getStems();
                head.remove();
                headStems.stream().filter(stem -> !stem.isRemoved()).forEach(Inter::remove);
                stems.removeIf(directed -> directed.stem.isRemoved());
                created.keySet().removeIf(Inter::isRemoved);
            }
        }

        return false;
    }

    //-----------//
    // lookupInk //
    //-----------//
    /**
     * Prepare the ink of the image, together with the stems and the bar lines already there.
     */
    private void lookupInk ()
    {
        if (ink != null) {
            return;
        }

        ink = sheet.getPicture().getSource(Picture.SourceKey.BINARY);

        for (Inter inter : sig.inters(StemInter.class)) {
            final StemInter stem = (StemInter) inter;
            stems.add(new DirectedStem(stem, getDirection(stem)));
        }

        bars = sig.inters(
                inter -> inter instanceof BarlineInter || inter instanceof BarConnectorInter);
    }

    //---------//
    // isAtEnd //
    //---------//
    /**
     * Tell whether the stem of a head can stand at the end of a beam.
     *
     * @param box the bounds of the head
     * @param end the end of the beam
     */
    private boolean isAtEnd (Rectangle box,
                             Point2D end)
    {
        final double maxDx = scale.toPixelsDouble(constants.maxEndDx);
        final double dx = Math.min(
                Math.abs(end.getX() - box.x),
                Math.abs(end.getX() - (box.x + box.width)));
        final double dy = Math.abs(end.getY() - getMiddle(box));

        return (dx <= maxDx) && (dy >= scale.toPixelsDouble(constants.minBeamDy)) //
                && (dy <= scale.toPixelsDouble(constants.maxBeamDy));
    }

    //------------//
    // isNextLost //
    //------------//
    /**
     * Tell whether another head is lost between a head and the closest stem of its beam.
     *
     * @param head the head at the end of the beam
     * @param beam the beam
     */
    private boolean isNextLost (HeadInter head,
                                AbstractBeamInter beam)
    {
        final Rectangle box = head.getBounds();
        final double x = box.getCenterX();
        final double xStem = beam.getStems().stream().map(stem -> (double) stem.getCenter().x) //
                .min(Comparator.comparingDouble(sx -> Math.abs(sx - x))).orElse(x);

        return Stream.concat(candidates.stream(), poorCandidates.stream()) //
                .filter(other -> other.isRemoved() && isFree(other)) //
                .map(Inter::getBounds).anyMatch(b -> {
                    final double bx = b.getCenterX();
                    final double yBeam = LineUtil.yAtX(beam.getMedian(), bx);

                    return (Math.min(Math.abs(bx - x), Math.abs(bx - xStem)) > box.width) //
                            && (((bx - x) * (bx - xStem)) < 0) //
                            && (((getMiddle(b) - yBeam) * (getMiddle(box) - yBeam)) > 0) //
                            && (Math.abs(getMiddle(b) - yBeam) <= scale.toPixelsDouble(
                                    constants.maxBeamDy));
                });
    }

    //--------------//
    // dropBeamless //
    //--------------//
    /**
     * Remove again the restored heads whose stem crosses the ink of a beam which is not known, to
     * be called once all the beams have been retrieved.
     * <p>
     * Such a note would be read much too long, and would push out the end of its measure.
     *
     * @return true if some heads were removed
     */
    public boolean dropBeamless ()
    {
        boolean dropped = false;

        for (Entry<StemInter, StemTrace> entry : created.entrySet()) {
            final StemInter stem = entry.getKey();

            if (!stem.isRemoved() && stem.getBeams().isEmpty() && isBeamCrossed(entry.getValue())) {
                logger.debug("S#{} no beam for {}", system.getId(), stem);

                for (HeadInter head : new ArrayList<>(stem.getHeads())) {
                    head.remove();
                }

                if (!stem.isRemoved()) {
                    stem.remove();
                }

                dropped = true;
            }
        }

        if (dropped) {
            rescued.removeIf(Inter::isRemoved);

            for (LedgerInter ledger : restoredLedgers) {
                if (!ledger.isRemoved() && !isNeeded(ledger)) {
                    ledger.remove();
                }
            }

            sig.contextualize();
        }

        return dropped;
    }

    //--------------//
    // getDirection //
    //--------------//
    /**
     * Report the direction of a stem, according to the location of its heads.
     *
     * @param stem the stem
     * @return -1 for stem up, +1 for stem down
     */
    private static int getDirection (StemInter stem)
    {
        final Rectangle box = stem.getBounds();
        final double yHeads = stem.getHeads().stream() //
                .mapToDouble(head -> getMiddle(head.getBounds())).average().orElse(getMiddle(box));

        return (yHeads < getMiddle(box)) ? 1 : -1;
    }

    //---------//
    // getBeam //
    //---------//
    /**
     * Look for the first beam which could end a stem, when the ink of this stem is very poor.
     * <p>
     * The other stems of this beam must come from the same side.
     *
     * @param trace the ink of the stem
     * @return ordinate of the beam, or null
     */
    private Double getBeam (StemTrace trace)
    {
        final double x = trace.getX();
        final double y = trace.getHeadOrdinate();
        final double margin = scale.toPixelsDouble(constants.maxBeamDx);
        final double min = scale.toPixelsDouble(constants.minBeamDy);
        final double max = scale.toPixelsDouble(constants.maxBeamDy);
        Double best = null;

        for (Inter inter : sig.inters(AbstractBeamInter.class)) {
            final AbstractBeamInter beam = (AbstractBeamInter) inter;
            final Line2D median = beam.getMedian();

            if ((x < (median.getX1() - margin)) || (x > (median.getX2() + margin))) {
                continue;
            }

            final double yBeam = LineUtil.yAtX(median, x);
            final double dy = (yBeam - y) * trace.dir;

            if ((dy <= min) || (dy >= max) || ((best != null) && (dy > ((best - y) * trace.dir)))) {
                continue;
            }

            final int side = beam.getStems().stream() //
                    .mapToInt(stem -> getDirectedStem(stem).dir).sum();

            if ((side * trace.dir) > 0) {
                best = yBeam;
            }
        }

        return ((best != null) //
                && (trace.getPartRatio(best) >= constants.minBeamInkRatio.getValue()) //
                && (trace.getOppositeInk() <= constants.maxOppositeInk.getValue())) ? best : null;
    }

    //-----------------//
    // getDirectedStem //
    //-----------------//
    private DirectedStem getDirectedStem (StemInter stem)
    {
        for (DirectedStem directed : stems) {
            if (directed.stem == stem) {
                return directed;
            }
        }

        throw new IllegalStateException("Unknown stem " + stem);
    }

    //-----------//
    // getMiddle //
    //-----------//
    private static double getMiddle (Rectangle box)
    {
        return box.y + (box.height / 2.0);
    }

    //---------------//
    // getPoorHolder //
    //---------------//
    /**
     * Report the only head which uses the ink of the provided head, if it is a much poorer reading
     * of this ink, at another pitch.
     *
     * @param head the hidden head
     * @return the poor head, or null
     */
    private HeadInter getPoorHolder (HeadInter head)
    {
        final Rectangle box = head.getBounds();
        final List<Inter> holders = sig.inters(HeadInter.class).stream() //
                .filter(other -> isSameInk(box, other.getBounds())).toList();

        if (holders.size() != 1) {
            return null;
        }

        final HeadInter holder = (HeadInter) holders.get(0);

        // A head on the other side of the stem would no longer be one step away
        for (Relation rel : sig.getRelations(holder, HeadStemRelation.class)) {
            final HorizontalSide side = ((HeadStemRelation) rel).getHeadSide();

            if (hasHead((StemInter) sig.getEdgeTarget(rel), side.opposite(), other -> true)) {
                return null;
            }
        }

        final boolean oval = (holder.getShape() == Shape.NOTEHEAD_BLACK) //
                || (holder.getShape() == Shape.NOTEHEAD_VOID);

        return (oval && (holder.getStaff() == head.getStaff()) //
                && isPoorReading(
                        holder.getGrade(),
                        holder.getIntegerPitch(),
                        head.getGrade(),
                        head.getIntegerPitch())) ? holder : null;
    }

    //---------//
    // hasHead //
    //---------//
    /**
     * Tell whether a stem has some head on the provided side which fulfills a condition.
     */
    private boolean hasHead (StemInter stem,
                             HorizontalSide headSide,
                             Predicate<HeadInter> predicate)
    {
        for (Relation rel : sig.getRelations(stem, HeadStemRelation.class)) {
            if ((((HeadStemRelation) rel).getHeadSide() == headSide) //
                    && predicate.test((HeadInter) sig.getEdgeSource(rel))) {
                return true;
            }
        }

        return false;
    }

    //--------//
    // isFree //
    //--------//
    /**
     * Check that the ink of the provided head is not used by another head.
     *
     * @param head the lost head
     * @return true if so
     */
    private boolean isFree (HeadInter head)
    {
        final Rectangle box = head.getBounds();

        return sig.inters(HeadInter.class).stream().noneMatch(
                other -> isSameInk(box, other.getBounds()));
    }

    //----------//
    // isNeeded //
    //----------//
    /**
     * Tell whether a ledger is needed by a rescued head.
     */
    private boolean isNeeded (LedgerInter ledger)
    {
        final Rectangle box = ledger.getBounds();
        final Staff staff = ledger.getStaff();
        final int pitch = Staff.getLedgerPitchPosition(
                Staff.getLedgerLineIndex(staff.pitchPositionOf(ledger.getCenter())));

        return rescued.stream().anyMatch(head -> {
            final int headPitch = head.getIntegerPitch();

            return (head.getStaff() == staff) //
                    && (Integer.signum(headPitch) == Integer.signum(pitch)) //
                    && (Math.abs(headPitch) >= Math.abs(pitch)) //
                    && (xOverlap(box, head.getBounds()) > (box.width / 2));
        });
    }

    //------------//
    // isPossible //
    //------------//
    /**
     * Check that there can be a head at this location.
     *
     * @param head the lost head
     * @return true if so
     */
    private boolean isPossible (HeadInter head)
    {
        final Rectangle box = head.getBounds();
        final Staff staff = head.getStaff();
        final double x = box.getCenterX();
        final double y = getMiddle(box);

        if ((x < staff.getHeaderStop()) || (x > (staff.getAbscissa(RIGHT) - scale.toPixelsDouble(
                constants.minEndDx)))) {
            return false;
        }

        for (HeadInter falseHead : system.getFalseHeads()) {
            if (isSameInk(box, falseHead.getBounds())) {
                return false;
            }
        }

        // A blob in a beam, or between two beams
        for (Inter inter : sig.inters(AbstractBeamInter.class)) {
            final AbstractBeamInter beam = (AbstractBeamInter) inter;
            final Line2D median = beam.getMedian();

            if ((x >= median.getX1()) && (x <= median.getX2()) //
                    && (Math.abs(LineUtil.yAtX(median, x) - y) <= beam.getHeight())) {
                return false;
            }
        }

        return true;
    }

    //---------------//
    // isBeamCrossed //
    //---------------//
    /**
     * Tell whether there is ink as thick as a beam along a stem.
     */
    static boolean isBeamCrossed (StemTrace trace)
    {
        return trace.getMaxThick() >= constants.minBeamThick.getValue();
    }

    //---------------//
    // isPoorReading //
    //---------------//
    /**
     * Tell whether a head is a much poorer reading, at another pitch, of the ink of a better head.
     *
     * @param poorGrade grade of the head which holds the ink
     * @param poorPitch its pitch
     * @param grade     grade of the head hidden by it
     * @param pitch     its pitch
     */
    static boolean isPoorReading (double poorGrade,
                                  int poorPitch,
                                  double grade,
                                  int pitch)
    {
        return (poorPitch != pitch) && (poorGrade <= (grade - constants.minGradeGap.getValue()));
    }

    //-------------//
    // isCleanStem //
    //-------------//
    /**
     * Tell whether the ink is clearly a stem, perhaps a short one.
     */
    static boolean isCleanStem (StemTrace trace)
    {
        return (trace.getMaxHole() <= constants.maxCleanHole.getValue()) //
                && ((isStem(trace) && (trace.getLength() >= constants.minCleanLength.getValue()))
                        || ((trace.getLength() >= constants.minShortLength.getValue()) //
                                && (trace.getNarrowLength() >= constants.minShortNarrowLength
                                        .getValue()) //
                                && (trace.getRatio() >= constants.minShortInkRatio.getValue())));
    }

    //------------//
    // getStemInk //
    //------------//
    /**
     * Report the ratio of ink along the stem which seems to start at the provided head.
     *
     * @param ink       the binary image
     * @param box       the bounds of the head
     * @param vSide     where the stem tail is: TOP for a stem on the right side of the head, BOTTOM
     *                  for a stem on its left side
     * @param interline the staff interline
     * @param maxStem   the maximum stem thickness
     * @return the ratio of ink, or 0 if this ink is not enough for a stem
     */
    public static double getStemInk (ByteProcessor ink,
                                     Rectangle box,
                                     VerticalSide vSide,
                                     int interline,
                                     int maxStem)
    {
        final StemTrace trace = StemTrace.trace(
                ink,
                box,
                (vSide == VerticalSide.TOP) ? -1 : 1,
                interline,
                maxStem);

        return (isStem(trace) || isCleanStem(trace)) ? trace.getRatio() : 0;
    }

    //--------------//
    // isGoodEnough //
    //--------------//
    /**
     * Tell whether a head is good enough to be brought back, whatever its location.
     *
     * @param head the head to check
     * @return true if so
     */
    public static boolean isGoodEnough (Inter head)
    {
        return (head.getShape() == Shape.NOTEHEAD_BLACK) //
                && (head.getGrade() >= constants.minHeadGrade.getValue());
    }

    //--------//
    // isLink //
    //--------//
    /**
     * Tell whether there is enough ink to link a head to a stem which already exists there.
     */
    static boolean isLink (StemTrace trace)
    {
        return (trace.getRatio() >= constants.minInkRatio.getValue()) //
                && (trace.getLength() >= constants.minLinkLength.getValue());
    }

    //--------//
    // isStem //
    //--------//
    /**
     * Tell whether there is enough ink for a new stem.
     */
    static boolean isStem (StemTrace trace)
    {
        return (trace.getRatio() >= constants.minInkRatio.getValue()) //
                && (trace.getLength() >= constants.minStemLength.getValue()) //
                && (trace.getNarrowLength() >= constants.minNarrowLength.getValue());
    }

    //-----------//
    // isSameInk //
    //-----------//
    /**
     * Tell whether two heads use the same ink.
     *
     * @param one bounds of a head
     * @param two bounds of another head
     * @return true if they overlap too much to be side by side in a chord
     */
    static boolean isSameInk (Rectangle one,
                              Rectangle two)
    {
        final Rectangle common = one.intersection(two);

        return (common.width > (constants.maxWidthOverlap.getValue() * Math.min(
                one.width,
                two.width))) && (common.height > (constants.maxHeightOverlap.getValue() * Math.min(
                        one.height,
                        two.height)));
    }

    //----------------//
    // restoreLedgers //
    //----------------//
    /**
     * Bring back the ledgers which have been removed together with the rescued heads.
     */
    private void restoreLedgers ()
    {
        for (LedgerInter ledger : ledgers) {
            if (!ledger.isRemoved()) {
                continue;
            }

            final Rectangle box = ledger.getBounds();
            final Staff staff = ledger.getStaff();
            final int index = Staff.getLedgerLineIndex(staff.pitchPositionOf(ledger.getCenter()));
            final List<LedgerInter> others = staff.getLedgers(index);

            if ((others != null) //
                    && others.stream().anyMatch(o -> xOverlap(box, o.getBounds()) > 0)) {
                continue;
            }

            if (isNeeded(ledger)) {
                sig.addVertex(ledger);
                restoredLedgers.add(ledger);
            }
        }
    }

    //----------//
    // xOverlap //
    //----------//
    private static int xOverlap (Rectangle one,
                                 Rectangle two)
    {
        return Math.min(one.x + one.width, two.x + two.width) - Math.max(one.x, two.x);
    }

    //~ Inner Classes ------------------------------------------------------------------------------

    //-----------//
    // Constants //
    //-----------//
    private static class Constants
            extends ConstantSet
    {
        private final Constant.Ratio minHeadGrade = new Constant.Ratio(
                0.7,
                "Minimum grade of a black head to be rescued");

        private final Constant.Ratio minEndHeadGrade = new Constant.Ratio(
                0.4,
                "Minimum grade of a black head to be rescued at the end of a beam");

        private final Scale.Fraction maxEndDx = new Scale.Fraction(
                0.5,
                "Maximum horizontal distance between the side of a head and the end of its beam");

        private final Constant.Ratio minGradeGap = new Constant.Ratio(
                0.2,
                "Minimum grade difference between a head and the poor one which hides it");

        private final Constant.Ratio maxWidthOverlap = new Constant.Ratio(
                0.3,
                "Maximum horizontal overlap with another head");

        private final Constant.Ratio maxHeightOverlap = new Constant.Ratio(
                0.25,
                "Maximum vertical overlap with another head");

        private final Scale.Fraction minEndDx = new Scale.Fraction(
                0.5,
                "Minimum distance from a head to the end of staff");

        private final Scale.Fraction maxBarDx = new Scale.Fraction(
                0.3,
                "Maximum horizontal distance between the ink of a bar line and the bar line");

        private final Scale.Fraction maxStemDx = new Scale.Fraction(
                0.35,
                "Maximum horizontal distance between the ink of a stem and the stem");

        private final Scale.Fraction minStemDy = new Scale.Fraction(
                0.4,
                "Minimum vertical overlap between the ink of a stem and the stem");

        private final Constant.Ratio minInkRatio = new Constant.Ratio(
                0.55,
                "Minimum ratio of ink along a stem");

        private final Constant.Double minLinkLength = new Constant.Double(
                "interline",
                1.2,
                "Minimum length of ink from a head to be linked to an existing stem");

        private final Constant.Double minStemLength = new Constant.Double(
                "interline",
                2.3,
                "Minimum length of ink for a new stem");

        private final Constant.Double minNarrowLength = new Constant.Double(
                "interline",
                0.9,
                "Minimum length of ink as wide as a stem for a new stem");

        private final Constant.Double minCleanLength = new Constant.Double(
                "interline",
                2.5,
                "Minimum length of ink for a clean stem");

        private final Constant.Double maxCleanHole = new Constant.Double(
                "interline",
                0.13,
                "Maximum hole in a clean stem");

        private final Constant.Double minShortLength = new Constant.Double(
                "interline",
                1.8,
                "Minimum length of ink for a clean short stem");

        private final Constant.Double minShortNarrowLength = new Constant.Double(
                "interline",
                1.2,
                "Minimum length of ink as wide as a stem for a clean short stem");

        private final Constant.Ratio minShortInkRatio = new Constant.Ratio(
                0.9,
                "Minimum ratio of ink along a clean short stem");

        private final Scale.Fraction minHeadDy = new Scale.Fraction(
                0.75,
                "Minimum vertical distance between two heads on the same side of a stem");

        private final Scale.Fraction maxHeadHole = new Scale.Fraction(
                0.34,
                "Maximum hole in a stem between two heads");

        private final Scale.Fraction maxSecondDy = new Scale.Fraction(
                0.6,
                "Maximum vertical distance between a head and the stem on its other side");

        private final Scale.Fraction maxBeamDx = new Scale.Fraction(
                0.3,
                "Maximum horizontal distance between a beam and the ink of its stem");

        private final Scale.Fraction minBeamDy = new Scale.Fraction(
                1.8,
                "Minimum vertical distance between a head and its beam");

        private final Scale.Fraction minLinkBeamDy = new Scale.Fraction(
                1.5,
                "Minimum vertical distance between a head and the beam of an existing stem");

        private final Scale.Fraction maxBeamDy = new Scale.Fraction(
                7,
                "Maximum vertical distance between a head and its beam");

        private final Constant.Ratio minBeamInkRatio = new Constant.Ratio(
                0.25,
                "Minimum ratio of ink along a stem which ends on a beam");

        private final Constant.Double maxOppositeInk = new Constant.Double(
                "interline",
                0.3,
                "Maximum ink on the other side of a head for a stem which ends on a beam");

        private final Constant.Double minBeamThick = new Constant.Double(
                "interline",
                0.5,
                "Minimum height of the ink beside a stem to be a beam");

        private final Constant.Ratio newStemGrade = new Constant.Ratio(
                0.5,
                "Minimum grade given to a new stem");
    }

    //--------------//
    // DirectedStem //
    //--------------//
    private static record DirectedStem(StemInter stem, int dir)
    {
        /** Side of the usual heads. */
        HorizontalSide getHeadSide ()
        {
            return (dir > 0) ? LEFT : RIGHT;
        }
    }

    //----------//
    // LostHead //
    //----------//
    private class LostHead
    {
        final HeadInter head;

        final Rectangle box;

        final double yHead;

        /** The poor head which uses the ink of this head, to be replaced, if any. */
        HeadInter holder;

        /** Ink of the possible stems. */
        final List<StemTrace> traces = new ArrayList<>();

        LostHead (HeadInter head)
        {
            this.head = head;
            box = head.getBounds();
            yHead = getMiddle(box);
        }

        //--------//
        // attach //
        //--------//
        /**
         * Bring back this head, linked to a stem.
         */
        private void attach (DirectedStem directed)
        {
            final StemInter stem = directed.stem;

            if (head.isVip() || stem.isVip()) {
                logger.info("VIP lost {} restored on {}", head, stem);
            }

            sig.addVertex(head);

            final VerticalSide tailSide = VerticalSide.of(directed.dir);
            HeadStemRelation rel = HeadStemRelation.checkRelation(
                    head,
                    stem.getMedian(),
                    null,
                    tailSide,
                    scale,
                    Profiles.MAX_VALUE);

            if (rel == null) {
                final HorizontalSide side = (stem.getCenter().x < box.getCenterX()) ? LEFT : RIGHT;
                final Point2D ref = head.getStemReferencePoint(side, tailSide);
                rel = new HeadStemRelation();
                rel.setHeadSide(side);
                rel.setInOutGaps(0, 0, Profiles.MAX_VALUE);
                rel.setExtensionPoint(
                        new Point2D.Double(
                                LineUtil.xAtY(stem.getMedian(), ref.getY()),
                                (directed.dir > 0) ? box.y : ((box.y + box.height) - 1)));
            }

            rel.setConsistency(head, stem);
            sig.addEdge(head, stem, rel);
        }

        //------------//
        // createStem //
        //------------//
        /**
         * Create a stem on the provided ink.
         *
         * @param trace the ink of the stem
         * @param yBeam ordinate of the beam to be reached, if any
         * @return the stem created
         */
        private DirectedStem createStem (StemTrace trace,
                                         Double yBeam)
        {
            final double yTail = (yBeam != null) ? getLastBeam(trace, yBeam) : trace.getTail();
            final Glyph glyph = getGlyph(trace, yTail);
            final Line2D line = trace.getLine(yTail);
            final double minGrade = constants.newStemGrade.getValue();
            final GradeImpacts impacts = new StemChecker(sheet).checkStem(glyph, Profiles.POOR);
            final StemInter stem = (impacts.getGrade() >= minGrade) ? new StemInter(glyph, impacts)
                    : new StemInter(glyph, minGrade);
            stem.setMedian(line.getP1(), line.getP2());
            sig.addVertex(stem);

            final DirectedStem directed = new DirectedStem(stem, trace.dir);
            stems.add(directed);
            attach(directed);
            stem.refineHeadEnd(trace.dir);

            if (holder == null) {
                created.put(stem, trace);
            }

            for (Link link : stem.lookupBeamLinks(system, Profiles.STANDARD)) {
                final AbstractBeamInter beam = (AbstractBeamInter) link.partner;
                final double dy = LineUtil.yAtX(beam.getMedian(), trace.getX()) - yHead;

                if ((dy * trace.dir) > scale.toPixelsDouble(constants.minBeamDy)) {
                    link.applyTo(stem);
                }
            }

            stem.refineTailEnd();

            return directed;
        }

        //---------------//
        // getOtherHeads //
        //---------------//
        /**
         * Report the heads of a stem, except the one to be replaced.
         */
        private List<HeadInter> getOtherHeads (StemInter stem)
        {
            return stem.getHeads().stream().filter(other -> other != holder).toList();
        }

        //----------//
        // getGlyph //
        //----------//
        /**
         * Report the ink found from the head to the provided ordinate.
         *
         * @param trace the ink of the stem
         * @param yTail the provided ordinate
         * @return the glyph, or null if there is no ink at all, which happens in a short gap
         */
        private Glyph getGlyph (StemTrace trace,
                                double yTail)
        {
            final StemTrace.Pixels pixels = trace.getPixels(yTail);
            final Point offset = new Point();
            final RunTable table = new RunTableFactory(Orientation.VERTICAL) //
                    .createTable(pixels.buffer()).trim(offset);

            if (table.getWeight() == 0) {
                return null;
            }

            return sheet.getGlyphIndex().registerOriginal(
                    new Glyph(pixels.left() + offset.x, pixels.top() + offset.y, table));
        }

        //-------------//
        // getLastBeam //
        //-------------//
        /**
         * Report the ordinate of the last beam in a pile of beams.
         *
         * @param trace the ink of the stem
         * @param yBeam ordinate of the first beam
         * @return ordinate of the last beam
         */
        private double getLastBeam (StemTrace trace,
                                    double yBeam)
        {
            final double margin = scale.toPixelsDouble(constants.maxBeamDx);
            final double maxDy = scale.toPixelsDouble(BeamGroupInter.getMaxYDistance());
            final double x = trace.getX();
            final List<Double> ordinates = new ArrayList<>();

            for (Inter inter : sig.inters(AbstractBeamInter.class)) {
                final Line2D median = ((AbstractBeamInter) inter).getMedian();

                if ((x >= (median.getX1() - margin)) && (x <= (median.getX2() + margin))) {
                    ordinates.add(LineUtil.yAtX(median, x));
                }
            }

            ordinates.sort(Comparator.comparingDouble(y -> y * trace.dir));

            double last = yBeam;

            for (double y : ordinates) {
                final double dy = (y - last) * trace.dir;

                if ((dy > 0) && (dy <= maxDy)) {
                    last = y;
                }
            }

            return last;
        }

        //------------//
        // isDetached //
        //------------//
        /**
         * Tell whether the stem is interrupted between this head and the next one.
         */
        private boolean isDetached (StemInter stem,
                                    StemTrace trace)
        {
            final Rectangle next = getOtherHeads(stem).stream().map(HeadInter::getBounds) //
                    .min(Comparator.comparingInt(b -> Math.abs(b.y - box.y))).orElse(null);

            if (next == null) {
                return false;
            }

            final double y1 = Math.min(yHead, getMiddle(next));
            final double y2 = Math.max(yHead, getMiddle(next));
            final int x = (int) Math.rint(trace.getX());
            final double max = scale.toPixelsDouble(constants.maxHeadHole);
            int hole = 0;

            for (int y = (int) y1; y < (int) y2; y++) {
                if (StemTrace.findInk(ink, x, y, 1) != -1) {
                    hole = 0;
                } else if (++hole >= max) {
                    return true;
                }
            }

            return false;
        }

        //------------//
        // lookAround //
        //------------//
        /**
         * Look for ink above and below this head.
         */
        void lookAround ()
        {
            final int interline = scale.getInterline();
            final double maxDx = scale.toPixelsDouble(constants.maxBarDx);

            for (int dir : new int[] { -1, 1 }) {
                final StemTrace trace = StemTrace.trace(
                        ink,
                        box,
                        dir,
                        interline,
                        scale.getMaxStem());
                final double yMin = Math.min(yHead, trace.getTail());
                final double yMax = Math.max(yHead, trace.getTail());
                final double x = trace.getX();

                if (bars.stream().map(Inter::getBounds).noneMatch(
                        b -> (x > (b.x - maxDx)) && (x < (b.x + b.width + maxDx)) //
                                && ((Math.min(yMax, b.y + b.height) - Math.max(yMin, b.y)) > (0.5
                                        * interline)))) {
                    traces.add(trace);
                }
            }
        }

        //--------//
        // rescue //
        //--------//
        /**
         * Try to bring back this head.
         *
         * @return true if successful
         */
        boolean rescue ()
        {
            double best = 0;
            Runnable action = null;
            StemInter target = null; // The stem to be linked, if it exists already

            for (DirectedStem directed : stems) {
                if (isSecond(directed)) {
                    best = 3;
                    target = directed.stem;
                    action = () -> attach(directed);

                    break;
                }
            }

            for (StemTrace trace : traces) {
                final double ratio = trace.getRatio();
                final boolean clean = isCleanStem(trace);
                final Double yBeam = (clean || isStem(trace)) ? null : getBeam(trace);
                final double yTail = (yBeam != null) ? yBeam : trace.getTail();
                final List<DirectedStem> nears = getNearStems(trace, yTail);
                final DirectedStem same = nears.stream() //
                        .filter(d -> (d.dir == trace.dir) && !d.stem.getHeads().isEmpty()) //
                        .max(Comparator.comparingInt(d -> d.stem.getBounds().height)).orElse(null);

                if (same != null) {
                    final double grade = 2 + head.getGrade();

                    if ((grade > best) && isLink(trace) && isCompatible(same, trace)) {
                        best = grade;
                        target = same.stem;
                        action = () -> {
                            attach(same);
                            extend(same, trace);
                        };
                    }
                } else if (nears.isEmpty() && (clean || (yBeam != null) || isStem(trace)) //
                        && !isAcrossHead(trace, yTail)) {
                    final double grade = (clean ? 3 : 1) + ratio;

                    if (grade > best) {
                        best = grade;
                        target = null;
                        action = () -> createStem(trace, yBeam);
                    }
                }
            }

            if (action == null) {
                return false;
            }

            if (holder == null) {
                action.run();
            } else if (isLastOnBeam(target)) {
                return false; // A wrong pitch is better than wrong durations in the whole group
            } else {
                replaceHolder(action);
            }

            return true;
        }

        //--------------//
        // isBehindHead //
        //--------------//
        /**
         * Tell whether there is another head between this one and the end of its stem.
         */
        private boolean isBehindHead (StemTrace trace,
                                      double yTail)
        {
            final double maxDx = scale.toPixelsDouble(constants.maxStemDx);
            final double x = trace.getX();

            return sig.inters(HeadInter.class).stream().map(Inter::getBounds).anyMatch(
                    b -> (x > (b.x - maxDx)) && (x < (b.x + b.width + maxDx)) //
                            && (((getMiddle(b) - yHead) * (getMiddle(b) - yTail)) < 0));
        }

        //--------------//
        // rescueToward //
        //--------------//
        /**
         * Try to bring back this head with a new stem, which goes up to the end of a beam.
         *
         * @param end the end of the beam
         * @return true if successful
         */
        boolean rescueToward (Point2D end)
        {
            for (StemTrace trace : traces) {
                if (((end.getY() - yHead) * trace.dir) <= 0) {
                    continue;
                }

                final boolean clean = isCleanStem(trace) || isStem(trace);
                final Double yBeam = clean ? null : getBeam(trace);
                final double yTail = (yBeam != null) ? yBeam : trace.getTail();

                if ((clean || (yBeam != null)) && getNearStems(trace, yTail).isEmpty() //
                        && !isBehindHead(trace, yTail)) {
                    createStem(trace, yBeam);

                    return true;
                }
            }

            return false;
        }

        //--------------//
        // isLastOnBeam //
        //--------------//
        /**
         * Tell whether the poor head is the only head of a stem with a beam, which would be lost
         * with it.
         *
         * @param target the stem to be linked to this head instead, if it exists already
         */
        private boolean isLastOnBeam (StemInter target)
        {
            return holder.getStems().stream().anyMatch(
                    stem -> (stem != target) && getOtherHeads(stem).isEmpty() //
                            && !stem.getBeams().isEmpty());
        }

        //---------------//
        // replaceHolder //
        //---------------//
        /**
         * Bring back this head in place of the poor one.
         *
         * @param action the action which brings back this head
         */
        private void replaceHolder (Runnable action)
        {
            final Set<StemInter> holderStems = holder.getStems();
            logger.debug("{} replaced by {}", holder, head);
            holder.remove(false); // Its stem may be needed
            action.run();

            for (StemInter stem : holderStems) {
                if (stem.isRemoved()) {
                    continue;
                }

                if (stem.getHeads().isEmpty()) {
                    stem.remove();
                } else {
                    stem.refineHeadEnd(getDirectedStem(stem).dir);
                }
            }
        }

        //--------//
        // extend //
        //--------//
        /**
         * Extend a stem up to this head, if needed.
         */
        private void extend (DirectedStem directed,
                             StemTrace trace)
        {
            final StemInter stem = directed.stem;
            final Rectangle stemBox = stem.getBounds();
            final int yEnd = (directed.dir > 0) ? stemBox.y : ((stemBox.y + stemBox.height) - 1);

            if (((yEnd - yHead) * directed.dir) > (box.height / 2.0)) {
                final Glyph gap = getGlyph(trace, yEnd);

                if ((stem.getGlyph() != null) && (gap != null)) {
                    final Glyph glyph = GlyphFactory.buildGlyph(
                            Arrays.asList(stem.getGlyph(), gap));
                    stem.setGlyph(sheet.getGlyphIndex().registerOriginal(glyph));
                }

                stem.refineHeadEnd(directed.dir);
            }
        }

        //--------------//
        // getNearStems //
        //--------------//
        /**
         * Report the stems located on the provided ink.
         *
         * @param trace the ink of the stem
         * @param yTail ordinate at tail
         * @return the stems found
         */
        private List<DirectedStem> getNearStems (StemTrace trace,
                                                 double yTail)
        {
            final double maxDx = scale.toPixelsDouble(constants.maxStemDx);
            final double minDy = scale.toPixelsDouble(constants.minStemDy);
            final double y1 = Math.min(yHead, yTail);
            final double y2 = Math.max(yHead, yTail);

            return stems.stream().filter(directed -> {
                final Line2D median = directed.stem.getMedian();
                final double yMin = Math.max(y1, median.getY1());
                final double yMax = Math.min(y2, median.getY2());

                return ((yMax - yMin) >= minDy) && (Math.abs(
                        LineUtil.xAtY(median, (yMin + yMax) / 2) - trace.getX()) <= maxDx);
            }).toList();
        }

        //--------------//
        // isAcrossHead //
        //--------------//
        /**
         * Tell whether a new stem would run along another head, which has its own stem.
         * <p>
         * They are both in the same chord, and this chord already has a stem.
         */
        private boolean isAcrossHead (StemTrace trace,
                                      double yTail)
        {
            final double x = trace.getX();
            final double y1 = Math.min(yHead, yTail);
            final double y2 = Math.max(yHead, yTail);

            return sig.inters(HeadInter.class).stream().filter(other -> other != holder) //
                    .map(Inter::getBounds).anyMatch(
                    b -> (x >= b.x) && (x <= (b.x + b.width)) //
                            && (getMiddle(b) > y1) && (getMiddle(b) < y2));
        }

        //--------------//
        // isCompatible //
        //--------------//
        /**
         * Tell whether this head can join the other heads of a stem.
         */
        private boolean isCompatible (DirectedStem directed,
                                      StemTrace trace)
        {
            final StemInter stem = directed.stem;
            final double minDy = scale.toPixelsDouble(constants.minHeadDy);

            return areBlack(stem) && !isOnBeam(stem) && !isDetached(stem, trace) && !hasHead(
                    stem,
                    directed.getHeadSide(),
                    other -> (other != holder) && (Math.abs(other.getBounds().y - box.y) < minDy));
        }

        //----------//
        // areBlack //
        //----------//
        private boolean areBlack (StemInter stem)
        {
            return getOtherHeads(stem).stream() //
                    .allMatch(other -> other.getShape() == Shape.NOTEHEAD_BLACK);
        }

        //----------//
        // isOnBeam //
        //----------//
        /**
         * Tell whether this head is too close to a beam of the stem, hence just a blob there.
         */
        private boolean isOnBeam (StemInter stem)
        {
            final double minDy = scale.toPixelsDouble(constants.minLinkBeamDy);
            final double x = stem.getCenter2D().getX();

            return stem.getBeams().stream().anyMatch(
                    beam -> Math.abs(LineUtil.yAtX(beam.getMedian(), x) - yHead) < minDy);
        }

        //----------//
        // isSecond //
        //----------//
        /**
         * Tell whether this head is on the other side of a stem, beside a head one step away.
         */
        private boolean isSecond (DirectedStem directed)
        {
            final Line2D median = directed.stem.getMedian();
            final double maxDx = scale.toPixelsDouble(constants.maxStemDx);
            final double maxDy = scale.toPixelsDouble(constants.maxSecondDy);

            if ((yHead <= (median.getY1() - maxDy)) || (yHead >= (median.getY2() + maxDy))) {
                return false;
            }

            final double xEdge = (directed.dir > 0) ? (box.x + box.width) : box.x;
            final int pitch = head.getIntegerPitch();

            return (Math.abs(LineUtil.xAtY(median, yHead) - xEdge) <= maxDx) //
                    && areBlack(directed.stem) //
                    && hasHead(
                            directed.stem,
                            directed.getHeadSide(),
                            other -> (other != holder) && (other.getStaff() == head.getStaff()) //
                                    && (Math.abs(other.getIntegerPitch() - pitch) == 1));
        }
    }
}
