//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                      F a l s e M a r k s                                       //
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
import org.audiveris.omr.glyph.Shape;
import org.audiveris.omr.sheet.Picture;
import org.audiveris.omr.sheet.Scale;
import org.audiveris.omr.sheet.Sheet;
import org.audiveris.omr.sheet.Staff;
import org.audiveris.omr.sheet.SystemInfo;
import org.audiveris.omr.sheet.grid.LineInfo;
import org.audiveris.omr.sheet.rhythm.TupletsBuilder;
import org.audiveris.omr.sig.inter.ArticulationInter;
import org.audiveris.omr.sig.inter.AugmentationDotInter;
import org.audiveris.omr.sig.inter.DynamicsInter;
import org.audiveris.omr.sig.inter.Inter;
import org.audiveris.omr.sig.inter.LedgerInter;
import org.audiveris.omr.sig.inter.TupletInter;
import org.audiveris.omr.sig.relation.ChordArticulationRelation;
import org.audiveris.omr.sig.relation.Relation;
import org.audiveris.omr.util.HorizontalSide;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import ij.process.ByteProcessor;

import java.awt.Point;
import java.awt.Rectangle;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Class <code>FalseMarks</code> discards the articulation marks, augmentation dots, dynamics and
 * tuplet signs which are just pieces of something else.
 * <p>
 * The classifier looks at a glyph alone, on a normalized size. It cannot see that:
 * <ul>
 * <li>a dot is the ball of a fingering digit (2, 3 or 5) whose thin stroke is broken, the point
 * of a letter or the period of a word,
 * <li>a tenuto line is a thicker portion of a staff line, a piece of a ledger, a dash after
 * "cresc.", or the bar between two alternate fingerings,
 * <li>a wedge is a digit 1, an angle is a digit 4,
 * <li>a <i>p</i> or a tuplet sign is a letter of a word that was missed by the text recognition,
 * <li>a dynamics sign is a pair of digits, one above the other.
 * </ul>
 * All this is clear when we look at the ink around the mark, in the binary image.
 * <p>
 * This must be done after the reduction of the LINKS step: the ink of a discarded mark is not
 * offered to another interpretation, which would be wrong as well.
 */
public class FalseMarks
{
    //~ Static fields/initializers -----------------------------------------------------------------

    private static final Constants constants = new Constants();

    private static final Logger logger = LoggerFactory.getLogger(FalseMarks.class);

    //~ Instance fields ----------------------------------------------------------------------------

    private final Sheet sheet;

    private final Scale scale;

    private final ByteProcessor binary;

    private final ByteProcessor noStaff;

    //~ Constructors -------------------------------------------------------------------------------

    /**
     * Creates a new <code>FalseMarks</code> object.
     *
     * @param sheet the sheet to process
     */
    public FalseMarks (Sheet sheet)
    {
        this.sheet = sheet;
        scale = sheet.getScale();
        binary = sheet.getPicture().getSource(Picture.SourceKey.BINARY);
        noStaff = sheet.getPicture().getSource(Picture.SourceKey.NO_STAFF);
    }

    //~ Methods ------------------------------------------------------------------------------------

    //---------//
    // process //
    //---------//
    /**
     * Process all the marks of the sheet.
     */
    public void process ()
    {
        if ((binary == null) || (noStaff == null)) {
            return;
        }

        // The dots, with their size when they are isolated
        final Map<ArticulationInter, Double> dots = new LinkedHashMap<>();

        for (SystemInfo system : sheet.getSystems()) {
            for (Inter inter : new ArrayList<>(system.getSig().vertexSet())) {
                if (inter.isManual() || inter.isRemoved()) {
                    continue;
                }

                final Rectangle box = inter.getBounds();
                final int il = interline(inter);

                if (inter instanceof DynamicsInter) {
                    final List<Blob> blobs = blobsAround(binary, box, 5 * il, il);

                    if (isInWord(box, blobs, inter.getShape(), il)) {
                        discard(inter, "letters of a word");
                    } else if (isDigitStack(box, blobs, il)) {
                        discard(inter, "digits");
                    }
                } else if (inter instanceof TupletInter tuplet) {
                    final List<Blob> blobs = blobsAround(binary, box, 5 * il, il);

                    if (isInWord(box, blobs, tuplet.getShape(), il)) {
                        logger.debug("False {}: letter of a word", tuplet);
                        TupletsBuilder.removeLetter(tuplet);
                    }
                } else if (inter instanceof AugmentationDotInter) {
                    final List<Blob> blobs = blobsAround(binary, box, 3 * il, 2 * il);

                    if (isInDigit(box, blobs, null, il) //
                            || isDigitPiece(blobs, constants.maxAugPieceGap.getValue(), il)) {
                        discard(inter, "piece of a digit");
                    }
                } else if (inter instanceof ArticulationInter mark) {
                    final String reason = check(mark);

                    if (reason != null) {
                        discard(mark, reason);
                    } else if (mark.getShape() == Shape.STACCATO) {
                        final int area = SpeckDots.blobArea(binary, box, il);
                        dots.put(mark, Math.sqrt(area) / il);
                    }
                }
            }
        }

        // The usual size, now that the pieces of digits are gone
        final double usual = SpeckDots.usualSize(
                dots.values().stream().filter(size -> size > 0).toList(),
                constants.minDotCount.getValue());

        for (Map.Entry<ArticulationInter, Double> entry : dots.entrySet()) {
            final ArticulationInter dot = entry.getKey();
            final double size = entry.getValue();

            if (dot.isRemoved()) {
                continue; // With the tuplet sign it was a piece of
            }

            if (size == 0) {
                if (SpeckDots.isPiece(sheet, dot.getBounds(), interline(dot), usual)) {
                    discard(dot, "piece of a larger sign");
                }
            } else if (size < (usual * constants.minDotRatio.getValue())) {
                discard(dot, "speck");
            }
        }
    }

