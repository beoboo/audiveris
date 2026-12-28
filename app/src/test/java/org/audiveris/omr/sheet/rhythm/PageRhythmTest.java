//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                  P a g e R h y t h m T e s t                                   //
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
package org.audiveris.omr.sheet.rhythm;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Class <code>PageRhythmTest</code> checks when a time value reused from a previous sheet is
 * acceptable for a page.
 */
public class PageRhythmTest
{
    //~ Methods ------------------------------------------------------------------------------------

    /** A page with no chords at all says nothing against the time value. */
    @Test
    public void testTimeFits_noMeasure ()
    {
        assertTrue(PageRhythm.timeFits(0, 0));
    }

    /** Even with the right time value, some measures may be badly read. */
    @Test
    public void testTimeFits_someWrong ()
    {
        assertTrue(PageRhythm.timeFits(20, 0));
        assertTrue(PageRhythm.timeFits(20, 7));
        assertTrue(PageRhythm.timeFits(20, 10));
    }

    /** When most measures are wrong, the time value is the wrong one. */
    @Test
    public void testTimeFits_mostWrong ()
    {
        assertFalse(PageRhythm.timeFits(20, 11));
        assertFalse(PageRhythm.timeFits(20, 20));
        assertFalse(PageRhythm.timeFits(1, 1));
    }
}
