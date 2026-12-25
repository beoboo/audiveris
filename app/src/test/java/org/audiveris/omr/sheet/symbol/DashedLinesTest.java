//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                 D a s h e d L i n e s T e s t                                  //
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
package org.audiveris.omr.sheet.symbol;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.awt.Point;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;

/**
 * Unit tests for {@link DashedLines}, with an interline of 20 pixels.
 */
public class DashedLinesTest
{
    private static final DashedLines.Parameters PARAMS = new DashedLines.Parameters(
            60, // maxDashGap
            3, // maxDashShift
            10, // maxEndShift
            10, // maxDashThickness
            2, // minDashLength
            100, // maxDashLength
            16, // maxHookGap
            5, // maxHookShift
            16, // maxHookThickness
            80, // maxHookLength
            24, // maxDensePitch
            7, // maxHeadDx
            120, // maxHeadDy
            6); // minDashCount

    private static final List<Point> NO_HEAD = List.of();

    /** The dots after the "8" of an octave shift. */
    @Test
    public void testDottedLine ()
    {
        final List<Rectangle> items = row(100, 50, 6, 5, 12, 30);
        final DashedLines lines = new DashedLines(items, NO_HEAD, PARAMS);

        assertEquals(1, lines.getLines().size());
        items.forEach(box -> assertTrue(lines.contains(box)));
    }

    /** The line of a scanned page may be slanted. */
    @Test
    public void testSlantedLine ()
    {
        final List<Rectangle> items = row(100, 50, 6, 5, 12, 60);

        for (int i = 0; i < items.size(); i++) {
            items.get(i).y += i / 4;
        }

        final DashedLines lines = new DashedLines(items, NO_HEAD, PARAMS);
        items.forEach(box -> assertTrue(lines.contains(box)));
    }

    /** On a worn print, some dots touch one another. */
    @Test
    public void testTouchingDots ()
    {
        final List<Rectangle> items = new ArrayList<>();
        int x = 100;

        for (int width : new int[] { 9, 20, 42, 20, 31, 9, 20, 20, 9, 9, 75, 20 }) {
            items.add(new Rectangle(x, 50, width, 8));
            x += width + 2;
        }

        final DashedLines lines = new DashedLines(items, NO_HEAD, PARAMS);
        items.forEach(box -> assertTrue(lines.contains(box)));
    }

    /** The distant dashes after "cresc." have generally no head above or below. */
    @Test
    public void testSparseDashes ()
    {
        final List<Rectangle> items = row(100, 50, 12, 2, 50, 20);
        final List<Point> heads = new ArrayList<>();

        for (int x = 106; x < 1100; x += 130) {
            heads.add(new Point(x, 100));
        }

        final DashedLines lines = new DashedLines(items, heads, PARAMS);
        items.forEach(box -> assertTrue(lines.contains(box)));
    }

    /** Tenuto signs are flat and evenly spaced as well, but each one is on a note. */
    @Test
    public void testTenutoSignsAreKept ()
    {
        final List<Rectangle> items = row(100, 50, 24, 4, 50, 12);
        final List<Point> heads = items.stream().map(
                box -> new Point((int) box.getCenterX(), 90)).toList();
        final DashedLines lines = new DashedLines(items, heads, PARAMS);

        assertTrue(lines.getLines().isEmpty());
        items.forEach(box -> assertFalse(lines.contains(box)));
    }

    /** Staccato dots are at least one note head apart, even if the heads are not known. */
    @Test
    public void testStaccatoDotsAreKept ()
    {
        final List<Rectangle> items = row(100, 50, 8, 8, 30, 12);
        final DashedLines lines = new DashedLines(items, NO_HEAD, PARAMS);

        assertTrue(lines.getLines().isEmpty());
    }

    /** A few aligned dots are no line. */
    @Test
    public void testShortRowIsKept ()
    {
        final DashedLines lines = new DashedLines(row(100, 50, 6, 5, 12, 5), NO_HEAD, PARAMS);

        assertTrue(lines.getLines().isEmpty());
    }

    /** The dots of the final hook belong to the line, even a fat one in the corner. */
    @Test
    public void testHook ()
    {
        final List<Rectangle> items = row(100, 50, 6, 5, 12, 30);
        final List<Rectangle> hook = List.of(
                new Rectangle(458, 49, 12, 12),
                new Rectangle(463, 65, 5, 6),
                new Rectangle(465, 76, 5, 6),
                new Rectangle(464, 87, 5, 6));
        items.addAll(hook);
        items.add(new Rectangle(456, 58, 1, 1)); // A speck on the way

        final DashedLines lines = new DashedLines(items, NO_HEAD, PARAMS);
        hook.forEach(box -> assertTrue(lines.contains(box)));
    }

    /** A hook may be just one dot, which continues the line with the same gap. */
    @Test
    public void testHookOfOneDot ()
    {
        final List<Rectangle> items = row(100, 50, 10, 10, 20, 12);
        final Rectangle dot = new Rectangle(321, 70, 10, 10);
        items.add(dot);

        final DashedLines lines = new DashedLines(items, NO_HEAD, PARAMS);
        assertTrue(lines.contains(dot));
    }

    /** At both ends of a dashed slur, the dashes get higher and higher. */
    @Test
    public void testDashedSlur ()
    {
        final List<Rectangle> items = row(100, 50, 16, 5, 26, 14);
        final int[] rises = { 19, 11, 5 };

        for (int i = 0; i < rises.length; i++) {
            items.get(i).y -= rises[i];
            items.get(items.size() - 1 - i).y -= rises[i];
        }

        final DashedLines lines = new DashedLines(items, NO_HEAD, PARAMS);
        items.forEach(box -> assertTrue(lines.contains(box)));
    }

    /** A staccato dot below the line is a sign, even close to the end of the line. */
    @Test
    public void testSignBelowLineIsKept ()
    {
        final List<Rectangle> items = row(100, 50, 6, 5, 12, 30);
        final Rectangle middle = new Rectangle(280, 68, 8, 8);
        final Rectangle end = new Rectangle(448, 68, 8, 8);
        items.add(middle);
        items.add(end);

        final DashedLines lines = new DashedLines(items, NO_HEAD, PARAMS);
        assertEquals(1, lines.getLines().size());
        assertFalse(lines.contains(middle));
        assertFalse(lines.contains(end));
    }

    /** Build a row of similar items. */
    private static List<Rectangle> row (int x,
                                        int y,
                                        int width,
                                        int height,
                                        int pitch,
                                        int count)
    {
        final List<Rectangle> items = new ArrayList<>();

        for (int i = 0; i < count; i++) {
            items.add(new Rectangle(x + (i * pitch), y, width, height));
        }

        return items;
    }
}
