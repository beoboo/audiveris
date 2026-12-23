//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                              E n d i n g s B u i l d e r T e s t                               //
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
package org.audiveris.omr.sheet.curve;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

/**
 * Unitary tests for class <code>EndingsBuilder</code>.
 */
public class EndingsBuilderTest
{
    //~ Methods ------------------------------------------------------------------------------------

    /**
     * The number clauses actually printed in endings are recognized.
     */
    @Test
    public void testIsEndingNumber_accepted ()
    {
        assertTrue(EndingsBuilder.isEndingNumber("1."));
        assertTrue(EndingsBuilder.isEndingNumber("2"));
        assertTrue(EndingsBuilder.isEndingNumber(" 2. "));
        assertTrue(EndingsBuilder.isEndingNumber("1.2."));
        assertTrue(EndingsBuilder.isEndingNumber("1, 2."));
        assertTrue(EndingsBuilder.isEndingNumber("1.-3."));
        assertTrue(EndingsBuilder.isEndingNumber("1 & 2"));
    }

    /**
     * Whatever is not the number clause of an ending is refused: a label, a bar number,
     * a repeat count, nothing.
     */
    @Test
    public void testIsEndingNumber_refused ()
    {
        assertFalse(EndingsBuilder.isEndingNumber(null));
        assertFalse(EndingsBuilder.isEndingNumber(""));
        assertFalse(EndingsBuilder.isEndingNumber("Verse 2"));
        assertFalse(EndingsBuilder.isEndingNumber("Chorus"));
        assertFalse(EndingsBuilder.isEndingNumber("24"));
        assertFalse(EndingsBuilder.isEndingNumber("x4"));
        assertFalse(EndingsBuilder.isEndingNumber("0"));
        assertFalse(EndingsBuilder.isEndingNumber("."));
    }
}
