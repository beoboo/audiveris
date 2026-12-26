//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                  B o t h H a n d s S h i f t s                                 //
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

import org.audiveris.omr.constant.ConstantSet;
import org.audiveris.omr.sheet.Part;
import org.audiveris.omr.sheet.Scale;
import org.audiveris.omr.sheet.Sheet;
import org.audiveris.omr.sheet.Staff;
import org.audiveris.omr.sheet.SystemInfo;
import org.audiveris.omr.sig.inter.AbstractChordInter;
import org.audiveris.omr.sig.inter.Inter;
import org.audiveris.omr.sig.inter.OctaveShiftInter;
import org.audiveris.omr.sig.inter.SentenceInter;
import org.audiveris.omr.sig.relation.Link;
import static org.audiveris.omr.util.HorizontalSide.RIGHT;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.Rectangle;
import java.text.Normalizer;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Class <code>BothHandsShifts</code> applies an octave shift to the two staves of a part, when it is
 * printed with words like "both hands".
 * <p>
 * Such a shift is printed only once, but there is one <code>OctaveShiftInter</code> per staff.
 * <p>
 * A shift which goes on in the next system is printed there again, generally as "(8va)" and without
 * the words, but it still applies to both staves.
 */
public class BothHandsShifts
{
    //~ Static fields/initializers -----------------------------------------------------------------

    private static final Constants constants = new Constants();

    private static final Logger logger = LoggerFactory.getLogger(BothHandsShifts.class);

    /** The words, in lower case and with no accent. */
    private static final Pattern WORDS = Pattern.compile(
            "\\b(both\\W*(hands|staves)|beide\\W*(hande|haende)|(deux|2)\\W*mains"
                    + "|(due|2)\\W*mani|(ambas|dos|2)\\W*manos)\\b");

    //~ Instance fields ----------------------------------------------------------------------------

    private final Sheet sheet;

    private final Scale scale;

    //~ Constructors -------------------------------------------------------------------------------

    /**
     * Creates a new <code>BothHandsShifts</code> object.
     *
     * @param sheet the sheet to process
     */
    public BothHandsShifts (Sheet sheet)
    {
        this.sheet = sheet;
        scale = sheet.getScale();
    }

    //~ Methods ------------------------------------------------------------------------------------

    //--------------//
    // continuesOne //
    //--------------//
    /**
     * Tell whether a shift continues one of the provided shifts of the previous system.
     *
     * @param os        the shift to check
     * @param previous  shifts of the previous system
     * @param firstLeft abscissa of the first chord center in the system
     * @return true if so
     */
    private boolean continuesOne (OctaveShiftInter os,
                                  Set<OctaveShiftInter> previous,
                                  int firstLeft)
    {
        if (os.getLine().getX1() > (firstLeft + scale.toPixels(constants.maxStartShift))) {
            return false; // Some chords are located before this shift
        }

        final Staff staff = os.getStaff();

        for (OctaveShiftInter prev : previous) {
            final Staff prevStaff = prev.getStaff();

            if ((prev.getShape() == os.getShape()) && (prev.getKind() == os.getKind())
                    && (prevStaff.getPart().getId() == staff.getPart().getId())
                    && (prevStaff.getPart().getStaves().indexOf(prevStaff) == staff.getPart()
                            .getStaves().indexOf(staff))
                    && (prev.getLine().getX2() >= (prevStaff.getAbscissa(RIGHT) - scale.toPixels(
                            constants.maxEndGap)))) {
                return true;
            }
        }

        return false;
    }

    //-----------//
    // duplicate //
    //-----------//
    /**
     * Apply a shift to another staff.
     *
     * @param os    the shift
     * @param staff the other staff
     */
    private void duplicate (OctaveShiftInter os,
                            Staff staff)
    {
        final SystemInfo system = staff.getSystem();

        for (Inter inter : system.getSig().inters(OctaveShiftInter.class)) {
            final OctaveShiftInter other = (OctaveShiftInter) inter;

            if ((other.getStaff() == staff) && (other.getLine().getX1() <= os.getLine().getX2())
                    && (other.getLine().getX2() >= os.getLine().getX1())) {
                return; // This staff has a shift of its own
            }
        }

        final OctaveShiftInter copy = new OctaveShiftInter(os, staff);
        system.getSig().addVertex(copy);

        for (Link link : copy.searchLinks(system)) {
            link.applyTo(copy);
        }

        logger.debug("{} applied to {} as {}", os, staff, copy);
    }

