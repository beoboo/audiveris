//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                H e a d e r T i m e B u i l d e r                               //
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

import org.audiveris.omr.classifier.Evaluation;
import org.audiveris.omr.classifier.ShapeClassifier;
import org.audiveris.omr.constant.Constant;
import org.audiveris.omr.constant.ConstantSet;
import org.audiveris.omr.glyph.Glyph;
import org.audiveris.omr.glyph.GlyphCluster;
import org.audiveris.omr.glyph.GlyphFactory;
import org.audiveris.omr.glyph.GlyphIndex;
import org.audiveris.omr.glyph.Glyphs;
import org.audiveris.omr.glyph.Grades;
import org.audiveris.omr.glyph.Shape;
import org.audiveris.omr.glyph.ShapeSet;
import org.audiveris.omr.math.GeoOrder;
import org.audiveris.omr.math.IntegerFunction;
import org.audiveris.omr.run.Orientation;
import org.audiveris.omr.run.RunTable;
import org.audiveris.omr.run.RunTableFactory;
import org.audiveris.omr.score.TimeRational;
import org.audiveris.omr.sheet.Picture;
import org.audiveris.omr.sheet.Sheet;
import org.audiveris.omr.sheet.Staff;
import org.audiveris.omr.sheet.header.StaffHeader;
import static org.audiveris.omr.sheet.time.TimeBuilder.TimeKind.DEN;
import static org.audiveris.omr.sheet.time.TimeBuilder.TimeKind.NUM;
import static org.audiveris.omr.sheet.time.TimeBuilder.TimeKind.WHOLE;
import org.audiveris.omr.sig.inter.AbstractNumberInter;
import org.audiveris.omr.sig.inter.AbstractTimeInter;
import org.audiveris.omr.sig.inter.BarlineInter;
import org.audiveris.omr.sig.inter.Inter;
import org.audiveris.omr.sig.inter.Inters;
import org.audiveris.omr.sig.inter.TimeNumberInter;
import org.audiveris.omr.sig.inter.TimePairInter;
import org.audiveris.omr.sig.inter.TimeWholeInter;
import org.audiveris.omr.sig.relation.BarGroupRelation;
import org.audiveris.omr.sig.relation.TimeTopBottomRelation;
import org.audiveris.omr.util.ChartPlotter;
import org.audiveris.omr.util.VerticalSide;
import static org.audiveris.omr.util.VerticalSide.BOTTOM;
import static org.audiveris.omr.util.VerticalSide.TOP;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.jfree.data.xy.XYSeries;

import ij.process.Blitter;
import ij.process.ByteProcessor;

import java.awt.Color;
import java.awt.Rectangle;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.ListIterator;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * A subclass of TimeBuilder specifically meant for extraction from system header.
 * <p>
 * The staff region that follows the staff clef (and staff key-sig if any) is searched for
 * presence of chunks.
 * <p>
 * A global match can be tried for TimeWholeInter: COMMON_TIME and for CUT_TIME shapes as well
 * as predefined combo shapes like 4/4, 3/4, 6/8, etc.
 * <p>
 * We also try to combine a numerator and a denominator into a TimePairInter (such as [3,4]),
 * by splitting time area using middle staff line to ease recognition of individual numbers.
 *
 * @author Hervé Bitteur
 */
