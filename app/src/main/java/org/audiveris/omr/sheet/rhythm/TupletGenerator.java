//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                  T u p l e t G e n e r a t o r                                 //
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
import org.audiveris.omr.glyph.Shape;
import org.audiveris.omr.math.GeoUtil;
import org.audiveris.omr.math.Rational;
import static org.audiveris.omr.math.Rational.ONE_OVER_FOUR;
import static org.audiveris.omr.math.Rational.THREE_OVER_TWO;
import org.audiveris.omr.score.TimeRational;
import org.audiveris.omr.sheet.Scale;
import org.audiveris.omr.sheet.SystemInfo;
import org.audiveris.omr.sig.SIGraph;
import org.audiveris.omr.sig.inter.AbstractChordInter;
import org.audiveris.omr.sig.inter.AbstractTimeInter;
import org.audiveris.omr.sig.inter.BeamGroupInter;
import org.audiveris.omr.sig.inter.Inter;
import org.audiveris.omr.sig.inter.Inters;
import org.audiveris.omr.sig.inter.StemInter;
import org.audiveris.omr.sig.inter.TupletInter;
import org.audiveris.omr.sig.relation.ChordTupletRelation;
import org.audiveris.omr.sig.relation.Relation;
import org.audiveris.omr.ui.symbol.FontSymbol;
import org.audiveris.omr.ui.symbol.MusicFamily;
import org.audiveris.omr.util.Entities;
import org.audiveris.omr.util.Translator;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Class <code>TupletGenerator</code> checks each voice of a measure for suitable implicit
 * tuplet signs.
 * <p>
 * We have to choose the type (3 or 6) for all inserted tuplet instances and their locations.
 * <ol>
 * <li>Find the number of beats in the measure,
 * <li>Group chords on these beats,
 * <li>Assign one implicit tuplet per beat.
 * </ol>
 * BEWARE:
 * Moonlight sonata has a cut common signature (2/2), for which a beat value is 1/2, but
 * the notes in a measure are grouped as in a 4/4 signature (4 triplets) rather than 2 sixlets.
 * <p>
 * So, using the beat unit does not always work.
 * We thus look at beam groups as well when processing a voice with x/2 signature
 *
 * @author Hervé Bitteur
 */
public class TupletGenerator
{
    //~ Static fields/initializers -----------------------------------------------------------------

    private static final Constants constants = new Constants();

    private static final Logger logger = LoggerFactory.getLogger(TupletGenerator.class);

    private static final Translator ct = new Translator();

    //~ Instance fields ----------------------------------------------------------------------------

    /** Underlying measure. */
    private final Measure measure;

    private final SystemInfo system;

    private final Scale scale;

    //~ Constructors -------------------------------------------------------------------------------

    /**
     * Create a <code>TupletGenerator</code> object.
     *
     * @param measure the underlying measure
     */
    public TupletGenerator (Measure measure)
    {
        this.measure = measure;

        system = measure.getPart().getSystem();
        scale = system.getSheet().getScale();
    }

    //~ Methods ------------------------------------------------------------------------------------

    //-------------//
    // buildGroups //
    //-------------//
    /**
     * Gather the chords of the provided voice into chord groups (likely to be linked
     * to a tuplet sign).
     *
     * @param voice    the provided voice
     * @param duration the normal duration of a chord group (generally one beat)
     * @return the sequence of chord groups
     */
    private List<List<AbstractChordInter>> buildGroups (Voice voice,
                                                        Rational duration)
    {
        // Raw duration (ignoring implicit tuplet signs)
        final Rational rawDuration = duration.times(THREE_OVER_TWO);

        final List<List<AbstractChordInter>> groups = new ArrayList<>();

        Rational nextTime = Rational.ZERO;
        List<AbstractChordInter> currentGroup = null;

        for (AbstractChordInter ch : voice.getChords()) {
            final Rational time = ch.getTimeOffset();

            if (time.compareTo(nextTime) >= 0) {
                nextTime = nextTime.plus(rawDuration);
                groups.add(currentGroup = new ArrayList<>());
            }

            if (currentGroup != null) {
                currentGroup.add(ch);
            }
        }

        return groups;
    }

