//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                C l e f C h a n g e B u i l d e r                               //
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
package org.audiveris.omr.sheet.clef;

import org.audiveris.omr.constant.Constant;
import org.audiveris.omr.constant.ConstantSet;
import org.audiveris.omr.glyph.Glyph;
import org.audiveris.omr.glyph.GlyphFactory;
import org.audiveris.omr.glyph.Glyphs;
import org.audiveris.omr.glyph.Grades;
import org.audiveris.omr.glyph.Shape;
import static org.audiveris.omr.run.Orientation.VERTICAL;
import org.audiveris.omr.run.RunTableFactory;
import org.audiveris.omr.sheet.Picture;
import org.audiveris.omr.sheet.Scale;
import org.audiveris.omr.sheet.Scale.InterlineScale;
import org.audiveris.omr.sheet.Sheet;
import org.audiveris.omr.sheet.Staff;
import org.audiveris.omr.sheet.SystemInfo;
import org.audiveris.omr.sheet.symbol.FontImages;
import org.audiveris.omr.sig.inter.ClefInter;
import org.audiveris.omr.sig.inter.ClefKind;
import org.audiveris.omr.util.HorizontalSide;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import ij.process.Blitter;
import ij.process.ByteProcessor;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;

/**
 * Class <code>ClefChangeBuilder</code> looks for the clef changes, that is the clefs printed past
 * the header of a staff, <b>before</b> their ink can be read as something else.
 * <p>
 * The clef of a staff header is looked for on its own, and nothing else is searched in the header
 * area. A clef change had no such protection: the HEADS and STEMS steps took its round and
 * straight parts for heads and stems, and the SYMBOLS step could hardly do anything with the
 * remains. All the notes that follow a lost clef are read with the previous one, hence at wrong
 * pitches.
 * <p>
 * This class looks at the ink of each staff once staff lines are removed. A candidate is a group of
 * nearby glyphs which has the size and the vertical position of a treble or a bass clef.
 * It is accepted if it looks like the clef of a music font, as measured by the correlation of the
 * two images brought to the same size.
 * On 100 pages of piano music from 30 engravings, this correlation was above 0.6 for
 * nearly all the real clefs and below 0.55 for the chords, repeat signs or groups of notes which
 * have the size of a clef.
 * <p>
 * An accepted clef is frozen, exactly like a header clef, and the later steps leave its ink alone.
 * The clefs missed here can still be found by the SYMBOLS step and by {@link ResidualClefBuilder}.
 */
public class ClefChangeBuilder
{
    //~ Static fields/initializers -----------------------------------------------------------------

    private static final Constants constants = new Constants();

    private static final Logger logger = LoggerFactory.getLogger(ClefChangeBuilder.class);

    //~ Enumerations -------------------------------------------------------------------------------

    /**
     * The clefs looked for, with their limits in interline fractions and in pitch positions.
     */
    static enum Model
    {
        TREBLE(Shape.G_CLEF, Shape.G_CLEF_SMALL, 6.3, 20, 52, 1.6, 3.1, 4.5, 7.4, -0.6, 1.8),
        BASS(Shape.F_CLEF, Shape.F_CLEF_SMALL, 2.9, 26, 34, 1.85, 3.1, 2.0, 3.9, -2.4, -0.3);

        /** Shape at full size. */
        final Shape shape;

        /** Shape at small size. */
        final Shape smallShape;

        /** Minimum height for the full size. */
        final double minFullHeight;

        /** Width of the reduced image. */
        final int cols;

        /** Height of the reduced image. */
        final int rows;

        final double minWidth;

        final double maxWidth;

        final double minHeight;

        final double maxHeight;

        /** Limits of the pitch position of clef center. */
        final double minPitch;

        final double maxPitch;

        /** Reduced images, one per font, built on first use. */
        private List<double[]> images;

        Model (Shape shape,
               Shape smallShape,
               double minFullHeight,
               int cols,
               int rows,
               double minWidth,
               double maxWidth,
               double minHeight,
               double maxHeight,
               double minPitch,
               double maxPitch)
        {
            this.shape = shape;
            this.smallShape = smallShape;
            this.minFullHeight = minFullHeight;
            this.cols = cols;
            this.rows = rows;
            this.minWidth = minWidth;
            this.maxWidth = maxWidth;
            this.minHeight = minHeight;
            this.maxHeight = maxHeight;
            this.minPitch = minPitch;
            this.maxPitch = maxPitch;
        }

