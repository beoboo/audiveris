//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                    T e x t R o l e T e s t                                     //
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
package org.audiveris.omr.text;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Unit tests for the rule by which {@link TextRole} tells a header line, found close above the
 * first staff of a page, from a direction.
 */
public class TextRoleTest
{
    //~ Static fields/initializers -----------------------------------------------------------------

    /** Abscissa of the page center. */
    private static final int PAGE_CENTER = 1240;

    /** Abscissa of the staff middle. */
    private static final int STAFF_MID = 1239;

    /** Maximum distance to a center: two interlines of 23 pixels. */
    private static final int MAX_DX = 46;

    //~ Methods ------------------------------------------------------------------------------------

    /** A composer name in tall letters, centered under the title. */
    @Test
    public void testIsHeaderLine_centeredTallLine ()
    {
        assertTrue(TextRole.isHeaderLine(true, 1240, PAGE_CENTER, STAFF_MID, MAX_DX));
    }

    /** A tempo mark in tall letters, at the left end of the staff. */
    @Test
    public void testIsHeaderLine_tempoOnTheLeft ()
    {
        assertFalse(TextRole.isHeaderLine(true, 437, PAGE_CENTER, STAFF_MID, MAX_DX));
    }

    /** A small centered text, such as "rit." in the middle of the system. */
    @Test
    public void testIsHeaderLine_smallCenteredText ()
    {
        assertFalse(TextRole.isHeaderLine(false, 1240, PAGE_CENTER, STAFF_MID, MAX_DX));
    }

    /** On a scan with uneven margins, the line is centered on the staves, not on the page. */
    @Test
    public void testIsHeaderLine_centeredOnStaves ()
    {
        assertTrue(TextRole.isHeaderLine(true, 1100, PAGE_CENTER, 1110, MAX_DX));
    }

    /** Finger numbers are digits up to 5, with no punctuation. */
    @Test
    public void testIsFingerNumbers ()
    {
        assertTrue(TextRole.isFingerNumbers("4"));
        assertTrue(TextRole.isFingerNumbers("1 1"));
        assertTrue(TextRole.isFingerNumbers("41 15"));
        assertFalse(TextRole.isFingerNumbers("1. 2."));
        assertFalse(TextRole.isFingerNumbers("8"));
        assertFalse(TextRole.isFingerNumbers("a 2"));
        assertFalse(TextRole.isFingerNumbers(""));
    }
}