    //-------//
    // check //
    //-------//
    /**
     * Check whether the provided mark (dot, line, wedge or angle) is a sign on its own.
     *
     * @param mark the mark to check
     * @return the reason why it is just a piece of something else, or null
     */
    private String check (ArticulationInter mark)
    {
        final int il = interline(mark);

        if (mark.getShape() == Shape.TENUTO) {
            return checkLine(mark, il);
        }

        if (mark.getShape() == Shape.STACCATO) {
            final Rectangle box = mark.getBounds();
            final List<Blob> blobs = blobsAround(binary, box, 3 * il, 2 * il);

            if (isDigitPiece(blobs, constants.maxPieceGap.getValue(), il) //
                    || isInDigit(box, blobs, chordBox(mark), il) //
                    || isBrokenDigit(blobs, il)) {
                return "piece of a digit";
            }

            if ((linkGap(mark) > constants.maxLinkGap.getValue()) && !isNextToHead(binary, box, il)
                    && isNextToSign(box, blobs, isAboveChord(mark), il)) {
                return "point of a text";
            }
        }

        if ((mark.getShape() == Shape.STACCATISSIMO) || (mark
                .getShape() == Shape.STACCATISSIMO_BELOW) || (mark.getShape() == Shape.MARCATO)
                || (mark.getShape() == Shape.MARCATO_BELOW)) {
            return checkWedge(mark, il);
        }

        return null;
    }

    //------------//
    // checkWedge //
    //------------//
    /**
     * Check whether the provided wedge or angle mark is a sign on its own.
     * <p>
     * Digits 1 and 4, or a digit together with a portion of staff line, look like these marks.
     *
     * @param mark the mark to check
     * @param il   interline value
     * @return the reason why it is no such mark, or null
     */
    private String checkWedge (ArticulationInter mark,
                               int il)
    {
        final Rectangle box = mark.getBounds();
        final List<Blob> blobs = blobsAround(binary, box, 2 * il, 2 * il);
        final Blob main = blobOf(blobs);

        if (main == null) {
            return null;
        }

        final double max = il * constants.maxMarkExcess.getValue();

        if (!main.cut() && (excess(main.box(), box) > max)) {
            return "piece of a larger sign";
        }

        for (Blob blob : blobs) {
            final Rectangle b = blob.box();

            if (!blob.cut() && (blob.inside() > 0) && isDigitSize(b, il) //
                    && (excess(b, box) <= max) && (excess(box, b) > max)) {
                return "digit and something else";
            }
        }

        if (!main.cut() && ((mark.getShape() == Shape.STACCATISSIMO) || (mark
                .getShape() == Shape.STACCATISSIMO_BELOW))
                && (solidity(binary, main.box()) < constants.minWedgeSolidity.getValue())) {
            return "no wedge";
        }

        return null;
    }

    //----------//
    // chordBox //
    //----------//
    /** Report the bounds of the chord a mark is linked to, or null. */
    private static Rectangle chordBox (ArticulationInter mark)
    {
        for (Relation rel : mark.getSig().getRelations(mark, ChordArticulationRelation.class)) {
            return mark.getSig().getOppositeInter(mark, rel).getBounds();
        }

        return null;
    }

    //-----------//
    // checkLine //
    //-----------//
    /**
     * Check whether the provided tenuto mark is a line on its own, close to its chord.
     *
     * @param mark the tenuto mark
     * @param il   interline value
     * @return the reason why it is no tenuto, or null
     */
    private String checkLine (ArticulationInter mark,
                              int il)
    {
        final Rectangle box = mark.getBounds();

        if (isOnLedger(mark, il)) {
            return "ledger";
        }

        final List<Blob> blobs = blobsAround(binary, box, 2 * il, 2 * il);
        final Blob line = blobOf(blobs);

        if ((line == null) || line.cut() || !isLine(line.box(), il)) {
            // Tenuto touching a staff line, or just a portion of the staff line?
            final Blob alone = blobOf(blobsAround(noStaff, box, 2 * il, 2 * il));

            if ((alone == null) || alone.cut() || !isLine(alone.box(), il)) {
                return "piece of a larger sign";
            }

            if (isOnStaffLine(mark, il)) {
                return "piece of a staff line";
            }

            return null;
        }

        return checkLoneLine(
                line.box(),
                blobs,
                linkGap(mark) > constants.maxLinkGap.getValue(),
                il);
    }

    //---------//
    // discard //
    //---------//
    private void discard (Inter inter,
                          String reason)
    {
        if (inter.isVip() || logger.isDebugEnabled()) {
            logger.info("False {} {}: {}", inter, inter.getBounds(), reason);
        }

        inter.remove();
    }

