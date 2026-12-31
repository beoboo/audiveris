//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                   S y m b o l s B u i l d e r                                  //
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

import org.audiveris.omr.classifier.Classifier;
import org.audiveris.omr.classifier.Evaluation;
import org.audiveris.omr.classifier.ShapeClassifier;
import org.audiveris.omr.constant.Constant;
import org.audiveris.omr.constant.ConstantSet;
import org.audiveris.omr.glyph.Glyph;
import org.audiveris.omr.glyph.GlyphCluster;
import org.audiveris.omr.glyph.GlyphGroup;
import org.audiveris.omr.glyph.GlyphLink;
import org.audiveris.omr.glyph.Glyphs;
import org.audiveris.omr.glyph.Grades;
import org.audiveris.omr.glyph.Shape;
import org.audiveris.omr.glyph.ShapeSet;
import org.audiveris.omr.math.GeoUtil;
import org.audiveris.omr.sheet.ProcessingSwitch;
import org.audiveris.omr.sheet.Scale;
import org.audiveris.omr.sheet.Sheet;
import org.audiveris.omr.sheet.Staff;
import org.audiveris.omr.sheet.SystemInfo;
import org.audiveris.omr.sheet.rhythm.Measure;
import org.audiveris.omr.sig.SIGraph;
import org.audiveris.omr.sig.inter.AbstractBeamInter;
import org.audiveris.omr.sig.inter.AbstractChordInter;
import org.audiveris.omr.sig.inter.BeamGroupInter;
import org.audiveris.omr.sig.inter.HeadChordInter;
import org.audiveris.omr.sig.inter.HeadInter;
import org.audiveris.omr.sig.inter.Inter;
import org.audiveris.omr.sig.inter.OctaveShiftInter;
import org.audiveris.omr.sig.inter.SmallChordInter;
import org.audiveris.omr.sig.inter.StemInter;
import org.audiveris.omr.sig.inter.WordInter;
import org.audiveris.omr.sig.relation.BeamPortion;
import org.audiveris.omr.sig.relation.BeamStemRelation;
import org.audiveris.omr.sig.relation.Exclusion;
import org.audiveris.omr.sig.relation.Relation;
import org.audiveris.omr.util.Dumping;
import org.audiveris.omr.util.Navigable;
import org.audiveris.omr.util.StopWatch;
import org.audiveris.omr.util.Translator;

import org.jgrapht.alg.connectivity.ConnectivityInspector;
import org.jgrapht.graph.SimpleGraph;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.Rectangle;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Class <code>SymbolsBuilder</code> is in charge, at system level, of retrieving all
 * possible symbols interpretations.
 *
 * @author Hervé Bitteur
 */
public class SymbolsBuilder
{
    //~ Static fields/initializers -----------------------------------------------------------------

    private static final Constants constants = new Constants();

    private static final Logger logger = LoggerFactory.getLogger(SymbolsBuilder.class);

    private static final Translator ct = new Translator();

    //~ Instance fields ----------------------------------------------------------------------------

    /** The dedicated system. */
    @Navigable(false)
    private final SystemInfo system;

    /** The related sheet. */
    @Navigable(false)
    private final Sheet sheet;

    /** Shape classifier to use. */
    private final Classifier classifier = ShapeClassifier.getInstance();

    /** Companion factory for symbols inters. */
    private final InterFactory factory;

    /** Areas where fine glyphs may be needed. */
    private final List<Rectangle> fineBoxes = new ArrayList<>();

    /** All the symbol interpretations created by this builder. */
    private final List<Inter> symbols = new ArrayList<>();

    /** Helper for the numbers of octave shifts. */
    private OctaveSigns octaveSigns;

    /** Scale-dependent global constants. */
    private final Parameters params;

    //~ Constructors -------------------------------------------------------------------------------

    /**
     * Creates a new SymbolsBuilder object.
     *
     * @param system  the dedicated system
     * @param factory the dedicated symbol factory
     */
    public SymbolsBuilder (SystemInfo system,
                           InterFactory factory)
    {
        this.system = system;
        this.factory = factory;

        sheet = system.getSheet();

        params = new Parameters(sheet.getScale());
    }

    //~ Methods ------------------------------------------------------------------------------------

