//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                    S i m i l a r R e s t s                                     //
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
import org.audiveris.omr.glyph.Glyph;
import org.audiveris.omr.glyph.Grades;
import org.audiveris.omr.glyph.Shape;
import org.audiveris.omr.sheet.Picture;
import org.audiveris.omr.sheet.Sheet;
import org.audiveris.omr.sheet.SystemInfo;
import org.audiveris.omr.sig.inter.AbstractChordInter;
import org.audiveris.omr.sig.inter.Inter;
import org.audiveris.omr.sig.inter.RestInter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import ij.process.ByteProcessor;

import java.awt.Point;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Class <code>SimilarRests</code> confirms the rests which look like the other rests of the sheet.
 * <p>
 * A rest has nothing to support it, except its own grade. This is why a true rest can get lost in
 * the LINKS step:
 * <ul>
 * <li>Because of an unusual font or of a worn print, its grade is just too low.
 * The classifier gives rather different grades to signs which are nearly the same.</li>
 * <li>Its ball alone is also read as a staccato dot, or as an augmentation dot. A note nearby
 * supports this dot, which then wins over the whole rest, even over a good one.</li>
 * </ul>
 * But all the rests of the same shape are printed the same way in a sheet. So, a rest whose ink can
 * be laid over the ink of at least half of the well-read rests of this shape is one of them,
 * whatever its grade.
 * A single look-alike is not enough, since it may be a false rest itself.
 * <p>
 * Some other signs, which look like each other, may be taken for well-read rests:
 * <ul>
 * <li>The pedal release signs and the fingering digits are located out of the staves.
 * With several voices, many true rests are there too, but not all of them.
 * So, at least one of the rests it looks like must be on its staff or next to it.</li>
 * <li>The waves of the arpeggios can be cut into many pieces which look like quarter rests.
 * There, the ink goes on right above or below the piece.</li>
 * </ul>
 * The confirmed rests get frozen: they can no longer be purged, nor lose against another inter.
 * <p>
 * This applies to the rests from quarter on. The whole and half rests are mere rectangles, which
 * look like many other things.
 * <p>
 * This must be done at the end of the SYMBOLS step: all the candidates of the sheet are then known,
 * and none has been purged yet.
 */
public class SimilarRests
{
    //~ Static fields/initializers -----------------------------------------------------------------

    private static final Constants constants = new Constants();

    private static final Logger logger = LoggerFactory.getLogger(SimilarRests.class);

    /** The rest shapes to process. */
    private static final Set<Shape> SHAPES = Collections.unmodifiableSet(
            EnumSet.of(
                    Shape.QUARTER_REST,
                    Shape.EIGHTH_REST,
                    Shape.ONE_16TH_REST,
                    Shape.ONE_32ND_REST,
                    Shape.ONE_64TH_REST,
                    Shape.ONE_128TH_REST));

    //~ Instance fields ----------------------------------------------------------------------------

    private final Sheet sheet;

    //~ Constructors -------------------------------------------------------------------------------

    /**
     * Creates a new <code>SimilarRests</code> object.
     *
     * @param sheet the sheet to process
     */
    public SimilarRests (Sheet sheet)
    {
        this.sheet = sheet;
    }

    //~ Methods ------------------------------------------------------------------------------------

    //---------//
    // process //
    //---------//
    /**
     * Process all the rests of the sheet.
     */
    public void process ()
    {
        final ByteProcessor noStaff = sheet.getPicture().getSource(Picture.SourceKey.NO_STAFF);
        final List<Candidate> candidates = new ArrayList<>();

        for (SystemInfo system : sheet.getSystems()) {
            for (Inter inter : system.getSig().inters(RestInter.class)) {
                final RestInter rest = (RestInter) inter;

                if (SHAPES.contains(rest.getShape()) && (rest.getGlyph() != null)
                        && (rest.getStaff() != null)) {
                    final Candidate candidate = new Candidate(rest);
                    candidate.cut = (noStaff != null) && isCut(
                            noStaff,
                            candidate.bounds,
                            candidate.interline);
                    candidates.add(candidate);
                }
            }
        }

        final double minLikeness = constants.minLikeness.getValue();
        final List<Candidate> models = selectModels(candidates);
        final List<Candidate> confirmed = new ArrayList<>();

        for (Candidate candidate : candidates) {
            final List<Double> likenesses = new ArrayList<>();
            boolean onStaff = false; // Does it look like a rest located on its staff?

            for (Candidate model : models) {
                if (candidate.isComparableWith(model)) {
                    final double likeness = likeness(
                            candidate.rest.getGlyph(),
                            model.rest.getGlyph(),
                            candidate.interline);
                    likenesses.add(likeness);
                    onStaff |= (likeness >= minLikeness) && model.isOnStaff();
                }
            }

            candidate.likeness = usualLikeness(likenesses, constants.minModels.getValue());

            if (onStaff && (candidate.likeness >= minLikeness)) {
                confirmed.add(candidate);
            }
        }

        // The end of a well-read sixteenth rest looks like an eighth rest
        confirmed.removeIf(c -> isPiece(c, candidates) || (c.cut && !c.isWellRead()));

        for (Candidate candidate : selectBest(confirmed)) {
            final RestInter rest = candidate.rest;

            if (rest.isVip() || logger.isDebugEnabled()) {
                logger.info(
                        "{} looks like the other ones, likeness:{}",
                        rest,
                        String.format("%.3f", candidate.likeness));
            }

            final AbstractChordInter chord = rest.getChord();

            if (chord != null) {
                chord.freeze(); // With its rest
            } else {
                rest.freeze();
            }
        }
    }