    //---------//
    // isFalse //
    //---------//
    /**
     * Report whether the provided mark is clearly a piece of something else, whatever its grade.
     * <p>
     * This is needed as soon as marks compete for the same chord: the ball of a fingering digit may
     * have a better grade than the true staccato dot printed between the digit and the chord.
     *
     * @param mark the mark to check, already linked to its chord
     * @return true if so
     */
    public boolean isFalse (ArticulationInter mark)
    {
        if ((binary == null) || (noStaff == null)) {
            return false;
        }

        final String reason = check(mark);

        if (reason != null) {
            logger.debug("Weak {} {}: {}", mark, mark.getBounds(), reason);
        }

        return reason != null;
    }

    //-----------//
    // interline //
    //-----------//
    private int interline (Inter inter)
    {
        final Staff staff = inter.getStaff();

        return (staff != null) ? staff.getSpecificInterline() : scale.getInterline();
    }

    //--------------//
    // isAboveChord //
    //--------------//
    /** Report whether the mark is above its chord. */
    private static boolean isAboveChord (ArticulationInter mark)
    {
        for (Relation rel : mark.getSig().getRelations(mark, ChordArticulationRelation.class)) {
            return mark.getCenter().y < mark.getSig().getOppositeInter(mark, rel).getCenter().y;
        }

        return false;
    }

    //--------------//
    // isNextToHead //
    //--------------//
    /**
     * Report whether there is a black head right above or below the dot.
     * <p>
     * The head may belong to another chord than the one the dot is linked to, when the heads of a
     * chord are dispatched between two voices, and it may not even have been recognized as a head.
     * Hence, this test is based on ink only: the core of a head is wider than a digit and higher
     * than a beam.
     *
     * @param image the binary image
     * @param box   bounds of the dot
     * @param il    interline value
     * @return true if so
     */
    static boolean isNextToHead (ByteProcessor image,
                                 Rectangle box,
                                 int il)
    {
        final int width = (int) Math.rint(il * constants.headCoreWidth.getValue());
        final int height = (int) Math.rint(il * constants.headCoreHeight.getValue());
        final int maxGap = (int) Math.rint(il * constants.maxHeadGap.getValue());
        final int x = (int) Math.rint(box.getCenterX() - (width / 2.0));

        for (int gap = 1; gap <= maxGap; gap++) {
            if (isFilled(image, new Rectangle(x, box.y - gap - height, width, height)) //
                    || isFilled(image, new Rectangle(x, box.y + box.height + gap, width, height))) {
                return true;
            }
        }

        return false;
    }

    //----------//
    // isFilled //
    //----------//
    /** Report whether a rectangle is (nearly) full of ink. */
    private static boolean isFilled (ByteProcessor image,
                                     Rectangle rect)
    {
        if (!new Rectangle(0, 0, image.getWidth(), image.getHeight()).contains(rect)) {
            return false;
        }

        int ink = 0;

        for (int y = rect.y; y < (rect.y + rect.height); y++) {
            for (int x = rect.x; x < (rect.x + rect.width); x++) {
                if (image.get(x, y) == 0) {
                    ink++;
                }
            }
        }

        return ink >= (rect.width * rect.height * constants.minHeadInk.getValue());
    }

    //------------//
    // isOnLedger //
    //------------//
    private static boolean isOnLedger (Inter inter,
                                       int il)
    {
        final Rectangle box = inter.getBounds();

        for (Inter ledger : inter.getSig().inters(LedgerInter.class)) {
            final Rectangle b = ledger.getBounds();

            if ((xOverlap(box, b) > (box.width / 2)) && (Math.abs(
                    b.getCenterY() - box.getCenterY()) <= (il * constants.maxLineShift
                            .getValue()))) {
                return true;
            }
        }

        return false;
    }

    //---------------//
    // isOnStaffLine //
    //---------------//
    private boolean isOnStaffLine (Inter inter,
                                   int il)
    {
        final Rectangle box = inter.getBounds();
        final Point center = new Point(box.x + (box.width / 2), box.y + (box.height / 2));

        for (Staff staff : sheet.getStaffManager().getStaves()) {
            if ((center.x < staff.getAbscissa(HorizontalSide.LEFT))
                    || (center.x > staff.getAbscissa(
                            HorizontalSide.RIGHT))) {
                continue;
            }

            for (LineInfo line : staff.getLines()) {
                if (Math.abs(line.yAt((double) center.x) - box.getCenterY()) <= (il
                        * constants.maxLineShift.getValue())) {
                    return true;
                }
            }
        }

        return false;
    }

    //---------//
    // linkGap //
    //---------//
    /** Report the vertical gap between the mark and its chord, in interlines. */
    private static double linkGap (ArticulationInter mark)
    {
        for (Relation rel : mark.getSig().getRelations(mark, ChordArticulationRelation.class)) {
            return ((ChordArticulationRelation) rel).getDy();
        }

        return 0;
    }

    //~ Static Methods -----------------------------------------------------------------------------

    //--------//
    // blobOf //
    //--------//
    /**
     * Report the blob a mark is made of.
     *
     * @param blobs the blobs around the mark
     * @return the blob with most ink inside the mark bounds, or null
     */
    static Blob blobOf (List<Blob> blobs)
    {
        Blob best = null;

        for (Blob blob : blobs) {
            if ((blob.inside() > 0) && ((best == null) || (blob.inside() > best.inside()))) {
                best = blob;
            }
        }

        return best;
    }