    //--------------//
    // buildSymbols //
    //--------------//
    /**
     * Find all possible interpretations of symbols composed from available system glyphs.
     * <p>
     * <b>Synopsis:</b>
     * <ol>
     * <li>retrieveFineBoxes() // Retrieve areas around small chords
     * <li>getSymbolsGlyphs() // Retrieve all glyphs usable for symbols
     * <li>buildLinks() // Build graph with distances
     * <li>processClusters(): // Group connected glyphs into clusters
     * <ol>
     * <li>FOREACH cluster of connected glyphs:
     * <ol>
     * <li>cluster.decompose() // Decompose cluster into all subsets
     * <li>FOREACH subset process(subset):
     * <ol>
     * <li>build compound glyph // Build one compound glyph per subset
     * <li>evaluateGlyph(compound) // Run shape classifier on compound
     * <li>FOREACH acceptable evaluation:
     * <ol>
     * <li>interFactory.create(eval, glyph) // Create inter(s) related to evaluation
     * </ol>
     * </ol>
     * </ol>
     * </ol>
     * </ol>
     *
     * @param optionalsMap the optional (weak) glyphs per system
     * @param octaveSigns  helper for the numbers of octave shifts
     */
    public void buildSymbols (Map<SystemInfo, List<Glyph>> optionalsMap,
                              OctaveSigns octaveSigns)
    {
        this.octaveSigns = octaveSigns;

        final StopWatch watch = new StopWatch("buildSymbols system #" + system.getId());
        logger.debug("System#{} buildSymbols", system.getId());

        // Identify areas for fine glyphs
        watch.start("retrieveFineBoxes");
        retrieveFineBoxes();

        // Retrieve all candidate glyphs
        watch.start("getSymbolsGlyphs");

        final List<Glyph> glyphs = getSymbolsGlyphs(optionalsMap);

        // Formalize glyphs relationships in a system-level graph
        watch.start("buildLinks");

        final SimpleGraph<Glyph, GlyphLink> systemGraph = Glyphs.buildLinks(glyphs, params.maxGap);

        // Process all sets of connected glyphs
        watch.start("processClusters");
        processClusters(systemGraph);

        // Small chords which nothing confirms as grace chords
        watch.start("settleSmallChords");
        settleSmallChords();

        if (constants.printWatch.isSet()) {
            watch.print();
        }
    }

    //---------------//
    // evaluateGlyph //
    //---------------//
    /**
     * Evaluate a provided glyph and create all acceptable inter instances.
     *
     * @param glyph the glyph to evaluate
     */
    private void evaluateGlyph (Glyph glyph)
    {
        if (glyph.getId() == 0) {
            glyph = sheet.getGlyphIndex().registerOriginal(glyph);
        }

        logger.debug("evaluateGlyph on {}", glyph);

        if (glyph.isVip()) {
            logger.info("VIP evaluateGlyph on {}", glyph);
        }

        final Point2D center = glyph.getCenter2D();
        final Staff closestStaff = system.getClosestStaff(center); // Just an indication!

        if (closestStaff == null) {
            return;
        }

        Evaluation[] evals = poolFlagSizes(
                poolClefSizes(
                        classifier.evaluate(
                                glyph,
                                system,
                                constants.maxEvaluationCount.getValue(),
                                Grades.symbolMinGrade,
                                EnumSet.of(Classifier.Condition.CHECKED))));

        final Glyph number = OctaveSigns.removeDot(glyph, sheet.getScale());
        final Evaluation octave = evaluateOctave(number, closestStaff);

        if (octave != null) {
            glyph = (number.getId() != 0) ? number
                    : sheet.getGlyphIndex().registerOriginal(number);
            evals = new Evaluation[] { octave };
        } else {
            final Glyph mark = MarkShape.isRest(evals) ? glyph
                    : MarkShape.removeDigit(glyph, sheet.getInterline());

            if (mark != glyph) {
                glyph = sheet.getGlyphIndex().registerOriginal(mark);
            }

            evals = MarkShape.evaluate(glyph, evals, sheet.getInterline());
        }

        // Create one interpretation for each acceptable evaluation
        final SIGraph sig = system.getSig();
        final List<Inter> createdInters = new ArrayList<>();

        for (Evaluation eval : evals) {
            try {
                final Staff staff = ShapeSet.OctaveShifts.contains(eval.shape) ? getOctaveStaff(
                        glyph,
                        closestStaff) : closestStaff;

                if (staff == null) {
                    continue; // This octave shift belongs to the other system
                }

                final Inter created = factory.create(eval, glyph, staff);

                if (created != null) {
                    // Set exclusion with all competitors already created for the same glyph
                    for (Inter other : createdInters) {
                        sig.insertExclusion(other, created, Exclusion.ExclusionCause.OVERLAP);
                    }

                    createdInters.add(created);
                    symbols.add(created);

                    if ((eval.shape == Shape.MARCATO) || (eval.shape == Shape.MARCATO_BELOW)) {
                        removeMarcatoWord(created);
                    }
                }
            } catch (Exception ex) {
                logger.warn(ct.trans("error.in.glyph.evaluation", ex), ex);
            }
        }
    }