    //~ Static Methods -----------------------------------------------------------------------------

    //-----//
    // ink //
    //-----//
    /**
     * Report the ink pixels of a glyph, with respect to its centroid.
     *
     * @param glyph the provided glyph
     * @return the relative locations of its pixels
     */
    private static List<Point> ink (Glyph glyph)
    {
        final Point centroid = glyph.getCentroid();
        final int dx = glyph.getLeft() - centroid.x;
        final int dy = glyph.getTop() - centroid.y;
        final ByteProcessor buffer = glyph.getRunTable().getBuffer();
        final List<Point> points = new ArrayList<>();

        for (int y = 0; y < buffer.getHeight(); y++) {
            for (int x = 0; x < buffer.getWidth(); x++) {
                if (buffer.get(x, y) == 0) {
                    points.add(new Point(x + dx, y + dy));
                }
            }
        }

        return points;
    }

    //-------//
    // isCut //
    //-------//
    /**
     * Tell whether an item is cut from something longer, with the ink going on without any gap
     * right above or right below it.
     *
     * @param noStaff   the binary image without the staff lines
     * @param box       bounds of the item
     * @param interline the staff interline
     * @return true if so
     */
    static boolean isCut (ByteProcessor noStaff,
                          Rectangle box,
                          int interline)
    {
        final int height = Math.max(3, (int) Math.rint(interline * constants.cutHeight.getValue()));

        return isFilled(noStaff, new Rectangle(box.x, box.y - height, box.width, height))
                || isFilled(noStaff, new Rectangle(box.x, box.y + box.height, box.width, height));
    }

    //----------//
    // isFilled //
    //----------//
    /**
     * Tell whether there is some ink in (nearly) all the rows of an area.
     *
     * @param image the image
     * @param area  the area to check
     * @return true if so
     */
    private static boolean isFilled (ByteProcessor image,
                                     Rectangle area)
    {
        int rows = 0;

        for (int y = Math.max(0, area.y); y < Math.min(image.getHeight(), area.y
                + area.height); y++) {
            for (int x = Math.max(0, area.x); x < Math.min(image.getWidth(), area.x
                    + area.width); x++) {
                if (image.get(x, y) == 0) {
                    rows++;
                    break;
                }
            }
        }

        return rows >= (area.height * constants.minCutRatio.getValue());
    }

    //---------//
    // isPiece //
    //---------//
    /**
     * Tell whether a candidate is just a piece of a well-read rest of a shorter duration.
     *
     * @param candidate  the candidate to check
     * @param candidates all the candidates of the sheet
     * @return true if so
     */
    private static boolean isPiece (Candidate candidate,
                                    List<Candidate> candidates)
    {
        return candidates.stream().anyMatch(
                c -> c.isWellRead() && c.isShorterThan(candidate) && c.overlaps(candidate));
    }

    //----------//
    // likeness //
    //----------//
    /**
     * Tell how much two glyphs look like each other, once laid one over the other.
     * <p>
     * They are aligned on their centroid, then slightly shifted to get the best match.
     *
     * @param one       a glyph
     * @param two       another glyph
     * @param interline the staff interline
     * @return the part of their ink in common, from 0 to 1, or 0 for rather different sizes
     */
    static double likeness (Glyph one,
                            Glyph two,
                            int interline)
    {
        if ((Math.abs(one.getWidth() - two.getWidth()) > (interline * constants.maxDx.getValue()))
                || (Math.abs(one.getHeight() - two.getHeight()) > (interline
                        * constants.maxDy.getValue()))) {
            return 0;
        }

        final int maxShift = Math.max(
                1,
                (int) Math.rint(interline * constants.maxShift.getValue()));
        final List<Point> ink = ink(one);
        final ByteProcessor buffer = two.getRunTable().getBuffer();
        final Point centroid = two.getCentroid();
        final int dx = centroid.x - two.getLeft();
        final int dy = centroid.y - two.getTop();
        int best = 0;

        for (int yShift = dy - maxShift; yShift <= (dy + maxShift); yShift++) {
            for (int xShift = dx - maxShift; xShift <= (dx + maxShift); xShift++) {
                int common = 0;

                for (Point p : ink) {
                    final int x = p.x + xShift;
                    final int y = p.y + yShift;

                    if ((x >= 0) && (x < buffer.getWidth()) && (y >= 0) && (y < buffer.getHeight())
                            && (buffer.get(x, y) == 0)) {
                        common++;
                    }
                }

                best = Math.max(best, common);
            }
        }

        return (2.0 * best) / (one.getWeight() + two.getWeight());
    }

