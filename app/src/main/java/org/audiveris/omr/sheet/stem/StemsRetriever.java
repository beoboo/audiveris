//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                    S t e m R e t r i e v e r                                   //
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

import ij.process.ByteProcessor;

import org.audiveris.omr.constant.Constant;
import org.audiveris.omr.constant.ConstantSet;
import org.audiveris.omr.glyph.Glyph;
import org.audiveris.omr.glyph.GlyphGroup;
import org.audiveris.omr.glyph.Glyphs;
import org.audiveris.omr.glyph.Grades;
import org.audiveris.omr.glyph.Shape;
import org.audiveris.omr.glyph.ShapeSet;
import org.audiveris.omr.image.PixelSource;
import org.audiveris.omr.math.AreaUtil;
import org.audiveris.omr.math.GeoOrder;
import org.audiveris.omr.math.LineUtil;
import org.audiveris.omr.sheet.Picture;
import org.audiveris.omr.sheet.ProcessingSwitch;
import org.audiveris.omr.sheet.Profiles;
import org.audiveris.omr.sheet.Scale;
import org.audiveris.omr.sheet.Sheet;
import org.audiveris.omr.sheet.Staff;
import org.audiveris.omr.sheet.SystemInfo;
import org.audiveris.omr.sheet.SystemManager;
import org.audiveris.omr.sheet.stem.BeamLinker.BLinker;
import org.audiveris.omr.sheet.stem.BeamLinker.BLinker.VLinker;
import org.audiveris.omr.sheet.stem.HeadLinker.SLinker;
import org.audiveris.omr.sheet.stem.HeadLinker.SLinker.CLinker;
import org.audiveris.omr.sig.GradeUtil;
import org.audiveris.omr.sig.SIGraph;
import org.audiveris.omr.sig.inter.AbstractBeamInter;
import org.audiveris.omr.sig.inter.BarlineInter;
import org.audiveris.omr.sig.inter.BeamHookInter;
import org.audiveris.omr.sig.inter.BeamInter;
import org.audiveris.omr.sig.inter.HeadInter;
import org.audiveris.omr.sig.inter.Inter;
import org.audiveris.omr.sig.inter.Inters;
import org.audiveris.omr.sig.inter.SmallChordInter;
import org.audiveris.omr.sig.inter.StemInter;
import org.audiveris.omr.sig.relation.BarConnectionRelation;
import org.audiveris.omr.sig.relation.BeamHeadRelation;
import org.audiveris.omr.sig.relation.BeamPortion;
import org.audiveris.omr.sig.relation.BeamStemRelation;
import org.audiveris.omr.sig.relation.HeadStemRelation;
import org.audiveris.omr.sig.relation.Relation;
import org.audiveris.omr.util.Dumping;
import org.audiveris.omr.util.HorizontalSide;
import org.audiveris.omr.util.Navigable;
import org.audiveris.omr.util.StopWatch;
import org.audiveris.omr.util.VerticalSide;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.Point;
import java.awt.Rectangle;
import java.awt.geom.Area;
import java.awt.geom.Line2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.TreeMap;

/**
 * Class <code>StemsRetriever</code> processes a system to retrieve stems that connect to note
 * heads and perhaps beams.
 * <p>
 * This class defines the main component in charge of retrieving all stems in a system.
 * It uses companion classes:
 * <ul>
 * <li>{@link BeamLinker} handles all links from one beam.<br>
 * It is composed of one {@link BLinker} for each relevant location of the beam:
 * One on each beam side and one on each detected stump.
 * Depending on the configuration, a BLinker can have several {@link VLinker} dedicated to
 * vertical directions (0 for an ANCHOR with no stump, 1 for a stump pointing out of beam, 2 for
 * beam horizontal side with no stump).
 * <li>{@link HeadLinker} handles all links from one head.<br>
 * It is composed of one {@link SLinker} for each head horizontal side, each SLinker being composed
 * of one {@link CLinker} for each vertical side.
 * <li>{@link StemBuilder} handles the building of one stem for any vertical Linker
 * (VLinker or CLinker).
 * <li>{@link StemChecker} handles stem checking for StemBuilder.
 * </ul>
 * At this point in the OMR pipeline:
 * <ul>
 * <li>Beams have been identified (in BEAMS step) as well as void and black heads (in HEADS step),
 * but no flags yet (flags will be addressed later in the SYMBOLS step).
 * <li>Some stem seeds have been identified (in STEM_SEEDS step). A stem seed has a minimum length
 * and no internal vertical gap.
 * <li>We got a measurement for main and max stem thickness in the sheet (in STEM_SEEDS step).
 * </ul>
 * <h2>Phase #1: one system at a time</h2>
 * <ul>
 * <li>{@link #inspectStems()}
 * <ul>
 * <li>Gather stem seeds for the system at hand.
 * <li>Allocate one BeamLinker for each beam.
 * <li>Allocate one HeadLinker for each head.
 * <li>For every beam, inspect every VLinker and populate its StemBuilder.
 * <li>For every head, inspect every CLinker and populate its StemBuilder.
 * </ul>
 * <li>{@link #linkStems()}
 * <ul>
 * <li>First, for every beam, link each of its horizontal sides, then each of its non-side stumps.
 * <li>Second, for every head not linked to a beam, try to link on both horizontal sides using
 * {@link HeadLinker#linkSides} with increasing profile values.
 * <li>Finally, for every still-not-linked head, try to connect to some existing stem.
 * </ul>
 * </ul>
 * <h3>Phase #2: once all systems have been processed</h3>
 * <ul>
 * <li>{@link #finalizeStems()}
 * <ul>
 * <li>Purge orphan beams located between two systems: a beam with no link is discarded if its
 * counterpart in the other system has links.
 * <li>Boost beam sides: beside stems linked to a beam side, boost the related heads as well, so
 * that they can survive and the beam with them.
 * <li>Check head stems: make sure that any head exhibits at most 2 stem links (in bottom left and
 * top right corners).
 * <li>Check needed stems: heads with no stem link at all are discarded.
 * </ul>
 * </ul>
 * <h3>Possible evolutions</h3>
 * <ul>
 * <li>For rather long stems, full stem expansion driven only from the initial head or beam may be
 * difficult. In such cases, we could delegate stem expansion to some intermediate heads carefully
 * chosen.
 * </ul>
 *
 * @author Hervé Bitteur
 */
public class StemsRetriever
{
    //~ Static fields/initializers -----------------------------------------------------------------

    private static final Constants constants = new Constants();

    private static final Logger logger = LoggerFactory.getLogger(StemsRetriever.class);

    //~ Instance fields ----------------------------------------------------------------------------

    /** The dedicated system. */
    @Navigable(false)
    private final SystemInfo system;

    /** The related SIG. */
    @Navigable(false)
    private final SIGraph sig;

    /** Sheet scale. */
    @Navigable(false)
    private final Scale scale;

    /** Scale-dependent parameters. */
    private Parameters params;

    /** Stem-compatible heads for this system. */
    private List<Inter> systemHeads;

    /** Vertical seeds for this system. */
    private List<Glyph> systemSeeds;