    //----------------//
    // evaluateOctave //
    //----------------//
    /**
     * Evaluate a provided glyph as the number of an octave shift, if a dashed line follows it.
     *
     * @param glyph        the glyph to evaluate
     * @param closestStaff the staff closest to the glyph
     * @return the evaluation as an octave shift, or null
     */
    private Evaluation evaluateOctave (Glyph glyph,
                                       Staff closestStaff)
    {
        if (!OctaveSigns.hasSizeOf8(glyph.getBounds(), sheet.getScale()) //
                || (closestStaff.distanceTo(glyph.getCenter()) <= 0)) {
            return null;
        }

        final Evaluation octave = OctaveSigns.pool(
                Arrays.asList(
                        classifier.evaluate(
                                glyph,
                                system,
                                constants.maxOctaveEvaluationCount.getValue(),
                                0,
                                EnumSet.noneOf(Classifier.Condition.class))));

        if ((octave == null) || (OctaveShiftInter.findDashes(glyph, closestStaff) == null)) {
            return null;
        }

        return octave;
    }

    //----------------//
    // getOctaveStaff //
    //----------------//
    /**
     * Report the staff an octave shift applies to.
     * <p>
     * A glyph located between two systems is evaluated in both.
     *
     * @param glyph        the number of the octave shift
     * @param closestStaff the closest staff in this system
     * @return the staff, or null if it is in another system
     */
    private Staff getOctaveStaff (Glyph glyph,
                                  Staff closestStaff)
    {
        final Rectangle dashes = OctaveShiftInter.findDashes(glyph, closestStaff);

        if ((octaveSigns == null) || (dashes == null)) {
            return closestStaff;
        }

        final Staff staff = octaveSigns.chooseStaff(
                glyph.getBounds(),
                dashes.x + dashes.width,
                sheet);

        if (staff == null) {
            return closestStaff;
        }

        return (staff.getSystem() == system) ? staff : null;
    }

    //---------------//
    // poolClefSizes //
    //---------------//
    /**
     * Pool the grades the classifier gave to the two sizes of the same clef.
     * <p>
     * G_CLEF and G_CLEF_SMALL (and F_CLEF and F_CLEF_SMALL) are one and the same clef for the
     * music, they differ only in drawn size. On a clef change printed at an intermediate size, the
     * classifier may split its confidence between the two (observed: G_CLEF_SMALL 0.50 and
     * G_CLEF 0.34 on the same glyph). Kept as two competing interpretations, neither reaches
     * {@link Grades#minContextualGrade} and the clef change is lost, although the classifier is
     * confident (0.84) that the glyph is a treble clef.
     * <p>
     * So, when both sizes of a clef are found among the evaluations, the better one receives the
     * sum of both grades and the other one is dropped.
     *
     * @param evals the evaluations for a glyph, by decreasing grade
     * @return the evaluations, with at most one size per clef
     */
    static Evaluation[] poolClefSizes (Evaluation[] evals)
    {
        final List<Evaluation> kept = new ArrayList<>(evals.length);

        for (Evaluation eval : evals) {
            final Shape twin = clefSizeTwin(eval.shape);
            Evaluation pooled = null;

            if (twin != null) {
                for (Evaluation k : kept) {
                    if (k.shape == twin) {
                        pooled = k;

                        break;
                    }
                }
            }

            if (pooled != null) {
                pooled.grade = Math.min(1.0, pooled.grade + eval.grade);
            } else {
                kept.add(eval);
            }
        }

        return kept.toArray(new Evaluation[0]);
    }

