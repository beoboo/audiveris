//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                   M a r k S h a p e T e s t                                    //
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

import org.audiveris.omr.classifier.Evaluation;
import org.audiveris.omr.glyph.Glyph;
import org.audiveris.omr.glyph.Shape;
import org.audiveris.omr.run.Orientation;
import org.audiveris.omr.run.RunTableFactory;
import static org.audiveris.omr.sheet.symbol.FlagShapeTest.pixels;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import ij.process.ByteProcessor;

/**
 * Unit tests for {@link MarkShape}, with marks found in Schumann op. 68 no. 2.
 */
public class MarkShapeTest
{
    //~ Static fields/initializers -----------------------------------------------------------------

    private static final int INTERLINE = 20;

    /** A marcato below the chord, with a tiny cut in its thin stroke. */
    private static final String[] BELOW = {
            ".###.............",
            "######........###",
            "######........###",
            "#######.......###",
            "#######.......##.",
            ".######......###.",
            ".#######.....##..",
            "..######....###..",
            "..######....##...",
            "...######........",
            "...######........",
            "....#########....",
            "....#########....",
            "....#########....",
            "....########.....",
            ".....######......",
            ".....######......",
            "......#####......",
            "......####.......",
            "......####.......",
            ".......###.......",
            ".......##........" };

    /** The same sign, with a staff line removed across it. */
    private static final String[] CUT_BELOW = {
            "##...............",
            "######...........",
            "#######........##",
            "#######.......###",
            "#######.......###",
            ".#######......##.",
            "..##..##......##.",
            "..######.....###.",
            "..#######....###.",
            "..#######.....##.",
            "..#########...##.",
            "..#########...##.",
            "..#########...##.",
            ".....#######..##.",
            ".....#######.....",
            ".....######......",
            ".....###.##......",
            "......#####......",
            "......#####......",
            "......####.......",
            "......###........",
            "......###........",
            ".......##........" };

    /** The same sign, whose thin stroke is not printed at all. */
    private static final String[] HALF = {
            ".##..........",
            "######.......",
            "#######......",
            ".######......",
            ".######......",
            "..#####......",
            "...#####.....",
            "...#####.....",
            "...######....",
            "...######....",
            "....#########",
            "....#########",
            ".....#######.",
            ".....######..",
            ".....######..",
            "......#####..",
            ".......####..",
            ".......###...",
            ".......###...",
            ".......###..." };

    /** A marcato above the chord, touched by the digit 5. */
    private static final String[] TOUCHED = {
            "..##........###...",
            "..#############...",
            "..#############...",
            "..############....",
            "..###########.....",
            "..##########......",
            "..########........",
            "..##..............",
            "..##..............",
            "..##..#####.......",
            "..###########.....",
            "..############....",
            "..#############...",
            "..........#####...",
            "...........####...",
            "...........####...",
            "######.....####...",
            "######.....####...",
            "######.....####...",
            "#####.....#####...",
            ".####....#####....",
            "..##########......",
            "...########.......",
            "....##..###.......",
            "........###.......",
            ".......####.......",
            ".......####.......",
            "......#####.......",
            "......#####.......",
            "......######......",
            ".....########.....",
            ".....########.....",
            ".....########.....",
            "....#########.....",
            "....##########....",
            "...###..######....",
            "...###..#######...",
            "..####..#######...",
            "..###...########..",
            ".####....#######..",
            ".###......######..",
            "####......#######.",
            "####......#######.",
            "###........#######",
            "##..........######" };

    /** A letter A. */
    private static final String[] LETTER_A = {
            ".......###.......",
            ".......###.......",
            "......#####......",
            "......#####......",
            "......##.##......",
            ".....###.###.....",
            ".....##...##.....",
            ".....##...##.....",
            "....###...###....",
            "....##.....##....",
            "....##.....##....",
            "...###.....###...",
            "...###########...",
            "...###########...",
            "..###.......###..",
            "..##.........##..",
            "..##.........##..",
            ".###.........###.",
            ".##...........##.",
            "###...........###",
            "##.............##" };

    /** A tenuto line. */
    private static final String[] TENUTO = {
            "........................###",
            "..#########################",
            ".##########################",
            ".########################..",
            "########################..." };

    /** A digit 4, found in b26-p18. */
    private static final String[] DIGIT_4 = {
            ".......#####.....",
            "......#######....",
            "......#######....",
            "......######.....",
            "......######.....",
            "......######.....",
            ".....#########...",
            ".....#########...",
            "....##########...",
            "....####.#####...",
            "...####...####...",
            "...###...#####...",
            "..###....######..",
            ".###.....#######.",
            ".####.###########",
            "#################",
            ".####..#########.",
            ".........######..",
            ".........######..",
            ".........######..",
            "........#######..",
            ".......#######...",
            "........##......." };

    /** A blurred digit 4, found in b26-p18. */
    private static final String[] BOLD_4 = {
            "........#.........",
            "........###.......",
            "........#####.....",
            "........######....",
            "........#######...",
            ".......########...",
            "......#########...",
            "......########....",
            ".....########.....",
            ".....########.....",
            ".....########.....",
            ".....#########....",
            "....###########...",
            "....#############.",
            "#################.",
            "#################.",
            "#################.",
            "#################.",
            "####...##########.",
            "##################",
            "##################",
            "........########..",
            ".........######...",
            ".........######...",
            "........#######...",
            ".......#########..",
            ".......#########.." };

    /** A digit 2, found in b12-p46. */
    private static final String[] DIGIT_2 = {
            "..........###......",
            "..........####.....",
            "...........#####...",
            "...........######..",
            "...........#######.",
            "...........#######.",
            "...........#######.",
            "..........#######..",
            ".........########..",
            "........#######....",
            "......########.....",
            ".....###...........",
            "....###..........##",
            "...####.........###",
            "..################.",
            "..################.",
            ".###..############.",
            ".###...##########..",
            "###.....########...",
            "###......######...." };