    //-------------//
    // blobsAround //
    //-------------//
    /**
     * Retrieve the blobs of ink around the provided location.
     *
     * @param image  the image, where 0 is ink
     * @param box    the location
     * @param dx     horizontal margin around the location
     * @param dy     vertical margin around the location
     * @return the blobs found
     */
    static List<Blob> blobsAround (ByteProcessor image,
                                   Rectangle box,
                                   int dx,
                                   int dy)
    {
        final Rectangle window = new Rectangle(box);
        window.grow(dx, dy);

        final Rectangle area = window.intersection(
                new Rectangle(0, 0, image.getWidth(), image.getHeight()));
        final List<Blob> blobs = new ArrayList<>();

        if (area.isEmpty()) {
            return blobs;
        }

        final boolean[] seen = new boolean[area.width * area.height];
        final Deque<Point> todo = new ArrayDeque<>();

        for (int i = 0; i < seen.length; i++) {
            final int x0 = i % area.width;
            final int y0 = i / area.width;

            if (seen[i] || (image.get(area.x + x0, area.y + y0) != 0)) {
                continue;
            }

            seen[i] = true;
            todo.add(new Point(x0, y0));

            int left = x0;
            int right = x0;
            int top = y0;
            int bottom = y0;
            int inside = 0;
            int ink = 0;

            while (!todo.isEmpty()) {
                final Point p = todo.remove();
                ink++;
                left = Math.min(left, p.x);
                right = Math.max(right, p.x);
                top = Math.min(top, p.y);
                bottom = Math.max(bottom, p.y);

                if (box.contains(area.x + p.x, area.y + p.y)) {
                    inside++;
                }

                for (int y = Math.max(0, p.y - 1); y <= Math.min(area.height - 1, p.y + 1); y++) {
                    for (int x = Math.max(0, p.x - 1); x <= Math.min(
                            area.width - 1,
                            p.x + 1); x++) {
                        final int j = (y * area.width) + x;

                        if (!seen[j] && (image.get(area.x + x, area.y + y) == 0)) {
                            seen[j] = true;
                            todo.add(new Point(x, y));
                        }
                    }
                }
            }

            // Does it go on beyond the window?
            final boolean cut = ((left == 0) && (area.x > 0)) || ((top == 0) && (area.y > 0))
                    || ((right == (area.width - 1)) && ((area.x + area.width) < image.getWidth()))
                    || ((bottom == (area.height - 1)) && ((area.y + area.height) < image
                            .getHeight()));

            blobs.add(
                    new Blob(
                            new Rectangle(
                                    area.x + left,
                                    area.y + top,
                                    right - left + 1,
                                    bottom - top + 1),
                            inside,
                            ink,
                            cut));
        }

        return blobs;
    }

    //---------------//
    // checkLoneLine //
    //---------------//
    /**
     * Check the surroundings of an isolated short horizontal line.
     *
     * @param line  bounds of the line
     * @param blobs the blobs around
     * @param isFar true if the line is far from its chord
     * @param il    interline value
     * @return the reason why it is no tenuto, or null
     */
    static String checkLoneLine (Rectangle line,
                                 List<Blob> blobs,
                                 boolean isFar,
                                 int il)
    {
        if (line.width < (il * constants.minTenutoWidth.getValue())) {
            return "short dash";
        }

        boolean digitAbove = false;
        boolean digitBelow = false;
        boolean alone = true;

        for (Blob blob : blobs) {
            final Rectangle b = blob.box();

            if (b.equals(line) || (xOverlap(line, b) <= 0)) {
                continue;
            }

            final int gap = yGap(line, b);

            if (gap > (il * constants.maxNeighborGap.getValue())) {
                continue;
            }

            alone = false;

            if (blob.cut()) {
                continue;
            }

            if (isLine(b, il) && (Math.abs(b.width - line.width) <= (il / 2))) {
                return "one of several dashes";
            }

            if (isDigitSize(b, il) && (gap <= (il * constants.maxFractionGap.getValue()))) {
                if (b.y < line.y) {
                    digitAbove = true;
                } else {
                    digitBelow = true;
                }
            }
        }

        if (digitAbove && digitBelow) {
            return "bar between two digits";
        }

        return (isFar && alone) ? "dash far from any note" : null;
    }

    //-------------//
    // isDigitSize //
    //-------------//
    private static boolean isDigitSize (Rectangle box,
                                        int il)
    {
        return (box.height >= (il * constants.minDigitHeight.getValue())) && (box.height <= (il
                * constants.maxDigitHeight.getValue())) && (box.width <= (il
                        * constants.maxDigitWidth.getValue()));
    }

    //--------//
    // excess //
    //--------//
    /** Report by how much a box extends beyond another one, on the worst side. */
    private static int excess (Rectangle box,
                               Rectangle other)
    {
        return Math.max(
                Math.max(other.x - box.x, (box.x + box.width) - other.x - other.width),
                Math.max(other.y - box.y, (box.y + box.height) - other.y - other.height));
    }