    //------------//
    // selectBest //
    //------------//
    /**
     * Among the confirmed candidates, keep only one for the same place.
     * <p>
     * The shortest duration is preferred, since a rest can be a piece of a shorter one.
     * Then come the best likeness, and the closest staff for a rest found by two systems.
     *
     * @param confirmed the candidates which look like the other ones
     * @return the candidates to keep
     */
    private static List<Candidate> selectBest (List<Candidate> confirmed)
    {
        final List<Candidate> sorted = new ArrayList<>(confirmed);
        sorted.sort(
                Comparator.comparing( (Candidate c) -> c.rest.getShape()).reversed() //
                        .thenComparing(c -> -c.likeness) //
                        .thenComparing(c -> Math.abs(c.rest.getPitch())));

        return withoutOverlap(sorted);
    }

    //--------------//
    // selectModels //
    //--------------//
    /**
     * Report the well-read rests, only one for the same place.
     *
     * @param candidates all the candidates of the sheet
     * @return the ones that can be used for comparison
     */
    private static List<Candidate> selectModels (List<Candidate> candidates)
    {
        final List<Candidate> sorted = new ArrayList<>(candidates);
        sorted.removeIf(c -> !c.isWellRead() || c.cut);
        sorted.sort(Comparator.comparing( (Candidate c) -> -c.rest.getGrade()));

        return withoutOverlap(sorted);
    }

    //---------------//
    // usualLikeness //
    //---------------//
    /**
     * Report the likeness reached with at least half of the models.
     *
     * @param likenesses the likeness with each of the models
     * @param minModels  minimum number of models
     * @return the likeness value, 0 when there are too few models
     */
    static double usualLikeness (Collection<Double> likenesses,
                                 int minModels)
    {
        if (likenesses.size() < minModels) {
            return 0;
        }

        final List<Double> sorted = new ArrayList<>(likenesses);
        Collections.sort(sorted);

        return sorted.get(sorted.size() / 2);
    }

    //----------------//
    // withoutOverlap //
    //----------------//
    private static List<Candidate> withoutOverlap (List<Candidate> sorted)
    {
        final List<Candidate> kept = new ArrayList<>();

        for (Candidate candidate : sorted) {
            if (kept.stream().noneMatch(candidate::overlaps)) {
                kept.add(candidate);
            }
        }

        return kept;
    }

    //~ Inner Classes ------------------------------------------------------------------------------

    //-----------//
    // Candidate //
    //-----------//
    /**
     * A rest, which may be a false one.
     */
    private static class Candidate
    {
        final RestInter rest;

        final Rectangle bounds;

        final int interline;

        /** Is it cut from something longer?. */
        boolean cut;

        /** Likeness with at least half of the well-read rests of the same shape. */
        double likeness;

        Candidate (RestInter rest)
        {
            this.rest = rest;
            bounds = rest.getGlyph().getBounds();
            interline = rest.getStaff().getSpecificInterline();
        }

        boolean isComparableWith (Candidate that)
        {
            return (rest.getShape() == that.rest.getShape()) && (interline == that.interline)
                    && !overlaps(that);
        }

        boolean isOnStaff ()
        {
            return Math.abs(rest.getPitch()) <= constants.maxPitch.getValue();
        }

        /** The order of rest shapes is by decreasing duration. */
        boolean isShorterThan (Candidate that)
        {
            return rest.getShape().compareTo(that.rest.getShape()) > 0;
        }

        boolean isWellRead ()
        {
            return rest.getGrade() >= Grades.minContextualGrade;
        }

        boolean overlaps (Candidate that)
        {
            return bounds.intersects(that.bounds);
        }
    }

    //-----------//
    // Constants //
    //-----------//
    private static class Constants
            extends ConstantSet
    {
        private final Constant.Integer minModels = new Constant.Integer(
                "rests",
                3,
                "Minimum number of other well-read rests of the same shape in the sheet");

        private final Constant.Double maxPitch = new Constant.Double(
                "PitchPosition",
                5.0,
                "Maximum absolute pitch position for a rest on its staff or next to it");

        private final Constant.Ratio minLikeness = new Constant.Ratio(
                0.78,
                "Minimum part of ink in common with at least half of these rests");

        private final Constant.Ratio cutHeight = new Constant.Ratio(
                0.4,
                "Height of ink above or below, for a piece of something longer, in interlines");

        private final Constant.Ratio minCutRatio = new Constant.Ratio(
                0.85,
                "Minimum part of this height which has some ink");

        private final Constant.Ratio maxShift = new Constant.Ratio(
                0.1,
                "Maximum shift to lay a rest over another one, in interlines");

        private final Constant.Ratio maxDx = new Constant.Ratio(
                0.25,
                "Maximum difference in width between similar rests, in interlines");

        private final Constant.Ratio maxDy = new Constant.Ratio(
                0.35,
                "Maximum difference in height between similar rests, in interlines");
    }
}
