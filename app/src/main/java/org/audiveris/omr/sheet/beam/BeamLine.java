//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                         B e a m L i n e                                        //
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

import org.audiveris.omr.util.Vip;

import java.awt.geom.Line2D;
import java.util.ArrayList;
import java.util.List;

/**
 * Class <code>BeamLine</code> represents a sequence of aligned BeamItem instances.
 * There may be one or several BeamLine instances in a BeamStructure, one for each index.
 *
 * @author Hervé Bitteur
 */
public class BeamLine
        implements Vip
{
    //~ Instance fields ----------------------------------------------------------------------------

    /** Items that compose the line, from left to right. */
    private final List<BeamItem> items = new ArrayList<>();

    /** VIP flag. */
    private boolean vip;

    /** The median line from left item to right item. */
    final Line2D median;

    /** The constant height of the line. */
    final double height;

    //~ Constructors -------------------------------------------------------------------------------

    /**
     * Creates a new BeamLine object.
     *
     * @param median the global line
     * @param height constant height for the line
     */
    public BeamLine (Line2D median,
                     double height)
    {
        this.median = median;
        this.height = height;
    }

    //~ Methods ------------------------------------------------------------------------------------

    /**
     * @return the items
     */
    public List<BeamItem> getItems ()
    {
        return items;
    }

    //-------//
    // isVip //
    //-------//
    @Override
    public boolean isVip ()
    {
        return vip;
    }

    //--------//
    // setVip //
    //--------//
    @Override
    public void setVip (boolean vip)
    {
        this.vip = vip;
    }

    //---------//
    // shifted //
    //---------//
    /**
     * Report a line parallel to this one, with one item over the whole range of its items.
     * <p>
     * This is meant for the split of stuck beams: since they form a single glyph, any gap between
     * items is just an artifact, typically due to a stem crossing the beams.
     *
     * @param dy        vertical shift
     * @param newHeight height for the new line
     * @return the shifted line
     */
    BeamLine shifted (double dy,
                      double newHeight)
    {
        final BeamLine line = new BeamLine(shifted(median, dy), newHeight);
        line.setVip(vip);

        if (!items.isEmpty()) {
            final Line2D first = items.get(0).median;
            final Line2D last = items.get(items.size() - 1).median;
            line.items.add(
                    new BeamItem(
                            shifted(new Line2D.Double(first.getP1(), last.getP2()), dy),
                            newHeight));
        }

        return line;
    }

    private static Line2D shifted (Line2D line,
                                   double dy)
    {
        return new Line2D.Double(
                line.getX1(),
                line.getY1() + dy,
                line.getX2(),
                line.getY2() + dy);
    }

    //----------//
    // toString //
    //----------//
    @Override
    public String toString ()
    {
        StringBuilder sb = new StringBuilder();

        for (BeamItem item : items) {
            sb.append(" ").append(item);
        }

        return sb.toString();
    }
}