    /** Beams and beam hooks for this system. */
    private List<Inter> systemBeams;

    /** Stems interpretations for this system. */
    private final HashMap<Glyph, StemInter> systemStems = new HashMap<>();

    /** Areas forbidden to stem candidates. */
    private final List<Area> noStemAreas;

    /** Bounds of the sign each glyph is a piece of, empty if none. */
    private final HashMap<Glyph, Rectangle> signPieces = new HashMap<>();

    /** For stem validation. */
    private StemChecker stemChecker;

    /** System(s) immediately above our system. */
    private final List<SystemInfo> systemsAbove;

    /** System(s) immediately below our system. */
    private final List<SystemInfo> systemsBelow;

    /** Maximum vertical gap, per profile level. */
    private final TreeMap<Integer, Integer> gapMap;

    /** Undefined head sides. */
    private final LinkedHashMap<Inter, Set<HorizontalSide>> undefs = new LinkedHashMap<>();

    private StopWatch watch;

    //~ Constructors -------------------------------------------------------------------------------

    /**
     * Creates a new StemsBuilder object.
     *
     * @param system the dedicated system
     */
    public StemsRetriever (SystemInfo system)
    {
        this.system = system;

        sig = system.getSig();

        Sheet sheet = system.getSheet();
        scale = sheet.getScale();

        gapMap = buildGapMap();

        noStemAreas = retrieveNoStemAreas();

        final SystemManager mgr = sheet.getSystemManager();
        systemsAbove = mgr.verticalNeighbors(system, VerticalSide.TOP);
        systemsBelow = mgr.verticalNeighbors(system, VerticalSide.BOTTOM);
    }

    //~ Methods ------------------------------------------------------------------------------------

    //--------------//
    // addStemInter //
    //--------------//
    /**
     * Record the provided stem into the system glyph-stem map.
     *
     * @param stem the provided stem
     */
    void addStemInter (StemInter stem)
    {
        if (stem.getGlyph() != null) {
            systemStems.put(stem.getGlyph(), stem);
        }
    }

    //-------------//
    // buildGapMap //
    //-------------//
    private TreeMap<Integer, Integer> buildGapMap ()
    {
        final TreeMap<Integer, Integer> map = new TreeMap<>();

        for (int p = 0; p <= Profiles.MAX_VALUE; p++) {
            map.put(p, scale.toPixels(StemChecker.getMaxYGap(p)));
        }

        logger.debug("gapMap:{}", map);

        return map;
    }

    //----------------//
    // checkHeadStems //
    //----------------//
    /**
     * A head can have links to two stems (non mutually exclusive) only when these
     * stems are compatible (head is on stem ends with one stem on bottom left and
     * one stem on top right).
     * <p>
     * Otherwise, we must clean up the configuration:
     * <ol>
     * <li>If there is a link with zero yGap, it has priority over non-zero yGap that are
     * generally due to stem extension. So cut the non-zero links.
     * <li>If there are two zero yGaps, if they are opposed on normal sides, it's OK.
     * <li>If not, cut the link to the one not on normal side.
     * <li>If there are two non-zero yGaps, cut the one with larger yGap.
     * </ol>
     *
     * @param head the note head to check
     */
    private void checkHeadStems (HeadInter head)
    {
        // Retrieve all stems connected to this head
        List<Inter> allStems = new ArrayList<>();

        for (Relation rel : sig.getRelations(head, HeadStemRelation.class)) {
            allStems.add(sig.getEdgeTarget(rel));
        }

        // List of non-conflicting stems ensembles
        List<List<Inter>> partners = sig.getPartitions(null, allStems);
        HeadStemsCleaner checker = null;

        for (List<Inter> ensemble : partners) {
            if (ensemble.size() <= 1) {
                continue;
            }

            if (checker == null) {
                checker = new HeadStemsCleaner(head);
            }

            checker.check(ensemble);
        }
    }

    //------------------//
    // checkNeededStems //
    //------------------//
    /**
     * For heads that need a stem, check there is at least one.
     *
     * @param systemHeads heads to check
     */
    private void checkNeededStems (List<Inter> systemHeads)
    {
        HeadLoop:
        for (Inter hInter : systemHeads) {
            if (ShapeSet.StemHeads.contains(hInter.getShape())) {
                if (!sig.hasRelation(hInter, HeadStemRelation.class)) {
                    final Set<HorizontalSide> hSides = undefs.get(hInter);
                    boolean linked = false;

                    if (hSides != null) {
                        final HeadInter head = (HeadInter) hInter;
                        final Point headCenter = head.getCenter();

                        for (HorizontalSide hSide : hSides) {
                            final SLinker sl = head.getLinker().getSLinkers().get(hSide);
                            logger.debug("{} undef  {}", head, sl);
                            // TODO: fix this?
                            //
                            // // If we have a VERTICAL_SEED on side, try a stem link
                            // final Glyph stump = sl.getStump();
                            //
                            // if (stump != null && stump.isVerticalSeed()) {
                            //     final Point stumpCenter = stump.getCenter();
                            //     final VerticalSide vSide = stumpCenter.y < headCenter.y
                            //             ? TOP : BOTTOM;
                            //     final CLinker cl = sl.getCornerLinker(vSide);
                            //     linked |= cl.link(0, 0, true);
                            // }
                        }
                    }

                    if (!linked) {
                        hInter.setAbnormal(true);
                    }
                }
            }
        }
    }

    //---------------//
    // finalizeBeams //
    //---------------//
    /**
     * Only when all systems have been processed, we can finalize the processing.
     */
    public void finalizeBeams ()
    {
        if (params == null) {
            params = new Parameters(system, scale);
        }

        // The abscissa-sorted stem seeds for this system
        systemSeeds = system.getGroupedGlyphs(GlyphGroup.VERTICAL_SEED);
        purgeNoStemSeeds(systemSeeds);

        new Finalizer().process();
    }

    //---------------//
    // finalizeStems //
    //---------------//
    /**
     * Final stems processing.
     */
    private void finalizeStems ()
    {
        // Check carefully multiple stem links on same head
        watch.start("checkHeadStems");
        for (Inter head : systemHeads) {
            checkHeadStems((HeadInter) head);
        }

        // Flag heads with no stem link as abnormal
        watch.start("checkNeededStems");
        checkNeededStems(systemHeads);
    }

    //-----------//
    // getGapMap //
    //-----------//
    /**
     * Report acceptable vertical gap per profile.
     *
     * @return the gapMap
     */
    TreeMap<Integer, Integer> getGapMap ()
    {
        return gapMap;
    }

    //---------------------------//
    // getMaxHeadContextualGrade //
    //---------------------------//
    /**
     * Report the maximum contextual grade for the provided head, assumed to be linked via
     * the provided head-stem relation to a perfect stem.
     *
     * @param head  head for which contextual grade is reported
     * @param hsRel relation that would stand between head and stem
     * @return head contextual grade (based only on support from a perfect stem)
     */
    double getMaxHeadContextualGrade (HeadInter head,
                                      HeadStemRelation hsRel)
    {
        final double maxStemGrade = Grades.intrinsicRatio;
        final double maxStemContrib = maxStemGrade * hsRel.getTargetRatio() - 1.0;
        final double maxCg = GradeUtil.contextual(head.getGrade(), maxStemContrib);

        return maxCg;
    }