    //---------------//
    // poolFlagSizes //
    //---------------//
    /**
     * Let the small flags benefit from the grade the classifier gave to the standard single
     * flag of the same direction.
     * <p>
     * A flag is small because it is on the stem of a small head, and only there can a small flag
     * be linked. So, when the classifier hesitates on the size (observed on the thin slashed flag
     * of a grace note: FLAG_1 0.21 and SMALL_FLAG_SLASH 0.16), the grade given to the standard
     * size also tells that the glyph is a flag, and it is added to the best small flag of the same
     * direction. If the classifier proposed no small flag at all, a plain small flag is proposed
     * with the grade of the standard one.
     * <p>
     * The standard flag is left untouched: on a standard stem, nothing changes.
     *
     * @param evals the evaluations for a glyph, by decreasing grade
     * @return the evaluations, by decreasing grade
     */
    static Evaluation[] poolFlagSizes (Evaluation[] evals)
    {
        final List<Evaluation> list = new ArrayList<>(Arrays.asList(evals));
        boolean modified = false;

        for (boolean up : new boolean[] { true, false }) {
            final Shape stdShape = up ? Shape.FLAG_1 : Shape.FLAG_1_DOWN;
            final List<Shape> smallShapes = up ? ShapeSet.SmallFlagsUp : ShapeSet.SmallFlagsDown;
            Evaluation std = null;
            Evaluation small = null;

            for (Evaluation eval : evals) {
                if (eval.shape == stdShape) {
                    std = eval;
                } else if ((small == null) && smallShapes.contains(eval.shape)) {
                    small = eval; // The best one, since evaluations are sorted
                }
            }

            if (std != null) {
                if (small != null) {
                    small.grade = Math.min(1.0, small.grade + std.grade);
                } else {
                    list.add(new Evaluation(smallShapes.get(0), std.grade));
                }

                modified = true;
            }
        }

        if (modified) {
            list.sort( (e1,
                        e2) -> Double.compare(e2.grade, e1.grade));
        }

        return list.toArray(new Evaluation[0]);
    }

    //--------------//
    // clefSizeTwin //
    //--------------//
    /**
     * Report the shape of the same clef in the other size, if any.
     *
     * @param shape the shape to check
     * @return the twin shape, or null
     */
    private static Shape clefSizeTwin (Shape shape)
    {
        if (shape == null) {
            return null;
        }

        return switch (shape) {
            case G_CLEF -> Shape.G_CLEF_SMALL;
            case G_CLEF_SMALL -> Shape.G_CLEF;
            case F_CLEF -> Shape.F_CLEF_SMALL;
            case F_CLEF_SMALL -> Shape.F_CLEF;
            default -> null;
        };
    }

    //------------------//
    // getSymbolsGlyphs //
    //------------------//
    /**
     * Report the collection of glyphs as symbols candidates.
     * <p>
     * Using a too low weight threshold would result in explosion of symbols (and inter-symbol
     * relations), which would be a disaster in terms of resources. However, we need really fine
     * glyphs to detect small flags (slashed or not).
     * <p>
     * So, we define a list of "fine boxes" at system level, which represents the boxes of system
     * small head-chords. And we use a different threshold depending on whether a glyph candidate
     * intersects or not a fine box.
     *
     * @return the candidates (ordered by abscissa)
     */
    private List<Glyph> getSymbolsGlyphs (Map<SystemInfo, List<Glyph>> optionalsMap)
    {
        // Sorted by abscissa, ordinate, id
        List<Glyph> glyphs = new ArrayList<>();

        for (Glyph glyph : system.getGroupedGlyphs(GlyphGroup.SYMBOL)) {
            final int weight = glyph.getWeight();

            if (weight >= params.minWeight) {
                glyphs.add(glyph);
            } else if ((weight >= params.minFineWeight) && hitFineBox(glyph)) {
                glyphs.add(glyph);
            }
        }

        // Include optional glyphs as well
        List<Glyph> optionals = optionalsMap.get(system);

        if ((optionals != null) && !optionals.isEmpty()) {
            for (Glyph glyph : optionals) {
                final int weight = glyph.getWeight();

                if (weight >= params.minWeight) {
                    glyphs.add(glyph);
                } else if ((weight >= params.minFineWeight) && hitFineBox(glyph)) {
                    glyphs.add(glyph);
                }
            }
        }

        return glyphs;
    }

    //------------//
    // hitFineBox //
    //------------//
    /**
     * Check whether the provided glyph intersects a fine box.
     *
     * @param glyph the glyph to check
     * @return true if in fine area
     */
    private boolean hitFineBox (Glyph glyph)
    {
        final Rectangle glyphBounds = glyph.getBounds();

        for (Rectangle box : fineBoxes) {
            if (box.intersects(glyphBounds)) {
                return true;
            }
        }

        return false;
    }