    //-----------//
    // isInDigit //
    //-----------//
    /**
     * Tell whether a dot is a whole digit, or a portion of a digit with no break between them.
     * <p>
     * A true dot may touch a digit, but it is then centered on it, above or below, and both
     * together are higher than a digit.
     *
     * @param box   bounds of the dot
     * @param blobs the blobs around the dot
     * @param chord bounds of the chord of the dot, or null
     * @param il    interline value
     * @return true if so
     */
    static boolean isInDigit (Rectangle box,
                              List<Blob> blobs,
                              Rectangle chord,
                              int il)
    {
        final Blob blob = blobOf(blobs);

        if ((blob == null) || blob.cut() || !isDigitSize(blob.box(), il)) {
            return false;
        }

        final Rectangle b = blob.box();

        if ((b.height > (il * constants.maxFullDigitHeight.getValue())) //
                || ((chord != null) && chord.intersects(b))) {
            return false;
        }

        final boolean high = b.height >= (il * constants.maxDotHeight.getValue());

        if (blob.inside() >= (blob.ink() * constants.maxBallCover.getValue())) {
            return high;
        }

        if (high && (b.height <= (il * constants.maxLoneDigitHeight.getValue()))) {
            return true;
        }

        return Math.abs(b.getCenterX() - box.getCenterX()) >= (b.width * constants.minBallShift
                .getValue());
    }

    //---------------//
    // isBrokenDigit //
    //---------------//
    /**
     * Tell whether a dot is one of the pieces of a digit broken by a poor printing.
     * <p>
     * No piece needs to look like a digit, but the pieces next to each other, once put together,
     * have the size of a digit.
     *
     * @param blobs the blobs around the dot
     * @param il    interline value
     * @return true if so
     */
    static boolean isBrokenDigit (List<Blob> blobs,
                                  int il)
    {
        final Blob dot = blobOf(blobs);

        if ((dot == null) || dot.cut()) {
            return false;
        }

        final List<Blob> others = new ArrayList<>();

        for (Blob blob : blobs) {
            final Rectangle b = blob.box();

            if ((blob != dot) && !blob.cut() //
                    && (b.height <= (il * constants.maxFullDigitHeight.getValue()))
                    && (b.width <= (il * constants.maxDigitWidth.getValue()))
                    && (blob.ink() >= (il * il * constants.minPieceInk.getValue()))) {
                others.add(blob);
            }
        }

        final double maxGap = il * constants.maxCrackGap.getValue();
        Rectangle digit = dot.box();
        int ink = dot.ink();
        boolean found;

        do {
            found = false;

            for (Blob blob : others) {
                if ((-xOverlap(digit, blob.box()) <= maxGap) //
                        && (-yOverlap(digit, blob.box()) <= maxGap)) {
                    digit = digit.union(blob.box());
                    ink += blob.ink();
                    others.remove(blob);
                    found = true;

                    break;
                }
            }
        } while (found);

        return (dot.ink() < (ink * constants.maxPieceInk.getValue())) //
                && (digit.height >= (il * constants.minBrokenHeight.getValue()))
                && (digit.height <= (il * constants.maxBrokenHeight.getValue()))
                && (digit.width >= (il * constants.minBrokenWidth.getValue()))
                && (digit.width <= (il * constants.maxBrokenWidth.getValue()));
    }

    //--------------//
    // isDigitPiece //
    //--------------//
    /**
     * Tell whether a dot is the ball of a digit (2, 3, 5) whose thin stroke is broken.
     * <p>
     * The rest of the digit is then right next to the ball, on the same height, and both together
     * have the size of a digit.
     *
     * @param blobs  the blobs around the dot
     * @param maxGap maximum gap between the ball and the rest of the digit, in interlines
     * @param il     interline value
     * @return true if so
     */
    static boolean isDigitPiece (List<Blob> blobs,
                                 double maxGap,
                                 int il)
    {
        final Blob dot = blobOf(blobs);

        if ((dot == null) || dot.cut() || (Math.max(dot.box().width, dot.box().height) >= il)) {
            return false;
        }

        final Rectangle d = dot.box();

        for (Blob blob : blobs) {
            final Rectangle b = blob.box();

            if ((blob != dot) && !blob.cut() && isDigitSize(b, il) //
                    && (-xOverlap(d, b) <= (il * maxGap))
                    && (yOverlap(d, b) >= (d.height / 2)) //
                    && (d.union(b).height <= (il * constants.maxDigitHeight.getValue()))
                    && !isBesideDigit(d, b)) {
                return true;
            }
        }

        return false;
    }

    //---------------//
    // isBesideDigit //
    //---------------//
    /**
     * Tell whether a dot is on the right side of a digit, at its mid-height.
     * <p>
     * There, it is neither the point after a digit nor the ball of a digit.
     *
     * @param dot   bounds of the dot
     * @param digit bounds of the digit
     * @return true if so
     */
    private static boolean isBesideDigit (Rectangle dot,
                                          Rectangle digit)
    {
        return (dot.x >= (digit.x + digit.width)) //
                && (Math.abs(dot.getCenterY() - digit.getCenterY()) <= (digit.height / 10.0));
    }