    //----------------------//
    // getNeighboringInters //
    //----------------------//
    /**
     * From the provided collection of interpretations, retrieve all those located
     * in some item vicinity.
     *
     * @param inters  the collection of interpretations to search
     * @param itemBox bounding box of item
     * @return the set of neighboring interpretations
     */
    List<Inter> getNeighboringInters (List<? extends Inter> inters,
                                      Rectangle itemBox)
    {
        // Retrieve neighboring inters, using a box of system height and sufficiently wide,
        // just to play with a limited number of inters.
        Rectangle systemBox = system.getBounds();
        Rectangle fatBox = new Rectangle(itemBox.x, systemBox.y, itemBox.width, systemBox.height);
        fatBox.grow(params.vicinityMargin, 0);

        return Inters.intersectedInters(inters, GeoOrder.BY_ABSCISSA, fatBox);
    }

    //---------------------//
    // getNeighboringSeeds //
    //---------------------//
    /**
     * Retrieve all vertical seeds in some item vicinity.
     *
     * @return the set of neighboring seeds
     */
    Set<Glyph> getNeighboringSeeds (Rectangle itemBox)
    {
        // Retrieve neighboring stem seeds, using a box of system height and sufficiently wide,
        // just to play with a limited number of seeds.
        Rectangle systemBox = system.getBounds();
        Rectangle fatBox = new Rectangle(itemBox.x, systemBox.y, itemBox.width, systemBox.height);
        fatBox.grow(params.vicinityMargin, 0);

        return Glyphs.intersectedGlyphs(systemSeeds, fatBox);
    }

    //-----------//
    // getParams //
    //-----------//
    /**
     * Give access to the whole set of parameters used by for stem retrieval.
     *
     * @return the parameters
     */
    Parameters getParams ()
    {
        return params;
    }

    /**
     * @return the stem checker
     */
    StemChecker getStemChecker ()
    {
        return stemChecker;
    }

    //--------------//
    // getStemInter //
    //--------------//
    /**
     * Report the stem interpretation if any for the glyph at hand.
     *
     * @param glyph the underlying glyph
     * @return the existing stem interpretation if any, or null
     */
    StemInter getStemInter (Glyph glyph)
    {
        return systemStems.get(glyph);
    }

    //------------------//
    // replaceStemInter //
    //------------------//
    /**
     * Use another stem for the glyph of a stem which is about to be removed.
     *
     * @param oldStem the stem to be removed
     * @param newStem the stem to be used instead
     */
    void replaceStemInter (StemInter oldStem,
                           StemInter newStem)
    {
        if (oldStem.getGlyph() != null) {
            systemStems.put(oldStem.getGlyph(), newStem);
        }
    }

    /**
     * @return the system
     */
    SystemInfo getSystem ()
    {
        return system;
    }

    /**
     * @return the system beams
     */
    List<Inter> getSystemBeams ()
    {
        return systemBeams;
    }

    /**
     * @return the system heads
     */
    List<Inter> getSystemHeads ()
    {
        return systemHeads;
    }

    //-------------//
    // getTargetPt //
    //-------------//
    /**
     * Compute the point where the (skewed) vertical from reference point crosses the
     * provided limit.
     *
     * @param refPt reference point for stem connection
     * @param limit the end of the white space (a rather horizontal line)
     * @return the limit crossing point with skewed vertical at reference point
     */
    Point2D getTargetPt (Point2D refPt,
                         Line2D limit)
    {
        return getTargetPt(refPt, limit, system.getSheet().getSkew().getSlope());
    }

    //--------------------//
    // getTheoreticalLine //
    //--------------------//
    /**
     * Compute the (skewed) vertical line from reference point to the ordinate limit.
     *
     * @param refPt  starting reference point
     * @param yLimit ordinate limit
     * @return the theoretical line oriented from ref point to limit
     */
    Line2D getTheoreticalLine (Point2D refPt,
                               double yLimit)
    {
        return new Line2D.Double(
                refPt,
                getTargetPt(refPt, new Line2D.Double(0, yLimit, 100, yLimit)));
    }

    //--------------//
    // inspectStems //
    //--------------//
    /**
     * Inspect stems to suitable heads and beams in the system.
     * <p>
     * No link is performed, we just gather information about heads, beams, glyphs, vertical gaps.
     */
    private void inspectStems ()
    {
        logger.debug("\n{} inspectStems", system);
        stemChecker = new StemChecker(system.getSheet());

        // The abscissa-sorted stem seeds for this system
        watch.start("Seeds");
        systemSeeds = system.getGroupedGlyphs(GlyphGroup.VERTICAL_SEED);
        purgeNoStemSeeds(systemSeeds);

        // The abscissa-sorted beam (and beam hook) interpretations for this system
        watch.start("Beams linkers");
        systemBeams = sig.inters(AbstractBeamInter.class);
        Collections.sort(systemBeams, Inters.byAbscissa);

        for (Iterator<Inter> it = systemBeams.iterator(); it.hasNext();) {
            final AbstractBeamInter beam = (AbstractBeamInter) it.next();

            if (beam.getLinker() == null) {
                final BeamLinker bl = new BeamLinker(beam, this);

                if (bl.looksLikeTremolo()) {
                    // Discard this false beam.
                    it.remove();
                    beam.remove();
                } else {
                    beam.setLinker(bl);
                }
            }
        }

        // The abscissa-sorted head interpretations for this system
        watch.start("Heads linkers");
        systemHeads = sig.inters(ShapeSet.getTemplateNotesStem(system.getSheet()));
        Collections.sort(systemHeads, Inters.byAbscissa);

        for (Inter h : systemHeads) {
            HeadInter head = (HeadInter) h;
            head.setLinker(new HeadLinker(head, this)); // -> 1 SLinker/hSide (-> 1 CLinker/vSide)
        }

        // Inspect each beam stump or side to reachable heads (and other beams w/i group)
        watch.start("Beams inspection");
        for (Inter b : systemBeams) {
            AbstractBeamInter beam = (AbstractBeamInter) b;
            beam.getLinker().inspectVLinkers(); // -> 1 VLinker/beam hit if needed (+ heads)
        }

        // Inspect each head to other heads and beam
        watch.start("Heads inspection");
        for (Inter h : systemHeads) {
            HeadInter head = (HeadInter) h;
            // -> 1 VLinker if beam hit (+ other heads)
            head.getLinker().inspectCLinkers(system.getSheet().getStub().getProfile());
        }
    }