    //-----------------//
    // processClusters //
    //-----------------//
    /**
     * Process all clusters of connected glyphs, based on the glyphs graph.
     *
     * @param systemGraph the graph of candidate glyphs, with their mutual distances
     */
    private void processClusters (SimpleGraph<Glyph, GlyphLink> systemGraph)
    {
        // Retrieve all the clusters of glyphs (sets of connected glyphs)
        final ConnectivityInspector<Glyph, GlyphLink> inspector = new ConnectivityInspector<>(
                systemGraph);
        final List<Set<Glyph>> sets = inspector.connectedSets();
        logger.debug("symbols sets: {}", sets.size());

        final int interline = sheet.getInterline();
        final int maxPartCount = constants.maxPartCount.getValue();

        for (Set<Glyph> set : sets) {
            final int setSize = set.size();
            logger.debug("set size: {}", setSize);

            if (setSize > 1) {
                final Set<Glyph> subSet; // Use an upper limit for set size

                if (setSize <= maxPartCount) {
                    subSet = set;
                } else {
                    List<Glyph> list = new ArrayList<>(set);
                    Collections.sort(list, Glyphs.byReverseWeight);
                    list = list.subList(0, Math.min(list.size(), maxPartCount));
                    subSet = new LinkedHashSet<>(list);
                    logger.debug("Symbol parts shrunk from {} to {}", setSize, maxPartCount);
                }

                // Use just the subgraph for this (sub)set
                final SimpleGraph<Glyph, GlyphLink> subGraph;
                subGraph = GlyphCluster.getSubGraph(subSet, systemGraph, true);
                new GlyphCluster(new SymbolAdapter(subGraph), GlyphGroup.SYMBOL).decompose();
            } else {
                // The set is just an isolated glyph, to be evaluated directly
                final Glyph glyph = set.iterator().next();

                if (classifier.isBigEnough(glyph, interline)) {
                    evaluateGlyph(glyph);
                }
            }
        }
    }

    //-------------------//
    // removeMarcatoWord //
    //-------------------//
    /**
     * Remove the short word (a "v", or the "A" of a chord name) read from the ink of a marcato.
     *
     * @param marcato the marcato, linked to its chord
     */
    private void removeMarcatoWord (Inter marcato)
    {
        final Rectangle box = marcato.getBounds();

        for (Inter inter : system.getSig().inters(WordInter.class)) {
            final WordInter word = (WordInter) inter;

            if (word.isManual() || (word.getValue().length() > constants.maxMarcatoWord
                    .getValue())) {
                continue;
            }

            final Rectangle wordBox = word.getBounds();
            final Rectangle common = box.intersection(wordBox);

            if (common.isEmpty()) {
                continue;
            }

            final double area = common.width * common.height;

            if ((area >= (constants.minMarcatoInWord.getValue() * wordBox.width * wordBox.height))
                    && (area >= (constants.minWordInMarcato.getValue() * box.width * box.height))) {
                logger.debug("Marcato instead of {}", word);
                word.remove();
            }
        }
    }

    //-------------------//
    // retrieveFineBoxes //
    //-------------------//
    /**
     * Define a fine box on the right side of every small chord, specifically meant for
     * detecting a potential small flag there.
     */
    private void retrieveFineBoxes ()
    {
        final List<Inter> smallChords = system.getSig().inters(SmallChordInter.class);

        for (Inter inter : smallChords) {
            final Rectangle box = inter.getBounds();
            final Rectangle fineBox = new Rectangle(
                    box.x + box.width,
                    box.y,
                    params.smallChordMargin,
                    box.height);
            fineBoxes.add(fineBox);
        }
    }