    //--------------//
    // isDigitStack //
    //--------------//
    /**
     * Tell whether a dynamics sign is made of two fingering digits, one above the other.
     *
     * @param box   bounds of the sign
     * @param blobs the blobs around
     * @param il    interline value
     * @return true if so
     */
    static boolean isDigitStack (Rectangle box,
                                 List<Blob> blobs,
                                 int il)
    {
        final List<Rectangle> letters = new ArrayList<>();

        for (Blob blob : blobs) {
            if (isLetter(blob, il) && isPartOf(blob, box)) {
                letters.add(blob.box());
            }
        }

        if (letters.size() != 2) {
            return false;
        }

        final Rectangle a = letters.get(0);
        final Rectangle b = letters.get(1);

        // A higher blob is likely to be a piece of f, a smaller one is a piece of anything
        for (Rectangle digit : letters) {
            if (!isDigitSize(digit, il) //
                    || (digit.height < (il * constants.minFullDigitHeight.getValue()))
                    || (digit.height > (il * constants.maxFullDigitHeight.getValue()))) {
                return false;
            }
        }

        return (yOverlap(a, b) <= 0) && (xOverlap(a, b) >= (Math.min(a.width, b.width) / 2));
    }

    //----------//
    // isInWord //
    //----------//
    /**
     * Tell whether a dynamics or tuplet sign is made of letters of a longer word.
     * <p>
     * The letters of a word are close to each other, while a dynamics sign stands alone, or
     * at some distance of a word ("p dolce").
     * No letter of a word is as high as the f of a dynamics sign.
     *
     * @param box   bounds of the sign
     * @param blobs the blobs around
     * @param shape the sign shape
     * @param il    interline value
     * @return true if so
     */
    static boolean isInWord (Rectangle box,
                             List<Blob> blobs,
                             Shape shape,
                             int il)
    {
        final List<Rectangle> neighbors = new ArrayList<>();
        int inside = 0;

        for (Blob blob : blobs) {
            if (isPartOf(blob, box)) {
                if (!blob.cut() //
                        && (blob.box().height > (il * constants.maxLetterHeight.getValue()))) {
                    return false; // This is the letter f of a dynamics sign
                }

                if (isLetter(blob, il)) {
                    inside++;
                }
            } else if (isLetter(blob, il)) {
                neighbors.add(blob.box());
            }
        }

        final List<Integer> before = letterGaps(box, neighbors, -1, il);
        final List<Integer> after = letterGaps(box, neighbors, 1, il);
        final int outside = before.size() + after.size();

        // A single neighbor could belong to a sign which was only partly recognized: mf, sf...
        if ((outside < 2) && ((outside < 1) || ((outside + inside) < 4))) {
            return false;
        }

        // A sign, then a word?
        if (before.isEmpty() && (after.size() >= 2) //
                && (((shape == Shape.DYNAMICS_P) && (inside == 1))
                        || ((shape == Shape.DYNAMICS_MP) && (inside == 2)))) {
            final List<Integer> next = new ArrayList<>(after.subList(1, after.size()));
            Collections.sort(next);

            final int usual = Math.max(0, next.get(next.size() / 2));
            final int first = after.get(0);

            return (first < (il * constants.minWordGap.getValue())) //
                    || ((first - usual) < (il * constants.minWordGapGain.getValue()));
        }

        return true;
    }

    //----------//
    // isPartOf //
    //----------//
    /** Report whether a blob belongs to the sign with these bounds, rather than touching them. */
    private static boolean isPartOf (Blob blob,
                                     Rectangle box)
    {
        final double x = blob.box().getCenterX();

        return (blob.inside() > 0) && (x >= box.x) && (x <= (box.x + box.width));
    }

    //------------//
    // letterGaps //
    //------------//
    /**
     * Follow the letters next to a sign, as long as they are close to each other.
     *
     * @param box     bounds of the sign
     * @param letters bounds of the letters around
     * @param dir     -1 for the letters before the sign, 1 for the ones after it
     * @param il      interline value
     * @return the gap before each letter found, negative when two letters overlap
     */
    private static List<Integer> letterGaps (Rectangle box,
                                             List<Rectangle> letters,
                                             int dir,
                                             int il)
    {
        final List<Integer> gaps = new ArrayList<>();
        Rectangle last = box;

        while (last != null) {
            Rectangle next = null;
            double nextShift = 0;

            for (Rectangle letter : letters) {
                final double shift = dir * (letter.getCenterX() - last.getCenterX());

                if ((shift > 0) && ((next == null) || (shift < nextShift)) //
                        && (-xOverlap(last, letter) <= (il * constants.maxLetterGap.getValue()))
                        && (yOverlap(last, letter) >= (Math.min(last.height, letter.height) / 2))) {
                    next = letter;
                    nextShift = shift;
                }
            }

            if (next != null) {
                gaps.add(-xOverlap(last, next));
            }

            last = next;
        }

        return gaps;
    }

    //----------//
    // isLetter //
    //----------//
    private static boolean isLetter (Blob blob,
                                     int il)
    {
        final Rectangle box = blob.box();

        return !blob.cut() //
                && (box.height >= (il * constants.minLetterHeight.getValue()))
                && (box.height <= (il * constants.maxLetterHeight.getValue()));
    }

    //--------//
    // isLine //
    //--------//
    private static boolean isLine (Rectangle box,
                                   int il)
    {
        return (box.width <= (il * constants.maxTenutoWidth.getValue())) && (box.height <= (il
                * constants.maxTenutoHeight.getValue())) && (box.width >= (2 * box.height));
    }