    //---------------//
    // isPieceOfSign //
    //---------------//
    /**
     * Tell whether the glyph is a piece of a small isolated sign, such as a finger number or an
     * accent, which is wider than a stem and shorter than a stem with its flag.
     * <p>
     * In a poor print, a stem may be cut into several pieces. They are not wider than a stem,
     * except for the bits of staff lines they cross, for the flag at the end of the stem and for
     * the heads.
     *
     * @param glyph the glyph to check
     * @param start the head the stem is searched from
     * @return true if so
     */
    boolean isPieceOfSign (Glyph glyph,
                           HeadInter start)
    {
        final Rectangle sign = signPieces.computeIfAbsent(glyph, this::getSignBox);

        if (sign.isEmpty()) {
            return false;
        }

        // A poor hollow head may well be a finger number, such as 0, 6 or 8
        if ((start.getShape() == Shape.NOTEHEAD_BLACK) && sign.contains(start.getCenter())) {
            return false;
        }

        final double minGrade = constants.minCutStemHeadGrade.getValue();

        for (Inter inter : systemHeads) {
            if (sign.contains(inter.getCenter()) && (inter.getGrade() >= minGrade)) {
                return false;
            }
        }

        return true;
    }

    //------------//
    // getSignBox //
    //------------//
    /**
     * Report the bounds of the small isolated sign the glyph is a piece of.
     *
     * @param glyph the glyph to check
     * @return the bounds of the sign, empty if there is no such sign
     */
    private Rectangle getSignBox (Glyph glyph)
    {
        final Picture picture = system.getSheet().getPicture();
        final Rectangle box = glyph.getBounds();
        final Rectangle ink = isolatedInk(
                picture.getSource(Picture.SourceKey.BINARY),
                box,
                scale.toPixels(constants.maxSignWidth),
                scale.toPixels(constants.maxSignHeight));

        if (ink == null) {
            return new Rectangle();
        }

        final List<Point> points = new ArrayList<>();
        final Rectangle sign = connectedInk(
                picture.getSource(Picture.SourceKey.NO_STAFF),
                ink,
                box,
                ink.width,
                ink.height,
                points::add);

        return ((sign != null) && (sign.width >= scale.toPixels(constants.minSignWidth)) //
                && !isFlagLike(sign, points, box, scale.toPixels(constants.minFlagWidth))) ? sign
                        : new Rectangle();
    }

    //------------//
    // isFlagLike //
    //------------//
    /**
     * Tell whether the vertical piece stands on the left border of its ink, as a stem does with its
     * flag.
     * <p>
     * This is also the case for the left side of a finger number such as 5, 6 or 8, but its right
     * side goes from top to bottom, while a flag goes away from one end of the stem. And the left
     * side of an accent is not as high as the accent.
     *
     * @param ink      bounds of the whole ink
     * @param points   the points of the whole ink
     * @param piece    bounds of the vertical piece
     * @param minWidth minimum width of a flag
     * @return true if so
     */
    static boolean isFlagLike (Rectangle ink,
                               Collection<Point> points,
                               Rectangle piece,
                               int minWidth)
    {
        final int left = piece.x - ink.x;
        final int right = (ink.x + ink.width) - (piece.x + piece.width);

        if ((left > 1) || (right < minWidth) || (piece.height < (ink.height * constants.minFlagStem
                .getValue()))) {
            return false;
        }

        // Vertical extent of the right third
        int top = Integer.MAX_VALUE;
        int bottom = Integer.MIN_VALUE;

        for (Point p : points) {
            if ((3 * (p.x - ink.x)) >= (2 * ink.width)) {
                top = Math.min(top, p.y);
                bottom = Math.max(bottom, p.y);
            }
        }

        return (bottom - top + 1) <= (ink.height * constants.maxFlagExtent.getValue());
    }

    //-------------//
    // isolatedInk //
    //-------------//
    /**
     * Report the bounds of the connected ink found in the provided box.
     *
     * @param source    the binary image
     * @param box       where to start from
     * @param maxWidth  maximum width of the connected ink
     * @param maxHeight maximum height of the connected ink
     * @return the bounds of the connected ink, or null if larger than the maximum values
     */
    static Rectangle isolatedInk (ByteProcessor source,
                                  Rectangle box,
                                  int maxWidth,
                                  int maxHeight)
    {
        final Rectangle image = new Rectangle(0, 0, source.getWidth(), source.getHeight());

        return connectedInk(source, image, box, maxWidth, maxHeight, p -> {});
    }

    //--------------//
    // connectedInk //
    //--------------//
    /**
     * Report the bounds of the connected ink found in the provided box.
     *
     * @param source    the binary image
     * @param limits    where to look at
     * @param box       where to start from
     * @param maxWidth  maximum width of the connected ink
     * @param maxHeight maximum height of the connected ink
     * @param consumer  called on each point of the connected ink
     * @return the bounds of the connected ink, or null if larger than the maximum values
     */
    static Rectangle connectedInk (ByteProcessor source,
                                   Rectangle limits,
                                   Rectangle box,
                                   int maxWidth,
                                   int maxHeight,
                                   Consumer<Point> consumer)
    {
        final Deque<Point> todo = new ArrayDeque<>();
        final Set<Point> seen = new HashSet<>();
        final Rectangle image = limits.intersection(
                new Rectangle(0, 0, source.getWidth(), source.getHeight()));

        for (int y = box.y; y < (box.y + box.height); y++) {
            for (int x = box.x; x < (box.x + box.width); x++) {
                final Point p = new Point(x, y);

                if (image.contains(p) && (source.get(x, y) == PixelSource.FOREGROUND)) {
                    todo.add(p);
                    seen.add(p);
                }
            }
        }

        Rectangle ink = null;

        while (!todo.isEmpty()) {
            final Point p = todo.remove();
            final Rectangle pixel = new Rectangle(p.x, p.y, 1, 1);
            consumer.accept(p);
            ink = (ink == null) ? pixel : ink.union(pixel);

            if ((ink.width > maxWidth) || (ink.height > maxHeight)) {
                return null;
            }

            for (int dy = -1; dy <= 1; dy++) {
                for (int dx = -1; dx <= 1; dx++) {
                    final Point q = new Point(p.x + dx, p.y + dy);

                    if (image.contains(q) && (source.get(q.x, q.y) == PixelSource.FOREGROUND)
                            && seen.add(q)) {
                        todo.add(q);
                    }
                }
            }
        }

        return ink;
    }

    //----------------//
    // isInNoStemArea //
    //----------------//
    /**
     * Report whether the provided box lies too much in a so-called noStemArea, that is on a
     * 2-staff barline or its connector.
     *
     * @param box the box of a stem candidate (seed or full stem)
     * @return true if so
     */
    boolean isInNoStemArea (Rectangle box)
    {
        final double boxSize = box.width * box.height;

        for (Area noStem : noStemAreas) {
            if (noStem.intersects(box)) {
                // Compute intersection over noStem area
                Area intersection = new Area(box);
                intersection.intersect(noStem);
                Rectangle2D interBox = intersection.getBounds2D();
                double interSize = interBox.getWidth() * interBox.getHeight();

                Rectangle2D barBox = noStem.getBounds2D();
                double barSize = barBox.getWidth() * barBox.getHeight();

                final double ratio = interSize / Math.min(barSize, boxSize);

                if (ratio > params.maxBarOverlap) {
                    return true;
                }
            }
        }

        return false;
    }