    //-------------------//
    // settleSmallChords //
    //-------------------//
    /**
     * Settle the small chords which, once the flags are known, nothing confirms as grace chords.
     * <p>
     * Small black heads are always looked up, because they are the heads of grace notes.
     * But the small template is small enough to fit a piece of a larger symbol, and a stem found
     * nearby proves nothing. A grace note has a flag or a small beam.
     * So, unless the {@link ProcessingSwitch#smallHeads} switch asks for any small note (cue
     * notes), a small chord with neither flag nor beam is discarded, with its stem.
     * The SYMBOLS filter has left the ink of these chords available, so that the symbol they may
     * be a piece of (the bulb and the stroke of a quarter rest) could be recognized.
     * <p>
     * Whatever the switch, a small chord which shares a beam with a standard chord is turned into
     * a standard chord.
     * <p>
     * Without the switch, so are the small chords of a beam group that cannot be a grace group, see
     * {@link SmallChordInter#isPlainRun}. Some editions print a whole hand in small notes, which
     * have their normal duration. On the staff of such a group, a small chord with neither flag nor
     * beam is kept as a standard chord, if such chords are few there, unless it is a piece of a well
     * recognized symbol.
     */
    private void settleSmallChords ()
    {
        final boolean keepAll = sheet.getStub().getProcessingSwitches().getValue(
                ProcessingSwitch.smallHeads);
        final SIGraph sig = system.getSig();
        final Set<Inter> plains = keepAll ? Collections.emptySet() : getPlainRuns();
        final Set<Staff> smallStaves = getSmallStaves(plains);

        for (Inter inter : sig.inters(SmallChordInter.class)) {
            final SmallChordInter small = (SmallChordInter) inter;

            if (small.isRemoved()) {
                continue;
            }

            final List<HeadInter> heads = new ArrayList<>();
            small.getNotes().forEach(note -> heads.add((HeadInter) note));

            // Whatever the switch, small chords and standard chords don't share a beam
            if (isBeamedWithStandard(small) || plains.contains(small)) {
                toStandardChord(small, heads);

                continue;
            }

            if (keepAll || small.isConfirmedGrace()) {
                continue;
            }

            if (small.isVip()) {
                logger.info("VIP unconfirmed {}", small);
            }

            final StemInter stem = small.getStem();

            // On a staff with normal notes printed small, a quarter is printed small as well
            if ((stem != null) && smallStaves.contains(small.getStaff())) {
                final List<Inter> rivals = getCoveringSymbols(heads);

                if (rivals.stream().allMatch(r -> r.getGrade() < Grades.minContextualGrade)) {
                    rivals.forEach(Inter::remove); // Poor readings of the note itself
                    toStandardChord(small, heads);

                    continue;
                }
            }

            if (stem != null) {
                removePartialSymbols(stem, heads);
            }

            heads.forEach(head -> head.remove());

            if ((stem != null) && !stem.isRemoved() && stem.getHeads().isEmpty()) {
                stem.remove();
            }
        }
    }

    //----------------//
    // getSmallStaves //
    //----------------//
    /**
     * Report the staves where a small chord with neither flag nor beam can be a quarter.
     * <p>
     * These are the staves with normal notes printed small, where such bare chords are few.
     * If they are many, then the small beams of the staff are badly recognized, and a bare chord is
     * more likely to be an eighth.
     *
     * @param plains the small chords known to be normal notes
     * @return the set of staves, perhaps empty
     */
    private Set<Staff> getSmallStaves (Set<Inter> plains)
    {
        final Set<Staff> staves = new LinkedHashSet<>();
        plains.forEach(chord -> staves.add(chord.getStaff()));

        staves.removeIf(staff -> {
            int bareCount = 0;
            int plainCount = 0;

            for (Inter inter : system.getSig().inters(SmallChordInter.class)) {
                if (inter.getStaff() == staff) {
                    if (plains.contains(inter)) {
                        plainCount++;
                    } else if (!((SmallChordInter) inter).isConfirmedGrace()) {
                        bareCount++;
                    }
                }
            }

            return bareCount > (plainCount * constants.maxBareRatio.getValue());
        });

        return staves;
    }

    //--------------//
    // getPlainRuns //
    //--------------//
    /**
     * Report the small chords which belong to a beam group that cannot be a grace group.
     *
     * @return the set of small chords to be taken as standard chords, perhaps empty
     */
    private Set<Inter> getPlainRuns ()
    {
        final Set<Inter> plains = new LinkedHashSet<>();

        for (Inter inter : system.getSig().inters(BeamGroupInter.class)) {
            final BeamGroupInter group = (BeamGroupInter) inter;
            final List<AbstractChordInter> chords = group.getChords();

            if (!chords.stream().allMatch(ch -> ch instanceof SmallChordInter)) {
                continue;
            }

            // A beam that lacks a stem on some side gets deleted later, and the chord durations
            // would then be wrong
            if (group.getBeams().stream().anyMatch(
                    beam -> (beam.getStemOn(BeamPortion.LEFT) == null) //
                            || (beam.getStemOn(BeamPortion.RIGHT) == null))) {
                continue;
            }

            if (SmallChordInter.isPlainRun(
                    chords.stream().map(ch -> ch.getLeadingNote().getCenter().x).toList(),
                    group.getMembers().size(),
                    sheet.getScale())) {
                plains.addAll(chords);
            }
        }

        return plains;
    }