        /**
         * Report whether the provided size is suitable for this clef.
         *
         * @param width  width, in interline fraction
         * @param height height, in interline fraction
         * @return true if OK
         */
        boolean hasSize (double width,
                         double height)
        {
            return (width >= minWidth) && (width <= maxWidth) //
                    && (height >= minHeight) && (height <= maxHeight);
        }

        /**
         * Report the reduced images of this clef in the known fonts.
         *
         * @return the list of images
         */
        synchronized List<double[]> getImages ()
        {
            if (images == null) {
                images = FontImages.getImages(shape, cols, rows);
            }

            return images;
        }
    }

    //~ Instance fields ----------------------------------------------------------------------------

    /** The related sheet. */
    private final Sheet sheet;

    //~ Constructors -------------------------------------------------------------------------------

    /**
     * Creates a new <code>ClefChangeBuilder</code> object.
     *
     * @param sheet the sheet to process
     */
    public ClefChangeBuilder (Sheet sheet)
    {
        this.sheet = sheet;
    }

    //~ Methods ------------------------------------------------------------------------------------

    //---------//
    // process //
    //---------//
    /**
     * Look for clef changes in all staves of the sheet.
     */
    public void process ()
    {
        for (SystemInfo system : sheet.getSystems()) {
            for (Staff staff : system.getStaves()) {
                if (staff.isTablature() || staff.isOneLineStaff()) {
                    continue;
                }

                for (Candidate candidate : findCandidates(staff)) {
                    final ClefInter clef = createClef(candidate, staff);

                    if (clef != null) {
                        system.getSig().addVertex(clef);
                        clef.freeze();
                        logger.info("Staff#{} clef change {}", staff.getId(), clef);
                    }
                }
            }
        }
    }

    //------------//
    // createClef //
    //------------//
    /**
     * Create the clef interpretation for the provided candidate.
     *
     * @param candidate the accepted candidate
     * @param staff     the containing staff
     * @return the clef, or null if its position in staff is not suitable
     */
    private ClefInter createClef (Candidate candidate,
                                  Staff staff)
    {
        final Glyph glyph = sheet.getGlyphIndex().registerOriginal(
                (candidate.parts.size() == 1) ? candidate.parts.get(0)
                        : GlyphFactory.buildGlyph(candidate.parts));
        final Model model = candidate.model;
        final double height = glyph.getHeight() / (double) staff.getSpecificInterline();
        final Shape shape = (height >= model.minFullHeight) ? model.shape : model.smallShape;
        final ClefInter clef = ClefInter.createValid(
                glyph,
                shape,
                Grades.intrinsicRatio * candidate.grade,
                staff);

        // An F clef may lie on another line, but this is too rare to be trusted here
        if ((clef == null) || ((model == Model.BASS) && (clef.getKind() != ClefKind.BASS))) {
            logger.debug("Staff#{} no kind for clef {}", staff.getId(), clef);

            return null;
        }

        return clef;
    }

