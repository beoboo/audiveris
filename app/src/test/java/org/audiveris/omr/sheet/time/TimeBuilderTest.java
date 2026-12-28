//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                 T i m e B u i l d e r T e s t                                  //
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
package org.audiveris.omr.sheet.time;

import org.audiveris.omr.glyph.Shape;
import org.audiveris.omr.run.RunTable;
import org.audiveris.omr.sheet.Book;
import org.audiveris.omr.sheet.Scale;
import org.audiveris.omr.sheet.Scale.InterlineScale;
import org.audiveris.omr.sheet.Sheet;
import org.audiveris.omr.sheet.SheetStub;
import org.audiveris.omr.sheet.Staff;
import org.audiveris.omr.sheet.StaffLine;
import org.audiveris.omr.sheet.SystemInfo;
import org.audiveris.omr.sheet.grid.LineInfo;
import org.audiveris.omr.sig.SIGraph;
import org.audiveris.omr.sig.inter.ClefInter;
import org.audiveris.omr.sig.inter.Inter;
import org.audiveris.omr.sig.inter.TimeNumberInter;
import org.audiveris.omr.sig.relation.TimeTopBottomRelation;
import org.audiveris.omr.util.VerticalSide;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.awt.Rectangle;
import java.awt.geom.Area;
import java.awt.geom.Point2D;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Class <code>TimeBuilderTest</code> checks the time digits that are left as candidates when
 * some of them lose against another sign at the same place.
 */
public class TimeBuilderTest
{
    //~ Instance fields ----------------------------------------------------------------------------

    private final Staff staff;

    private final SIGraph sig;

    private final BasicTimeBuilder builder;

    //~ Constructors -------------------------------------------------------------------------------

    public TimeBuilderTest ()
    {
        final SheetStub stub = new SheetStub(Book.createBook(Path.of("time-builder.omr")), 1);
        final Sheet sheet = new Sheet(stub, (RunTable) null);
        sheet.setScale(new Scale(new InterlineScale(9, 10, 11), null, null, null, null));

        final List<LineInfo> lines = new ArrayList<>();

        for (int y = 100; y <= 140; y += 10) {
            lines.add(
                    new StaffLine(
                            List.of(new Point2D.Double(0, y), new Point2D.Double(300, y)),
                            1));
        }

        staff = new Staff(1, 0, 300, 10, lines);
        staff.setArea(new Area(new Rectangle(0, 0, 300, 240)));
        sig = new SystemInfo(1, sheet, List.of(staff)).getSig();
        builder = new BasicTimeBuilder(staff, null);
    }

    //~ Methods ------------------------------------------------------------------------------------

    /** The loser is a bottom digit: it must leave the list of the bottom digits. */
    @Test
    public void testRemovedBottomDigit ()
    {
        final Inter six = digit(Shape.TIME_SIX, VerticalSide.TOP, 50);
        final Inter eight = digit(Shape.TIME_EIGHT, VerticalSide.BOTTOM, 45);
        final Inter four = digit(Shape.TIME_FOUR, VerticalSide.BOTTOM, 58);
        addClef(new Rectangle(62, 121, 10, 18));

        assertTrue(builder.filterCandidates());
        assertTrue(four.isRemoved());
        assertEquals(List.of(six), builder.nums);
        assertEquals(List.of(eight), builder.dens);
        checkInGraph();
    }

    /** The loser is a top digit: it must leave the list of the top digits. */
    @Test
    public void testRemovedTopDigit ()
    {
        final Inter six = digit(Shape.TIME_SIX, VerticalSide.TOP, 45);
        final Inter three = digit(Shape.TIME_THREE, VerticalSide.TOP, 58);
        final Inter eight = digit(Shape.TIME_EIGHT, VerticalSide.BOTTOM, 50);
        addClef(new Rectangle(62, 101, 10, 18));

        assertTrue(builder.filterCandidates());
        assertTrue(three.isRemoved());
        assertEquals(List.of(six), builder.nums);
        assertEquals(List.of(eight), builder.dens);
        checkInGraph();
    }

    /** The graph throws an exception when it is asked about a digit it does not contain. */
    private void checkInGraph ()
    {
        for (List<Inter> list : List.of(builder.nums, builder.dens)) {
            for (Inter inter : list) {
                assertTrue(sig.hasRelation(inter, TimeTopBottomRelation.class));
            }
        }
    }

    /** A sign that wins over any digit it overlaps. */
    private void addClef (Rectangle bounds)
    {
        final ClefInter clef = new ClefInter(Shape.G_CLEF, 0.9);
        clef.setStaff(staff);
        clef.setBounds(bounds);
        sig.addVertex(clef);
    }

    private Inter digit (Shape shape,
                         VerticalSide side,
                         int x)
    {
        final TimeNumberInter digit = new TimeNumberInter(null, shape, 0.5, side);
        digit.setBounds(new Rectangle(x, (side == VerticalSide.TOP) ? 101 : 121, 12, 18));
        sig.addVertex(digit);
        ((side == VerticalSide.TOP) ? builder.nums : builder.dens).add(digit);

        return digit;
    }
}