    //----------------------//
    // isBeamedWithStandard //
    //----------------------//
    /**
     * Report whether the provided small chord shares a beam with a standard chord.
     *
     * @param small the small chord to check
     * @return true if so
     */
    private boolean isBeamedWithStandard (SmallChordInter small)
    {
        final SIGraph sig = system.getSig();
        final StemInter stem = small.getStem();

        if (stem == null) {
            return false;
        }

        for (Relation rel : sig.getRelations(stem, BeamStemRelation.class)) {
            final AbstractBeamInter beam = (AbstractBeamInter) sig.getOppositeInter(stem, rel);

            for (AbstractChordInter chord : beam.getChords()) {
                if (!(chord instanceof SmallChordInter)) {
                    return true;
                }
            }
        }

        return false;
    }

    //--------//
    // coreOf //
    //--------//
    /**
     * Report the central half, in width and in height, of the provided box.
     *
     * @param box the provided box
     * @return the core rectangle, at least one pixel wide and high
     */
    static Rectangle coreOf (Rectangle box)
    {
        final int dx = box.width / 4;
        final int dy = box.height / 4;

        return new Rectangle(
                box.x + dx,
                box.y + dy,
                Math.max(1, box.width - (2 * dx)),
                Math.max(1, box.height - (2 * dy)));
    }

    //----------------------//
    // removePartialSymbols //
    //----------------------//
    /**
     * Remove the symbols built with the stem ink of a small chord to be discarded, but
     * without the ink of its heads.
     * <p>
     * The ink of such a chord was offered to symbol recognition in pieces: head, stem and what
     * remains around. Recognized as a whole, it is the symbol the chord was a piece of (a quarter
     * rest for example) and this symbol is kept.
     * But a symbol made of the stem and of other pieces without the head (a "flat" made of the
     * stem and the flag of a grace note not read as such) is a mere artifact of this split.
     *
     * @param stem  the stem of the small chord
     * @param heads the heads of the small chord
     */
    private void removePartialSymbols (StemInter stem,
                                       List<HeadInter> heads)
    {
        final Rectangle stemBox = stem.getBounds();

        for (Inter symbol : symbols) {
            final Glyph glyph = symbol.getGlyph();

            if (symbol.isRemoved() || (glyph == null) || !glyph.intersects(stemBox)) {
                continue;
            }

            if (!coversHeads(glyph.getBounds(), heads)) {
                if (symbol.isVip() || stem.isVip()) {
                    logger.info("VIP {} removed with unconfirmed small {}", symbol, stem);
                }

                symbol.remove();
            }
        }
    }

    //--------------------//
    // getCoveringSymbols //
    //--------------------//
    /**
     * Report the recognized symbols that cover the provided heads.
     *
     * @param heads the heads of a small chord
     * @return the covering symbols, perhaps empty
     */
    private List<Inter> getCoveringSymbols (List<HeadInter> heads)
    {
        return symbols.stream().filter(
                symbol -> !symbol.isRemoved() && (symbol.getGlyph() != null) && coversHeads(
                        symbol.getGlyph().getBounds(),
                        heads)).toList();
    }

    //-------------//
    // coversHeads //
    //-------------//
    /**
     * Tell whether the provided symbol box covers the core of every provided head.
     *
     * @param box   the bounds of a symbol glyph
     * @param heads the heads to check
     * @return true if so
     */
    private static boolean coversHeads (Rectangle box,
                                        List<HeadInter> heads)
    {
        for (HeadInter head : heads) {
            if (!box.contains(coreOf(head.getBounds()))) {
                return false;
            }
        }

        return true;
    }

    //-----------------//
    // toStandardChord //
    //-----------------//
    /**
     * Replace a small chord by a standard chord with the same heads and stem.
     *
     * @param small the small chord to replace
     * @param heads the heads of the small chord
     */
    private void toStandardChord (SmallChordInter small,
                                  List<HeadInter> heads)
    {
        final SIGraph sig = system.getSig();
        final StemInter stem = small.getStem();
        final Measure measure = small.getMeasure();
        final HeadChordInter chord = new HeadChordInter(null);
        sig.addVertex(chord);

        heads.forEach(head -> small.removeMember(head));
        small.remove();

        if (stem != null) {
            chord.setStem(stem);
        }

        for (HeadInter head : heads) {
            head.renameShapeAs(standardOf(head.getShape()));
            chord.addMember(head);
        }

        if ((measure != null) && (chord.getMeasure() == null)) {
            measure.addInter(chord);
        }
    }

    //------------//
    // standardOf //
    //------------//
    /**
     * Report the standard size shape of a small head shape.
     *
     * @param shape a head shape
     * @return the shape of the same head in standard size, or the provided shape if not small
     */
    static Shape standardOf (Shape shape)
    {
        return switch (shape) {
            case NOTEHEAD_BLACK_SMALL -> Shape.NOTEHEAD_BLACK;
            case NOTEHEAD_VOID_SMALL -> Shape.NOTEHEAD_VOID;
            case WHOLE_NOTE_SMALL -> Shape.WHOLE_NOTE;
            case BREVE_SMALL -> Shape.BREVE;
            default -> shape;
        };
    }