    //-----------//
    // linkStems //
    //-----------//
    /**
     * Try to actually link from beams and from heads.
     */
    private void linkStems ()
    {
        logger.debug("\n{} linkStems", system);
        stemChecker = new StemChecker(system.getSheet());

        // Beams first
        systemBeams = sig.inters(AbstractBeamInter.class);
        Collections.sort(systemBeams, Inters.byReverseWidth); // Link longest beams first

        watch.start("Beams sides linking");
        for (Iterator<Inter> it = systemBeams.iterator(); it.hasNext();) {
            final AbstractBeamInter beam = (AbstractBeamInter) it.next();

            boolean ok = beam.getLinker().linkSides(system.getProfile());
            if (!ok) {
                logger.debug("Cannot link both sides of {}", beam);
                it.remove();
            }
        }

        watch.start("Beams stumps linking");
        for (Iterator<Inter> it = systemBeams.iterator(); it.hasNext();) {
            final AbstractBeamInter beam = (AbstractBeamInter) it.next();
            beam.getLinker().linkStumps(system.getProfile());
        }

        // Heads second
        watch.start("Heads linking phase 1");
        systemHeads = sig.inters(ShapeSet.getTemplateNotesStem(system.getSheet()));
        Collections.sort(systemHeads, Inters.byReverseGrade);
        final List<HeadInter> unlinkedHeads = new ArrayList<>();

        for (Inter h : systemHeads) {
            final HeadInter head = (HeadInter) h;
            if (!head.getLinker().linkSides(Profiles.STRICT, system.getProfile(), undefs, false)) {
                unlinkedHeads.add(head);
            }
        }

        watch.start("Heads linking phase 2");
        for (HeadInter head : unlinkedHeads) {
            head.getLinker().linkSides(Profiles.STRICT, system.getProfile(), undefs, true);
        }

        watch.start("Heads linking phase 3");
        final List<HeadInter> heads = new ArrayList<>();
        systemHeads.forEach(h -> heads.add((HeadInter) h));
        Collections.sort(systemHeads, Inters.byAbscissa); // Needed to look up heads around a head
        new StemRepairer(this).process(heads);
        Collections.sort(systemHeads, Inters.byReverseGrade);
    }

    //---------//
    // process //
    //---------//
    public void process ()
    {
        watch = new StopWatch("StemsRetriever.process S#" + system.getId());

        if (params == null) {
            params = new Parameters(system, scale);
        }

        inspectStems();
        linkStems();
        finalizeStems();
        purgeBareSmallHeads();

        if (constants.printWatch.isSet()) {
            watch.print();
        }
    }

    //----------//
    // flagArea //
    //----------//
    /**
     * Report the area where a flag is expected for a stem: on the right side of the stem,
     * from the stem end which is away from the head.
     *
     * @param stemBox   the stem bounds
     * @param headBelow true if the head is at the bottom of the stem
     * @param width     the area width
     * @param height    the area height (limited by the stem height)
     * @return the area to check for flag ink
     */
    static Rectangle flagArea (Rectangle stemBox,
                               boolean headBelow,
                               int width,
                               int height)
    {
        final int h = Math.min(height, stemBox.height);
        final int y = headBelow ? stemBox.y : ((stemBox.y + stemBox.height) - h);

        return new Rectangle(stemBox.x + stemBox.width, y, width, h);
    }

    //------------//
    // hasFlagInk //
    //------------//
    /**
     * Tell whether there is some ink where the flag of the provided stem would be.
     *
     * @param stem the stem to check
     * @param head a head linked to the stem
     * @param ink  the sheet image without staff lines
     * @return true if enough ink is found
     */
    private boolean hasFlagInk (StemInter stem,
                                HeadInter head,
                                ByteProcessor ink)
    {
        final Rectangle stemBox = stem.getBounds();
        final boolean headBelow = head.getCenter().y > (stemBox.y + (stemBox.height / 2));
        final Rectangle area = flagArea(
                stemBox,
                headBelow,
                params.flagAreaWidth,
                params.flagAreaHeight).intersection(
                        new Rectangle(0, 0, ink.getWidth(), ink.getHeight()));
        int weight = 0;

        for (int y = area.y; y < (area.y + area.height); y++) {
            for (int x = area.x; x < (area.x + area.width); x++) {
                if (ink.get(x, y) == PixelSource.FOREGROUND) {
                    weight++;
                }
            }
        }

        return weight >= params.minFlagInkWeight;
    }

    //-----------------------//
    // getStavesOfSmallNotes //
    //-----------------------//
    /**
     * Report the staves where at least one beam is linked to a run of normal notes printed small.
     * <p>
     * At this point, two small heads alone could still be pieces of larger symbols.
     *
     * @return the set of staves, perhaps empty
     */
    private Set<Staff> getStavesOfSmallNotes ()
    {
        final Set<Staff> staves = new LinkedHashSet<>();

        for (Inter inter : sig.inters(AbstractBeamInter.class)) {
            final List<Integer> abscissae = new ArrayList<>();
            Staff staff = null;
            int beamCount = 1;

            for (StemInter stem : ((AbstractBeamInter) inter).getStems()) {
                for (HeadInter head : stem.getHeads()) {
                    if (head.getShape().isSmallHead()) {
                        abscissae.add(head.getCenter().x);
                        beamCount = Math.max(beamCount, stem.getBeams().size());
                        staff = head.getStaff();

                        break; // One head per stem is enough
                    }
                }
            }

            if ((abscissae.size() > 2) && SmallChordInter.isPlainRun(
                    abscissae,
                    beamCount,
                    scale)) {
                staves.add(staff);
            }
        }

        return staves;
    }

    //---------------------//
    // purgeBareSmallHeads //
    //---------------------//
    /**
     * Discard the small heads that nothing designates as grace notes.
     * <p>
     * Unless the {@link ProcessingSwitch#smallHeads} switch is set, a small head is looked up
     * only as the head of a grace note, and a grace note has a flag or a small beam.
     * The small template being small enough to match a piece of a larger symbol, even a piece
     * of a standard head, a small head candidate is discarded right now, before it can compete
     * with any other candidate, unless:
     * <ul>
     * <li>It is linked to a stem which is linked to a beam that accepts small heads,
     * <li>Or it is linked to a stem with no beam, and there is some ink where the flag would be.
     * Whether this ink is a flag is known in the SYMBOLS step.
     * <li>Or it is linked to a stem, on a staff where some beam groups show that normal notes are
     * printed small, see {@link SmallChordInter#isPlainRun}.
     * </ul>
     * A stem left with neither head nor beam is discarded as well.
     */
    private void purgeBareSmallHeads ()
    {
        final Sheet sheet = system.getSheet();

        if (sheet.getStub().getProcessingSwitches().getValue(ProcessingSwitch.smallHeads)) {
            return;
        }

        final ByteProcessor ink = sheet.getPicture().getSource(Picture.SourceKey.NO_STAFF);
        final Set<Staff> smallStaves = getStavesOfSmallNotes();

        for (Inter inter : sig.inters(HeadInter.class)) {
            final HeadInter head = (HeadInter) inter;

            if (!head.getShape().isSmallHead() || head.isRemoved()) {
                continue;
            }

            final List<StemInter> stems = new ArrayList<>();
            boolean designated = false;

            for (Relation rel : sig.getRelations(head, HeadStemRelation.class)) {
                final StemInter stem = (StemInter) sig.getOppositeInter(head, rel);
                final Set<AbstractBeamInter> stemBeams = stem.getBeams();
                stems.add(stem);

                if (stemBeams.isEmpty()) {
                    designated |= hasFlagInk(stem, head, ink);
                } else {
                    for (AbstractBeamInter beam : stemBeams) {
                        designated |= BeamLinker.acceptsSmallHead(beam);
                    }
                }
            }

            designated |= !stems.isEmpty() && smallStaves.contains(head.getStaff());

            if (!designated) {
                if (head.isVip()) {
                    logger.info("VIP no flag, no small beam for {}", head);
                }

                head.remove();

                for (StemInter stem : stems) {
                    if (!stem.isRemoved() && stem.getHeads().isEmpty() && stem.getBeams()
                            .isEmpty()) {
                        stem.remove();
                    }
                }
            }
        }
    }

