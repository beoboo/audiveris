//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                        R e s t I n t e r                                       //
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
package org.audiveris.omr.sig.inter;

import org.audiveris.omr.constant.Constant;
import org.audiveris.omr.constant.ConstantSet;
import org.audiveris.omr.glyph.Glyph;
import org.audiveris.omr.glyph.Shape;
import org.audiveris.omr.math.GeoUtil;
import org.audiveris.omr.math.LineUtil;
import org.audiveris.omr.run.RunTable;
import org.audiveris.omr.sheet.Scale;
import org.audiveris.omr.sheet.Staff;
import org.audiveris.omr.sheet.SystemInfo;
import org.audiveris.omr.sheet.rhythm.Measure;
import org.audiveris.omr.sig.relation.Containment;
import org.audiveris.omr.sig.relation.Link;
import org.audiveris.omr.sig.ui.AdditionTask;
import org.audiveris.omr.sig.ui.UITask;
import org.audiveris.omr.util.HorizontalSide;
import org.audiveris.omr.util.WrappedBoolean;
import org.audiveris.omr.util.Wrapper;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import ij.process.ByteProcessor;

import java.awt.Point;
import java.awt.Rectangle;
import java.awt.geom.Line2D;
import java.awt.geom.Point2D;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;

import javax.xml.bind.annotation.XmlRootElement;

/**
 * Class <code>RestInter</code> represents a rest note.
 *
 * @author Hervé Bitteur
 */