public class HeaderTimeBuilder
        extends TimeBuilder
{
    //~ Static fields/initializers -----------------------------------------------------------------

    private static final Constants constants = new Constants();

    private static final Logger logger = LoggerFactory.getLogger(HeaderTimeBuilder.class);

    /** Rare num/den combinations. */
    private static final List<TimeRational> rareTimes = TimeRational.parseValues(
            constants.rareTimes.getValue());

    //~ Instance fields ----------------------------------------------------------------------------

    /** Time range info. */
    private final StaffHeader.Range range;

    /** Projection of foreground pixels, indexed by abscissa. */
    private IntegerFunction projection;

    /** Region of interest for time-sig. */
    private Rectangle roi;

    /** 3 adapters for glyph building, one for each kind: whole, num & den. */
    final Map<TimeKind, TimeAdapter> adapters = new EnumMap<>(TimeKind.class);

    /** True to look for a time signature printed far from what precedes it. */
    private boolean far;

    //~ Constructors -------------------------------------------------------------------------------

    /**
     * Creates an instance of {code HeaderTimeBuilder}.
     *
     * @param staff       the staff to work on
     * @param column      the column manager
     * @param browseStart abscissa offset to start browsing from
     *                    (overridden by header.timeRange if already known)
     */
    public HeaderTimeBuilder (Staff staff,
                              TimeColumn column,
                              int browseStart)
    {
        super(staff, column);

        final StaffHeader header = staff.getHeader();

        if (header.timeRange != null) {
            range = header.timeRange;
        } else {
            header.timeRange = (range = new StaffHeader.Range());
            range.browseStart = browseStart;
        }

        final Sheet sheet = staff.getSystem().getSheet();
        roi = sheet.clamp(getRoi(params.roiWidth));

        projection = getProjection();
    }

    //~ Methods ------------------------------------------------------------------------------------

    //-----------//
    // addNumber //
    //-----------//
    /**
     * Include a number candidate in sig and in the list of candidates.
     *
     * @param number the number to include
     * @param inters (output) the list of candidates, nums or dens
     */
    private void addNumber (Inter number,
                            List<Inter> inters)
    {
        number.setBounds(number.getSymbolBounds(staff.getSpecificInterline()));
        number.setStaff(staff);
        sig.addVertex(number);
        inters.add(number);
    }

    //---------//
    // addPlot //
    //---------//
    /**
     * Augment the provided plotter with projection data pertaining to time signature
     *
     * @param plotter the plotter to augment
     */
    protected void addPlot (ChartPlotter plotter)
    {
        {
            // Values
            XYSeries series = projection.getValueSeries("Time");
            plotter.add(series, Color.BLUE);
        }

        if (range.hasStart() || (staff.getTimeStop() != null)) {
            // Area limits
            XYSeries series = new XYSeries("TimeArea", false); // No autosort
            int start = range.hasStart() ? range.getStart() : staff.getTimeStart();
            int stop = range.hasStart() ? range.getStop() : staff.getTimeStop();
            series.add(start, 0);
            series.add(start, staff.getHeight());
            series.add(stop, staff.getHeight());
            series.add(stop, 0);
            plotter.add(series, Color.BLUE);
        }
    }

    //------------------//
    // browseProjection //
    //------------------//
    /**
     * Analyze projection data to refine time sig abscissa range.
     * We expect a small space before, suitable range for time sig, space after.
     * Output: range.start & range.stop
     */
    private void browseProjection ()
    {
        List<Space> spaces = getSpaces();

        // We need at least space before and space after
        if (spaces.size() < 2) {
            logger.debug("Staff#{} lacking spaces around time sig", staff.getId());

            return;
        }

        Space first = spaces.get(0);

        // Check distance from roi start
        int delta = first.stop - roi.x;

        if (delta > params.maxFirstSpaceWidth) {
            logger.debug(
                    "Staff#{} too large space before time sig: {} vs {}",
                    staff.getId(),
                    delta,
                    params.maxFirstSpaceWidth);

            return;
        }

        range.setStart(first.stop);
        range.setStop(spaces.get(spaces.size() - 1).start);
    }

    //------------//
    // buildParts //
    //------------//
    /**
     * Build all the glyphs (not registered) found in the provided area.
     *
     * @param rect the area to search
     * @return the glyphs found, the tiny ones excepted
     */
    private List<Glyph> buildParts (Rectangle rect)
    {
        final Sheet sheet = system.getSheet();

        // Grab pixels out of staff-free source
        ByteProcessor source = sheet.getPicture().getSource(Picture.SourceKey.NO_STAFF);
        ByteProcessor buf = new ByteProcessor(rect.width, rect.height);
        buf.copyBits(source, -rect.x, -rect.y, Blitter.COPY);

        // Extract parts
        RunTable runTable = new RunTableFactory(Orientation.VERTICAL).createTable(buf);
        List<Glyph> parts = GlyphFactory.buildGlyphs(runTable, rect.getLocation());

        // Keep only interesting parts
        purgeParts(parts, rect);

        return parts;
    }

    //-----------//
    // buildTeen //
    //-----------//
    /**
     * Build number 12 or 16 from its last digit and a digit 1 right before it.
     * <p>
     * The two digits are often separate glyphs, and their compound may be too wide for the search,
     * or unknown to the classifier.
     *
     * @param parts   the glyphs found in the half of the staff
     * @param bestMap (input/output) the best inter found for each shape
     * @param digit   shape of the last digit
     * @param teen    shape of the whole number
     */
    private void buildTeen (List<Glyph> parts,
                            Map<Shape, Inter> bestMap,
                            Shape digit,
                            Shape teen)
    {
        final Inter last = bestMap.get(digit);

        if (last == null) {
            return;
        }

        final Inter known = bestMap.get(teen);

        if ((known != null) && (known.getGrade() >= last.getGrade())) {
            return;
        }

        final Rectangle lastBox = last.getGlyph().getBounds();

        for (Glyph part : parts) {
            final Rectangle box = part.getBounds();
            final int gap = lastBox.x - (box.x + box.width);

            if ((box.x < lastBox.x) && (gap >= -params.maxOneOverlap) && (gap <= params.maxOneGap)
                    && TimeDigits.isOne(part.getBuffer(), lastBox.height)) {
                final Glyph glyph = system.registerGlyph(
                        GlyphFactory.buildGlyph(Arrays.asList(part, last.getGlyph())),
                        null);
                final Inter inter = TimeNumberInter.create(glyph, teen, last.getGrade(), staff);

                if (inter != null) {
                    logger.debug("Staff#{} {} built from {} {}", staff.getId(), teen, part, last);
                    bestMap.put(teen, inter);
                }

                return;
            }
        }
    }

    //---------//
    // cleanup //
    //---------//
    @Override
    public void cleanup ()
    {
        for (TimeBuilder.TimeKind kind : TimeBuilder.TimeKind.values()) {
            TimeAdapter adapter = adapters.get(kind);

            if (adapter != null) {
                adapter.cleanup();
            }
        }

        // Numbers built for a time value read on another staff
        nums.forEach(Inter::remove);
        dens.forEach(Inter::remove);
    }

    //---------//
    // canVeto // Copied from PR #1013 of manolo
    //---------//
    /**
     * {@inheritDoc}
     * <p>
     * A barline never gets a say here. A staff header holds none by definition, and
     * {@link org.audiveris.omr.sheet.header.HeaderBuilder} deletes any that turns up inside one,
     * but it does so only once clef, key and time have been retrieved. A vertical stroke picked
     * up over the time signature would otherwise outgrade it and delete it for good, before the
     * purge it is bound to lose to ever runs.
     * <p>
     * The veto from barlines is limited to non-indented systems.
     * This is so because the header of an indented system (the starting system of a movement)
     * should always contain a time signature.
     * <p>
     * A barline grouped with another one keeps its veto even there: a double bar or a repeat sign
     * is not a stroke read across a time signature, and an indented system may open on one
     * without any time signature.
     */
    @Override
    protected boolean canVeto (Inter neighbor)
    {
        if (!system.isIndented() || !(neighbor instanceof BarlineInter)) {
            return true;
        }

        return !system.getSig().getRelations(neighbor, BarGroupRelation.class).isEmpty();
    }

    //--------------//
    // completePair //
    //--------------//
    /**
     * Build a time value read on another staff of the system, for which a digit is missing here.
     * <p>
     * All the staves of a system have the same time signature. So if there is a digit at the same
     * place here, it is this one, although the classifier takes it for another one.
     *
     * @param value      the time value read on another staff
     * @param mayReplace true if a digit read here can be replaced by another one
     * @return the time pair, with a low grade for the number that was missing,
     *         or null if there is no suitable digit in the upper or in the lower half of the staff
     */
    TimePairInter completePair (TimeRational value,
                                boolean mayReplace)
    {
        if (!AbstractTimeInter.isSupported(value)) {
            return null; // A rare value must be read on every staff
        }

        if (!hasDigits()) {
            return null;
        }

        final TimeNumberInter num = findNumber(NUM, value.num, mayReplace);
        final TimeNumberInter den = (num != null) ? findNumber(DEN, value.den, mayReplace) : null;

        if (den == null) {
            if ((num != null) && !sig.hasRelation(num, TimeTopBottomRelation.class)) {
                num.remove();
                nums.remove(num);
            }

            return null;
        }

        if (sig.getRelation(num, den, TimeTopBottomRelation.class) == null) {
            sig.addEdge(num, den, new TimeTopBottomRelation());
        }

        sig.computeContextualGrade(num);
        sig.computeContextualGrade(den);

        return TimePairInter.createAdded(num, den);
    }

    //------------------//
    // filterCandidates //
    //------------------//
    /**
     * {@inheritDoc}
     * <p>
     * A staff with digits that make no known time value is kept as well, since the value may be read
     * on another staff.
     *
     * @see #completePair(TimeRational, boolean)
     */
    @Override
    protected boolean filterCandidates ()
    {
        return super.filterCandidates() || hasDigits();
    }

    //------------//
    // findNumber //
    //------------//
    /**
     * Report the candidate with the provided value.
     * If there is none, it is built with a low grade from the best glyph of this staff half,
     * unless this glyph is clearly another digit.
     *
     * @param half       which half (top or bottom) is being searched for
     * @param value      the desired value
     * @param mayReplace true if the best glyph can be used when it was read as another digit
     * @return the number, or null if there is no suitable glyph
     */
    private TimeNumberInter findNumber (TimeKind half,
                                        int value,
                                        boolean mayReplace)
    {
        final List<Inter> numbers = (half == NUM) ? nums : dens;

        for (Inter inter : numbers) {
            if (((TimeNumberInter) inter).getValue() == value) {
                return (TimeNumberInter) inter;
            }
        }

        // Candidates with no partner in the other half have been removed, but their glyph remains
        final TimeAdapter adapter = adapters.get(half);
        final Shape shape = AbstractNumberInter.shapeOf(value);
        Inter source = adapter.bestMap.get(shape);
        double grade = Grades.timeMinGrade;

        if (source != null) {
            grade = source.getGrade();
        } else if (!mayReplace) {
            return null;
        } else {
            source = Collections.max(
                    adapter.bestMap.values(),
                    Comparator.comparingDouble(Inter::getGrade));

            if (source.getGrade() >= constants.minSureGrade.getValue()) {
                return null;
            }
        }

        final TimeNumberInter number = TimeNumberInter.create(
                source.getGlyph(),
                shape,
                grade,
                staff);

        if (number != null) {
            addNumber(number, numbers);
        }

        return number;
    }

    //-------------//
    // contradicts //
    //-------------//
    /**
     * Report whether a digit clearly read on this staff is not the one of the provided value.
     *
     * @param value a time value
     * @return true if so
     */
    boolean contradicts (TimeRational value)
    {
        return hasDigits() && (contradicts(NUM, value.num) || contradicts(DEN, value.den));
    }

    private boolean contradicts (TimeKind half,
                                 int number)
    {
        return adapters.get(half).bestMap.values().stream().anyMatch(
                inter -> (((TimeNumberInter) inter).getValue() != number)
                        && (inter.getGrade() >= constants.minContraryGrade.getValue()));
    }

    //---------------//
    // createTimeSig //
    //---------------//
    @Override
    protected void createTimeSig (AbstractTimeInter bestTimeInter)
    {
        super.createTimeSig(bestTimeInter);

        // Expend header info
        if (bestTimeInter != null) {
            Rectangle timeBox = bestTimeInter.getSymbolBounds(staff.getSpecificInterline());
            int end = timeBox.x + timeBox.width;
            staff.setTimeStop(end);
            staff.getHeader().time = bestTimeInter;
        }
    }

    //----------------//
    // findCandidates //
    //----------------//
    @Override
    protected void findCandidates ()
    {
        if (far) {
            findFarCandidates();

            return;
        }

        searchCandidates();

        // A wide signature (such as 12/8) may extend beyond the region of interest
        if (wholes.isEmpty() && (nums.isEmpty() || dens.isEmpty()) && isRoiCut()) {
            setRoi(params.wideRoiWidth);

            if (startsWithOne()) {
                logger.debug("Staff#{} time sig perhaps cut, using a wider region", staff.getId());
                discardCandidates();
                processHalf(NUM);
                processHalf(DEN);

                if (!dens.isEmpty() && nums.stream().anyMatch(
                        n -> n.getShape() == Shape.TIME_TWELVE)) {
                    return;
                }

                // Not a wide signature, back to standard region
                discardCandidates();
                setRoi(params.roiWidth);
                searchCandidates();
            } else {
                setRoi(params.roiWidth);
                browseProjection();
            }
        }
    }

    //-------------------//
    // findFarCandidates //
    //-------------------//
    /**
     * Search the wide region of interest for a time signature with some space on both sides.
     * <p>
     * It is the first item, unless there may be a key signature that was not recognized.
     */
    private void findFarCandidates ()
    {
        final boolean mayHaveKey = (staff.getKeyStop() == null) //
                && (system.getStaves().size() > 1);

        for (Space block : getFarBlocks(
                getSpaces(),
                roi.x + params.maxFarSpaceWidth,
                params.minFarStopWidth)) {
            if ((block.getWidth() >= params.minTimeWidth) //
                    && (block.getWidth() <= params.maxFarWidth)) {
                discardCandidates();
                range.setStart(block.start);
                range.setStop(block.stop);
                processCandidates();

                if (!wholes.isEmpty() || (!nums.isEmpty() && !dens.isEmpty())) {
                    return;
                }
            }

            if (!mayHaveKey) {
                return;
            }
        }
    }

    //-------------------//
    // discardCandidates //
    //-------------------//
    /**
     * Forget all the candidates found so far.
     */
    private void discardCandidates ()
    {
        cleanup();
        adapters.clear();
        wholes.clear();
        nums.clear();
        dens.clear();
    }

    //----------//
    // isRoiCut //
    //----------//
    /**
     * Report whether there is still some ink on the last column of the region of interest.
     *
     * @return true if so
     */
    private boolean isRoiCut ()
    {
        return projection.getValue((roi.x + roi.width) - 1) > params.maxSpaceCumul;
    }

    //--------//
    // setFar //
    //--------//
    /**
     * From now on, look for a time signature printed far from what precedes it, but with some space
     * on both sides.
     */
    void setFar ()
    {
        far = true;
        setRoi(params.farRoiWidth);
    }

    //------------------//
    // searchCandidates //
    //------------------//
    /**
     * Search the current region of interest for whole, num and den candidates.
     */
    private void searchCandidates ()
    {
        // Projection can help refine the abscissa range
        browseProjection();

        if (range.hasStart() && (range.getWidth() >= params.minTimeWidth)) {
            processCandidates();
        }
    }

    //-------------------//
    // processCandidates //
    //-------------------//
    /**
     * Search the current abscissa range for whole, num and den candidates.
     */
    private void processCandidates ()
    {
        processWhole(); //   Look for whole time sigs (common, cut or combo like 6/8)
        processHalf(NUM); // Look for top halves      (like 6/)
        processHalf(DEN); // Look for bottom halves   (like /8)
    }

    //--------------//
    // getFarBlocks //
    //--------------//
    /**
     * Report the abscissa ranges of ink that are separated by wide enough spaces.
     *
     * @param spaces   the sequence of spaces in the region of interest
     * @param maxStart maximum abscissa for the beginning of the first range
     * @param minSpace minimum width of the space after each range
     * @return the sequence of ink ranges, perhaps empty
     */
    static List<Space> getFarBlocks (List<Space> spaces,
                                     int maxStart,
                                     int minSpace)
    {
        final List<Space> blocks = new ArrayList<>();

        if (!spaces.isEmpty() && ((spaces.get(0).stop + 1) <= maxStart)) {
            int start = spaces.get(0).stop + 1;

            for (Space space : spaces.subList(1, spaces.size())) {
                if (space.getWidth() >= minSpace) {
                    blocks.add(new Space(start, space.start - 1));
                    start = space.stop + 1;
                }
            }
        }

        return blocks;
    }

    //-------------//
    // getHalfRect //
    //-------------//
    /**
     * Report the rectangular search area for the desired half of time-sig.
     *
     * @param half which half (top or bottom) is being searched for
     * @return the search area
     */
    private Rectangle getHalfRect (TimeKind half)
    {
        final int top = roi.y + ((half == NUM) ? 0 : (roi.height - (roi.height / 2)));
        final Rectangle rect = new Rectangle(
                range.getStart(),
                top,
                range.getWidth(),
                roi.height / 2);
        rect.grow(0, -params.yMargin);

        return rect;
    }

    //----------//
    // getParts //
    //----------//
    /**
     * Retrieve all glyph instances that could be part of time sig.
     *
     * @return time sig possible parts
     */
    private List<Glyph> getParts (Rectangle rect)
    {
        final List<Glyph> parts = buildParts(rect);
        final GlyphIndex glyphIndex = system.getSheet().getGlyphIndex();

        for (ListIterator<Glyph> li = parts.listIterator(); li.hasNext();) {
            final Glyph part = li.next();
            Glyph glyph = glyphIndex.registerOriginal(part);
            li.set(glyph);
        }

        return parts;
    }

    //---------------//
    // getProjection //
    //---------------//
    /**
     * We use the NO_STAFF source of pixels.
     *
     * @return the projection on x-axis
     */
    private IntegerFunction getProjection ()
    {
        // Staff-free pixel source
        final ByteProcessor source = system.getSheet().getPicture().getSource(
                Picture.SourceKey.NO_STAFF);
        final int xMin = roi.x;
        final int xMax = (roi.x + roi.width) - 1;
        final IntegerFunction function = new IntegerFunction(xMin, xMax);

        for (int x = xMin; x <= xMax; x++) {
            short cumul = 0;

            for (int y = roi.y, yBreak = roi.y + roi.height; y < yBreak; y++) {
                if (source.get(x, y) == 0) {
                    cumul++;
                }
            }

            function.setValue(x, cumul);
        }

        return function;
    }

    //--------//
    // getRoi //
    //--------//
    /**
     * Define the region of interest to browse for time signature.
     *
     * @param width the desired region width
     * @return the Region Of Interest rectangle
     */
    private Rectangle getRoi (int width)
    {
        final int start = range.browseStart;
        final int stop = staff.getBrowseStop(start, (start + width) - 1);
        final int top = Math.min(staff.getFirstLine().yAt(start), staff.getFirstLine().yAt(stop));
        final int bottom = Math.max(staff.getLastLine().yAt(stop), staff.getLastLine().yAt(stop));
        range.browseStop = stop;

        return new Rectangle(start, top, stop - start + 1, bottom - top + 1);
    }

    //-----------//
    // getSpaces //
    //-----------//
    private List<Space> getSpaces ()
    {
        final int xMin = roi.x;
        final int xMax = (roi.x + roi.width) - 1;
        final List<Space> spaces = new ArrayList<>();

        // Space parameters
        int spaceStart = -1; // Space start abscissa
        int spaceStop = -1; // Space stop abscissa

        for (int x = xMin; x <= xMax; x++) {
            int cumul = projection.getValue(x);

            if (cumul <= params.maxSpaceCumul) {
                // We are in a space
                if (spaceStart == -1) {
                    // Start of space
                    spaceStart = x;
                }

                spaceStop = x;
            } else if (spaceStart != -1) {
                // End of space
                spaces.add(new Space(spaceStart, spaceStop));
                spaceStart = -1;
            }
        }

        // Finish ongoing space if any
        if (spaceStart != -1) {
            spaces.add(new Space(spaceStart, spaceStop));
        }

        return spaces;
    }

    //------------//
    // lookupTime //
    //------------//
    /**
     * Look up for an existing time inter at proper location
     *
     * @return time inter or null
     */
    public AbstractTimeInter lookupTime ()
    {
        // In staff
        final List<Inter> staffTimes = sig.inters(staff, AbstractTimeInter.class);

        // In staff header
        final List<Inter> headerTimes = Inters.intersectedInters(staffTimes, GeoOrder.NONE, roi);

        if (!headerTimes.isEmpty()) {
            final StaffHeader header = staff.getHeader();
            timeInter = (AbstractTimeInter) headerTimes.get(0);
            header.time = timeInter;

            final Rectangle bounds = timeInter.getBounds();
            range.valid = true;
            range.setStart(bounds.x);
            range.setStop((bounds.x + bounds.width) - 1);

            return timeInter;
        }

        return null;
    }

    //---------------//
    // hasCandidates //
    //---------------//
    /**
     * Report whether there is at least one candidate, either whole or made of two numbers.
     *
     * @return true if so
     */
    boolean hasCandidates ()
    {
        return !wholes.isEmpty() || !nums.isEmpty();
    }

    //-----------//
    // hasDigits //
    //-----------//
    /**
     * Report whether some digit has been found in each half of the staff.
     *
     * @return true if so
     */
    private boolean hasDigits ()
    {
        return Stream.of(NUM, DEN).map(adapters::get).allMatch(
                adapter -> (adapter != null) && !adapter.bestMap.isEmpty());
    }

    //------------//
    // isCentered //
    //------------//
    /**
     * Report whether the provided glyph is centered on the staff middle line, as a common or a cut
     * time sign is.
     *
     * @param glyph the glyph to check
     * @param shape COMMON_TIME or CUT_TIME
     * @return true if so
     */
    boolean isCentered (Glyph glyph,
                        Shape shape)
    {
        return isCentered(shape, pitchOf(glyph, TOP), pitchOf(glyph, BOTTOM));
    }

    /**
     * Report whether a sign is centered on the staff middle line.
     *
     * @param shape  COMMON_TIME or CUT_TIME
     * @param top    pitch position of the sign top
     * @param bottom pitch position of the sign bottom
     * @return true if so
     */
    static boolean isCentered (Shape shape,
                               double top,
                               double bottom)
    {
        // The vertical stroke of a cut time sign is as long as the staff height
        return (Math.abs((top + bottom) / 2) <= constants.maxCenterPitch.getValue())
                && ((shape != Shape.COMMON_TIME)
                        || ((bottom - top) <= constants.maxCommonHeight.getValue()));
    }

    //--------------//
    // isDigitPlace //
    //--------------//
    /**
     * Report whether a glyph stands where a time digit does: it fills one half of the staff.
     *
     * @param half   which half (top or bottom) is being searched for
     * @param top    pitch position of the glyph top
     * @param bottom pitch position of the glyph bottom
     * @return true if so
     */
    static boolean isDigitPlace (TimeKind half,
                                 double top,
                                 double bottom)
    {
        final double outer = constants.minOuterPitch.getValue();
        final double inner = constants.maxInnerPitch.getValue();

        return (half == NUM) ? ((top <= -outer) && (bottom >= -inner))
                : ((bottom >= outer) && (top <= inner));
    }

    //--------------//
    // isPlainStart //
    //--------------//
    /**
     * Report whether the staff begins with neither a clef nor a key signature.
     *
     * @return true if so
     */
    boolean isPlainStart ()
    {
        return range.browseStart <= staff.getHeaderStart();
    }

    //----------------//
    // isRightAtStart //
    //----------------//
    /**
     * Report whether the first item found is close enough to the start of the staff, for a line
     * that begins with neither a clef nor a key signature.
     *
     * @return true if so
     */
    boolean isRightAtStart ()
    {
        return range.hasStart()
                && ((range.getStart() - range.browseStart) <= params.maxPlainStart);
    }

    //-------------//
    // isSupported //
    //-------------//
    /**
     * {@inheritDoc}
     * <p>
     * In a header, rare values are supported as well, provided that their digits are well read and
     * that the line begins with a clef or a key signature.
     * And a digit 2 (or 3, which looks like it) is not a number of its own if there is something
     * before it, it is the end of number 12.
     */
    @Override
    protected boolean isSupported (TimeRational value,
                                   TimeNumberInter top,
                                   TimeNumberInter bottom)
    {
        if (((value.num == 2) || (value.num == 3))
                && ((top.getGlyph().getLeft() - range.getStart()) > params.maxTwoShift)) {
            return false;
        }

        if (super.isSupported(value, top, bottom)) {
            return true;
        }

        // Number 16 can hardly be something else
        return rareTimes.contains(value) && !isPlainStart() && ((value.den == 16) || (Math.min(
                top.getGrade(),
                bottom.getGrade()) >= constants.minRareGrade.getValue()));
    }

    //---------//
    // pitchOf //
    //---------//
    /**
     * Report the pitch position of the top or the bottom of a glyph.
     *
     * @param glyph the provided glyph
     * @param side  TOP or BOTTOM
     * @return the pitch position, the staff middle line being 0
     */
    private double pitchOf (Glyph glyph,
                            VerticalSide side)
    {
        final Rectangle box = glyph.getBounds();

        return staff.pitchPositionOf(
                new Point2D.Double(
                        box.getCenterX(),
                        (side == TOP) ? box.y : ((box.y + box.height) - 1)));
    }

    //-------------//
    // processHalf //
    //-------------//
    /**
     * Lookup staff header for half time-sig candidates.
     * Populates 'nums' or 'dens' and sig.
     *
     * @param half which half (top or bottom) is being searched for
     */
    private void processHalf (TimeKind half)
    {
        final List<Inter> inters = (half == NUM) ? nums : dens;

        // Define proper rectangular search area for this side
        Rectangle rect = getHalfRect(half);
        staff.addAttachment("T" + ((half == NUM) ? "N" : "D"), rect);

        //TODO: Should not try each and every combination of parts
        // Perhaps take all of them (or the largest ones?) and evaluate the compound
        List<Glyph> parts = getParts(rect);
        trimWideParts(parts);
        HalfAdapter adapter = new HalfAdapter(half, parts);
        adapters.put(half, adapter);
        new GlyphCluster(adapter, null).decompose();
        logger.debug(
                "Staff#{} {} {} trials:{}",
                staff.getId(),
                half,
                Glyphs.ids("parts", parts),
                adapter.trials);

        if (half == NUM) {
            buildTeen(parts, adapter.bestMap, Shape.TIME_TWO, Shape.TIME_TWELVE);
        } else {
            buildTeen(parts, adapter.bestMap, Shape.TIME_SIX, Shape.TIME_SIXTEEN);
        }

        // A quarter rest may look like two digits, but it is narrower
        adapter.bestMap.values().removeIf(i -> i.getGlyph().getWidth() < params.minDigitWidth);

        if (!adapter.bestMap.isEmpty()) {
            for (Map.Entry<Shape, Inter> entry : adapter.bestMap.entrySet()) {
                Inter inter = entry.getValue();
                addNumber(inter, inters);

                int gid = inter.getGlyph().getId();
                logger.debug(
                        "Staff#{} {} {} g#{} {}",
                        staff.getId(),
                        half,
                        inter,
                        gid,
                        inter.getBounds());
            }
        }
    }

    //--------------//
    // processWhole //
    //--------------//
    /**
     * Lookup staff header for whole time-sig candidates.
     * Populates 'wholes' and sig.
     */
    private void processWhole ()
    {
        // Define proper rectangular search area for a whole time-sig
        Rectangle rect = new Rectangle(range.getStart(), roi.y, range.getWidth(), roi.height);
        rect.grow(0, -params.yMargin);
        staff.addAttachment("TF", rect);

        List<Glyph> parts = getParts(rect);
        TimeAdapter wholeAdapter = new WholeAdapter(parts);
        adapters.put(WHOLE, wholeAdapter);
        new GlyphCluster(wholeAdapter, null).decompose();
        logger.debug(
                "Staff#{} WHOLE {} trials:{}",
                staff.getId(),
                Glyphs.ids("parts", parts),
                wholeAdapter.trials);

        if (!wholeAdapter.bestMap.isEmpty()) {
            for (Map.Entry<Shape, Inter> entry : wholeAdapter.bestMap.entrySet()) {
                Inter inter = entry.getValue();
                Rectangle timeBox = inter.getSymbolBounds(staff.getSpecificInterline());
                inter.setBounds(timeBox);
                inter.setStaff(staff);
                sig.addVertex(inter);
                wholes.add(inter);

                int gid = inter.getGlyph().getId();
                logger.debug("Staff#{} {} g#{} {}", staff.getId(), inter, gid, timeBox);
            }
        }
    }

    //------------//
    // purgeParts //
    //------------//
    /**
     * Purge the population of parts candidates as much as possible, since the cost
     * of their later combinations is worse than exponential.
     *
     * @param parts the collection to purge
     * @param rect  the slice rectangle
     */
    private void purgeParts (List<Glyph> parts,
                             Rectangle rect)
    {
        //        // The rect is used for cropping only.
        //        // Use a smaller core rectangle which must be intersected by any part candidate
        //        Rectangle core = new Rectangle(rect);
        //        core.grow(-params.xCoreMargin, -params.yCoreMargin);
        //        staff.addAttachment("c", core);
        List<Glyph> toRemove = new ArrayList<>();

        for (Glyph part : parts) {
            ///if ((part.getWeight() < params.minPartWeight) || !part.getBounds().intersects(core)) {
            if (part.getWeight() < params.minPartWeight) {
                toRemove.add(part);
            }
        }

        if (!toRemove.isEmpty()) {
            parts.removeAll(toRemove);
        }
    }

    //--------//
    // setRoi //
    //--------//
    /**
     * Use a region of interest of the provided width, and forget the precise range.
     *
     * @param width the desired region width
     */
    private void setRoi (int width)
    {
        range.reset();
        roi = system.getSheet().clamp(getRoi(width));
        projection = getProjection();
    }

    //---------------//
    // startsWithOne //
    //---------------//
    /**
     * Browse the region of interest and report whether the leftmost item in its upper half is
     * a digit 1.
     *
     * @return true if so
     */
    private boolean startsWithOne ()
    {
        browseProjection();

        if (!range.hasStart() || (range.getWidth() < params.minTimeWidth)) {
            return false;
        }

        final Rectangle rect = getHalfRect(NUM);

        return buildParts(rect).stream().min(Comparator.comparingInt(Glyph::getLeft)).filter(
                g -> TimeDigits.isOne(g.getBuffer(), rect.height)).isPresent();
    }

    //---------------//
    // trimWideParts //
    //---------------//
    /**
     * Trim the parts slightly too wide for a digit, by removing their almost empty side columns.
     * <p>
     * A digit may be joined to a remnant of staff line, or to the serif of a digit in the other
     * half.
     *
     * @param parts (input/output) the parts found in one half
     */
    private void trimWideParts (List<Glyph> parts)
    {
        for (ListIterator<Glyph> li = parts.listIterator(); li.hasNext();) {
            final Glyph part = li.next();

            if (part.getWidth() <= params.maxTimeWidth) {
                continue;
            }

            final Rectangle core = getCore(part.getBuffer(), params.maxTrimCumul);

            if ((core == null) || (core.width == part.getWidth())
                    || (core.width > params.maxTimeWidth)) {
                continue;
            }

            final ByteProcessor buf = new ByteProcessor(core.width, core.height);
            buf.copyBits(part.getBuffer(), -core.x, -core.y, Blitter.COPY);

            final RunTable table = new RunTableFactory(Orientation.VERTICAL).createTable(buf);
            final Glyph trimmed = system.registerGlyph(
                    new Glyph(part.getLeft() + core.x, part.getTop() + core.y, table),
                    null);
            logger.debug("Staff#{} {} trimmed to {}", staff.getId(), part, trimmed);
            li.set(trimmed);
        }
    }

    /**
     * Report the region left when almost empty columns are removed from both sides.
     *
     * @param buf      the pixels
     * @param maxCumul maximum number of pixels in an almost empty column
     * @return the remaining region (at full height), or null if nothing is left
     */
    static Rectangle getCore (ByteProcessor buf,
                              int maxCumul)
    {
        int left = -1;
        int right = -1;

        for (int x = 0; x < buf.getWidth(); x++) {
            int cumul = 0;

            for (int y = 0; y < buf.getHeight(); y++) {
                if (buf.get(x, y) == 0) {
                    cumul++;
                }
            }

            if (cumul > maxCumul) {
                left = (left == -1) ? x : left;
                right = x;
            }
        }

        return (left == -1) ? null : new Rectangle(left, 0, right - left + 1, buf.getHeight());
    }

    //~ Inner Classes ------------------------------------------------------------------------------

    //-----------//
    // Constants //
    //-----------//
    private static class Constants
            extends ConstantSet
    {
        private final Constant.String rareTimes = new Constant.String(
                "4/2, 2/8, 4/8, 5/8, 3/16, 6/16, 9/16, 12/16",
                "Rare time sigs, supported in system header");

        private final Constant.Ratio minRareGrade = new Constant.Ratio(
                0.35,
                "Minimum grade of both digits in a rare time sig");

        private final Constant.Ratio minSureGrade = new Constant.Ratio(
                0.5,
                "Minimum grade of a digit not to be replaced by the one read on another staff");

        private final Constant.Ratio minContraryGrade = new Constant.Ratio(
                0.6,
                "Minimum grade of a digit to contradict the time sig found on all staves");

        private final Constant.Double maxCenterPitch = new Constant.Double(
                "pitch",
                0.5,
                "Maximum distance of a common or cut time sign center from staff middle line");

        private final Constant.Double maxCommonHeight = new Constant.Double(
                "pitch",
                6.0,
                "Maximum height of a common time sign");

        private final Constant.Double minOuterPitch = new Constant.Double(
                "pitch",
                3.2,
                "Minimum pitch reached by a time digit towards the outer staff line");

        private final Constant.Double maxInnerPitch = new Constant.Double(
                "pitch",
                1.1,
                "Maximum pitch left between a time digit and the staff middle line");
    }

    //-------------//
    // HalfAdapter //
    //-------------//
    /**
     * Handles the integration between glyph clustering class and time-sig environment.
     * <p>
     * For each time kind, we keep the best result found if any.
     */
    private class HalfAdapter
            extends TimeAdapter
    {
        /** Which half is being searched. (NUM or DEN) */
        private final TimeKind half;

        public HalfAdapter (TimeKind half,
                            List<Glyph> parts)
        {
            super(parts);
            this.half = half;
        }

        @Override
        public void evaluateGlyph (Glyph glyph,
                                   Set<Glyph> parts)
        {
            trials++;

            // A rest or a note may look like a digit, but it generally lies elsewhere
            if (!isDigitPlace(half, pitchOf(glyph, TOP), pitchOf(glyph, BOTTOM))) {
                return;
            }

            if (glyph.getId() == 0) {
                glyph = system.registerGlyph(glyph, null);
            }

            Evaluation[] evals = ShapeClassifier.getInstance().evaluate(
                    glyph,
                    staff.getSpecificInterline(),
                    params.maxEvalRank,
                    Grades.timeMinGrade / Grades.intrinsicRatio,
                    null);

            for (Evaluation eval : evals) {
                final Shape shape = TimeDigits.checkSixNine(
                        eval.shape,
                        glyph.getBuffer(),
                        glyph.getHeight());

                if (halfShapes.contains(shape)) {
                    final double grade = Grades.intrinsicRatio * eval.grade;
                    logger.debug("   {} eval {} for glyph#{}", half, eval, glyph.getId());

                    Inter bestInter = bestMap.get(shape);

                    if ((bestInter == null) || (bestInter.getGrade() < grade)) {
                        TimeNumberInter inter = TimeNumberInter.create(glyph, shape, grade, staff);

                        if (inter != null) {
                            bestMap.put(shape, inter);
                        }
                    }
                }
            }
        }

        @Override
        public boolean isTooLight (int weight)
        {
            return weight < params.minHalfTimeWeight;
        }
    }

    //-------//
    // Space //
    //-------//
    static class Space
    {
        /** Left abscissa. */
        protected final int start;

        /** Right abscissa. */
        protected final int stop;

        public Space (int start,
                      int stop)
        {
            this.start = start;
            this.stop = stop;
        }

        public int getWidth ()
        {
            return stop - start + 1;
        }

        @Override
        public String toString ()
        {
            StringBuilder sb = new StringBuilder();

            sb.append("Space(").append(start).append("-").append(stop).append(")");

            return sb.toString();
        }
    }

    //-------------//
    // TimeAdapter //
    //-------------//
    private abstract class TimeAdapter
            extends GlyphCluster.AbstractAdapter
    {
        /** Best inter per time shape. */
        public Map<Shape, Inter> bestMap = new EnumMap<>(Shape.class);

        public TimeAdapter (List<Glyph> parts)
        {
            super(parts, params.maxPartGap);
        }

        public void cleanup ()
        {
            for (Inter inter : bestMap.values()) {
                inter.remove();
            }
        }

        public Inter getSingleInter ()
        {
            for (Inter inter : bestMap.values()) {
                if (!inter.isRemoved()) {
                    return inter;
                }
            }

            return null;
        }

        @Override
        public boolean isTooLarge (Rectangle bounds)
        {
            return bounds.width > params.maxTimeWidth;
        }
    }

    //--------------//
    // WholeAdapter //
    //--------------//
    /**
     * Handles the integration between glyph clustering class and time-sig environment.
     * <p>
     * For each time value, we keep the best result found if any.
     */
    private class WholeAdapter
            extends TimeAdapter
    {
        public WholeAdapter (List<Glyph> parts)
        {
            super(parts);
        }

        @Override
        public void evaluateGlyph (Glyph glyph,
                                   Set<Glyph> parts)
        {
            //TODO: check glyph centroid for a whole symbol is not too far from staff middle line
            trials++;

            if (glyph.getId() == 0) {
                glyph = system.registerGlyph(glyph, null);
            }

            Evaluation[] evals = ShapeClassifier.getInstance().evaluate(
                    glyph,
                    staff.getSpecificInterline(),
                    params.maxEvalRank,
                    Grades.timeMinGrade / Grades.intrinsicRatio,
                    null);

            for (Evaluation eval : evals) {
                final Shape shape = eval.shape;

                if (wholeShapes.contains(shape)) {
                    if (!ShapeSet.SingleWholeTimes.contains(shape) && !isStaffHigh(glyph)) {
                        logger.debug("   WHOLE {} too short for {}", glyph, shape);
                        continue; // Two digits, one above the other, are as high as the staff
                    }

                    if (isNineTaken(shape, glyph)) {
                        logger.debug("   WHOLE {} is not {}", glyph, shape);
                        continue; // There is no whole shape for 9/8, the pair will be used
                    }

                    final double grade = Grades.intrinsicRatio * eval.grade;
                    logger.debug("   WHOLE eval {} for glyph#{}", eval, glyph.getId());

                    Inter bestInter = bestMap.get(shape);

                    if ((bestInter == null) || (bestInter.getGrade() < grade)) {
                        TimeWholeInter inter = new TimeWholeInter(glyph, shape, grade);
                        inter.setStaff(staff);
                        bestMap.put(shape, inter);
                    }
                } else if (halfShapes.contains(shape) && straddlesMidLine(glyph)) {
                    // A digit of a numerator/denominator pair stays within its half of the staff.
                    // A glyph which extends well on both sides of the staff middle line cannot
                    // be such a digit (a small common time sign can look like a 6),
                    // so let's go on with its next evaluations.
                    continue;
                } else {
                    // Without this break, a wholeshape could be picked up
                    // Even if there is a (non-wholeshape) better inter
                    break;
                }
            }
        }

        /**
         * Report whether the top digit is a 9 taken for a 6.
         *
         * @param shape the whole shape found
         * @param glyph the underlying glyph
         * @return true if so
         */
        private boolean isNineTaken (Shape shape,
                                     Glyph glyph)
        {
            return ((shape == Shape.TIME_SIX_EIGHT) || (shape == Shape.TIME_SIX_FOUR))
                    && (TimeDigits.checkSixNine(
                            Shape.TIME_SIX,
                            glyph.getBuffer(),
                            glyph.getHeight() / 2) == Shape.TIME_NINE);
        }

        /**
         * Report whether the provided glyph extends from the top line to the bottom line.
         *
         * @param glyph the glyph to check
         * @return true if so
         */
        private boolean isStaffHigh (Glyph glyph)
        {
            return isDigitPlace(NUM, pitchOf(glyph, TOP), 0)
                    && isDigitPlace(DEN, 0, pitchOf(glyph, BOTTOM));
        }

        /**
         * Report whether the provided glyph extends on both sides of the staff middle line,
         * by at least the minimum straddle on each side.
         *
         * @param glyph the glyph to check
         * @return true if so
         */
        private boolean straddlesMidLine (Glyph glyph)
        {
            final Rectangle box = glyph.getBounds();
            final double x = box.getCenterX();
            final double topPitch = staff.pitchPositionOf(new Point2D.Double(x, box.y));
            final double bottomPitch = staff.pitchPositionOf(
                    new Point2D.Double(x, (box.y + box.height) - 1));

            // A pitch unit is half an interline
            final double minPitch = 2 * params.minWholeStraddle;

            return (topPitch <= -minPitch) && (bottomPitch >= minPitch);
        }

        @Override
        public boolean isTooLight (int weight)
        {
            return weight < params.minWholeTimeWeight;
        }
    }
}
