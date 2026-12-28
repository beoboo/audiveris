//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                          S t a f f B a r l i n e I n t e r T e s t                             //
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
package org.audiveris.omr.sig.inter;

import org.audiveris.omr.glyph.Shape;
import org.audiveris.omr.run.RunTable;
import org.audiveris.omr.sheet.Book;
import org.audiveris.omr.sheet.Sheet;
import org.audiveris.omr.sheet.SheetStub;
import org.audiveris.omr.sheet.SystemInfo;
import org.audiveris.omr.sig.SIGraph;
import org.audiveris.omr.sig.relation.BarConnectionRelation;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

import java.awt.geom.Line2D;
import java.nio.file.Path;
import java.util.List;

/**
 * Unitary tests for class <code>StaffBarlineInter</code>.
 *
 * @author Hervé Bitteur
 */
public class StaffBarlineInterTest
{
    //~ Constructors -------------------------------------------------------------------------------

    public StaffBarlineInterTest ()
    {
    }

    //~ Methods ------------------------------------------------------------------------------------

    /**
     * Test that the counts actually printed on a chart are read.
     */
    @Test
    public void testRepeatCountAccepted ()
    {
        assertEquals(Integer.valueOf(4), StaffBarlineInter.repeatCountOf("x4"));
        assertEquals(Integer.valueOf(4), StaffBarlineInter.repeatCountOf("X4"));
        assertEquals(Integer.valueOf(4), StaffBarlineInter.repeatCountOf("4x"));
        assertEquals(Integer.valueOf(4), StaffBarlineInter.repeatCountOf("4X"));
        assertEquals(Integer.valueOf(4), StaffBarlineInter.repeatCountOf("x 4"));
        assertEquals(Integer.valueOf(4), StaffBarlineInter.repeatCountOf("4 x"));
        assertEquals(Integer.valueOf(19), StaffBarlineInter.repeatCountOf("19x"));
        assertEquals(Integer.valueOf(2), StaffBarlineInter.repeatCountOf(" 2x "));
    }

    /**
     * Test that whatever is not a printed count is refused.
     */
    @Test
    public void testRepeatCountRefused ()
    {
        assertNull(StaffBarlineInter.repeatCountOf(null));
        assertNull(StaffBarlineInter.repeatCountOf(""));

        // A bare number is an ending number or a measure number
        assertNull(StaffBarlineInter.repeatCountOf("4"));
        assertNull(StaffBarlineInter.repeatCountOf("2."));

        // A bare x is a cross note head
        assertNull(StaffBarlineInter.repeatCountOf("x"));
        assertNull(StaffBarlineInter.repeatCountOf("xx x x"));

        // Playing once is not a repeat
        assertNull(StaffBarlineInter.repeatCountOf("x1"));

        // Prose is out of scope
        assertNull(StaffBarlineInter.repeatCountOf("Play 4 times"));
        assertNull(StaffBarlineInter.repeatCountOf("Fill 4"));
        assertNull(StaffBarlineInter.repeatCountOf("4x4"));
    }

    /**
     * Test that a poor bar line supported by the bar line of the other staff is kept, together with
     * its staff bar line, which has no support by itself.
     */
    @Test
    public void testSupportedBarKept ()
    {
        final SIGraph sig = createSig();
        final BarlineInter upper = addBar(sig, 0.744, 100);
        final BarlineInter lower = addBar(sig, 0.469, 200);
        final BarConnectionRelation relation = new BarConnectionRelation();
        relation.setGrade(1);
        sig.addEdge(upper, lower, relation);
        final StaffBarlineInter upperBar = new StaffBarlineInter(List.of(upper));
        final StaffBarlineInter lowerBar = new StaffBarlineInter(List.of(lower));

        sig.contextualize();
        assertTrue(sig.deleteWeakInters().isEmpty());

        assertFalse(upperBar.isRemoved());
        assertFalse(lowerBar.isRemoved());
        assertEquals(List.of(lower), lowerBar.getMembers());
    }

    /**
     * Test that a poor bar line without any support is removed, together with its staff bar line.
     */
    @Test
    public void testIsolatedBarRemoved ()
    {
        final SIGraph sig = createSig();
        final BarlineInter bar = addBar(sig, 0.469, 100);
        final StaffBarlineInter staffBar = new StaffBarlineInter(List.of(bar));

        sig.contextualize();
        sig.deleteWeakInters();

        assertTrue(bar.isRemoved());
        assertTrue(staffBar.isRemoved());
    }

    private static BarlineInter addBar (SIGraph sig,
                                        double grade,
                                        int y)
    {
        final BarlineInter bar = new BarlineInter(
                null,
                Shape.THIN_BARLINE,
                grade,
                new Line2D.Double(50, y, 50, y + 40),
                4.0);
        sig.addVertex(bar);

        return bar;
    }

    private static SIGraph createSig ()
    {
        final SheetStub stub = new SheetStub(Book.createBook(Path.of("staff-barline.omr")), 1);

        return new SystemInfo(1, new Sheet(stub, (RunTable) null), List.of()).getSig();
    }
}