    //-------------//
    // checkGroups //
    //-------------//
    /**
     * Check there is at most one beam group per chord group.
     *
     * @param groups the sequence of chord groups
     * @return the starting chord of the first different group found, or null
     */
    private AbstractChordInter checkGroups (List<List<AbstractChordInter>> groups)
    {
        for (List<AbstractChordInter> group : groups) {
            BeamGroupInter beamGroup = null;

            for (AbstractChordInter ch : group) {
                final BeamGroupInter bg = ch.getBeamGroup();

                if (bg != null) {
                    if (beamGroup == null) {
                        beamGroup = bg;
                    } else if (beamGroup != bg) {
                        return ch;
                    }
                }
            }
        }

        return null; // No different beam group found
    }

    //------------//
    // dumpVoices //
    //------------//
    /**
     * Dump measure voices, except the whole rest voices.
     */
    private void dumpVoices ()
    {
        logger.info("{}", measure);

        final List<Voice> voices = new ArrayList<>(measure.getVoices());
        Collections.sort(voices, Voices.byId);

        for (Voice voice : voices) {
            Rational end = null;

            for (AbstractChordInter ch : voice.getChords()) {
                final Rational chDur = ch.getDuration();
                end = (end == null) ? chDur : end.plus(chDur);
            }

            logger.info("   " + ct.trans("voice.duration.end", voice, end));
        }
    }

    //---------------------//
    // findImplicitTuplets //
    //---------------------//
    /**
     * Inspect all measure voices for those that start in first slot and exhibit a
     * duration (without any implicit tuplet) which is exactly 3/2 times the measure
     * expected duration.
     * <p>
     * NOTA: this works only if ALL chords in voice should get a tuplet!
     * <p>
     * Then force tuplet injection to each such voice
     *
     * @return the collection of tuplet signs created, perhaps empty
     */
    public List<TupletInter> findImplicitTuplets ()
    {
        final Rational expected = measure.getStack().getExpectedDuration();
        List<TupletInter> created = null;

        for (Voice voice : measure.getVoices()) {
            if (voice.isMeasureRest()) {
                continue;
            }

            final List<AbstractChordInter> chords = voice.getChords();
            final Rational start = chords.get(0).getTimeOffset();

            if (!Rational.ZERO.equals(start)) {
                continue;
            }

            // Compute total voice duration, ignoring tuplets if any
            // So, we cannot simply use last chord end time
            final Rational stop = voice.getDurationSansTuplet();
            final Rational ratio = stop.divides(expected);

            if (ratio.equals(THREE_OVER_TWO)) {
                if (created == null) {
                    created = new ArrayList<>();
                }

                created.addAll(forceTuplets(voice));
                logger.debug("{} {} rechecked with implicit tuplets", measure, voice);
            }
        }

        if (created == null) {
            return Collections.emptyList();
        }

        return created;
    }

    //--------------//
    // forceTuplets //
    //--------------//
    /**
     * Inject implicit tuplet(s) for the provided voice.
     *
     * @param voice the voice to be processed
     * @return the collection of created tuplet signs
     */
    private List<TupletInter> forceTuplets (Voice voice)
    {
        // Use the time signature if available, otherwise assume 4 beats
        final AbstractTimeInter timeSig = measure.getStack().getCurrentTimeSignature();
        final Rational duration;

        if (timeSig != null) {
            duration = timeSig.getBeatValue();
        } else {
            duration = ONE_OVER_FOUR;
        }

        // Group chords by duration
        List<List<AbstractChordInter>> groups = buildGroups(voice, duration);

        // Check beam grouping in voice, is it consistent with beat value?
        // At least we can do this for beat value of 1/2
        if ((checkGroups(groups) != null) && duration.equals(Rational.HALF)) {
            groups = buildGroups(voice, ONE_OVER_FOUR);
        }

        final List<TupletInter> created = new ArrayList<>();

        // Process each beat group
        for (List<AbstractChordInter> group : groups) {
            final List<AbstractChordInter> extGroup = new ArrayList<>();
            created.addAll(generateTuplets(group, extGroup));
        }

        return created;
    }

