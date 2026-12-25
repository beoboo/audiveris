//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                       W e a k R e s t s                                        //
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
package org.audiveris.omr.sheet.rhythm;

import org.audiveris.omr.constant.Constant;
import org.audiveris.omr.constant.ConstantSet;
import org.audiveris.omr.glyph.Grades;
import org.audiveris.omr.math.Rational;
import org.audiveris.omr.sheet.SystemInfo;
import org.audiveris.omr.sig.SIGraph;
import org.audiveris.omr.sig.inter.AbstractChordInter;
import org.audiveris.omr.sig.inter.Inter;
import org.audiveris.omr.sig.inter.RestChordInter;
import org.audiveris.omr.sig.inter.RestInter;
import org.audiveris.omr.sig.relation.Exclusion;
import org.audiveris.omr.sig.relation.Relation;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Class <code>WeakRests</code> gives a second chance to the rests that were purged only because
 * the classifier was not confident enough.
 * <p>
 * Nothing around a rest can support it: no stem, no head, no beam. So, on a rather worn print, many
 * true rests are purged at the end of the LINKS step, and all the chords that follow lose their
 * time offset. But some false rests (pieces of a beam, digits, etc) have the same grades, hence the
 * grade alone cannot tell them apart.
 * <p>
 * The rhythm can. A purged rest is put back in its measure if, without the rest, the measure has no
 * correct rhythm or is too short, and if, with the rest, the measure is correct and the voice of the
 * rest lasts exactly the expected duration of the measure.
 * The rest must also be located on its staff or next to it, which excludes the fingering digits.
 *
 * @author Hervé Bitteur
 */
public class WeakRests
{
    //~ Static fields/initializers -----------------------------------------------------------------

    private static final Constants constants = new Constants();

    private static final Logger logger = LoggerFactory.getLogger(WeakRests.class);

    //~ Instance fields ----------------------------------------------------------------------------

    /** The containing system. */
    private final SystemInfo system;

    /** The rests that may get purged, each with its competitors. */
    private final Map<RestInter, Set<Inter>> competitors = new LinkedHashMap<>();

    //~ Constructors -------------------------------------------------------------------------------

    /**
     * Creates a new <code>WeakRests</code> object, to be done before the purge of weak inters.
     *
     * @param system the system to process
     */
    public WeakRests (SystemInfo system)
    {
        this.system = system;

        final SIGraph sig = system.getSig();

        for (Inter inter : sig.inters(RestInter.class)) {
            final Set<Inter> others = new LinkedHashSet<>();

            for (Relation rel : sig.getRelations(inter, Exclusion.class)) {
                others.add(sig.getOppositeInter(inter, rel));
            }

            competitors.put((RestInter) inter, others);
        }
    }

    //~ Methods ------------------------------------------------------------------------------------

    //---------//
    // process //
    //---------//
    /**
     * Once weak inters have been purged, make the purged rests available to the system, except the
     * ones that lost against an inter that is still there.
     */
    public void process ()
    {
        final List<RestInter> purged = new ArrayList<>();

        for (Map.Entry<RestInter, Set<Inter>> entry : competitors.entrySet()) {
            final RestInter rest = entry.getKey();

            if (rest.isRemoved() && (rest.getGrade() >= constants.minGrade.getValue())
                    && (rest.getGrade() < Grades.minContextualGrade)
                    && (Math.abs(rest.getPitch()) <= constants.maxPitch.getValue())
                    && entry.getValue().stream().allMatch(Inter::isRemoved)) {
                purged.add(rest);
            }
        }

        logger.debug("{} purged rests: {}", system, purged);
        system.setPurgedRests(purged);
    }

    //~ Static Methods -----------------------------------------------------------------------------

    //------------//
    // candidates //
    //------------//
    /**
     * Report the purged rests of a measure, the best ones first.
     *
     * @param measure the measure at hand
     * @return the purged rests, by decreasing grade, limited in number
     */
    private static List<RestInter> candidates (Measure measure)
    {
        final List<RestInter> found = new ArrayList<>();

        for (RestInter rest : measure.getStack().getSystem().getPurgedRests()) {
            if (measure == measure.getPart().getMeasureAt(rest.getCenter()) //
                    && (rest.getStaff().getPart() == measure.getPart())) {
                found.add(rest);
            }
        }

        found.sort(Comparator.comparingDouble(RestInter::getGrade).reversed());

        return found.subList(0, Math.min(found.size(), constants.maxCandidates.getValue()));
    }

    //----------//
    // complete //
    //----------//
    /**
     * Once a measure is correct with some rests put back, put back the other rests that complete
     * their own voice, the measure being still correct.
     *
     * @param measure  the measure, already processed with the first rests
     * @param rests    the first rests put back
     * @param chords   (input/output) the chords of the rests put back
     * @param expected the expected duration of the measure
     * @return all the rests put back, the measure being processed with them
     */
    private static List<RestInter> complete (Measure measure,
                                             List<RestInter> rests,
                                             List<RestChordInter> chords,
                                             Rational expected)
    {
        final List<RestInter> all = new ArrayList<>(rests);
        boolean processed = true;

        for (RestInter rest : candidates(measure)) {
            if (overlaps(rest, all)) {
                continue; // One of the rests put back, or another reading of the same sign
            }

            final RestChordInter chord = putBack(List.of(rest), measure).getFirst();
            chords.add(chord);
            processed = new MeasureRhythm(measure).process() && fillMeasure(chords, expected);

            if (processed) {
                all.add(rest);
            } else {
                chords.remove(chord);
                chord.remove();
            }
        }

        if (!processed) {
            new MeasureRhythm(measure).process();
        }

        return all;
    }