    //--------------//
    // isNextToSign //
    //--------------//
    /**
     * Tell whether a dot is right next to a letter, a digit or any other sign of limited size.
     * <p>
     * A digit printed over a dot, which is itself over its chord, says nothing about the dot.
     *
     * @param box        bounds of the dot
     * @param blobs      the blobs around
     * @param aboveChord true if the dot is above its chord
     * @param il         interline value
     * @return true if so
     */
    static boolean isNextToSign (Rectangle box,
                                 List<Blob> blobs,
                                 boolean aboveChord,
                                 int il)
    {
        final int margin = (int) Math.rint(il * constants.maxTextGap.getValue());

        for (Blob blob : blobs) {
            final Rectangle b = blob.box();

            if (aboveChord && ((b.y + b.height) <= box.y) && isDigitSize(b, il)
                    && (box.getCenterX() > b.x) && (box.getCenterX() < (b.x + b.width))) {
                continue;
            }

            if ((blob.inside() == 0) && !blob.cut() //
                    && (b.height >= (il * constants.minLetterHeight.getValue()))
                    && (-xOverlap(box, b) <= margin) && (yGap(box, b) <= margin)) {
                return true;
            }
        }

        return false;
    }

    //----------//
    // solidity //
    //----------//
    /**
     * Report the ratio between the ink found in a box and the area of its convex hull.
     *
     * @param image the image, where 0 is ink
     * @param box   the location
     * @return the ratio, 1 for a convex sign
     */
    static double solidity (ByteProcessor image,
                            Rectangle box)
    {
        // Upper and lower chains of the hull, built column by column
        final List<Point> tops = new ArrayList<>();
        final List<Point> bottoms = new ArrayList<>();
        int ink = 0;

        for (int x = box.x; x < (box.x + box.width); x++) {
            int top = -1;
            int bottom = -1;

            for (int y = box.y; y < (box.y + box.height); y++) {
                if (image.get(x, y) == 0) {
                    ink++;
                    bottom = y + 1;

                    if (top == -1) {
                        top = y;
                    }
                }
            }

            if (top != -1) {
                for (int side = 0; side <= 1; side++) {
                    addToChain(tops, new Point(x + side, top), -1);
                    addToChain(bottoms, new Point(x + side, bottom), 1);
                }
            }
        }

        final double hull = chainArea(bottoms) - chainArea(tops);

        return (hull > 0) ? (ink / hull) : 0;
    }

    /** Add a point to a convex chain, dir being -1 for the top one and 1 for the bottom one. */
    private static void addToChain (List<Point> chain,
                                    Point p,
                                    int dir)
    {
        while (!chain.isEmpty()) {
            final Point b = chain.get(chain.size() - 1);

            if (b.x == p.x) {
                if ((dir * (p.y - b.y)) <= 0) {
                    return;
                }
            } else {
                if (chain.size() < 2) {
                    break;
                }

                final Point a = chain.get(chain.size() - 2);

                if ((dir * (((b.x - a.x) * (p.y - a.y)) - ((b.y - a.y) * (p.x - a.x)))) < 0) {
                    break;
                }
            }

            chain.remove(chain.size() - 1);
        }

        chain.add(p);
    }

    /** Report the area between a chain and the x axis. */
    private static double chainArea (List<Point> chain)
    {
        double area = 0;

        for (int i = 1; i < chain.size(); i++) {
            final Point a = chain.get(i - 1);
            final Point b = chain.get(i);
            area += ((b.x - a.x) * (a.y + b.y)) / 2.0;
        }

        return area;
    }

    //----------//
    // xOverlap //
    //----------//
    /** Report the common width of two boxes, or if negative the gap between them. */
    private static int xOverlap (Rectangle a,
                                 Rectangle b)
    {
        return Math.min(a.x + a.width, b.x + b.width) - Math.max(a.x, b.x);
    }

    //------//
    // yGap //
    //------//
    private static int yGap (Rectangle a,
                             Rectangle b)
    {
        return Math.max(0, -yOverlap(a, b));
    }

    //----------//
    // yOverlap //
    //----------//
    /** Report the common height of two boxes, or if negative the gap between them. */
    private static int yOverlap (Rectangle a,
                                 Rectangle b)
    {
        return Math.min(a.y + a.height, b.y + b.height) - Math.max(a.y, b.y);
    }

    //~ Inner Classes ------------------------------------------------------------------------------

    //------//
    // Blob //
    //------//
    /**
     * A connected set of ink pixels.
     *
     * @param box    its bounds
     * @param inside number of pixels inside the location looked at
     * @param ink    total number of pixels
     * @param cut    true if the ink goes on beyond the area looked at
     */
    static record Blob (Rectangle box, int inside, int ink, boolean cut)
    {
    }