    //---------------------//
    // generateBeamTuplets //
    //---------------------//
    /**
     * Generate implicit tuplets only for the beam groups of the measure that look like tuplets,
     * regardless of any time offset.
     * <p>
     * Tuplets printed without their sign come in runs.
     * So, nothing is generated for a single group of 3 chords, which is more likely due to
     * a beam not recognized.
     *
     * @param minSize minimum number of chords in a group
     * @return the generated implicit tuplets, perhaps none
     * @see #isTupletRun
     */
    public List<TupletInter> generateBeamTuplets (int minSize)
    {
        final AbstractTimeInter timeSig = measure.getStack().getCurrentTimeSignature();
        final boolean compound = (timeSig != null) && isCompound(timeSig.getTimeRational());
        final List<List<AbstractChordInter>> runs = new ArrayList<>();
        int total = 0;

        for (BeamGroupInter beamGroup : measure.getBeamGroups()) {
            final List<AbstractChordInter> chords = beamGroup.getChords();
            final List<Rational> durations = new ArrayList<>();
            boolean eligible = chords.size() >= minSize;

            for (AbstractChordInter ch : chords) {
                eligible &= (ch.getMeasure() == measure) && !ch.hasTuplet();
                durations.add(ch.getDurationSansTuplet());
            }

            if (eligible && isTupletRun(durations, compound)) {
                runs.add(chords);
                total += chords.size();
            }
        }

        final List<TupletInter> created = new ArrayList<>();

        if (total >= 6) {
            for (List<AbstractChordInter> chords : runs) {
                // One sign for 3 chords, otherwise one sign for every 6 chords
                final int count = Math.min(chords.size(), 6);

                for (int i = 0; i < chords.size(); i += count) {
                    created.add(generateOneTuplet(chords.subList(i, i + count)));
                }
            }
        }

        return created;
    }

    //-------------------//
    // generateBeamFives //
    //-------------------//
    /**
     * Generate implicit quintuplets for the beam groups of the measure that look like quintuplets,
     * regardless of any time offset.
     * <p>
     * A single group of 5 chords is more likely a group of 4 with a false note.
     * So, nothing is generated for it unless the previous measure has quintuplets.
     *
     * @return the generated implicit tuplets, perhaps none
     * @see #isFiveRun
     */
    public List<TupletInter> generateBeamFives ()
    {
        final AbstractTimeInter timeSig = measure.getStack().getCurrentTimeSignature();

        if ((timeSig != null) && isCompound(timeSig.getTimeRational())) {
            return Collections.emptyList();
        }

        final List<List<AbstractChordInter>> fives = new ArrayList<>();

        for (BeamGroupInter beamGroup : measure.getBeamGroups()) {
            final List<AbstractChordInter> chords = beamGroup.getChords();
            final List<Rational> durations = new ArrayList<>();
            boolean eligible = true;

            for (AbstractChordInter ch : chords) {
                eligible &= (ch.getMeasure() == measure) && !ch.hasTuplet();
                durations.add(ch.getDurationSansTuplet());
            }

            if (eligible && isFiveRun(durations) && isComplete(chords)) {
                for (int i = 0; i < chords.size(); i += 5) {
                    fives.add(chords.subList(i, i + 5));
                }
            }
        }

        final Measure previous = measure.getPrecedingInPage();
        final boolean follows = (previous != null) && previous.getTuplets().stream().anyMatch(
                t -> t.getShape() == Shape.TUPLET_FIVE);
        final List<TupletInter> created = new ArrayList<>();

        if ((fives.size() >= 2) || follows) {
            for (List<AbstractChordInter> chords : fives) {
                created.add(generateOneTuplet(chords, Shape.TUPLET_FIVE));
            }
        }

        return created;
    }

    //-------------------//
    // generateOneTuplet //
    //-------------------//
    /**
     * Generate one implicit tuplet for the provided group of chords.
     * <p>
     * If the chords are already linked to a tuplet, this existing tuplet is returned.
     * <p>
     * We use the approximate number of notes in the provided beat group to choose between
     * TUPLET_THREE and TUPLET_SIX for tuplet shape.
     * <p>
     * Working assumption: If a chord of a beam group is implied, link the whole beam group,
     * including the interleaved rests.
     *
     * @param group the group of chords
     * @return the generated implicit tuplet
     */
    public TupletInter generateOneTuplet (List<AbstractChordInter> group)
    {
        // Simplistic approach
        final int nb = (int) Math.rint(group.size() / 3.0);

        return generateOneTuplet(group, (nb == 1) ? Shape.TUPLET_THREE : Shape.TUPLET_SIX);
    }