    /** An eighth rest. */
    private static final String[] EIGHTH_REST = {
            ".....................##.",
            "....######...........###",
            "..#########.........####",
            ".###########.......####.",
            ".###########.......####.",
            "#############.....#####.",
            "#############....#####..",
            "#############....#####..",
            ".############....#####..",
            ".###########.....####...",
            "..###########.....###...",
            "...##########.....###...",
            "....#########....###....",
            ".......####......###....",
            ".................###....",
            ".................###....",
            "...............#####....",
            "...............#####....",
            "...............#####....",
            "...............###......",
            "...............###......",
            "..............####......",
            "..............###.......",
            "..............###.......",
            ".............####.......",
            ".............###........",
            ".............###........",
            ".............###........",
            "............###.........",
            "............###.........",
            "............###.........",
            "...........###..........",
            "...........###..........",
            "...........###..........",
            "..........###...........",
            "..........###...........",
            "..........###...........",
            "..........##............",
            "...........#............" };

    //~ Methods ------------------------------------------------------------------------------------

    /** The sign is recognized with small defects, but not when one stroke is missing. */
    @Test
    public void testMarcatoBelow ()
    {
        assertTrue(MarkShape.isMarcato(pixels(BELOW), false, INTERLINE));
        assertTrue(MarkShape.isMarcato(pixels(CUT_BELOW), false, INTERLINE));
        assertFalse(MarkShape.isMarcato(pixels(HALF), false, INTERLINE));
        assertFalse(MarkShape.isMarcato(pixels(BELOW), true, INTERLINE));
    }

    /** The two strokes of a letter join again. */
    @Test
    public void testLetter ()
    {
        assertFalse(MarkShape.isMarcato(pixels(LETTER_A), true, INTERLINE));
    }

    /** In a digit, the strokes join again, or only one is left. */
    @Test
    public void testDigits ()
    {
        for (String[] digit : new String[][] { DIGIT_4, BOLD_4, DIGIT_2 }) {
            assertFalse(MarkShape.isMarcato(pixels(digit), true, INTERLINE));
            assertFalse(MarkShape.isMarcato(pixels(digit), false, INTERLINE));
        }
    }

    /** The sign must have the size of a sign. */
    @Test
    public void testSize ()
    {
        assertFalse(MarkShape.isMarcato(pixels(BELOW), false, INTERLINE / 2));
        assertFalse(MarkShape.isMarcato(pixels(BELOW), false, INTERLINE * 2));
    }

    /** The digit is left out. */
    @Test
    public void testRemoveDigit ()
    {
        final Glyph glyph = glyph(TOUCHED);
        final Glyph mark = MarkShape.removeDigit(glyph, INTERLINE);

        assertTrue(mark.getHeight() < 25);
        assertEquals(TOUCHED.length, mark.getTop() + mark.getHeight());
        assertTrue(MarkShape.isMarcato(mark, Shape.MARCATO, INTERLINE));

        final Glyph alone = glyph(BELOW);
        assertSame(alone, MarkShape.removeDigit(alone, INTERLINE));
    }

    /** The leg of an eighth rest is not a digit. */
    @Test
    public void testEighthRest ()
    {
        final Glyph rest = glyph(EIGHTH_REST);
        assertSame(rest, MarkShape.removeDigit(rest, INTERLINE));
    }

    /** A marcato is nothing else, and a better grade of the classifier is kept. */
    @Test
    public void testEvaluateMarcato ()
    {
        final Evaluation[] weak = { new Evaluation(Shape.DIGIT_1, 0.5), new Evaluation(
                Shape.MARCATO_BELOW,
                0.2) };
        final Evaluation[] evals = MarkShape.evaluate(glyph(BELOW), weak, INTERLINE);

        assertEquals(1, evals.length);
        assertEquals(Shape.MARCATO_BELOW, evals[0].shape);
        assertEquals(0.6, evals[0].grade, 0.001);

        final Evaluation[] good = { new Evaluation(Shape.MARCATO_BELOW, 0.75) };
        assertEquals(0.75, MarkShape.evaluate(glyph(BELOW), good, INTERLINE)[0].grade, 0.001);
    }

    /** A tenuto is horizontal, a tremolo stroke is not. */
    @Test
    public void testTenuto ()
    {
        assertTrue(MarkShape.isTenuto(pixels(TENUTO), INTERLINE));

        final boolean[][] slanted = new boolean[8][26];

        for (int x = 0; x < 26; x++) {
            for (int y = 0; y < 4; y++) {
                slanted[y + (x / 6)][x] = true;
            }
        }

        assertFalse(MarkShape.isTenuto(slanted, INTERLINE));

        final Evaluation[] weak = { new Evaluation(Shape.TREMOLO_1, 0.5) };
        final Evaluation[] evals = MarkShape.evaluate(glyph(TENUTO), weak, INTERLINE);

        assertEquals(2, evals.length);
        assertEquals(Shape.TENUTO, evals[0].shape);
        assertEquals(Shape.TREMOLO_1, evals[1].shape);
    }

    /** Build a glyph, at the origin. */
    static Glyph glyph (String[] drawing)
    {
        final boolean[][] rows = pixels(drawing);
        final ByteProcessor buffer = new ByteProcessor(rows[0].length, rows.length);

        for (int y = 0; y < rows.length; y++) {
            for (int x = 0; x < rows[y].length; x++) {
                buffer.set(x, y, rows[y][x] ? 0 : 255);
            }
        }

        return new Glyph(0, 0, new RunTableFactory(Orientation.VERTICAL).createTable(buffer));
    }
}