    //-----------//
    // Constants //
    //-----------//
    private static class Constants
            extends ConstantSet
    {
        private final Constant.Ratio maxLinkGap = new Constant.Ratio(
                1.6,
                "Vertical gap beyond which a mark is far from its chord, in interlines");

        private final Constant.Integer minDotCount = new Constant.Integer(
                "dots",
                5,
                "Minimum number of dots needed to know their usual size");

        private final Constant.Ratio minDotRatio = new Constant.Ratio(
                0.55,
                "Minimum size of a staccato dot, vs the usual dot size in the page");

        private final Constant.Ratio maxAugPieceGap = new Constant.Ratio(
                0.1,
                "Maximum gap between a digit and its ball, taken for an augmentation dot");

        private final Constant.Ratio maxPieceGap = new Constant.Ratio(
                0.25,
                "Maximum gap between the ball of a digit and the rest of it, in interlines");

        private final Constant.Ratio minDigitHeight = new Constant.Ratio(
                0.6,
                "Minimum height of a digit, perhaps broken, in interlines");

        private final Constant.Ratio maxDigitHeight = new Constant.Ratio(
                1.8,
                "Maximum height of a digit, in interlines");

        private final Constant.Ratio maxDigitWidth = new Constant.Ratio(
                1.5,
                "Maximum width of a digit, in interlines");

        private final Constant.Ratio minLetterHeight = new Constant.Ratio(
                0.6,
                "Minimum height of a letter, in interlines");

        private final Constant.Ratio maxLetterHeight = new Constant.Ratio(
                2.2,
                "Maximum height of a letter, in interlines");

        private final Constant.Ratio maxLetterGap = new Constant.Ratio(
                0.45,
                "Maximum gap between two letters of a word, in interlines");

        private final Constant.Ratio minWordGap = new Constant.Ratio(
                0.25,
                "Minimum gap between a dynamics sign and a word, in interlines");

        private final Constant.Ratio minWordGapGain = new Constant.Ratio(
                0.15,
                "Minimum difference between this gap and the ones in the word, in interlines");

        private final Constant.Ratio minFullDigitHeight = new Constant.Ratio(
                0.8,
                "Minimum height of a whole digit, in interlines");

        private final Constant.Ratio maxFullDigitHeight = new Constant.Ratio(
                1.6,
                "Maximum height of a whole digit, in interlines");

        private final Constant.Ratio maxBallCover = new Constant.Ratio(
                0.7,
                "Maximum part of a digit taken for a dot");

        private final Constant.Ratio maxLoneDigitHeight = new Constant.Ratio(
                1.3,
                "Height, in interlines, above which a digit is perhaps joined with a dot");

        private final Constant.Ratio maxDotHeight = new Constant.Ratio(
                0.95,
                "Height, in interlines, from which a sign cannot be a dot");

        private final Constant.Ratio maxCrackGap = new Constant.Ratio(
                0.15,
                "Maximum gap between two pieces of a broken digit, in interlines");

        private final Constant.Ratio minPieceInk = new Constant.Ratio(
                0.02,
                "Minimum ink of a piece of a broken digit, in square interlines");

        private final Constant.Ratio maxPieceInk = new Constant.Ratio(
                0.6,
                "Maximum part of the ink of a broken digit found in one piece");

        private final Constant.Ratio minBrokenHeight = new Constant.Ratio(
                0.9,
                "Minimum height of a broken digit, in interlines");

        private final Constant.Ratio maxBrokenHeight = new Constant.Ratio(
                1.5,
                "Maximum height of a broken digit, in interlines");

        private final Constant.Ratio minBrokenWidth = new Constant.Ratio(
                0.5,
                "Minimum width of a broken digit, in interlines");

        private final Constant.Ratio maxBrokenWidth = new Constant.Ratio(
                1.3,
                "Maximum width of a broken digit, in interlines");

        private final Constant.Ratio minBallShift = new Constant.Ratio(
                0.12,
                "Minimum shift between a digit and its ball, vs the digit width");

        private final Constant.Ratio maxMarkExcess = new Constant.Ratio(
                0.25,
                "Maximum difference between the bounds of a mark and its ink, in interlines");

        private final Constant.Ratio minWedgeSolidity = new Constant.Ratio(
                0.8,
                "Minimum area of a staccatissimo wedge, vs the area of its convex hull");

        private final Constant.Ratio minTenutoWidth = new Constant.Ratio(
                1.05,
                "Minimum width of a tenuto line, in interlines");

        private final Constant.Ratio maxHeadGap = new Constant.Ratio(
                1.0,
                "Maximum gap between a dot and a head next to it, in interlines");

        private final Constant.Ratio headCoreWidth = new Constant.Ratio(
                1.0,
                "Width of the core of a black head, in interlines");

        private final Constant.Ratio headCoreHeight = new Constant.Ratio(
                0.7,
                "Height of the core of a black head, in interlines");

        private final Constant.Ratio minHeadInk = new Constant.Ratio(
                0.92,
                "Minimum ratio of ink in the core of a black head");

        private final Constant.Ratio maxTextGap = new Constant.Ratio(
                0.6,
                "Maximum gap between a point and the text it belongs to, in interlines");

        private final Constant.Ratio maxTenutoWidth = new Constant.Ratio(
                1.9,
                "Maximum width of a tenuto line, in interlines");

        private final Constant.Ratio maxTenutoHeight = new Constant.Ratio(
                0.55,
                "Maximum height of a tenuto line, in interlines");

        private final Constant.Ratio maxLineShift = new Constant.Ratio(
                0.25,
                "Maximum distance between a staff line and a portion of it, in interlines");

        private final Constant.Ratio maxNeighborGap = new Constant.Ratio(
                1.5,
                "Maximum vertical gap between a tenuto line and its neighbor, in interlines");

        private final Constant.Ratio maxFractionGap = new Constant.Ratio(
                0.7,
                "Maximum vertical gap between two digits and the bar between them, in interlines");
    }
}
