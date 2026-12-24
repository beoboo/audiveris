//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                              S t e m s R e t r i e v e r T e s t                               //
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
package org.audiveris.omr.sheet.stem;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.awt.Rectangle;

/**
 * Unit tests for the area where {@link StemsRetriever} looks for the flag ink of a small head.
 * <p>
 * Values are the ones of a grace note with an interline of 20 pixels: a stem 2 pixels wide and
 * 53 pixels high, an area 14 pixels wide and 30 pixels high.
 */
public class StemsRetrieverTest
{
    //~ Methods ------------------------------------------------------------------------------------

    /** Stem up: the flag hangs from the top of the stem, on its right side. */
    @Test
    public void testFlagArea_stemUp ()
    {
        assertEquals(new Rectangle(2152, 2477, 14, 30), StemsRetriever.flagArea(
                new Rectangle(2150, 2477, 2, 53),
                true,
                14,
                30));
    }

    /** Stem down: the flag rises from the bottom of the stem, still on its right side. */
    @Test
    public void testFlagArea_stemDown ()
    {
        assertEquals(new Rectangle(2152, 2500, 14, 30), StemsRetriever.flagArea(
                new Rectangle(2150, 2477, 2, 53),
                false,
                14,
                30));
    }

    /** The area is never higher than the stem. */
    @Test
    public void testFlagArea_shortStem ()
    {
        assertEquals(new Rectangle(2152, 2477, 14, 20), StemsRetriever.flagArea(
                new Rectangle(2150, 2477, 2, 20),
                true,
                14,
                30));
    }
}
