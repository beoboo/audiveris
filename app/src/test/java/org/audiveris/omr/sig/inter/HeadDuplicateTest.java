// SPDX-License-Identifier: AGPL-3.0-or-later
package org.audiveris.omr.sig.inter;

import org.audiveris.omr.glyph.Grades;
import org.audiveris.omr.glyph.Shape;
import org.audiveris.omr.run.RunTable;
import org.audiveris.omr.sheet.Book;
import org.audiveris.omr.sheet.Sheet;
import org.audiveris.omr.sheet.SheetStub;
import org.audiveris.omr.sheet.Staff;
import org.audiveris.omr.sheet.StaffLine;
import org.audiveris.omr.sheet.SystemInfo;
import org.audiveris.omr.sheet.grid.LineInfo;
import org.audiveris.omr.sig.SIGraph;
import org.junit.Test;

import java.awt.Rectangle;
import java.awt.geom.Area;
import java.awt.geom.Point2D;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * A head shared by two voices (say a half note, stem down, which also starts a beamed group,
 * stem up) is duplicated, so that each voice gets its own chord.
 */
public class HeadDuplicateTest
{
    private final SIGraph sig;
    private final Staff staff;

    public HeadDuplicateTest ()
    {
        var stub = new SheetStub(Book.createBook(Path.of("head-duplicate.omr")), 1);
        var sheet = new Sheet(stub, (RunTable) null);
        List<LineInfo> lines = new ArrayList<>();
        for (int y = 100; y <= 140; y += 10) {
            lines.add(new StaffLine(List.of(new Point2D.Double(0, y), new Point2D.Double(300, y)), 1));
        }
        staff = new Staff(1, 0, 300, 10, lines);
        staff.setArea(new Area(new Rectangle(0, 0, 300, 240)));
        sig = new SystemInfo(1, sheet, List.of(staff)).getSig();
    }

    /** A faint head, whose intrinsic grade alone would not survive a purge. */
    private HeadInter faintHead ()
    {
        var head = new HeadInter(
                new Rectangle(20, 115, 11, 10),
                Shape.NOTEHEAD_VOID, 0.496, staff, 0.0);
        sig.addVertex(head);
        return head;
    }

    private HeadChordInter chordOf (HeadInter head)
    {
        var chord = new HeadChordInter(null);
        sig.addVertex(chord);
        chord.addMember(head);
        return chord;
    }

    @Test
    public void chordOfDuplicatedHeadIsAsStrongAsTheOriginal ()
    {
        var head = faintHead();
        head.setContextualGrade(0.878);
        var clone = head.duplicate();
        sig.addVertex(clone);

        var chord = chordOf(head);
        var mirror = chordOf(clone);
        assertEquals(chord.getGrade(), mirror.getGrade(), 1E-6);
        assertTrue(mirror.getGrade() >= Grades.minContextualGrade);
    }

    @Test
    public void duplicateWithAnotherShapeKeepsTheContextualGrade ()
    {
        var head = faintHead();
        head.setContextualGrade(0.878);
        assertEquals(0.878, head.duplicateAs(Shape.NOTEHEAD_BLACK).getContextualGrade(), 1E-6);
    }

    @Test
    public void duplicateOfHeadWithNoContextHasNone ()
    {
        var clone = faintHead().duplicate();
        assertNull(clone.getContextualGrade());
        assertEquals(0.496, clone.getGrade(), 1E-6);
    }
}