    //----------------//
    // findCandidates //
    //----------------//
    /**
     * Find the groups of glyphs that look like a clef past the header of the provided staff.
     *
     * @param staff the staff to process
     * @return the accepted candidates, with no overlap
     */
    List<Candidate> findCandidates (Staff staff)
    {
        final List<Candidate> found = new ArrayList<>();
        final int interline = staff.getSpecificInterline();
        final List<Glyph> glyphs = getGlyphs(staff);
        final int minMainWeight = InterlineScale.toPixels(interline, constants.minMainWeight);
        final int maxWidth = (int) Math.rint(interline * Model.TREBLE.maxWidth);
        final int maxHeight = (int) Math.rint(interline * Model.TREBLE.maxHeight);

        // Each glyph in turn is taken as the main part of a clef, with smaller parts around it
        glyphs.sort(Glyphs.byReverseWeight);

        for (int i = 0; i < glyphs.size(); i++) {
            final Glyph main = glyphs.get(i);

            if (main.getWeight() < minMainWeight) {
                break;
            }

            final List<Glyph> parts = new ArrayList<>();
            parts.add(main);

            for (Glyph glyph : glyphs.subList(i + 1, glyphs.size())) {
                final Rectangle box = main.getBounds().union(glyph.getBounds());

                if ((box.width <= maxWidth) && (box.height <= maxHeight)) {
                    parts.add(glyph);

                    if (parts.size() >= constants.maxPartCount.getValue()) {
                        break;
                    }
                }
            }

            final Candidate best = getBestCandidate(parts, staff);

            if ((best != null) && (best.grade >= constants.minGrade.getValue())) {
                found.add(best);
            }
        }

        // Keep the best ones
        found.sort( (c1,
                     c2) -> Double.compare(c2.grade, c1.grade));

        final List<Candidate> kept = new ArrayList<>();

        for (Candidate candidate : found) {
            if (kept.stream().noneMatch(k -> k.box.intersects(candidate.box))) {
                // Include the specks located within the clef
                for (Glyph glyph : glyphs) {
                    if (candidate.box.contains(glyph.getBounds()) //
                            && !candidate.parts.contains(glyph)) {
                        candidate.parts.add(glyph);
                    }
                }

                kept.add(candidate);
            }
        }

        return kept;
    }

    //------------------//
    // getBestCandidate //
    //------------------//
    /**
     * Report the best clef that can be made of the main part and any of the other parts.
     *
     * @param parts the parts, starting with the main one
     * @param staff the containing staff
     * @return the best candidate, or null if none has a suitable size and position
     */
    private Candidate getBestCandidate (List<Glyph> parts,
                                        Staff staff)
    {
        final double interline = staff.getSpecificInterline();
        final int others = parts.size() - 1;
        Candidate best = null;

        for (int mask = 0; mask < (1 << others); mask++) {
            final Rectangle box = parts.get(0).getBounds();

            for (int i = 0; i < others; i++) {
                if ((mask & (1 << i)) != 0) {
                    box.add(parts.get(i + 1).getBounds());
                }
            }

            for (Model model : Model.values()) {
                if (!model.hasSize(box.width / interline, box.height / interline)) {
                    continue;
                }

                final double pitch = staff.pitchPositionOf(
                        new java.awt.geom.Point2D.Double(box.getCenterX(), box.getCenterY()));

                if ((pitch < model.minPitch) || (pitch > model.maxPitch)) {
                    continue;
                }

                final List<Glyph> chosen = new ArrayList<>();
                chosen.add(parts.get(0));

                for (int i = 0; i < others; i++) {
                    if ((mask & (1 << i)) != 0) {
                        chosen.add(parts.get(i + 1));
                    }
                }

                final double grade = evaluate(chosen, box, model);

                if ((best == null) || (grade > best.grade)) {
                    best = new Candidate(model, chosen, box, grade);
                }
            }
        }

        return best;
    }

    //-----------//
    // getGlyphs //
    //-----------//
    /**
     * Report the glyphs, once staff lines are removed, that can be part of a clef.
     *
     * @param staff the staff to process
     * @return the glyphs found past the staff header
     */
    private List<Glyph> getGlyphs (Staff staff)
    {
        final int interline = staff.getSpecificInterline();
        final int left = staff.getHeaderStop() + 1;
        final int right = staff.getAbscissa(HorizontalSide.RIGHT);
        final List<Glyph> glyphs = new ArrayList<>();
        final ByteProcessor source = sheet.getPicture().getSource(Picture.SourceKey.NO_STAFF);

        if ((source == null) || ((right - left) < interline)) {
            return glyphs;
        }

        // Vertical limits, for the whole staff then at each abscissa
        final int yMargin = InterlineScale.toPixels(interline, constants.yMargin);
        int top = Integer.MAX_VALUE;
        int bottom = 0;

        for (int x = left; x <= right; x += interline) {
            top = Math.min(top, staff.getFirstLine().yAt(x) - yMargin);
            bottom = Math.max(bottom, staff.getLastLine().yAt(x) + yMargin);
        }

        final Rectangle area = new Rectangle(left, top, right - left + 1, bottom - top + 1)
                .intersection(new Rectangle(0, 0, source.getWidth(), source.getHeight()));

        if (area.isEmpty()) {
            return glyphs;
        }

        final ByteProcessor buffer = new ByteProcessor(area.width, area.height);
        buffer.copyBits(source, -area.x, -area.y, Blitter.COPY);

        final int minWeight = InterlineScale.toPixels(interline, constants.minPartWeight);
        final double maxWidth = interline * Model.TREBLE.maxWidth;
        final double maxHeight = interline * Model.TREBLE.maxHeight;

        for (Glyph glyph : GlyphFactory.buildGlyphs(
                new RunTableFactory(VERTICAL).createTable(buffer),
                area.getLocation())) {
            final Rectangle box = glyph.getBounds();

            if ((glyph.getWeight() < minWeight) || (box.width > maxWidth)
                    || (box.height > maxHeight)) {
                continue;
            }

            final int x = box.x + (box.width / 2);
            final int y = box.y + (box.height / 2);

            if ((y >= (staff.getFirstLine().yAt(x) - yMargin)) //
                    && (y <= (staff.getLastLine().yAt(x) + yMargin))) {
                glyphs.add(glyph);
            }
        }

        return glyphs;
    }

