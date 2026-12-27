//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                               B e a m S t r u c t u r e T e s t                                //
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
package org.audiveris.omr.sheet.beam;

import org.audiveris.omr.sheet.Scale;
import org.audiveris.omr.sheet.Scale.BeamScale;
import org.audiveris.omr.sheet.Scale.InterlineScale;
import org.audiveris.omr.sheet.beam.BeamsBuilder.ItemParameters;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import org.junit.Test;

/**
 * Class <code>BeamStructureTest</code> checks which thick glyphs can be split in two beams.
 */
public class BeamStructureTest
{
    //~ Static fields/initializers -----------------------------------------------------------------

    /** Interline is 20 pixels. */
    private static final ItemParameters params = new ItemParameters(
            new Scale(new InterlineScale(20, 20, 20), null, new BeamScale(12, false), null, null),
            12,
            false);

    //~ Methods ------------------------------------------------------------------------------------

    /** A black head is as thick as two beams. */
    @Test
    public void testHead ()
    {
        assertFalse(BeamStructure.isWideEnough(27, params, () -> 0.05));
        assertFalse(BeamStructure.isWideEnough(27, params, () -> 0));
    }

    /** Two heads side by side are wider, but they are round. */
    @Test
    public void testHeadPair ()
    {
        assertFalse(BeamStructure.isWideEnough(50, params, () -> 0.035));
    }

    /** The beams of a pair of notes close to each other. */
    @Test
    public void testShortBeams ()
    {
        assertTrue(BeamStructure.isWideEnough(41, params, () -> 0.011));
    }

    /** Worn beams, no need to look at their borders. */
    @Test
    public void testWideBeams ()
    {
        assertTrue(BeamStructure.isWideEnough(105, params, () -> {
            fail("Jitter is not needed");

            return 0;
        }));
    }
}
