//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                        L i n k s S t e p                                       //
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
import org.audiveris.omr.score.Page;
import org.audiveris.omr.sheet.Part;
import org.audiveris.omr.sheet.PartBarline;
import org.audiveris.omr.sheet.Sheet;
import org.audiveris.omr.sheet.SystemInfo;
import org.audiveris.omr.sheet.clef.ResidualClefBuilder;
import org.audiveris.omr.sheet.rhythm.Measure;
import org.audiveris.omr.sheet.rhythm.MeasureFiller;
import org.audiveris.omr.sheet.rhythm.MeasureStack;
import org.audiveris.omr.sheet.rhythm.WeakRests;
import org.audiveris.omr.sig.BeamHeadCleaner;
import org.audiveris.omr.sig.SigReducer;
import org.audiveris.omr.sig.inter.HeadChordInter;
import org.audiveris.omr.sig.inter.Inter;
import org.audiveris.omr.sig.inter.LyricItemInter;
import org.audiveris.omr.sig.inter.SentenceInter;
import org.audiveris.omr.sig.inter.SlurInter;
import org.audiveris.omr.sig.inter.StaffBarlineInter;
import org.audiveris.omr.sig.inter.TremoloInter;
import org.audiveris.omr.sig.inter.WordInter;
import org.audiveris.omr.sig.ui.AdditionTask;
import org.audiveris.omr.sig.ui.InterTask;
import org.audiveris.omr.sig.ui.SentenceRoleTask;
import org.audiveris.omr.sig.ui.UITask;
import org.audiveris.omr.sig.ui.UITask.OpKind;
import org.audiveris.omr.sig.ui.UITaskList;
import org.audiveris.omr.step.AbstractSystemStep;
import org.audiveris.omr.step.StepException;
import org.audiveris.omr.util.StopWatch;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Class <code>LinksStep</code> implements <b>LINKS</b> step, which assigns relations between
 * certain symbols and makes a final reduction.
 *
 * @author Hervé Bitteur
 */
