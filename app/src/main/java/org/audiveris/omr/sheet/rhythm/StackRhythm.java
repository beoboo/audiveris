//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                      S t a c k R h y t h m                                     //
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

import org.audiveris.omr.glyph.Shape;
import org.audiveris.omr.math.Rational;
import org.audiveris.omr.sheet.ProcessingSwitch;
import org.audiveris.omr.sheet.Staff;
import org.audiveris.omr.sheet.rhythm.MeasureRhythm.Quality;
import org.audiveris.omr.sig.inter.AbstractChordInter;
import org.audiveris.omr.util.Translator;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.TreeMap;

/**
 * Class <code>StackRhythm</code> computes the rhythm content of a given MeasureStack.
 * <p>
 * This class builds the time slots and voices that result from stack content, and checks for the
 * "time correctness" of the stack.
 *
 * @author Hervé Bitteur
 */
public class StackRhythm
{
    //~ Static fields/initializers -----------------------------------------------------------------

    private static final Logger logger = LoggerFactory.getLogger(StackRhythm.class);

    private static final Translator ct = new Translator();

    //~ Instance fields ----------------------------------------------------------------------------

    /** The dedicated measure stack. */
    private final MeasureStack stack;

    /** True if the implicit tuplets switch is on. */
    private final boolean implicitTuplets;

    //~ Constructors -------------------------------------------------------------------------------

    /**
     * Creates a new <code>StackRhythm</code> object.
     *
     * @param stack the measure stack to process
     */
    public StackRhythm (MeasureStack stack)
    {
        this.stack = stack;
        implicitTuplets = stack.getSystem().getSheet().getStub().getProcessingSwitches().getValue(
                ProcessingSwitch.implicitTuplets);
    }

    //~ Methods ------------------------------------------------------------------------------------

    //----------------------//
    // checkStavesAreFilled //
    //----------------------//
    /**
     * Except in "merged grand staff" case, no staff should be left empty.
     *
     * @return true if OK
     */
    private boolean checkStavesAreFilled ()
    {
        // Use a temporary map: (staff -> chords)
        Map<Staff, List<AbstractChordInter>> map = new HashMap<>();

        for (Staff staff : stack.getSystem().getStaves()) {
            if (!staff.isTablature()) {
                map.put(staff, new ArrayList<>());
            }
        }

        // Populate map of staves with installed chords
        for (Measure measure : stack.getMeasures()) {
            for (AbstractChordInter chord : measure.getStandardChords()) {
                for (Staff staff : chord.getStaves()) {
                    map.get(staff).add(chord);
                }
            }
        }

        // Look for empty staves
        for (Map.Entry<Staff, List<AbstractChordInter>> entry : map.entrySet()) {
            if (entry.getValue().isEmpty()) {
                logger.info(ct.trans("staff.is.empty", stack, entry.getKey().getId()));

                return false;
            }
        }

        return true;
    }

    //-----------//
    // doProcess //
    //-----------//
    /**
     * Try to process stack rhythm.
     *
     * @return OK if successful
     */
    private boolean doProcess ()
    {
        stack.resetRhythm();

        boolean stackOk = true;

        // Process measure by measure
        for (Measure measure : stack.getMeasures()) {
            final boolean measureOk = processMeasure(measure);

            if (!measureOk) {
                measure.setAbnormal(true);
            }

            stackOk &= measureOk;
        }

        generateStackSlots(); // Gather all chords into stack slots

        readStackActualDuration(); // Read stack actual duration

        return stackOk;
    }

    //--------------------//
    // hasExplicitTuplets //
    //--------------------//
    /**
     * Report whether the measure holds at least one printed tuplet sign.
     *
     * @param measure the measure to check
     * @return true if so
     */
    private static boolean hasExplicitTuplets (Measure measure)
    {
        return measure.getTuplets().stream().anyMatch(t -> !t.isImplicit());
    }

    //------------//
    // hasTuplets //
    //------------//
    /**
     * Report whether the measure holds at least one tuplet, printed or implicit.
     *
     * @param measure the measure to check, perhaps null
     * @return true if so
     */
    private static boolean hasTuplets (Measure measure)
    {
        return (measure != null) && measure.getTuplets().stream().anyMatch(
                t -> t.getShape() != Shape.TUPLET_FIVE);
    }

    //---------//
    // isShort //
    //---------//
    /**
     * Report whether every voice of the measure ends before the expected end of the measure.
     *
     * @param measure the measure to check, already processed and correct
     * @return true if so
     */
    private static boolean isShort (Measure measure)
    {
        final Rational expected = measure.getStack().getExpectedDuration();

        return (expected != null) && !measure.getVoices().isEmpty() //
                && measure.getVoices().stream().noneMatch(
                        voice -> voice.isMeasureRest() || (voice.getLastChord().getEndTime()
                                .compareTo(expected) >= 0));
    }