    //-------------------//
    // generateOneTuplet //
    //-------------------//
    /**
     * Generate one implicit tuplet of the provided shape for the provided group of chords.
     * <p>
     * If the chords are already linked to a tuplet, this existing tuplet is returned.
     *
     * @param group the group of chords
     * @param shape the tuplet shape
     * @return the generated implicit tuplet
     */
    private TupletInter generateOneTuplet (List<AbstractChordInter> group,
                                           Shape shape)
    {
        final SIGraph sig = system.getSig();

        // Existing tuplet?
        for (AbstractChordInter ch : group) {
            for (Relation rel : sig.getRelations(ch, ChordTupletRelation.class)) {
                return (TupletInter) sig.getOppositeInter(ch, rel);
            }
        }

        final TupletInter tuplet = new TupletInter(null, shape, 1.0);
        tuplet.setImplicit(true);

        // Precise tuplet bounds, above or below group
        tuplet.setBounds(inferTupletBounds(group, shape));

        sig.addVertex(tuplet);
        tuplet.setAbnormal(false);
        measure.addInter(tuplet);

        // Set relation between tuplet and every chord in group
        for (AbstractChordInter ch : group) {
            sig.addEdge(ch, tuplet, ChordTupletRelation.create());
        }

        return tuplet;
    }

    //-----------------//
    // generateTuplets //
    //-----------------//
    /**
     * Generate one or several implicit tuplet 's for the provided group of chords.
     * <p>
     * If the provided group of chords contains more than one beam group, it is split in 2.
     *
     * @param group    (input) the original group of chords
     * @param extGroup (output) the extended group of chords
     * @return the generated implicit tuplet(s)
     */
    public List<TupletInter> generateTuplets (List<AbstractChordInter> group,
                                              List<AbstractChordInter> extGroup)
    {
        final List<TupletInter> tuplets = new ArrayList<>();

        // Extend to beam group?
        for (AbstractChordInter chord : group) {
            final BeamGroupInter bg = chord.getBeamGroup();

            if (bg != null) {
                for (AbstractChordInter c : bg.getChords()) {
                    if (!extGroup.contains(c)) {
                        extGroup.add(c);
                    }
                }
            } else {
                extGroup.add(chord);
            }
        }

        Collections.sort(extGroup, Inters.byCenterAbscissa);

        // Check if more than one beam group is present
        final AbstractChordInter pivot = checkGroups(Arrays.asList(extGroup));

        if (pivot != null) {
            final int index = extGroup.indexOf(pivot);
            tuplets.add(generateOneTuplet(extGroup.subList(0, index)));
            tuplets.add(generateOneTuplet(extGroup.subList(index, extGroup.size())));
        } else {
            tuplets.add(generateOneTuplet(extGroup));
        }

        return tuplets;
    }

    //------------//
    // isCompound //
    //------------//
    /**
     * Report whether the time signature is a compound one, whose beat is split in three.
     *
     * @param time the signature rational, null if not known
     * @return true for 3/8, 6/8, 9/8, 12/8, 6/16, etc
     */
    static boolean isCompound (TimeRational time)
    {
        return (time != null) && (time.den >= 8) && ((time.num % 3) == 0);
    }

    //------------//
    // isComplete //
    //------------//
    /**
     * Report whether no note was missed among the chords of a beam group.
     * <p>
     * Six notes would otherwise look like a quintuplet, when one of them is missing (there is a
     * larger gap) or shares the stem of its neighbor (there are two heads side by side).
     *
     * @param chords the chords of the beam group, from left to right
     * @return true if so
     */
    private boolean isComplete (List<AbstractChordInter> chords)
    {
        final int maxWidth = scale.toPixels(constants.maxHeadsWidth);
        final List<Integer> abscissae = new ArrayList<>();

        for (AbstractChordInter chord : chords) {
            final StemInter stem = chord.getStem();
            abscissae.add((stem != null) ? stem.getCenter().x : chord.getCenter().x);

            Rectangle heads = null;

            for (Inter note : chord.getNotes()) {
                heads = (heads == null) ? note.getBounds() : heads.union(note.getBounds());
            }

            if ((heads != null) && (heads.width > maxWidth)) {
                return false;
            }
        }

        return isEvenlySpaced(abscissae);
    }

    //----------------//
    // isEvenlySpaced //
    //----------------//
    /**
     * Report whether the notes are at similar distances from each other.
     * Accidentals make a gap a bit larger, not twice as large.
     *
     * @param abscissae the notes abscissae, from left to right
     * @return true if so
     */
    static boolean isEvenlySpaced (List<Integer> abscissae)
    {
        int min = Integer.MAX_VALUE;
        int max = 0;

        for (int i = 1; i < abscissae.size(); i++) {
            final int gap = abscissae.get(i) - abscissae.get(i - 1);
            min = Math.min(min, gap);
            max = Math.max(max, gap);
        }

        return (min > 0) && (max <= (min * constants.maxGapRatio.getValue()));
    }