    //~ Static Methods -----------------------------------------------------------------------------

    //----------//
    // evaluate //
    //----------//
    /**
     * Report how much the provided glyphs, taken together, look like the provided clef.
     *
     * @param parts the glyphs
     * @param box   the bounds of all glyphs
     * @param model the clef to compare with
     * @return the best correlation with the fonts
     */
    static double evaluate (List<Glyph> parts,
                            Rectangle box,
                            Model model)
    {
        final int cols = model.cols;
        final int rows = model.rows;
        final double[] cells = new double[cols * rows];

        // Any pixel is shared among the cells it covers (and there can be more cells than pixels)
        final double dx = cols / (double) box.width;
        final double dy = rows / (double) box.height;

        for (Glyph part : parts) {
            final ByteProcessor buffer = part.getRunTable().getBuffer();
            final int x0 = part.getLeft() - box.x;
            final int y0 = part.getTop() - box.y;

            for (int y = 0; y < buffer.getHeight(); y++) {
                for (int x = 0; x < buffer.getWidth(); x++) {
                    if (buffer.get(x, y) != 0) {
                        continue; // Not a foreground pixel
                    }

                    final double left = (x0 + x) * dx;
                    final double top = (y0 + y) * dy;

                    for (int r = (int) top; (r < rows) && (r < (top + dy)); r++) {
                        final double h = Math.min(r + 1, top + dy) - Math.max(r, top);

                        for (int c = (int) left; (c < cols) && (c < (left + dx)); c++) {
                            final double w = Math.min(c + 1, left + dx) - Math.max(c, left);
                            cells[(r * cols) + c] += w * h;
                        }
                    }
                }
            }
        }

        final double[] image = FontImages.smooth(cells, cols, rows);
        double best = -1;

        for (double[] reference : model.getImages()) {
            best = Math.max(best, FontImages.correlate(image, reference));
        }

        return best;
    }

    //~ Inner Classes ------------------------------------------------------------------------------

    //-----------//
    // Candidate //
    //-----------//
    /**
     * A group of glyphs that may be a clef.
     */
    static class Candidate
    {
        final Model model;

        final List<Glyph> parts;

        final Rectangle box;

        final double grade;

        Candidate (Model model,
                   List<Glyph> parts,
                   Rectangle box,
                   double grade)
        {
            this.model = model;
            this.parts = parts;
            this.box = box;
            this.grade = grade;
        }
    }

    //-----------//
    // Constants //
    //-----------//
    private static class Constants
            extends ConstantSet
    {
        private final Constant.Ratio minGrade = new Constant.Ratio(
                0.6,
                "Minimum correlation between a clef change and the clef of a music font");

        private final Constant.Integer maxPartCount = new Constant.Integer(
                "Glyphs",
                8,
                "Maximum number of parts considered for a clef change");

        private final Scale.AreaFraction minPartWeight = new Scale.AreaFraction(
                0.01,
                "Minimum weight for a part of clef change");

        private final Scale.AreaFraction minMainWeight = new Scale.AreaFraction(
                0.7,
                "Minimum weight for the main part of a clef change");

        private final Scale.Fraction yMargin = new Scale.Fraction(
                2.0,
                "Vertical margin above and below staff when looking for a clef change");
    }
}
