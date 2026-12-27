//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                    B e a m L i n e T e s t                                     //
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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

import java.awt.geom.Line2D;

/**
 * Class <code>BeamLineTest</code> checks the split of a line made of two stuck beams.
 */
public class BeamLineTest
{
    //~ Methods ------------------------------------------------------------------------------------

    /** Each line resulting from the split must cover the items of the original line. */
    @Test
    public void testShiftedCoversItems ()
    {
        final BeamLine line = new BeamLine(new Line2D.Double(0, 100, 200, 120), 28);
        line.getItems().add(new BeamItem(new Line2D.Double(10, 101, 80, 108), 28));
        line.getItems().add(new BeamItem(new Line2D.Double(120, 112, 200, 120), 28));

        final BeamLine top = line.shifted(-7, 14);

        assertEquals(14, top.height, 0);
        assertEquals(93, top.median.getY1(), 0);
        assertEquals(1, top.getItems().size());

        final BeamItem item = top.getItems().get(0);
        assertEquals(14, item.height, 0);
        assertEquals(10, item.median.getX1(), 0);
        assertEquals(94, item.median.getY1(), 0);
        assertEquals(200, item.median.getX2(), 0);
        assertEquals(113, item.median.getY2(), 0);

        // Original line is not modified
        assertEquals(100, line.median.getY1(), 0);
        assertEquals(2, line.getItems().size());
        assertEquals(112, line.getItems().get(1).median.getY1(), 0);
    }

    /** No item, nothing to cover. */
    @Test
    public void testShiftedNoItem ()
    {
        final BeamLine line = new BeamLine(new Line2D.Double(0, 100, 200, 120), 28);

        assertTrue(line.shifted(7, 14).getItems().isEmpty());
    }
}