    //-----------//
    // isFiveRun //
    //-----------//
    /**
     * Report whether the chords of one beam group can be read as one or two quintuplets.
     * <p>
     * This is so for 5 or 10 chords (or interleaved rests) of the same plain duration.
     *
     * @param durations the chords durations, with no tuplet effect
     * @return true if so
     */
    static boolean isFiveRun (List<Rational> durations)
    {
        return ((durations.size() == 5) || (durations.size() == 10)) && isPlainRun(durations);
    }

    //------------//
    // isPlainRun //
    //------------//
    /**
     * Report whether the durations are all the same, with no dot.
     *
     * @param durations the chords durations, at least one
     * @return true if so
     */
    private static boolean isPlainRun (List<Rational> durations)
    {
        final Rational first = durations.get(0);

        if ((first == null) || (first.num != 1)) {
            return false; // Dotted value
        }

        return durations.stream().allMatch(first::equals);
    }

    //-------------//
    // isTupletRun //
    //-------------//
    /**
     * Report whether the chords of one beam group can be read as a run of tuplets.
     * <p>
     * This is so for 3, 6 or 12 chords (or interleaved rests) of the same plain duration.
     * In a compound time signature, a group that fills whole beats is a normal one.
     *
     * @param durations the chords durations, with no tuplet effect
     * @param compound  true for a compound time signature
     * @return true if so
     */
    static boolean isTupletRun (List<Rational> durations,
                                boolean compound)
    {
        final int size = durations.size();

        if ((size != 3) && (size != 6) && (size != 12)) {
            return false;
        }

        if (!isPlainRun(durations)) {
            return false;
        }

        // Compound beat is at least 3/8 for x/8 signatures
        return !compound || (durations.get(0).times(size).compareTo(new Rational(3, 8)) < 0);
    }

    //-------------------//
    // inferTupletBounds //
    //-------------------//
    /**
     * Determine acceptable location and dimension for an implicit tuplet that would
     * apply to the provided group of chords.
     *
     * @param group the provided group of chords
     * @param shape the tuplet shape
     * @return the precise tuplet bounds
     */
    private Rectangle inferTupletBounds (List<AbstractChordInter> group,
                                         Shape shape)
    {
        // Tuplet dimension
        final MusicFamily family = system.getSheet().getStub().getMusicFamily();
        final FontSymbol fs = shape.getFontSymbolByInterline(family, scale.getInterline());
        final Dimension dim = fs.getDimension();

        // Vertical direction from group to tuplet, based on group tails side
        final TreeMap<Integer, List<AbstractChordInter>> dirs = new TreeMap<>();

        for (AbstractChordInter ch : group) {
            final int dir = ch.getStemDir();

            if (dir != 0) {
                List<AbstractChordInter> chords = dirs.get(dir);

                if (chords == null) {
                    dirs.put(dir, chords = new ArrayList<>());
                }

                chords.add(ch);
            }
        }

        int dir = 0;
        int bestCount = 0;

        for (Map.Entry<Integer, List<AbstractChordInter>> entry : dirs.entrySet()) {
            final int count = entry.getValue().size();

            if ((dir == 0) || (bestCount < count)) {
                dir = entry.getKey();
                bestCount = count;
            }
        }

        if (dir == 0) {
            dir = -1; // Safer
        }

        // Tuplet bounds
        final Rectangle box = Entities.getBounds(group);
        final Point center = GeoUtil.center(box);
        final int margin = dim.height / 10; // Small vertical margin between chord tail and tuplet
        final Rectangle tupletBox = new Rectangle(
                center.x - (dim.width / 2),
                center.y + (dir * ((box.height / 2) + margin + ((dir < 0) ? dim.height : 0))),
                dim.width,
                dim.height);

        return tupletBox;
    }

    //~ Inner Classes ------------------------------------------------------------------------------

    //-----------//
    // Constants //
    //-----------//
    private static class Constants
            extends ConstantSet
    {
        private final Scale.Fraction maxHeadsWidth = new Scale.Fraction(
                1.9,
                "Maximum width of the heads of a chord, when none of them is beside another one");

        private final Constant.Ratio maxGapRatio = new Constant.Ratio(
                1.8,
                "Maximum ratio between the largest and the smallest gap in a quintuplet");
    }
}
