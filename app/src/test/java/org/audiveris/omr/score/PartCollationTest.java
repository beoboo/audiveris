//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                               P a r t C o l l a t i o n T e s t                                //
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

import org.audiveris.omr.sheet.Book;
import org.audiveris.omr.sheet.SheetStub;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Class <code>PartCollationTest</code> checks how the parts of the systems are gathered into the
 * logical parts of the score, according to the names read in the margin.
 */
public class PartCollationTest
{
    //~ Instance fields ----------------------------------------------------------------------------

    private final PageRef page = new PageRef(
            new SheetStub(Book.createBook(Path.of("collation.omr")), 1),
            1,
            true);

    private final List<List<PartRef>> sequences = new ArrayList<>();

    //~ Methods ------------------------------------------------------------------------------------

    /** The keys of an exercise, one per system, are not instruments. */
    @Test
    public void testLabelsOfSinglePart ()
    {
        addSystem("Do");
        addSystem("Sol");
        addSystem((String) null);
        addSystem("La min.");

        final List<PartCollation.Record> records = collate(null);
        assertEquals(1, records.size());
        assertEquals(4, records.get(0).partRefs.size());
        assertEquals(1, records.get(0).logical.getId());
        assertNull(records.get(0).logical.getName());
        assertNull(records.get(0).logical.getAbbreviation());
    }

    /** Same, with a system of two staves among the systems of one staff. */
    @Test
    public void testLabelsOfTwoSizes ()
    {
        addSystem("Do");
        addSystem("Sol");
        addStaff(1, false);
        addSystem("Re");

        final List<PartCollation.Record> records = collate(null);
        assertEquals(1, records.size());
        assertNull(records.get(0).logical.getName());
        assertNull(records.get(0).logical.getAbbreviation());
    }

    /** Lines for one hand, printed small or not, among the systems of a piano score. */
    @Test
    public void testLinesForOneHand ()
    {
        addSystem((String) null);
        addSystem((String) null);
        sequences.get(1).get(0).getStaffConfigs().set(0, new StaffConfig(5, true));
        addSystem((String) null);
        addStaff(2, false);
        addSystem((String) null);

        final List<PartCollation.Record> records = collate(null);
        assertEquals(1, records.size());
        assertEquals(4, records.get(0).partRefs.size());
        assertEquals(1, records.get(0).logical.getId());
        assertEquals(PartCollation.PIANO_CONFIG, records.get(0).logical.getStaffConfigs());
    }

    /** A singer with a piano: a system of one staff is for the singer. */
    @Test
    public void testLineForSinger ()
    {
        addSystem(null, null);
        sequences.get(0).get(1).getStaffConfigs().add(new StaffConfig(5, false));
        addSystem((String) null);

        final List<PartCollation.Record> records = collate(null);
        assertEquals(2, records.size());
        assertEquals(2, records.get(0).partRefs.size());
        assertEquals(1, records.get(1).partRefs.size());
        assertEquals(2, records.get(1).logical.getStaffCount());
    }

    /** With two logical parts set by the user, the names tell which one is in the system. */
    @Test
    public void testLockedParts ()
    {
        addSystem("Fl.");
        addSystem("Vln.");

        final List<LogicalPart> logicals = List.of(logical(1, "Flute"), logical(2, "Violin"));
        final List<PartCollation.Record> records = collate(logicals);
        assertEquals(2, records.size());
        assertEquals(List.of(sequences.get(0).get(0)), records.get(0).partRefs);
        assertEquals(List.of(sequences.get(1).get(0)), records.get(1).partRefs);
        assertEquals("Flute", records.get(0).logical.getName());
    }

    /** The name of a single instrument is kept, with its abbreviation. */
    @Test
    public void testNameOfSinglePart ()
    {
        addSystem("Violin");
        addSystem("Vln.");
        addSystem((String) null);

        final List<PartCollation.Record> records = collate(null);
        assertEquals(1, records.size());
        assertEquals("Violin", records.get(0).logical.getName());
        assertEquals("Vln.", records.get(0).logical.getAbbreviation());
    }

    /** A system without the flute: the names tell that its only part is the violin. */
    @Test
    public void testNamesOfSeveralParts ()
    {
        addSystem("Violin", "Flute");
        addSystem("Vln.");
        addSystem("Fl.");

        final List<PartCollation.Record> records = collate(null);
        assertEquals(2, records.size());
        assertEquals("Violin", records.get(0).logical.getName());
        assertEquals(2, records.get(0).partRefs.size());
        assertEquals("Flute", records.get(1).logical.getName());
        assertEquals(2, records.get(1).partRefs.size());
    }

    /** Add a second staff to the only part of a system. */
    private void addStaff (int systemIndex,
                           boolean isSmall)
    {
        sequences.get(systemIndex).get(0).getStaffConfigs().add(new StaffConfig(5, isSmall));
    }

    /** Add a system of one-staff parts with the provided names. */
    private void addSystem (String... names)
    {
        final SystemRef system = new SystemRef();
        system.pageRef = page;
        page.addSystem(system);

        for (String name : names) {
            final PartRef part = new PartRef(system, Collections.emptyList());
            part.getStaffConfigs().add(new StaffConfig(5, false));
            part.setName(name);
            system.getParts().add(part);
        }

        sequences.add(system.getParts());
    }

    private List<PartCollation.Record> collate (List<LogicalPart> logicals)
    {
        return new PartCollation(sequences, logicals).getRecords();
    }

    private LogicalPart logical (int id,
                                 String name)
    {
        final LogicalPart logical = new LogicalPart(id, 1, List.of(new StaffConfig(5, false)));
        logical.setName(name);

        return logical;
    }
}