    //-------------//
    // fillMeasure //
    //-------------//
    /**
     * Report whether every provided rest belongs to a voice with some heads, which lasts exactly
     * the expected duration of the measure.
     *
     * @param chords   the chords of the rests put back
     * @param expected the expected duration of the measure
     * @return true if so
     */
    private static boolean fillMeasure (List<RestChordInter> chords,
                                        Rational expected)
    {
        for (RestChordInter chord : chords) {
            final Voice voice = chord.getVoice();

            if ((voice == null) || voice.isMeasureRest()
                    || voice.getChords().stream().allMatch(AbstractChordInter::isRest)
                    || !expected.equals(voice.getLastChord().getEndTime())) {
                return false;
            }
        }

        return true;
    }

    //----------//
    // overlaps //
    //----------//
    /**
     * Report whether a rest overlaps at least one of the others.
     *
     * @param rest   the rest to check
     * @param others the other rests
     * @return true if so
     */
    private static boolean overlaps (RestInter rest,
                                     List<RestInter> others)
    {
        return others.stream().anyMatch(o -> o.getBounds().intersects(rest.getBounds()));
    }

    //---------//
    // putBack //
    //---------//
    /**
     * Insert a copy of some purged rests, each with its chord, in the measure.
     *
     * @param rests   the purged rests
     * @param measure the containing measure
     * @return the chords of the rests
     */
    private static List<RestChordInter> putBack (List<RestInter> rests,
                                                 Measure measure)
    {
        final SIGraph sig = measure.getStack().getSystem().getSig();
        final List<RestChordInter> chords = new ArrayList<>();

        for (RestInter rest : rests) {
            final RestInter copy = new RestInter(
                    rest.getGlyph(),
                    rest.getShape(),
                    rest.getGrade(),
                    rest.getStaff(),
                    rest.getPitch());
            sig.addVertex(copy);
            rest.getStaff().addNote(copy);

            final RestChordInter chord = new RestChordInter(null);
            sig.addVertex(chord);
            chord.setStaff(rest.getStaff());
            chord.addMember(copy);
            measure.addInter(chord);
            chords.add(chord);
        }

        return chords;
    }

    //---------//
    // recover //
    //---------//
    /**
     * Try to get a correct rhythm for a measure by putting back some of its purged rests.
     * <p>
     * The whole measure must be correct with the rests, and each of them must complete its voice:
     * with it, the voice lasts exactly the expected duration of the measure.
     * A rest that merely improves a measure is not kept: such a rest is often a false one.
     * <p>
     * The fewer rests the better, then the higher their grades.
     * Once the measure is correct, the other rests that complete their own voice are put back too.
     *
     * @param measure the measure at hand
     * @return true if successful, the measure being then processed with the rests put back.
     *         If false, the measure content is unchanged but its rhythm must be processed again.
     */
    static boolean recover (Measure measure)
    {
        final Rational expected = measure.getStack().getExpectedDuration();

        if (expected == null) {
            return false;
        }

        for (List<RestInter> rests : subsets(
                candidates(measure),
                constants.maxPutBack.getValue())) {
            final List<RestChordInter> chords = putBack(rests, measure);

            if (new MeasureRhythm(measure).process() && fillMeasure(chords, expected)) {
                final List<RestInter> all = complete(measure, rests, chords, expected);
                logger.debug("{} rests put back: {}", measure, all);

                // They are no longer purged
                measure.getStack().getSystem().getPurgedRests().removeAll(all);

                return true;
            }

            chords.forEach(RestChordInter::remove);
        }

        return false;
    }

    //---------//
    // subsets //
    //---------//
    /**
     * Report the non-empty subsets of rests that do not overlap, the smallest subsets first, then
     * the ones with best total grade.
     *
     * @param rests   the available rests
     * @param maxSize maximum number of rests in a subset
     * @return the ordered subsets
     */
    static List<List<RestInter>> subsets (List<RestInter> rests,
                                          int maxSize)
    {
        final List<List<RestInter>> all = new ArrayList<>();
        List<List<RestInter>> previous = Collections.singletonList(new ArrayList<>());

        for (int size = 1; size <= maxSize; size++) {
            final List<List<RestInter>> current = new ArrayList<>();

            for (List<RestInter> subset : previous) {
                final int from = subset.isEmpty() ? 0 : rests.indexOf(subset.getLast()) + 1;

                for (RestInter rest : rests.subList(from, rests.size())) {
                    if (!overlaps(rest, subset)) {
                        final List<RestInter> larger = new ArrayList<>(subset);
                        larger.add(rest);
                        current.add(larger);
                    }
                }
            }

            current.sort(
                    Comparator.comparingDouble(
                            (List<RestInter> s) -> s.stream().mapToDouble(RestInter::getGrade)
                                    .sum()).reversed());
            all.addAll(current);
            previous = current;
        }

        return all;
    }

    //~ Inner Classes ------------------------------------------------------------------------------

    //-----------//
    // Constants //
    //-----------//
    private static class Constants
            extends ConstantSet
    {
        private final Constant.Ratio minGrade = new Constant.Ratio(
                0.25,
                "Minimum intrinsic grade for a purged rest to be put back");

        private final Constant.Double maxPitch = new Constant.Double(
                "PitchPosition",
                5.0,
                "Maximum absolute pitch position for a purged rest to be put back");

        private final Constant.Integer maxCandidates = new Constant.Integer(
                "rests",
                4,
                "Maximum number of purged rests to consider in a measure");

        private final Constant.Integer maxPutBack = new Constant.Integer(
                "rests",
                3,
                "Maximum number of purged rests to put back in a measure");
    }
}