public class LinksStep
        extends AbstractSystemStep<Void>
{
    //~ Static fields/initializers -----------------------------------------------------------------

    private static final Constants constants = new Constants();

    private static final Logger logger = LoggerFactory.getLogger(LinksStep.class);

    /** Classes that may impact texts. */
    private static final Set<Class<?>> forTexts;

    /** All impacting classes. */
    private static final Set<Class<?>> impactingClasses;

    static {
        forTexts = new HashSet<>();
        forTexts.add(WordInter.class);
        forTexts.add(SentenceInter.class);
    }

    static {
        impactingClasses = new HashSet<>();
        impactingClasses.addAll(forTexts);
    }

    //~ Constructors -------------------------------------------------------------------------------

    /**
     * Creates a new <code>LinksStep</code> object.
     */
    public LinksStep ()
    {
    }

    //~ Methods ------------------------------------------------------------------------------------

    //----------//
    // doEpilog //
    //----------//
    @Override
    protected void doEpilog (Sheet sheet,
                             Void context)
        throws StepException
    {
        // Some measures may have been merged
        for (Page page : sheet.getPages()) {
            page.numberMeasures();
        }

        // Discard the marks, dots and dynamics which are pieces of digits, words, staff lines...,
        // before the usual size of the dots is measured
        new FalseMarks(sheet).process();

        // Discard the specks taken for augmentation dots, by comparison with all dots of the sheet,
        // now that the weak dots are gone
        new SpeckDots(sheet).process();

        // Recover any mid-staff clef change missed by the general symbol search, before anything
        // below (ties, pitch-dependent chores) reads clef state -- see ResidualClefBuilder.
        new ResidualClefBuilder(sheet).process();

        // Add the accidentals missed by the general symbol search, and correct the wrong ones,
        // before the ties are checked
        new AccidentalChecker(sheet).process();

        // Apply to both staves the octave shifts printed with "both hands"
        new BothHandsShifts(sheet).process();

        // Check for ties in same staff, now that head alterations and clef changes are available
        for (SystemInfo system : sheet.getSystems()) {
            List<Inter> systemHeadChords = system.getSig().inters(HeadChordInter.class);

            for (Inter inter : system.getSig().inters(SlurInter.class)) {
                SlurInter slur = (SlurInter) inter;
                slur.checkStaffTie(systemHeadChords);
            }
        }
    }

    //----------//
    // doSystem //
    //----------//
    @Override
    public void doSystem (SystemInfo system,
                          Void context)
        throws StepException
    {
        final StopWatch watch = new StopWatch("LinksStep doSystem #" + system.getId());

        // Fill each measure with all detected clef(s) and key if any
        // Because key change detection requires access to effective clef and key
        new MeasureFiller(system).process();

        watch.start("SymbolsLinker");
        new SymbolsLinker(system).process();

        // Reduction
        watch.start("reduceLinks");
        final WeakRests weakRests = new WeakRests(system);
        new SigReducer(system, true).reduceLinks();
        weakRests.process();

        // Merge the measures that were separated by a barline which has just been discarded
        mergeOpenMeasures(system);

        // Aggregate tremolos whenever needed
        TremoloInter.aggregate(system);

        // Complete each measure with clef(s) and key if any
        new MeasureFiller(system).process();

        // Purge deleted lyrics from containing part
        new InterCleaner(system).purgeContainers();

        // Remove all Beam-Head relations, now useless
        new BeamHeadCleaner(system).process();

        // Remove all free glyphs?
        if (constants.removeFreeGlyphs.isSet()) {
            system.clearFreeGlyphs();
        }

        if (constants.printWatch.isSet()) {
            watch.print();
        }
    }

    //--------//
    // impact //
    //--------//
    @Override
    public void impact (UITaskList seq,
                        OpKind opKind)
    {
        logger.debug("LINKS impact {} {}", opKind, seq);

        for (UITask task : seq.getTasks()) {
            if (task instanceof InterTask interTask) {
                final Inter inter = interTask.getInter();

                if (isImpactedBy(inter.getClass(), forTexts)) {
                    final SystemInfo system = inter.getSig().getSystem();

                    switch (inter) {
                        case LyricItemInter item -> {
                            if ((opKind != OpKind.UNDO) && task instanceof AdditionTask) {
                                final int profile = Math.max(
                                        item.getProfile(),
                                        system.getProfile());
                                item.mapToChord(profile);
                            }
                        }
                        case SentenceInter sentence -> {
                            if ((opKind != OpKind.UNDO) && task instanceof AdditionTask) {
                                sentence.link(system);
                            } else if (task instanceof SentenceRoleTask roleTask) {
                                sentence.unlink(
                                        (opKind == OpKind.UNDO) //
                                                ? roleTask.getNewRole()
                                                : roleTask.getOldRole());
                                sentence.link(system);
                            }
                        }
                        default -> {}
                    }
                }
            }
        }
    }

    //-------------//
    // isDiscarded //
    //-------------//
    /**
     * Tell whether the barline which ended the provided stack has been removed from all staves.
     *
     * @param stack the measure stack to check
     * @return true if so, false if the barline is still there or if there was no barline
     */
    private boolean isDiscarded (MeasureStack stack)
    {
        for (Measure measure : stack.getMeasures()) {
            if (!isDiscarded(measure.getRightPartBarline())) {
                return false;
            }
        }

        return !stack.getMeasures().isEmpty();
    }

    //-------------//
    // isDiscarded //
    //-------------//
    /**
     * Tell whether the provided part barline has been removed from all staves of the part.
     *
     * @param partBarline the barline to check, perhaps null
     * @return true if so, false if the barline is still there or if there was no barline
     */
    private boolean isDiscarded (PartBarline partBarline)
    {
        if (partBarline == null) {
            return false;
        }

        for (StaffBarlineInter staffBar : partBarline.getStaffBarlines()) {
            if (!staffBar.isRemoved()) {
                return false;
            }
        }

        return true;
    }

    //--------------//
    // isImpactedBy //
    //--------------//
    @Override
    public boolean isImpactedBy (Class<?> classe)
    {
        return isImpactedBy(classe, impactingClasses);
    }

    //-------------------//
    // mergeOpenMeasures //
    //-------------------//
    /**
     * Merge each measure whose right barline has been discarded with the measure on its right.
     * <p>
     * Measures are built before symbols are recognized. If the vertical stroke of a symbol was
     * taken for a barline, the final reduction can discard this barline for the symbol.
     *
     * @param system the system to process
     */
    private void mergeOpenMeasures (SystemInfo system)
    {
        for (Part part : system.getParts()) {
            if (isDiscarded(part.getLeftPartBarline())) {
                part.setLeftPartBarline(null); // The part starts with its staves
            }
        }

        for (MeasureStack stack : new ArrayList<>(system.getStacks())) {
            if (!system.getStacks().contains(stack)) {
                continue; // Already merged with a stack on the left
            }

            while (isDiscarded(stack)) {
                final MeasureStack next = stack.getNextSibling();
                logger.info("{}Barline discarded at the end of {}", system.getLogPrefix(), stack);

                for (Measure measure : stack.getMeasures()) {
                    measure.setRightPartBarline(null);
                }

                if (next != null) {
                    stack.mergeWithRight(next);
                    system.removeStack(next);
                }
            }
        }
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

        private final Constant.Boolean removeFreeGlyphs = new Constant.Boolean(
                false,
                "Should we remove all free glyphs?");
    }
}
