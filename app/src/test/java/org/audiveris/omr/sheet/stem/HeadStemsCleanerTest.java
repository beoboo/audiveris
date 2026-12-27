//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                            H e a d S t e m s C l e a n e r T e s t                             //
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

import static org.audiveris.omr.util.HorizontalSide.LEFT;
import static org.audiveris.omr.util.HorizontalSide.RIGHT;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Unit tests for the choice made by {@link HeadStemsCleaner} between two stems of the same
 * strength around a head.
 * <p>
 * Values are the ones of a scanned page where four sixteenths stand under their beams: the last
 * head touches both its own stem and the stem of the previous head.
 */
public class HeadStemsCleanerTest
{
    //~ Methods ------------------------------------------------------------------------------------

    /** The leg of a natural sign and the short stems of tiny notes are no clear stems. */
    @Test
    public void testIsClearStem ()
    {
        assertTrue(HeadStemsCleaner.isClearStem(0.777));
        assertTrue(HeadStemsCleaner.isClearStem(0.651));
        assertFalse(HeadStemsCleaner.isClearStem(0.553));
        assertFalse(HeadStemsCleaner.isClearStem(0.42));
    }

    /** Both stems go up: only the one on the right side of the head is natural. */
    @Test
    public void testIsNaturalSide_stemsUp ()
    {
        assertTrue(HeadStemsCleaner.isNaturalSide(RIGHT, 445, 413.5));
        assertFalse(HeadStemsCleaner.isNaturalSide(LEFT, 445, 423.5));
    }

    /** Both stems go down: only the one on the left side of the head is natural. */
    @Test
    public void testIsNaturalSide_stemsDown ()
    {
        assertTrue(HeadStemsCleaner.isNaturalSide(LEFT, 445, 476.5));
        assertFalse(HeadStemsCleaner.isNaturalSide(RIGHT, 445, 466.5));
    }

    /** A gap of a few thousandths is no reason to choose a stem. */
    @Test
    public void testIsTie ()
    {
        assertTrue(HeadStemsCleaner.isTie(0.777, 0.774));
        assertTrue(HeadStemsCleaner.isTie(0.774, 0.777));
        assertFalse(HeadStemsCleaner.isTie(0.387, 0.369));
        assertFalse(HeadStemsCleaner.isTie(0.777, 0.6));
    }
}
