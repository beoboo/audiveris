//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                             P a r t w i s e B u i l d e r T e s t                              //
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
package org.audiveris.omr.score;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

/**
 * Unit tests for the clef that {@link PartwiseBuilder} takes as the clef which opens a system,
 * when it was not retrieved as a header clef: it must stand before any chord of its measure.
 */
public class PartwiseBuilderTest
{
    //~ Methods ------------------------------------------------------------------------------------

    /** A clef on the left of all the chords of the first measure opens the system. */
    @Test
    public void testIsLeading_beforeChords ()
    {
        assertTrue(PartwiseBuilder.isLeading(224, Arrays.asList(317, 561, 804)));
        assertTrue(PartwiseBuilder.isLeading(224, Collections.emptyList()));
    }

    /** A clef found after a chord is a change within the measure. */
    @Test
    public void testIsLeading_afterChord ()
    {
        assertFalse(PartwiseBuilder.isLeading(700, Arrays.asList(317, 561, 804)));
    }
}