    //------------------//
    // purgeNoStemSeeds //
    //------------------//
    /**
     * In the provided seeds collection, remove the ones that are located in so-called
     * noStemAreas.
     *
     * @param seeds the collection to purge
     */
    private void purgeNoStemSeeds (List<Glyph> seeds)
    {
        seeds.removeIf(seed -> isInNoStemArea(seed.getBounds()));
    }

    //---------------------//
    // retrieveNoStemAreas //
    //---------------------//
    /**
     * Remember those inters that candidate stems cannot compete with.
     * <p>
     * Typically, these are 2-staff barlines with their connector.
     *
     * @return list of no-stem areas, sorted by abscissa
     */
    private List<Area> retrieveNoStemAreas ()
    {
        final List<Area> areas = new ArrayList<>();

        for (Inter barline : sig.inters(BarlineInter.class)) {
            Set<Relation> connections = sig.getRelations(barline, BarConnectionRelation.class);

            for (Relation connection : connections) {
                BarlineInter source = (BarlineInter) sig.getEdgeSource(connection);

                if (source == barline) {
                    // Top area
                    areas.add(barline.getArea());

                    // Bottom area
                    BarlineInter target = (BarlineInter) sig.getEdgeTarget(connection);
                    areas.add(target.getArea());

                    // Middle area
                    Line2D median = new Line2D.Double(
                            source.getMedian().getP2(),
                            target.getMedian().getP1());
                    double width = 0.5 * (source.getWidth() + target.getWidth());
                    Area middle = AreaUtil.verticalRibbon(median, width);
                    areas.add(middle);
                }
            }
        }

        // Sort by abscissa
        Collections.sort(
                areas,
                (Area a1,
                 Area a2) -> Double.compare(
                         a1.getBounds2D().getMinX(),
                         a2.getBounds2D().getMinX()));

        return areas;
    }

    //----------//
    // toString //
    //----------//
    @Override
    public String toString ()
    {
        return new StringBuilder(getClass().getSimpleName()).append("{S#").append(system.getId())
                .append('}').toString();
    }

    //~ Static Methods -----------------------------------------------------------------------------

    //----------//
    // getLimit //
    //----------//
    /**
     * Report closer beam limit, according to corner vertical direction.
     *
     * @param beam the beam or hook of interest
     * @param yDir vertical direction from reference point
     * @return the top or bottom beam limit, according to dir
     */
    private static Line2D getLimit (AbstractBeamInter beam,
                                    int yDir)
    {
        return beam.getBorder(VerticalSide.of(yDir));
    }

    //-------------//
    // getTargetPt //
    //-------------//
    /**
     * Compute the point where the (skewed) vertical from reference point crosses the
     * provided limit.
     *
     * @param refPt reference point for stem connection
     * @param limit the end of the white space (a rather horizontal line)
     * @param slope global sheet slope
     * @return the limit crossing point with skewed vertical at reference point
     */
    public static Point2D getTargetPt (Point2D refPt,
                                       Line2D limit,
                                       double slope)
    {
        final Point2D p2 = new Point2D.Double(refPt.getX() - (100 * slope), refPt.getY() + 100);

        return LineUtil.intersection(refPt, p2, limit.getP1(), limit.getP2());
    }

    //------------------//
    // sortBeamsFromRef //
    //------------------//
    /**
     * Sort the provided beams vertically from the reference point.
     *
     * @param refPt starting reference point
     * @param yDir  vertical direction from reference point
     * @param beams the beams to sort
     */
    public static void sortBeamsFromRef (Point2D refPt,
                                         int yDir,
                                         List<Inter> beams)
    {
        if (beams.isEmpty()) {
            return;
        }

        final double slope = beams.get(0).getSig().getSystem().getSheet().getSkew().getSlope();

        Comparator<Inter> fromRef = (i1,
                                     i2) ->
        {
            final AbstractBeamInter b1 = (AbstractBeamInter) i1;
            final AbstractBeamInter b2 = (AbstractBeamInter) i2;
            return Double.compare(
                    yDir * (getTargetPt(refPt, getLimit(b1, yDir), slope).getY() - refPt.getY()),
                    yDir * (getTargetPt(refPt, getLimit(b2, yDir), slope).getY() - refPt.getY()));
        };

        Collections.sort(beams, fromRef);
    }

    //~ Inner Classes ------------------------------------------------------------------------------

