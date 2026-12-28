//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                        S c o r e T e s t                                       //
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

import org.audiveris.omr.run.RunTable;
import org.audiveris.omr.sheet.Book;
import org.audiveris.omr.sheet.Sheet;
import org.audiveris.omr.sheet.SheetStub;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.nio.file.Path;

/**
 * Class <code>ScoreTest</code> checks the pages of the scores when a new score starts in the middle
 * of a sheet: this sheet then contains several pages, each one in a different score.
 */
public class ScoreTest
{
    //~ Instance fields ----------------------------------------------------------------------------

    private final Sheet sheet;

    private final Score first = new Score();

    private final Score second = new Score();

    //~ Constructors -------------------------------------------------------------------------------

    /** Sheet #1 ends the first score and starts the second one, which goes on with sheet #2. */
    public ScoreTest ()
    {
        final Book book = Book.createBook(Path.of("score.omr"));
        final SheetStub stub1 = new SheetStub(book, 1);
        final SheetStub stub2 = new SheetStub(book, 2);
        sheet = new Sheet(stub1, (RunTable) null);

        first.setBook(book);
        first.addPageNumber(1, new PageRef(stub1, 1, false));

        second.setBook(book);
        second.addPageNumber(1, new PageRef(stub1, 2, true));
        second.addPageNumber(2, new PageRef(stub2, 1, false));
    }

    //~ Methods ------------------------------------------------------------------------------------

    @Test
    public void testFirstPageOfSheet ()
    {
        final Page page = new Page(sheet, 1, null);

        assertEquals(new PageNumber(1, 1), first.getPageNumber(page));
        assertEquals(0, first.getPageIndex(page));
        assertNull(second.getPageNumber(page));
        assertEquals(-1, second.getPageIndex(page));
    }

    @Test
    public void testSecondPageOfSheet ()
    {
        final Page page = new Page(sheet, 2, null);

        assertNull(first.getPageNumber(page));
        assertEquals(-1, first.getPageIndex(page));
        assertEquals(new PageNumber(1, 2), second.getPageNumber(page));
        assertEquals(0, second.getPageIndex(page));
    }
}
