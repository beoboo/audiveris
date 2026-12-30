//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                 H e a d e r T i m e C o l u m n                                //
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
package org.audiveris.omr.sheet.time;

import org.audiveris.omr.constant.Constant;
import org.audiveris.omr.constant.ConstantSet;
import org.audiveris.omr.glyph.Shape;
import org.audiveris.omr.glyph.ShapeSet;
import org.audiveris.omr.score.TimeRational;
import org.audiveris.omr.score.TimeValue;
import org.audiveris.omr.sheet.Staff;
import org.audiveris.omr.sheet.SystemInfo;
import org.audiveris.omr.sig.inter.AbstractTimeInter;
import org.audiveris.omr.sig.inter.Inter;
import org.audiveris.omr.sig.inter.TimePairInter;
import org.audiveris.omr.util.ChartPlotter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Arrays;
import java.util.Comparator;
import java.util.IntSummaryStatistics;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.IntStream;

/**
 * A subclass of {@link TimeColumn}, specifically meant for managing times in a system
 * header.
 *
 * @author Hervé Bitteur
 */
public class HeaderTimeColumn
        extends TimeColumn
{
    //~ Static fields/initializers -----------------------------------------------------------------

    private static final Constants constants = new Constants();

    private static final Logger logger = LoggerFactory.getLogger(HeaderTimeColumn.class);

    //~ Instance fields ----------------------------------------------------------------------------

    /** True to look for time signatures printed far from the clef or the key signature. */
    private boolean far;

    //~ Constructors -------------------------------------------------------------------------------

    /**
     * Creates a new <code>HeaderTimeColumn</code> object.
     *
     * @param system containing system
     */
    public HeaderTimeColumn (SystemInfo system)
    {
        super(system);
    }

    //~ Methods ------------------------------------------------------------------------------------

    //---------//
    // addPlot //
    //---------//
    /**
     * Contribute to the staff plotter with data related to time signature.
     * <p>
     * Since the user can ask for time plot at any time, we allocate an instance of
     * HeaderTimeBuilder on demand just to provide the plot information that pertains to the
     * desired staff. This saves us the need to keep rather useless instances in memory.
     *
     * @param plotter the staff plotter to populate
     * @param staff   the desired staff
     * @return the time chosen to be added to plot title
     */
    public String addPlot (ChartPlotter plotter,
                           Staff staff)
    {
        final int browseStart;

        if (staff.getKeyStop() != null) {
            browseStart = staff.getKeyStop();
        } else if (staff.getClefStop() != null) {
            browseStart = staff.getClefStop();
        } else {
            browseStart = staff.getHeaderStart();
        }

        HeaderTimeBuilder builder = new HeaderTimeBuilder(staff, this, browseStart);
        builder.addPlot(plotter);

        AbstractTimeInter timeInter = staff.getHeader().time;

        if (timeInter != null) {
            return "time:" + timeInter.getValue();
        } else {
            return null;
        }
    }

    @Override
    protected TimeBuilder allocateBuilder (Staff staff)
    {
        int browseStart = staff.getHeaderStop();
        final HeaderTimeBuilder builder = new HeaderTimeBuilder(staff, this, browseStart);

        if (far) {
            builder.setFar();
        }

        return builder;
    }

    @Override
    protected void cleanup ()
    {
        for (TimeBuilder builder : builders.values()) {
            builder.cleanup();
        }
    }

    //-----------------//
    // completeVectors //
    //-----------------//
    /**
     * When a time pair is well read on one staff of the system, but not on all of them, try to
     * build it on the other ones.
     * <p>
     * If another value is already found on all staves, it is likely to be the right one, even with
     * poor grades. So no digit is replaced then, unless a clear digit contradicts this value.
     *
     * @param vectors (input/output) the vectors of candidates found
     */
    private void completeVectors (Map<TimeValue, AbstractTimeInter[]> vectors)
    {
        final List<Staff> staves = system.getStaves();
        final TimeRational common = vectors.entrySet().stream().filter(
                e -> isComplete(e.getValue())).max(
                        Comparator.comparingDouble(e -> getMeanGrade(e.getValue()))).map(
                                e -> e.getKey().timeRational).orElse(null);
        final boolean mayReplace = (common == null) || builders.values().stream().anyMatch(
                b -> ((HeaderTimeBuilder) b).contradicts(common));

        VectorLoop:
        for (Map.Entry<TimeValue, AbstractTimeInter[]> entry : vectors.entrySet()) {
            final AbstractTimeInter[] vector = entry.getValue();

            if (Arrays.stream(vector).noneMatch(
                    t -> (t instanceof TimePairInter pair) && isWellRead(pair))) {
                continue;
            }

            for (int i = 0; i < vector.length; i++) {
                if ((vector[i] == null) && !staves.get(i).isTablature()) {
                    vector[i] = ((HeaderTimeBuilder) builders.get(staves.get(i))).completePair(
                            entry.getKey().timeRational,
                            mayReplace);

                    if (vector[i] == null) {
                        continue VectorLoop;
                    }
                }
            }
        }
    }

    //--------------//
    // getMeanGrade //
    //--------------//
    /**
     * Report the mean grade of the time signatures in the provided vector.
     *
     * @param vector the vector of candidates for a time value
     * @return the mean grade
     */
    private static double getMeanGrade (AbstractTimeInter[] vector)
    {
        return Arrays.stream(vector).filter(Objects::nonNull).mapToDouble(
                AbstractTimeInter::getGrade).average().orElse(0);
    }

    //-----------------//
    // getValueVectors //
    //-----------------//
    /**
     * {@inheritDoc}
     * <p>
     * On a line that begins with neither a clef nor a key signature (as most lines of a lead sheet
     * do), what comes first is nearly always a note or a rest.
     * So there, a time signature must be a rather good one, and stand right at the line start.
     */
    @Override
    protected Map<TimeValue, AbstractTimeInter[]> getValueVectors ()
    {
        final Map<TimeValue, AbstractTimeInter[]> vectors = super.getValueVectors();
        final boolean lacking = builders.values().stream().anyMatch(
                b -> !((HeaderTimeBuilder) b).hasCandidates());
        completeVectors(vectors);

        if (far) {
            // What stands far from the clef and the key is generally a note or a rest
            vectors.values().removeIf(v -> !isComplete(v) || !isWellRead(v) || !isAligned(v));

            if (vectors.isEmpty()) {
                cleanup();
            }

            return vectors;
        }

        if (lacking && vectors.values().stream().noneMatch(this::isComplete)) {
            cleanup();
            vectors.clear();

            return vectors;
        }

        if (builders.values().stream().allMatch(b -> ((HeaderTimeBuilder) b).isPlainStart())) {
            final boolean atStart = builders.values().stream().anyMatch(
                    b -> ((HeaderTimeBuilder) b).isRightAtStart());
            vectors.values().removeIf(
                    v -> !atStart || (getMeanGrade(v) < constants.minPlainGrade.getValue()));

            if (vectors.isEmpty()) {
                logger.debug("System#{} no reliable time sig on plain line", system.getId());
                cleanup();
            }
        }

        return vectors;
    }

    //-----------//
    // isAligned //
    //-----------//
    /**
     * Report whether all the time signatures of a vector stand at the same distance from the start
     * of their staff.
     *
     * @param vector the vector of candidates for a time value
     * @return true if so
     */
    private boolean isAligned (AbstractTimeInter[] vector)
    {
        final IntSummaryStatistics stats = Arrays.stream(vector).filter(
                Objects::nonNull).mapToInt(
                        t -> t.getCenter().x - t.getStaff().getHeaderStart()).summaryStatistics();

        return (stats.getMax() - stats.getMin()) <= getMaxDxOffset(system.getSheet());
    }

    //------------//
    // isComplete //
    //------------//
    /**
     * Report whether the provided vector has a time signature for each standard staff.
     *
     * @param vector the vector of candidates for a time value
     * @return true if so
     */
    private boolean isComplete (AbstractTimeInter[] vector)
    {
        final List<Staff> staves = system.getStaves();

        return IntStream.range(0, vector.length).allMatch(
                i -> (vector[i] != null) || staves.get(i).isTablature());
    }

    //------------//
    // isWellRead //
    //------------//
    /**
     * Report whether the provided pair is good enough to look for the same one on the other staves.
     *
     * @param pair the time pair read on a staff
     * @return true if so
     */
    private static boolean isWellRead (TimePairInter pair)
    {
        // The digits support each other, hence the pair may look good in spite of a poor digit
        return (pair.getGrade() >= constants.minSourceGrade.getValue())
                && pair.getMembers().stream().allMatch(
                        digit -> digit.getGrade() >= constants.minSourceDigitGrade.getValue());
    }

    /**
     * Report whether all the time signatures of a vector are well read.
     *
     * @param vector the vector of candidates for a time value
     * @return true if so
     */
    private static boolean isWellRead (AbstractTimeInter[] vector)
    {
        return Arrays.stream(vector).filter(Objects::nonNull).allMatch(
                t -> (t instanceof TimePairInter pair) ? isWellRead(pair)
                        : (t.getGrade() >= constants.minSourceGrade.getValue()));
    }

    //------------//
    // lookupTime //
    //------------//
    /**
     * Look up for a column of <b>existing</b> time-signatures near headers end.
     *
     * @return ending abscissa offset of time-sig column WRT measure start, or -1 if invalid
     */
    public int lookupTime ()
    {
        // Allocate one time-sig builder for each staff within system
        for (Staff staff : system.getStaves()) {
            if (!staff.isTablature()) {
                builders.put(staff, allocateBuilder(staff));
            }
        }

        // Process each staff on turn, to look up time-sig
        for (TimeBuilder builder : builders.values()) {
            // Look up header time
            AbstractTimeInter time = ((HeaderTimeBuilder) builder).lookupTime();

            if (time == null) {
                return -1;
            }
        }

        // Push abscissa end for each StaffHeader
        int maxTimeOffset = 0;

        for (Staff staff : system.getStaves()) {
            if (!staff.isTablature()) {
                int measureStart = staff.getHeaderStart();
                Integer timeStop = staff.getTimeStop();

                if (timeStop != null) {
                    maxTimeOffset = Math.max(maxTimeOffset, timeStop - measureStart);
                }
            }
        }

        return maxTimeOffset;
    }

    //----------------//
    // purgeUnaligned //
    //----------------//
    /**
     * A common or cut time sign is centered on the staff middle line.
     * <p>
     * The sign of one staff may be joined to some noise, hence the position is not checked on every
     * staff. But when no staff has a sign of this kind at the right place, all of them are something
     * else: a digit, a note, a clef...
     */
    @Override
    protected void purgeUnaligned ()
    {
        for (Shape shape : ShapeSet.SingleWholeTimes) {
            final boolean centered = builders.values().stream().anyMatch(
                    b -> b.wholes.stream().anyMatch(
                            w -> (w.getShape() == shape) && ((HeaderTimeBuilder) b).isCentered(
                                    w.getGlyph(),
                                    shape)));

            if (!centered) {
                for (TimeBuilder builder : builders.values()) {
                    for (Inter whole : builder.wholes) {
                        if (whole.getShape() == shape) {
                            whole.remove();
                        }
                    }

                    builder.wholes.removeIf(Inter::isRemoved);
                }
            }
        }
    }

    //--------------//
    // retrieveTime //
    //--------------//
    /**
     * {@inheritDoc}
     *
     * @return ending abscissa offset of time-sig column WRT measure start, or -1 if invalid
     */
    @Override
    public int retrieveTime ()
    {
        int offset = super.retrieveTime();

        if ((offset == -1) && builders.values().stream().noneMatch(
                b -> ((HeaderTimeBuilder) b).isPlainStart())) {
            // Second attempt, with a wider region but stricter conditions
            far = true;
            builders.clear();
            offset = super.retrieveTime();

            if (offset != -1) {
                logger.debug("System#{} time sig {} far from clef", system.getId(), timeValue);
            }
        }

        if (offset != -1) {
            // Push abscissa end for each StaffHeader
            int maxTimeOffset = 0;

            for (Staff staff : system.getStaves()) {
                if (!staff.isTablature()) {
                    int measureStart = staff.getHeaderStart();
                    Integer timeStop = staff.getTimeStop();

                    if (timeStop != null) {
                        maxTimeOffset = Math.max(maxTimeOffset, timeStop - measureStart);
                    }
                }
            }

            return maxTimeOffset;
        } else {
            return -1;
        }
    }

    //~ Inner Classes ------------------------------------------------------------------------------

    //-----------//
    // Constants //
    //-----------//
    private static class Constants
            extends ConstantSet
    {
        private final Constant.Ratio minSourceGrade = new Constant.Ratio(
                0.6,
                "Minimum grade of a time pair to look for the same one on the other staves");

        private final Constant.Ratio minSourceDigitGrade = new Constant.Ratio(
                0.25,
                "Minimum grade of each digit of such a time pair");

        private final Constant.Ratio minPlainGrade = new Constant.Ratio(
                0.25,
                "Minimum grade of a time signature on a line with no clef and no key");
    }
}