    //--------------//
    // getFirstLeft //
    //--------------//
    /**
     * Report the abscissa of the first chord center in a part.
     *
     * @param part the part
     * @return the minimum abscissa
     */
    private int getFirstLeft (Part part)
    {
        int left = Integer.MAX_VALUE;

        for (Staff staff : part.getStaves()) {
            for (AbstractChordInter chord : staff.getChords()) {
                left = Math.min(left, chord.getCenter().x);
            }
        }

        return left;
    }

    //----------//
    // hasWords //
    //----------//
    /**
     * Tell whether words like "both hands" are printed next to the number of a shift.
     *
     * @param os the shift
     * @return true if so
     */
    private boolean hasWords (OctaveShiftInter os)
    {
        final Rectangle number = os.getGlyph() != null ? os.getGlyph().getBounds() : os.getBounds();

        for (Inter inter : os.getSig().inters(SentenceInter.class)) {
            if (isBothHands(((SentenceInter) inter).getValue()) && isNextTo(
                    inter.getBounds(),
                    number,
                    scale.toPixels(constants.maxWordsDx),
                    scale.toPixels(constants.maxWordsDy))) {
                return true;
            }
        }

        return false;
    }

    //---------//
    // process //
    //---------//
    /**
     * Process all the systems of the sheet, from top to bottom.
     */
    public void process ()
    {
        Set<OctaveShiftInter> previous = new HashSet<>();

        for (SystemInfo system : sheet.getSystems()) {
            final Set<OctaveShiftInter> current = new HashSet<>();

            for (Inter inter : system.getSig().inters(OctaveShiftInter.class)) {
                final OctaveShiftInter os = (OctaveShiftInter) inter;
                final Staff staff = os.getStaff();
                final List<Staff> staves = staff.getPart().getStaves();

                if ((staves.size() == 2) && (hasWords(os) || (!previous.isEmpty() && continuesOne(
                        os,
                        previous,
                        getFirstLeft(staff.getPart()))))) {
                    current.add(os);
                    duplicate(os, staves.get((staves.get(0) == staff) ? 1 : 0));
                }
            }

            previous = current;
        }
    }

    //~ Static Methods -----------------------------------------------------------------------------

    //-------------//
    // isBothHands //
    //-------------//
    /**
     * Tell whether a text says that a sign applies to both hands.
     *
     * @param text the text to check
     * @return true if so
     */
    static boolean isBothHands (String text)
    {
        final String plain = Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase();

        return WORDS.matcher(plain).find();
    }

    //----------//
    // isNextTo //
    //----------//
    /**
     * Tell whether some words are close to a number.
     *
     * @param words  bounds of the words
     * @param number bounds of the number
     * @param maxDx  maximum horizontal gap
     * @param maxDy  maximum vertical gap
     * @return true if so
     */
    static boolean isNextTo (Rectangle words,
                             Rectangle number,
                             int maxDx,
                             int maxDy)
    {
        final Rectangle fat = new Rectangle(number);
        fat.grow(maxDx, maxDy);

        return fat.intersects(words);
    }

    //~ Inner Classes ------------------------------------------------------------------------------

    //-----------//
    // Constants //
    //-----------//
    private static class Constants
            extends ConstantSet
    {
        private final Scale.Fraction maxWordsDx = new Scale.Fraction(
                4.0,
                "Maximum horizontal gap between the words and the number");

        private final Scale.Fraction maxWordsDy = new Scale.Fraction(
                1.5,
                "Maximum vertical gap between the words and the number");

        private final Scale.Fraction maxEndGap = new Scale.Fraction(
                3.0,
                "Maximum gap between the end of a continued line and the staff end");

        private final Scale.Fraction maxStartShift = new Scale.Fraction(
                1.5,
                "Maximum abscissa of a continued number after the first chord center");
    }
}
