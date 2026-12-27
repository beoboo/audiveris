//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                              S t a f f P r o j e c t o r T e s t                               //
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
package org.audiveris.omr.sheet.grid;

import org.audiveris.omr.sheet.grid.StaffProjector.Blank;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import org.junit.Test;

import java.util.Arrays;
import java.util.List;

/**
 * Class <code>StaffProjectorTest</code> checks how the left end of a staff is found, when the
 * number of an exercise is printed on the left of the staff.
 */
public class StaffProjectorTest
{
    //~ Static fields/initializers -----------------------------------------------------------------

    /** Interline value. */
    private static final int IL = 18;

    /** Number "6" at 167-198, dot at 208-212, staff lines from 255. */
    private static final List<Blank> NUMBER = Arrays.asList(
            new Blank(0, 166),
            new Blank(199, 207),
            new Blank(213, 254),
            new Blank(2397, 2547));

    //~ Methods ------------------------------------------------------------------------------------

    /** Lines wrongly extended to the number. */
    @Test
    public void testNumberBeforeStaff ()
    {
        assertEquals(new Blank(213, 254), find(NUMBER, 179, 255));
    }

    /** Lines correctly ended. */
    @Test
    public void testLinesNotExtended ()
    {
        assertNull(find(NUMBER, 255, 255));
    }

    /** A worn staff, with a hole in its lines after the clef. */
    @Test
    public void testHoleInStaff ()
    {
        assertNull(find(NUMBER, 179, 167));
    }

    /** Something else further right. */
    @Test
    public void testFarBlank ()
    {
        assertNull(find(Arrays.asList(new Blank(0, 166), new Blank(300, 340)), 167, 341));
    }

    /** No staff lines right after the blank. */
    @Test
    public void testNoLinesAfterBlank ()
    {
        assertNull(find(NUMBER, 179, 400));
    }

    private static Blank find (List<Blank> blanks,
                               int linesEnd,
                               int actualStart)
    {
        return StaffProjector.findBlankAfterForeign(
                blanks,
                linesEnd,
                5 * IL,
                IL,
                (x1, x2) -> x2 >= actualStart);
    }
}