    //~ Inner Classes ------------------------------------------------------------------------------

    //-----------//
    // Constants //
    //-----------//
    private static class Constants
            extends ConstantSet
    {
        private final Constant.Integer maxMarcatoWord = new Constant.Integer(
                "letter count",
                3,
                "Maximum number of chars for a word which is a marcato");

        private final Constant.Ratio minMarcatoInWord = new Constant.Ratio(
                0.4,
                "Minimum part of a word covered by the marcato it is read from");

        private final Constant.Ratio minWordInMarcato = new Constant.Ratio(
                0.6,
                "Minimum part of a marcato covered by the word read from it");

        private final Constant.Boolean printWatch = new Constant.Boolean(
                false,
                "Should we print out the stop watch?");

        private final Constant.Integer maxPartCount = new Constant.Integer(
                "Glyphs",
                7,
                "Maximum number of parts considered for a symbol");

        private final Constant.Integer maxEvaluationCount = new Constant.Integer(
                "Evaluations",
                2,
                "Maximum number of evaluations kept for a symbol");

        private final Constant.Integer maxOctaveEvaluationCount = new Constant.Integer(
                "Evaluations",
                5,
                "Maximum number of evaluations checked for an octave number");

        private final Scale.Fraction maxGap = new Scale.Fraction(
                0.8,
                "Maximum distance between two compound parts");

        private final Scale.AreaFraction minWeight = new Scale.AreaFraction(
                0.03,
                "Minimum weight for glyph consideration");

        private final Scale.AreaFraction minFineWeight = new Scale.AreaFraction(
                0.006,
                "Minimum weight for glyph consideration in a fine area");

        private final Constant.Ratio maxBareRatio = new Constant.Ratio(
                0.5,
                "Maximum ratio of bare small chords over beamed ones to take them as quarters");

        private final Scale.Fraction smallChordMargin = new Scale.Fraction(
                1,
                "Margin on right side of small chords to extend fine boxes");

        private final Scale.Fraction maxSymbolWidth = new Scale.Fraction(
                4.0,
                "Maximum width for a symbol");

        private final Scale.Fraction maxSymbolHeight = new Scale.Fraction(
                10.0,
                "Maximum height for a symbol (when found within staff abscissa range)");
    }

    //------------//
    // Parameters //
    //------------//
    /**
     * Class <code>Parameters</code> gathers all pre-scaled constants.
     */
    private static class Parameters
    {
        final double maxGap;

        final int maxSymbolWidth;

        final int maxSymbolHeight;

        final int smallChordMargin;

        final int minWeight;

        final int minFineWeight;

        Parameters (Scale scale)
        {
            maxGap = scale.toPixelsDouble(constants.maxGap);
            maxSymbolWidth = scale.toPixels(constants.maxSymbolWidth);
            maxSymbolHeight = scale.toPixels(constants.maxSymbolHeight);
            smallChordMargin = scale.toPixels(constants.smallChordMargin);
            minWeight = scale.toPixels(constants.minWeight);
            minFineWeight = scale.toPixels(constants.minFineWeight);

            if (logger.isDebugEnabled()) {
                new Dumping().dump(this);
            }
        }
    }

    //---------------//
    // SymbolAdapter //
    //---------------//
    private class SymbolAdapter
            extends GlyphCluster.AbstractAdapter
    {
        private final Scale scale = sheet.getScale();

        SymbolAdapter (SimpleGraph<Glyph, GlyphLink> graph)
        {
            super(graph);
        }

        @Override
        public void evaluateGlyph (Glyph glyph,
                                   Set<Glyph> parts)
        {
            SymbolsBuilder.this.evaluateGlyph(glyph);
        }

        @Override
        public boolean isTooLarge (Rectangle symBox)
        {
            // Check width
            if (symBox.width > params.maxSymbolWidth) {
                return true;
            }

            // Check height (not limited if on left of system: braces / brackets)
            if (GeoUtil.center2D(symBox).getX() < system.getLeft()) {
                return false;
            } else {
                return symBox.height > params.maxSymbolHeight;
            }
        }

        @Override
        public boolean isTooLight (int weight)
        {
            double normed = scale.pixelsToAreaFrac(weight);

            return !classifier.isBigEnough(normed);
        }
    }
}
