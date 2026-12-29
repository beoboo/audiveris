//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                   F a l s e H e a d T e s t                                    //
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
package org.audiveris.omr.sig;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Class <code>FalseHeadTest</code> checks when a poor head is a false reading of a better one.
 */
public class FalseHeadTest
{
    //~ Methods ------------------------------------------------------------------------------------

    /** A void head found in the ink of a black one. */
    @Test
    public void testFalse ()
    {
        assertTrue(SigReducer.isFalseHead(0.2, 0.75));
        assertTrue(SigReducer.isFalseHead(0.35, 0.78));
    }

    /** Two readings which are close to each other, or two rather good ones. */
    @Test
    public void testDoubtful ()
    {
        assertFalse(SigReducer.isFalseHead(0.35, 0.5));
        assertFalse(SigReducer.isFalseHead(0.45, 0.8));
        assertFalse("The better one", SigReducer.isFalseHead(0.75, 0.2));
    }
}