    //--------------------//
    // mayContinueTuplets //
    //--------------------//
    /**
     * Tell whether a measure is worth a second reading with implicit tuplets, while the
     * implicit tuplets switch is off.
     * <p>
     * A run of tuplets is often printed with its sign on the first groups only.
     * So the second reading is tried only for a measure that does not add up as it is,
     * and that goes on after tuplets: printed ones in the measure itself, or tuplets of any
     * kind in the measure just before.
     *
     * @param measureOk      true if the plain reading of the measure is correct
     * @param switchOn       true if the implicit tuplets switch is on (nothing more to try)
     * @param hasExplicit    true if the measure holds a printed tuplet sign
     * @param prevHasTuplets true if the preceding measure holds a tuplet, printed or implicit
     * @return true if the second reading is to be tried
     */
    static boolean mayContinueTuplets (boolean measureOk,
                                       boolean switchOn,
                                       boolean hasExplicit,
                                       boolean prevHasTuplets)
    {
        return !measureOk && !switchOn && (hasExplicit || prevHasTuplets);
    }

    //--------------------//
    // generateStackSlots //
    //--------------------//
    /**
     * Using the voices detected in each measure of the stack, dispatch all chords in
     * separate stack-level slots according to their time value.
     */
    private void generateStackSlots ()
    {
        stack.getSlots().clear();

        int slotCount = 0;
        final TreeMap<Rational, List<AbstractChordInter>> times = new TreeMap<>();

        for (Measure measure : stack.getMeasures()) {
            for (Voice voice : measure.getVoices()) {
                if (!voice.isMeasureRest()) {
                    for (AbstractChordInter chord : voice.getChords()) {
                        Rational time = chord.getTimeOffset();

                        if (time != null) {
                            List<AbstractChordInter> list = times.get(time);

                            if (list == null) {
                                times.put(time, list = new ArrayList<>());
                            }

                            list.add(chord);
                        } else {
                            measure.setAbnormal(true);
                        }
                    }
                }
            }
        }

        TreeMap<Rational, Slot> timeToSlot = new TreeMap<>();

        for (Entry<Rational, List<AbstractChordInter>> entry : times.entrySet()) {
            Slot slot = new Slot(++slotCount, stack, entry.getValue());
            slot.setTimeOffset(entry.getKey());
            timeToSlot.put(entry.getKey(), slot);
            stack.getSlots().add(slot);
        }

        for (Measure measure : stack.getMeasures()) {
            for (Voice voice : measure.getVoices()) {
                if (!voice.isMeasureRest()) {
                    for (AbstractChordInter chord : voice.getChords()) {
                        Rational time = chord.getTimeOffset();

                        if (time != null) {
                            Slot slot = timeToSlot.get(time);
                            voice.putSlotInfo(
                                    slot,
                                    new SlotVoice(chord, SlotVoice.ChordStatus.BEGIN));
                        } else {
                            measure.setAbnormal(true);
                        }
                    }

                    voice.completeSlotTable();
                }
            }
        }
    }