@XmlRootElement(name = "rest")
public class RestInter
        extends AbstractNoteInter
{
    //~ Static fields/initializers -----------------------------------------------------------------

    private static final Constants constants = new Constants();

    private static final Logger logger = LoggerFactory.getLogger(RestInter.class);

    //~ Constructors -------------------------------------------------------------------------------

    /**
     * No-argument constructor meant for JAXB (and dummy measure).
     */
    protected RestInter ()
    {
    }

    /**
     * Creates a new RestInter object.
     *
     * @param glyph underlying glyph
     * @param shape rest shape
     * @param grade evaluation value
     * @param staff the related staff
     * @param pitch the rest pitch
     */
    public RestInter (Glyph glyph,
                      Shape shape,
                      Double grade,
                      Staff staff,
                      Double pitch)
    {
        super(glyph, null, shape, grade, staff, pitch);
    }

    //~ Methods ------------------------------------------------------------------------------------

    //--------//
    // accept //
    //--------//
    @Override
    public void accept (InterVisitor visitor)
    {
        visitor.visit(this);
    }

    //----------//
    // getChord //
    //----------//
    /**
     * Report the containing rest chord.
     *
     * @return containing rest chord
     */
    @Override
    public RestChordInter getChord ()
    {
        return (RestChordInter) getEnsemble();
    }

    //--------//
    // preAdd //
    //--------//
    @Override
    public List<? extends UITask> preAdd (WrappedBoolean cancel,
                                          Wrapper<Inter> toPublish)
    {
        // Standard addition task for this rest
        final List<UITask> tasks = new ArrayList<>(super.preAdd(cancel, toPublish));

        // Wrap this rest within a rest chord
        final RestChordInter restChord = new RestChordInter(null);
        restChord.setManual(true);
        restChord.setStaff(staff);

        tasks.add(
                new AdditionTask(
                        staff.getSystem().getSig(),
                        restChord,
                        getBounds(),
                        Arrays.asList(new Link(this, new Containment(), true))));

        return tasks;
    }

    //~ Static Methods -----------------------------------------------------------------------------

    //-------------//
    // createValid //
    //-------------//
    /**
     * Try to create a Rest inter.
     * <p>
     * A rest cannot be too close abscissa-wise to a head-chord.
     * And a whole or half rest cannot touch a beam: it is a piece of beam.
     * Nor can a rest located out of the staff be made of stacked pieces: they are fingering digits.
     *
     * @param glyph            underlying glyph
     * @param shape            precise shape
     * @param grade            evaluation value
     * @param system           the related system
     * @param systemHeadChords abscissa-ordered list of head-chords in this system
     * @return the created instance or null if failed
     */
    public static RestInter createValid (Glyph glyph,
                                         Shape shape,
                                         double grade,
                                         SystemInfo system,
                                         List<Inter> systemHeadChords)
    {
        final Point centroid = glyph.getCentroid();

        // Pick up the closest staff
        final Staff restStaff = system.getClosestStaff(centroid);

        if ((restStaff == null) || restStaff.isTablature()) {
            return null;
        }

        final Measure measure = restStaff.getPart().getMeasureAt(centroid);

        if (measure == null) {
            return null;
        }

        // Check for a piece of beam
        if (((shape == Shape.WHOLE_REST) || (shape == Shape.HALF_REST)) && isPieceOfBeam(
                glyph.getBounds(),
                system.getSig().inters(AbstractBeamInter.class),
                system.getSheet().getScale().toPixelsDouble(constants.maxBeamGap))) {
            logger.debug("Piece of beam taken for a rest glyph#{}", glyph.getId());

            return null;
        }

        // Check for stacked pieces
        if (isStacked(glyph, shape, restStaff)) {
            logger.debug("Stacked pieces taken for a rest glyph#{}", glyph.getId());

            return null;
        }

        // Check for a digit "7", far from any note
        if (isLost(centroid, shape, restStaff, system)) {
            logger.debug("Item too far to be a rest glyph#{}", glyph.getId());

            return null;
        }

        // Check horizontal position WRT head-chords
        final int minDx = system.getSheet().getScale().toPixels(constants.minInterChordDx);
        final Rectangle glyphBox = glyph.getBounds();
        final Point2D restCenter = GeoUtil.center2D(glyphBox);
        final Rectangle fatBox = new Rectangle(glyphBox);
        fatBox.grow(minDx, 0);

        // All head-chords in staff measure
        final int left = measure.getAbscissa(HorizontalSide.LEFT, restStaff);
        final int right = measure.getAbscissa(HorizontalSide.RIGHT, restStaff);
        final List<Inter> measureChords = Inters.inters(systemHeadChords, (Inter inter) -> {
            if (inter.getStaff() != restStaff) {
                return false;
            }

            final Point center = inter.getCenter();

            return (center.x > left) && (center.x <= right); // Away from left, include right
        });

        for (Inter chord : measureChords) {
            if (fatBox.intersects(chord.getBounds())) {
                double dx = chord.getCenter2D().getX() - restCenter.getX();

                if (Math.abs(dx) < minDx) {
                    if (glyph.isVip() || logger.isDebugEnabled()) {
                        logger.info("Discarded stuck rest candidate glyph#{}", glyph.getId());
                    }

                    return null; // Failure
                }
            }
        }

        // Pitch value WRT staff
        final double restPitch = restStaff.pitchPositionOf(centroid);

        RestInter restInter = new RestInter(glyph, shape, grade, restStaff, restPitch);
        restStaff.addNote(restInter);

        return restInter;
    }

    //----------//
    // isBeyond //
    //----------//
    /**
     * Report whether an item located out of the staff is too far from the staff and from all the
     * notes nearby to be a rest.
     *
     * @param pitch    pitch of the item with respect to the staff
     * @param edge     pitch of the last staff line, as a positive value
     * @param notes    pitches of the notes nearby, with respect to the same staff
     * @param maxDelta maximum distance, in pitches
     * @return true if so
     */
    static boolean isBeyond (double pitch,
                             double edge,
                             Collection<Double> notes,
                             double maxDelta)
    {
        final double distance = Math.abs(pitch);

        if ((distance - edge) <= maxDelta) {
            return false;
        }

        for (double note : notes) {
            if (Math.abs(note - pitch) <= maxDelta) {
                return false;
            }
        }

        return true;
    }

    //--------//
    // isLost //
    //--------//
    /**
     * Report whether a candidate for a short rest is far from the staff with no note around.
     * <p>
     * In chord symbols like "G7" and in fingerings, a "7" looks like an eighth rest.
     * But a rest gets out of the staff only to leave some room to the notes of another voice, hence
     * it is always close to the staff or to some notes.
     * <p>
     * This does not apply to the longer rests, which do not look like a digit and may be found
     * further away.
     *
     * @param center the center of the candidate
     * @param shape  the rest shape
     * @param staff  the closest staff
     * @param system the containing system
     * @return true if so
     */
    private static boolean isLost (Point center,
                                   Shape shape,
                                   Staff staff,
                                   SystemInfo system)
    {
        switch (shape) {
            case EIGHTH_REST, ONE_16TH_REST, ONE_32ND_REST, ONE_64TH_REST, ONE_128TH_REST -> {}
            default -> {
                return false;
            }
        }

        final double maxDx = constants.maxNoteDx.getValue() * staff.getSpecificInterline();
        final List<Double> notes = new ArrayList<>();

        for (Inter inter : system.getSig().inters(HeadInter.class)) {
            final Point2D head = inter.getCenter2D();

            if (Math.abs(head.getX() - center.x) <= maxDx) {
                notes.add(staff.pitchPositionOf(head));
            }
        }

        return isBeyond(
                staff.pitchPositionOf(center),
                staff.getLineCount() - 1,
                notes,
                constants.maxNoteDy.getValue());
    }

    //---------------//
    // isPieceOfBeam //
    //---------------//
    /**
     * Report whether a rectangular glyph lies right against a beam.
     * <p>
     * When a beam is only partly recognized, a piece of the ink left over looks like a whole or a
     * half rest, but no real rest touches a beam.
     *
     * @param box    the glyph bounds
     * @param beams  the beams in system
     * @param maxGap maximum vertical gap between glyph and beam, in pixels
     * @return true if so
     */
    static boolean isPieceOfBeam (Rectangle box,
                                  Collection<Inter> beams,
                                  double maxGap)
    {
        final double x = box.getCenterX();

        for (Inter inter : beams) {
            final AbstractBeamInter beam = (AbstractBeamInter) inter;
            final Line2D median = beam.getMedian();

            if ((median == null) || (x < median.getX1()) || (x > median.getX2())) {
                continue;
            }

            final double y = LineUtil.yAtX(median, x);
            final double gap = Math.max(box.y - y, y - (box.y + box.height)) //
                    - (beam.getHeight() / 2);

            if (gap <= maxGap) {
                return true;
            }
        }

        return false;
    }

    //------------//
    // isLargeGap //
    //------------//
    /**
     * Report whether a vertical gap is too large to be a cut in a true rest.
     *
     * @param gap    the gap height, in interlines
     * @param shape  the rest shape
     * @param onLine true if the glyph crosses the first or the last staff line
     * @return true if so
     */
    static boolean isLargeGap (double gap,
                               Shape shape,
                               boolean onLine)
    {
        final boolean solid = (shape == Shape.QUARTER_REST) && !onLine;

        return gap > (solid ? constants.maxGapSolid.getValue() : constants.maxGap.getValue());
    }

    //-----------//
    // isStacked //
    //-----------//
    /**
     * Report whether a glyph located out of the staff is made of pieces, one above the other.
     * <p>
     * Two fingering digits, like a "3" above a "1", look like a quarter rest.
     * But a rest is in one piece, except perhaps for a cut left by the removal of a staff line, or on
     * a worn page for a cut in the thin stroke of an eighth rest or shorter.
     *
     * @param glyph the underlying glyph
     * @param shape the rest shape
     * @param staff the closest staff
     * @return true if so
     */
    private static boolean isStacked (Glyph glyph,
                                      Shape shape,
                                      Staff staff)
    {
        final Point2D center = glyph.getCentroidDouble();
        final double top = staff.getFirstLine().yAt(center.getX());
        final double bottom = staff.getLastLine().yAt(center.getX());
        final Rectangle box = glyph.getBounds();

        if ((center.getY() >= top) && (center.getY() <= bottom)) {
            return false; // Within staff
        }

        final boolean onLine = (box.y <= bottom) && ((box.y + box.height) >= top);
        final double gap = maxVerticalGap(glyph.getRunTable());

        return isLargeGap(gap / staff.getSpecificInterline(), shape, onLine);
    }

    //----------------//
    // maxVerticalGap //
    //----------------//
    /**
     * Report the height of the largest blank band between two pieces of a glyph.
     *
     * @param table the glyph runs
     * @return the number of consecutive rows with no ink, 0 if the glyph is in one piece
     */
    static int maxVerticalGap (RunTable table)
    {
        final ByteProcessor buffer = table.getBuffer();
        int lastInk = -1;
        int maxGap = 0;

        for (int y = 0; y < buffer.getHeight(); y++) {
            for (int x = 0; x < buffer.getWidth(); x++) {
                if (buffer.get(x, y) == 0) {
                    if (lastInk >= 0) {
                        maxGap = Math.max(maxGap, y - lastInk - 1);
                    }

                    lastInk = y;

                    break;
                }
            }
        }

        return maxGap;
    }

    //~ Inner Classes ------------------------------------------------------------------------------

    //-----------//
    // Constants //
    //-----------//
    private static class Constants
            extends ConstantSet
    {
        private final Scale.Fraction maxBeamGap = new Scale.Fraction(
                0.15,
                "Maximum vertical gap between a beam and a piece of it taken for a rest");

        private final Constant.Ratio maxGap = new Constant.Ratio(
                0.33,
                "Maximum vertical gap within a rest out of the staff, in interlines");

        private final Constant.Ratio maxGapSolid = new Constant.Ratio(
                0.15,
                "Maximum vertical gap within a quarter rest which crosses no staff line");

        private final Constant.Double maxNoteDy = new Constant.Double(
                "PitchPosition",
                5.2,
                "Maximum vertical distance between a short rest and the staff or a note nearby");

        private final Constant.Ratio maxNoteDx = new Constant.Ratio(
                12.0,
                "Maximum horizontal distance between a rest and a note nearby, in interlines");

        private final Constant.Double suspiciousPitchPosition = new Constant.Double(
                "PitchPosition",
                2.0,
                "Maximum absolute pitch position for a rest to avoid additional checks");

        private final Scale.Fraction minInterChordDx = new Scale.Fraction(
                0.5,
                "Minimum horizontal delta between two chords");
    }
}