    //-----------//
    // Constants //
    //-----------//
    private static class Constants
            extends ConstantSet
    {
        private final Constant.Boolean printWatch = new Constant.Boolean(
                false,
                "Should we print out the stop watch?");

        private final Scale.Fraction minSignWidth = new Scale.Fraction(
                0.45,
                "Minimum width of an isolated sign (wider than a stem)");

        private final Scale.Fraction minFlagWidth = new Scale.Fraction(
                0.25,
                "Minimum width of a flag, on the right side of its stem");

        private final Constant.Ratio minFlagStem = new Constant.Ratio(
                0.7,
                "Minimum height of the piece of stem, with respect to stem and flag");

        private final Constant.Ratio maxFlagExtent = new Constant.Ratio(
                0.8,
                "Maximum height of the right side of a flag, with respect to stem and flag");

        private final Scale.Fraction maxSignWidth = new Scale.Fraction(
                1.15,
                "Maximum width of an isolated sign (narrower than a head)");

        private final Scale.Fraction maxSignHeight = new Scale.Fraction(
                1.6,
                "Maximum height of an isolated sign (shorter than a stem with its flag)");

        private final Scale.Fraction maxCutStemTailLg = new Scale.Fraction(
                4.75,
                "Maximum tail length when adding a last piece to a stem already long enough");

        private final Constant.Ratio minCutStemHeadGrade = new Constant.Ratio(
                0.4,
                "Minimum intrinsic grade of a head to look for its beam behind a cut in the stem");

        private final Scale.Fraction flagAreaWidth = new Scale.Fraction(
                0.7,
                "Width of the area checked for flag ink, on the right of a small head stem");

        private final Scale.Fraction flagAreaHeight = new Scale.Fraction(
                1.5,
                "Height of the area checked for flag ink, from the stem end away from head");

        private final Scale.AreaFraction minFlagInkWeight = new Scale.AreaFraction(
                0.08,
                "Minimum ink weight in the flag area of a small head stem");

        private final Scale.Fraction vicinityMargin = new Scale.Fraction(
                1.0,
                "Rough abscissa margin when looking for neighbors above and below in the system");

        private final Constant.Double slopeMargin = new Constant.Double(
                "tangent",
                0.015,
                "Margin around slope to define lookup areas");

        private final Constant.Ratio maxBarOverlap = new Constant.Ratio(
                0.25,
                "Maximum stem overlap area ratio on a connected barline");

        private final Scale.Fraction maxBeamSideDx = new Scale.Fraction(
                0.25,
                "Maximum horizontal dx around beam sides to catch sibling groups");

        private final Scale.Fraction maxBeamGroupDy = new Scale.Fraction(
                5.0,
                "Maximum vertical gap between two beam groups on same stem");

        private final Scale.Fraction minBeamHeadDy = new Scale.Fraction(
                1.0,
                "Minimum vertical distance between beam and head");

        private final Scale.Fraction maxBeamLinkerDx = new Scale.Fraction(
                0.25,
                "Maximum horizontal distance to reuse a beam linker");

        private final Scale.Fraction halfBeamLuDx = new Scale.Fraction(
                0.3,
                "Half dx for beam lookup area for stem and heads");

        private final Scale.Fraction minSeedContrib = new Scale.Fraction(
                0.5,
                "Minimum seed vertical contribution to stem");

        private final Scale.Fraction maxBeamSeedDx = new Scale.Fraction(
                0.1,
                "Maximum horizontal gap between beam and seed");

        private final Constant.Ratio maxBeamSeedDyRatio = new Constant.Ratio(
                0.25,
                "Maximum vertical gap between beam and seed as ratio of max gap with stem");

        private final Scale.Fraction minBeamStemsDx = new Scale.Fraction(
                1.0,
                "Minimum horizontal distance between two stems on the same beam");

        private final Scale.Fraction minBeamStumpDy = new Scale.Fraction(
                0.5,
                "Minimum stump length above and below beam group");

        private final Scale.Fraction maxLineSeedDx = new Scale.Fraction(
                0.15,
                "Maximum distance from stem seed to theoretical line");

        private final Scale.Fraction maxLineSectionDx = new Scale.Fraction(
                0.3,
                "Maximum distance from section center to target line");

        private final Scale.Fraction maxLineGlyphDx = new Scale.Fraction(
                0.2,
                "Maximum distance from glyph centroid to current stem line");

        private final Scale.Fraction maxStemAlignmentDx = new Scale.Fraction(
                0.15,
                "Maximum dx between aligned stem seeds");

        private final Scale.Fraction maxStemAlignmentDy = new Scale.Fraction(
                4.0,
                "Maximum dy to check for aligned stem seeds");

        private final Scale.Fraction minHeadHeadDy = new Scale.Fraction(
                0.25,
                "Minimum vertical distance between two heads on a stem");

        private final Scale.Fraction maxHeadSeedDy = new Scale.Fraction(
                0.25,
                "Maximum vertical gap between seed & head reference point");

        private final Scale.Fraction stumpAreaDy = new Scale.Fraction(
                0.2,
                "Height of stump lookup area in head corner");

        private final Scale.Fraction stumpAreaDxIn = new Scale.Fraction(
                0.1,
                "Inside half width of stump lookup area");

        private final Scale.Fraction stumpAreaDxOut = new Scale.Fraction(
                0.1,
                "Outside half width of stump lookup area");

        private final Scale.Fraction minHeadStumpDy = new Scale.Fraction(
                0.5,
                "Minimum stump length away from head corner reference");

        private final Scale.Fraction minLinkerLength = new Scale.Fraction(
                0.85,
                "Minimum concrete length for a linker");

        private final Constant.Ratio artificialStemGrade = new Constant.Ratio(
                0.4,
                "Default grade for an artificial stem");
    }

    //-----------//
    // Finalizer //
    //-----------//
    /**
     * This class is to be run after a pass of {@link #inspectStems} and
     * {@link #linkStems} on all systems.
     */
    private class Finalizer
    {
        private final StopWatch watch = new StopWatch(
                "StemsRetriever.finalizer S#" + system.getId());

        /** Longest length of relevant beam stem as observed in our system. */
        int maxStemLength = Integer.MIN_VALUE;

        /** Collection of standard beams in current system. */
        final List<AbstractBeamInter> beams;

        ////** Typical abscissa gap among stem/heads along a beam. */
        ///final Integer typicalBeamGap;
        /** The abscissa-sorted head interpretations for this system. */
        final List<Inter> systemHeads = sig.inters(
                ShapeSet.getTemplateNotesStem(system.getSheet()));

        public Finalizer ()
        {
            watch.start("<init>");
            Collections.sort(systemHeads, Inters.byAbscissa);

            beams = getStandardBeams();
            ///typicalBeamGap = typicalBeamStemsDx();
        }

        //----------------//
        // boostBeamSides //
        //----------------//
        /**
         * Boost stems and heads, if any, found on each horizontal side of the provided
         * (good) beam.
         *
         * @param beam provided beam
         */
        private void boostBeamSides (Inter beam)
        {
            if (!beam.isGood()) {
                return;
            }

            for (Relation r : sig.getRelations(beam, BeamStemRelation.class)) {
                final BeamStemRelation bsRel = (BeamStemRelation) r;

                if (bsRel.getBeamPortion() != BeamPortion.CENTER) {
                    StemInter stem = (StemInter) sig.getEdgeTarget(bsRel);
                    // Nota: Stem is already boosted via specific BeamStemRelation

                    // Boost heads as well, at least the rather good ones
                    for (Relation rr : sig.getRelations(stem, HeadStemRelation.class)) {
                        final HeadStemRelation hsRel = (HeadStemRelation) rr;
                        final HeadInter head = (HeadInter) sig.getEdgeSource(hsRel);

                        if (!head.getShape().isSmallHead()) {
                            final double grade = 0.5 * (bsRel.getGrade() + hsRel.getGrade());
                            sig.addEdge(beam, head, new BeamHeadRelation(grade, true));
                        }
                    }
                }
            }
        }

        //--------------------//
        // getCrossSystemBeam //
        //--------------------//
        /**
         * Report another beam instance, if any, found in a system above or below with the
         * same underlying glyph.
         *
         * @param beam the beam at hand
         * @return the other beam (in a different system/sig) or null if not found
         */
        private AbstractBeamInter getCrossSystemBeam (AbstractBeamInter beam)
        {
            final Point center = beam.getCenter();
            final Glyph glyph = beam.getGlyph();

            if (glyph == null) {
                return null;
            }

            if (!systemsAbove.isEmpty()) {
                if (center.y < system.getFirstStaff().getFirstLine().yAt(center.x)) {
                    for (SystemInfo syst : systemsAbove) {
                        for (Inter b : syst.getSig().inters(BeamInter.class)) {
                            if (b.getGlyph() == glyph) {
                                return (AbstractBeamInter) b;
                            }
                        }
                    }
                }
            }

            if (!systemsBelow.isEmpty()) {
                if (center.y > system.getLastStaff().getLastLine().yAt(center.x)) {
                    for (SystemInfo syst : systemsBelow) {
                        for (Inter b : syst.getSig().inters(BeamInter.class)) {
                            if (b.getGlyph() == glyph) {
                                return (AbstractBeamInter) b;
                            }
                        }
                    }
                }
            }

            return null;
        }