    //----------------//
    // processMeasure //
    //----------------//
    /**
     * Determine the rhythm of one measure of the stack.
     * <p>
     * When the plain reading is not correct, the measure may contain tuplets with no printed sign.
     * If so, other readings are tried, and the best one is kept.
     *
     * @param measure the measure to process
     * @return true if the measure is correct
     */
    private boolean processMeasure (Measure measure)
    {
        if (new MeasureRhythm(measure).process()) {
            if (!isShort(measure)) {
                return true;
            }

            // Is it short because some successive chords were given the same time?
            if (MeasureRhythm.processWithStrictOrder(measure)) {
                logger.debug("{} read with strict order", measure);

                return true;
            }

            // Is it short because true rests were purged? If not, back to the plain reading
            return WeakRests.recover(measure) || new MeasureRhythm(measure).process();
        }

        // Tuplets printed without their sign, as the continuation of signed ones?
        final boolean mayContinue = mayContinueTuplets(
                false,
                implicitTuplets,
                hasExplicitTuplets(measure),
                hasTuplets(measure.getPrecedingInPage()));

        // A measure-long chord printed just before the notes that move under it?
        if (MeasureRhythm.processWithHeldStart(measure, implicitTuplets, false) //
                || MeasureRhythm.processWithHeldStart(measure, false, true)
                || (mayContinue && MeasureRhythm.processWithHeldStart(measure, true, false))) {
            logger.debug("{} read with a chord held from the start", measure);

            return true;
        }

        // Back to the plain reading
        new MeasureRhythm(measure).process();

        if (implicitTuplets) {
            return false; // Implicit tuplets have just been tried
        }

        // Beam groups that look like tuplets?
        final Quality plain = Quality.of(measure, false);
        final Quality beamed = MeasureRhythm.processWithBeamTuplets(measure, 3, false, false);

        if ((beamed != null) && beamed.ok()) {
            logger.debug("{} read with beam groups as tuplets", measure);

            return true;
        }

        // Perhaps except the groups of 3 chords, which make a plain group of 4 with a rest
        final Quality longBeamed = MeasureRhythm.processWithBeamTuplets(measure, 6, false, false);

        if ((longBeamed != null) && longBeamed.ok()) {
            logger.debug("{} read with long beam groups as tuplets", measure);

            return true;
        }

        // Beam groups that look like quintuplets?
        final Quality fives = MeasureRhythm.processWithBeamTuplets(
                measure,
                MeasureRhythm.FIVES,
                false,
                false);

        if ((fives != null) && fives.ok()) {
            logger.debug("{} read with beam groups as quintuplets", measure);

            return true;
        }

        if (mayContinue) {
            if (new MeasureRhythm(measure, true).process()) {
                logger.debug("{} read with implicit tuplets", measure);

                return true;
            }
        }

        // Some successive chords with the same time?
        if (MeasureRhythm.processWithStrictOrder(measure)) {
            logger.debug("{} read with strict order", measure);

            return true;
        }

        // True rests that were purged because of their low grade?
        if (WeakRests.recover(measure)) {
            return true;
        }

        // No correct reading, so back to the best one
        final boolean useBeams = (beamed != null) && beamed.isBetterThan(plain);
        final Quality best = useBeams ? beamed : plain;

        if (best.unplaced() == 0) {
            processAgain(measure, useBeams, false, false);

            return false;
        }

        // A chord with no time offset is not exported, and neither are the chords that follow it.
        // So guess its time, if this does not make the measure longer.
        final Quality guessed = processAgain(measure, useBeams, true, false);
        final boolean useGuess = (guessed != null) && guessed.isBetterThan(best);
        final int lostNotes = useGuess ? guessed.lostNotes() : best.lostNotes();

        // Otherwise, let the voices go on past the end of the measure, but only to save notes.
        // The measure gets too long, but this is what is read.
        if (lostNotes > 0) {
            final Quality longer = processAgain(measure, useBeams, true, true);

            if ((longer != null) && (longer.lostNotes() < lostNotes)) {
                logger.debug("{} past the end: {} vs {}", measure, longer, best);

                return false;
            }
        }

        if (!useGuess || (lostNotes > 0)) {
            processAgain(measure, useBeams, useGuess, false);
        }

        return false;
    }

    //--------------//
    // processAgain //
    //--------------//
    /**
     * Process a measure for which no reading is correct.
     *
     * @param measure    the measure to process
     * @param useBeams   true to take as tuplets the beam groups that look like tuplets
     * @param guessTimes true to guess a time offset for a chord that would get none
     * @param pastEnd    true to let voices go on past the end of the measure
     * @return the quality of the reading, perhaps null
     */
    private static Quality processAgain (Measure measure,
                                         boolean useBeams,
                                         boolean guessTimes,
                                         boolean pastEnd)
    {
        if (useBeams) {
            return MeasureRhythm.processWithBeamTuplets(measure, 3, guessTimes, pastEnd);
        }

        if (guessTimes) {
            return MeasureRhythm.processWithGuess(measure, pastEnd);
        }

        return Quality.of(measure, new MeasureRhythm(measure, false).process());
    }

    //---------//
    // process //
    //---------//
    /**
     * Determine stack rhythm data (voices and timing).
     *
     * @param expectedDuration The expected duration for this stack, null if not known
     */
    public void process (Rational expectedDuration)
    {
        stack.setExpectedDuration(expectedDuration);

        try {
            if (!doProcess()) {
                logger.info(ct.trans("no.correct.rhythm", stack.getSystem().getLogPrefix(), stack));
            }
        } catch (Exception ex) {
            logger.warn(ct.trans("error.processing.rhythm.of", stack, ex), ex);
        }
    }

    //-------------------------//
    // readStackActualDuration //
    //-------------------------//
    /**
     * Retrieve stack actual duration.
     */
    private void readStackActualDuration ()
    {
        try {
            // Determine stack actual duration
            final Rational actualDuration;

            if (stack.getVoices().isEmpty()) {
                actualDuration = Rational.ZERO; // No voice, hence no duration
            } else {
                Rational slotsDur = stack.getSlotsDuration();

                if (!slotsDur.equals(Rational.ZERO)) {
                    actualDuration = slotsDur; // Slots found, use slots-based duration
                } else {
                    actualDuration = stack.getExpectedDuration(); // No slot, just whole/multi rests
                }
            }

            stack.setActualDuration(actualDuration);
        } catch (Exception ex) {
            logger.warn(ct.trans("error.rhythm.visiting", stack, ex), ex);
        }
    }
}