        /**
         * Retrieve all the standard (non-small) beams in system.
         *
         * @return the collection of relevant beams
         */
        private List<AbstractBeamInter> getStandardBeams ()
        {
            final List<AbstractBeamInter> found = new ArrayList<>();

            for (Inter beam : sig.inters(AbstractBeamInter.class)) {
                if (beam instanceof BeamInter || beam instanceof BeamHookInter) {
                    found.add((AbstractBeamInter) beam);
                }
            }

            return found;
        }

        public void process ()
        {
            // Purge cross-system orphan beams
            watch.start("beam purge");
            purgeOrphanBeams();

            // Boost beam sides
            watch.start("beam sides");
            for (AbstractBeamInter beam : beams) {
                boostBeamSides(beam);
            }

            if (constants.printWatch.isSet()) {
                watch.print();
            }
        }

        //------------------//
        // purgeOrphanBeams //
        //------------------//
        /**
         * Purge any beam with no stem linked if it has a counterpart in other system
         * and this counterpart beam has stems linked.
         * <p>
         * This method can be called only when all systems have been linked.
         */
        private void purgeOrphanBeams ()
        {
            for (Iterator<AbstractBeamInter> it = beams.iterator(); it.hasNext();) {
                final AbstractBeamInter beam = it.next();

                if (beam.isVip()) {
                    logger.info("VIP {} purgeOrphanBeams", beam);
                }

                if (beam.getStems().isEmpty()) {
                    // Beam located between systems?
                    AbstractBeamInter crossBeam = getCrossSystemBeam(beam);

                    if (crossBeam != null) {
                        if (!crossBeam.getStems().isEmpty()) {
                            if (beam.isVip()) {
                                logger.info("VIP {} discarding cross system {}", system, beam);
                            }

                            beam.remove();
                            it.remove();
                        }
                    }
                }
            }
        }
    }

    //------------//
    // Parameters //
    //------------//
    /**
     * Class <code>Parameters</code> gathers all pre-scaled constants.
     */
    static class Parameters
    {
        final double slopeMargin;

        final double maxBarOverlap;

        final int maxHeadOutDx;

        final int maxHeadInDx;

        final int vicinityMargin;

        final int minHeadHeadDy;

        final int minSeedContrib;

        final int maxHeadSeedDy;

        final int stumpAreaDy;

        final double stumpAreaDxIn;

        final double stumpAreaDxOut;

        final int mainStemThickness;

        final int maxStemThickness;

        final int minBeamHeadDy;

        final int maxBeamLinkerDx;

        final double halfBeamLuDx;

        final int maxBeamSideDx;

        final int maxBeamGroupDy;

        final double maxBeamSeedDx;

        final int minBeamStumpDy;

        final int minHeadStumpDy;

        final double maxBeamSeedDyRatio;

        final int minBeamStemsDx;

        final double maxLineSeedDx;

        final double maxLineSectionDx;

        final double maxLineGlyphDx;

        final int minChunkWeight;

        final double minCutStemHeadGrade;

        final int maxCutStemTailLg;

        final int minStemTailLg;

        final int bestStemTailLg;

        final int minLinkerLength;

        final double maxStemAlignmentDx;

        final double maxStemAlignmentDy;

        final double artificialStemGrade;

        final int flagAreaWidth;

        final int flagAreaHeight;

        final int minFlagInkWeight;

        /**
         * Creates a new Parameters object.
         *
         * @param scale the scaling factor
         */
        Parameters (SystemInfo system,
                    Scale scale)
        {
            final int profile = system.getProfile();

            slopeMargin = constants.slopeMargin.getValue();
            maxBarOverlap = constants.maxBarOverlap.getValue();
            vicinityMargin = scale.toPixels(constants.vicinityMargin);

            minHeadHeadDy = scale.toPixels(constants.minHeadHeadDy);
            minSeedContrib = scale.toPixels(constants.minSeedContrib);
            maxHeadSeedDy = scale.toPixels(constants.maxHeadSeedDy);
            maxHeadOutDx = scale.toPixels(HeadStemRelation.getXOutGapMaximum(profile));
            maxHeadInDx = scale.toPixels(HeadStemRelation.getXInGapMaximum(profile));

            stumpAreaDy = scale.toPixels(constants.stumpAreaDy);
            stumpAreaDxIn = scale.toPixelsDouble(constants.stumpAreaDxIn);
            stumpAreaDxOut = scale.toPixelsDouble(constants.stumpAreaDxOut);

            minBeamHeadDy = scale.toPixels(constants.minBeamHeadDy);
            maxBeamLinkerDx = scale.toPixels(constants.maxBeamLinkerDx);
            halfBeamLuDx = scale.toPixelsDouble(constants.halfBeamLuDx);

            maxBeamSideDx = scale.toPixels(constants.maxBeamSideDx);
            maxBeamGroupDy = scale.toPixels(constants.maxBeamGroupDy);

            maxBeamSeedDx = scale.toPixels(constants.maxBeamSeedDx);
            maxBeamSeedDyRatio = constants.maxBeamSeedDyRatio.getValue();

            minBeamStemsDx = scale.toPixels(constants.minBeamStemsDx);

            minBeamStumpDy = scale.toPixels(constants.minBeamStumpDy);
            minHeadStumpDy = scale.toPixels(constants.minHeadStumpDy);

            mainStemThickness = scale.getStemThickness();
            maxStemThickness = scale.getMaxStem();
            maxLineSeedDx = scale.toPixelsDouble(constants.maxLineSeedDx);
            maxLineSectionDx = scale.toPixelsDouble(constants.maxLineSectionDx);
            maxLineGlyphDx = scale.toPixelsDouble(constants.maxLineGlyphDx);
            maxStemAlignmentDx = scale.toPixelsDouble(constants.maxStemAlignmentDx);
            maxStemAlignmentDy = scale.toPixelsDouble(constants.maxStemAlignmentDy);

            minChunkWeight = scale.getStemThickness(); // Not too stupid...

            minCutStemHeadGrade = constants.minCutStemHeadGrade.getValue();
            maxCutStemTailLg = scale.toPixels(constants.maxCutStemTailLg);
            minStemTailLg = scale.toPixels(StemInter.minTailLength());
            bestStemTailLg = scale.toPixels(StemInter.bestTailLength());

            minLinkerLength = scale.toPixels(constants.minLinkerLength);

            artificialStemGrade = constants.artificialStemGrade.getValue();
            flagAreaWidth = scale.toPixels(constants.flagAreaWidth);
            flagAreaHeight = scale.toPixels(constants.flagAreaHeight);
            minFlagInkWeight = scale.toPixels(constants.minFlagInkWeight);

            if (logger.isDebugEnabled()) {
                new Dumping().dump(this);
            }
        }
    }
}
