//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                  F a l s e M a r k s T e s t                                   //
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
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.audiveris.omr.glyph.Shape;
import org.audiveris.omr.sheet.symbol.FalseMarks.Blob;

import org.junit.Test;

import ij.process.ByteProcessor;

import java.awt.Rectangle;
import java.awt.geom.Line2D;
import java.awt.geom.Point2D;
import java.util.List;

/**
 * Class <code>FalseMarksTest</code> checks how a mark is told from a piece of something else.
 * <p>
 * All sizes are those met on a printed page with an interline of 21 pixels.
 */
public class FalseMarksTest
{
    //~ Static fields/initializers -----------------------------------------------------------------

    private static final int IL = 21;

    /** A light p sign, found in hove.png. */
    private static final String[] NARROW_P = {
            ".............###........",
            "............####........",
            "............####........",
            "............###.........",
            "............##..........",
            "............##..........",
            "...........###..........",
            "...........#########....",
            "..........############..",
            ".........#####...######.",
            "......#######.....#####.",
            ".....########......#####",
            "......#..####......#####",
            ".........###........####",
            ".........###........####",
            ".........###........####",
            ".........##.........###.",
            "........###........####.",
            "........###........####.",
            ".......###.........###..",
            ".......###........###...",
            ".......###........###...",
            "......###........###....",
            "......###.......###.....",
            "......###......####.....",
            ".....####.....###.......",
            ".....#####..####........",
            ".....####....#..........",
            ".....###................",
            "....###.................",
            "....###.................",
            "...####.................",
            "...####.................",
            "..#####.................",
            ".########...............",
            "##########.............." };

    /** A letter b, found in b20-p7. */
    private static final String[] LETTER_B = {
            ".#######...............",
            "#########..............",
            "##########.............",
            "##########.............",
            ".#########.............",
            "..########.............",
            "...#######.............",
            "...#######.............",
            "...######..............",
            "...#######.............",
            "...#######.............",
            "....######.............",
            "...#######.............",
            "...##############......",
            "....###############....",
            "...#################...",
            "...##################..",
            "...#########...######..",
            "...########.....######.",
            "...#######......######.",
            "...#######......#######",
            "...#######......#######",
            "...#######......#######",
            "...#######......#######",
            "...#######......#######",
            "...#######......#######",
            "...#######......#######",
            "..########......######.",
            "..########......######.",
            "..########.....#######.",
            "..########.....######..",
            "..##########.########..",
            "..##################...",
            "..#####..##########....",
            "...###.....#####......." };

    /** The p of "Op.", found in b07-p27. */
    private static final String[] LETTER_P = {
            "......#############....",
            ".....###############...",
            "...##################..",
            "######################.",
            "######################.",
            "#############..#######.",
            ".###########....#######",
            "..#########.....#######",
            "...########.....#######",
            "....#######.....#######",
            "....#######.....#######",
            "....#######.....#######",
            "....#######.....#######",
            "....#######.....#######",
            "....#######.....######.",
            "....#######.....######.",
            "....########...#######.",
            "....#################..",
            "....#################..",
            "....################...",
            "....###############....",
            "....#############......",
            "....######.............",
            "...#######.............",
            "...#######.............",
            "...#######.............",
            "...########............",
            "..#########............",
            ".###########...........",
            ".###########...........",
            ".###########...........",
            ".###########...........",
            "...########............" };

    //~ Methods ------------------------------------------------------------------------------------

    /** Blobs are measured as a whole, and those which go on beyond the window are told. */
    @Test
    public void testBlobs ()
    {
        final ByteProcessor image = image();
        fill(image, 100, 100, 10, 10);
        fill(image, 0, 130, 300, 3); // Staff line

        final List<Blob> blobs = around(image, new Rectangle(100, 100, 10, 5), 40, 40);
        assertEquals(2, blobs.size());

        final Blob dot = FalseMarks.blobOf(blobs);
        assertEquals(new Rectangle(100, 100, 10, 10), dot.box());
        assertEquals(50, dot.inside());
        assertFalse(dot.cut());
        assertTrue(blobs.get(1).cut());
    }

    /** The ball of a "2" is separated from the rest by a white column. */
    @Test
    public void testDigitPiece ()
    {
        final ByteProcessor image = image();
        fill(image, 100, 100, 7, 8);
        fill(image, 108, 98, 13, 24);

        assertTrue(digitPiece(dotBlobs(image, 100, 100, 7, 8)));
    }

    /** A true dot, with a digit above it and a note below. */
    @Test
    public void testDotBelowDigit ()
    {
        final ByteProcessor image = image();
        fill(image, 100, 100, 10, 10);
        fill(image, 96, 65, 18, 24);
        fill(image, 91, 120, 28, 20);

        assertFalse(digitPiece(dotBlobs(image, 100, 100, 10, 10)));
    }

    /** A true dot at the same height as the digit of the next note. */
    @Test
    public void testDotBesideDigit ()
    {
        final ByteProcessor image = image();
        fill(image, 100, 100, 10, 10);
        fill(image, 122, 94, 18, 24);

        assertFalse(digitPiece(dotBlobs(image, 100, 100, 10, 10)));
    }

    /** Augmentation dot before the digit of the next note. */
    @Test
    public void testAugmentationDot ()
    {
        final ByteProcessor image = image();
        fill(image, 100, 100, 9, 10);
        fill(image, 113, 82, 20, 31);

        final List<Blob> blobs = dotBlobs(image, 100, 100, 9, 10);
        assertTrue(FalseMarks.isDigitPiece(blobs, 0.25, IL));
        assertFalse(FalseMarks.isDigitPiece(blobs, 0.1, IL));
    }

    /** Dot after an eighth rest, before a second dot, a parenthesis, or the digit it belongs to. */
    @Test
    public void testAugDigitPiece ()
    {
        final ByteProcessor rest = image();
        fill(rest, 100, 100, 9, 9);
        fill(rest, 78, 95, 18, 36);
        assertTrue(FalseMarks.isDigitPiece(dotBlobs(rest, 100, 100, 9, 9), 0.25, IL));
        assertFalse(FalseMarks.isAugDigitPiece(dotBlobs(rest, 100, 100, 9, 9), IL));

        final ByteProcessor twoDots = image();
        fill(twoDots, 100, 100, 9, 9);
        fill(twoDots, 111, 100, 9, 9);
        assertFalse(FalseMarks.isAugDigitPiece(dotBlobs(twoDots, 100, 100, 9, 9), IL));

        final ByteProcessor parenthesis = image();
        fill(parenthesis, 100, 100, 9, 9);
        fill(parenthesis, 111, 90, 9, 30);
        assertFalse(FalseMarks.isAugDigitPiece(dotBlobs(parenthesis, 100, 100, 9, 9), IL));

        final ByteProcessor digit = image();
        fill(digit, 100, 100, 8, 8);
        fill(digit, 109, 97, 13, 24);
        assertTrue(FalseMarks.isAugDigitPiece(dotBlobs(digit, 100, 100, 8, 8), IL));
    }

    /** The two halves of the bracket around a "3", compared with a letter. */
    @Test
    public void testHalfBracket ()
    {
        final Rectangle three = new Rectangle(98, 98, 18, 30);
        final ByteProcessor image = image();
        fill(image, 100, 100, 14, 22);
        fill(image, 60, 109, 34, 3); // Left half
        fill(image, 60, 109, 3, 14);
        fill(image, 113, 125, 41, 3); // Right half, which starts within the bounds of the sign
        fill(image, 151, 111, 3, 14);

        final List<Blob> halves = around(image, three, 4 * IL, IL);
        assertEquals(3, halves.size());

        for (Blob blob : halves) {
            final boolean isDigit = blob.box().x == 100;
            assertEquals(!isDigit, FalseMarks.isHalfBracket(image, blob, three, IL));
        }

        final ByteProcessor word = image();
        fill(word, 100, 100, 14, 22);
        fill(word, 118, 100, 20, 22);

        for (Blob blob : around(word, three, 4 * IL, IL)) {
            assertFalse(FalseMarks.isHalfBracket(word, blob, three, IL));
        }
    }

    /** The line of an ending is printed as a whole, a slur just crosses the straight line. */
    @Test
    public void testInkAlong ()
    {
        final Line2D line = new Line2D.Double(50, 101, 249, 101);
        final ByteProcessor printed = image();
        fill(printed, 50, 100, 200, 3);
        assertEquals(1.0, FalseMarks.inkAlong(printed, line, IL), 0.01);

        final ByteProcessor dashed = image();

        for (int x = 50; x < 250; x += 20) {
            fill(dashed, x, 100, 10, 3);
        }

        assertEquals(0.5, FalseMarks.inkAlong(dashed, line, IL), 0.01);
        assertEquals(0.0, FalseMarks.inkAlong(image(), line, IL), 0.01);
    }

    /** The ledger between two chords is next to a second head, a tenuto is not. */
    @Test
    public void testBeforeHead ()
    {
        final Rectangle line = new Rectangle(100, 100, 45, 5);

        // Tenuto above a head, with a digit above it
        final ByteProcessor tenuto = image();
        fill(tenuto, 100, 100, 45, 5);
        fill(tenuto, 108, 112, 28, 20);
        fill(tenuto, 115, 70, 15, 24);
        assertFalse(beforeHead(tenuto, line, true));
        assertTrue(beforeHead(tenuto, line, false));

        // Ledger below a black head with its stem
        final ByteProcessor black = image();
        fill(black, 100, 100, 45, 5);
        fill(black, 108, 75, 28, 20);
        fill(black, 133, 25, 3, 60);
        assertTrue(beforeHead(black, line, true));

        // Ledger below a whole note
        final ByteProcessor whole = image();
        fill(whole, 100, 100, 45, 5);
        fill(whole, 105, 75, 36, 4);
        fill(whole, 105, 91, 36, 4);
        fill(whole, 105, 75, 10, 20);
        fill(whole, 131, 75, 10, 20);
        assertTrue(beforeHead(whole, line, true));
    }

    /** The line of an ending is alone, with some text below. */
    @Test
    public void testStaffLine ()
    {
        final Line2D line = new Line2D.Double(50, 51, 249, 51);
        final ByteProcessor ending = image();
        fill(ending, 50, 50, 200, 3);
        fill(ending, 60, 65, 100, 24);
        assertFalse(FalseMarks.isStaffLine(ending, line, IL));

        // The first line of a staff, then the middle one
        final ByteProcessor staff = image();

        for (int i = 0; i < 5; i++) {
            fill(staff, 0, 50 + (i * IL), 300, 3);
        }

        assertTrue(FalseMarks.isStaffLine(staff, line, IL));

        final Line2D middle = new Line2D.Double(50, 51 + (2 * IL), 249, 51 + (2 * IL));
        assertTrue(FalseMarks.isStaffLine(staff, middle, IL));
    }

    /** The leg of an ending starts at its line, a bar line between two staves crosses it. */
    @Test
    public void testInkBeyond ()
    {
        final Point2D corner = new Point2D.Double(101, 101);
        final ByteProcessor bracket = image();
        fill(bracket, 100, 100, 150, 3);
        fill(bracket, 100, 100, 3, 80);
        assertEquals(0.0, FalseMarks.inkBeyond(bracket, corner, IL, -2.0), 0.01);
        assertEquals(1.0, FalseMarks.inkBeyond(bracket, corner, IL, 2.5), 0.01);

        final ByteProcessor crossed = image();
        fill(crossed, 100, 100, 150, 3);
        fill(crossed, 100, 50, 3, 150);
        assertEquals(1.0, FalseMarks.inkBeyond(crossed, corner, IL, -2.0), 0.01);
    }

    /** Period after "cresc". */
    @Test
    public void testPeriod ()
    {
        final ByteProcessor image = image();
        fill(image, 85, 86, 12, 23);
        fill(image, 103, 101, 8, 8);

        final Rectangle box = new Rectangle(103, 101, 8, 8);
        assertTrue(FalseMarks.isNextToSign(box, dotBlobs(image, 103, 101, 8, 8), true, IL));

        // Nothing but a small speck
        final ByteProcessor alone = image();
        fill(alone, 95, 100, 3, 3);
        fill(alone, 103, 101, 8, 8);
        assertFalse(FalseMarks.isNextToSign(box, dotBlobs(alone, 103, 101, 8, 8), true, IL));
    }

    /** True dot on the right of digit 1, and point after digit 1. */
    @Test
    public void testDotAfterOne ()
    {
        final ByteProcessor middle = image();
        fill(middle, 81, 90, 15, 21);
        fill(middle, 100, 94, 9, 11);
        assertFalse(digitPiece(dotBlobs(middle, 100, 94, 9, 11)));

        final ByteProcessor base = image();
        fill(base, 81, 90, 15, 21);
        fill(base, 100, 103, 8, 8);
        assertTrue(digitPiece(dotBlobs(base, 100, 103, 8, 8)));
    }

    /** True dot between a digit and the chord below, and point of an i below the staff. */
    @Test
    public void testSignAboveOrBelow ()
    {
        final Rectangle box = new Rectangle(100, 100, 10, 11);
        final ByteProcessor digit = image();
        fill(digit, 90, 72, 21, 24);
        fill(digit, 100, 100, 10, 11);
        assertFalse(
                FalseMarks.isNextToSign(box, dotBlobs(digit, 100, 100, 10, 11), true, IL));

        final ByteProcessor letter = image();
        fill(letter, 98, 115, 9, 16);
        fill(letter, 100, 100, 10, 11);
        assertTrue(
                FalseMarks.isNextToSign(box, dotBlobs(letter, 100, 100, 10, 11), false, IL));
    }

    /** Tenuto, or dash, or bar between two digits. */
    @Test
    public void testLoneLine ()
    {
        final Rectangle line = new Rectangle(100, 100, 24, 5);

        // Above a head
        final ByteProcessor tenuto = image();
        fill(tenuto, 100, 100, 24, 5);
        fill(tenuto, 98, 115, 28, 20);
        assertNull(lone(tenuto, line, false));
        assertNull(lone(tenuto, line, true));

        // Below the digit of the same note
        fill(tenuto, 103, 70, 18, 24);
        fill(tenuto, 0, 112, 300, 3);
        assertNull(lone(tenuto, line, false));

        // Nothing around
        final ByteProcessor dash = image();
        fill(dash, 100, 100, 24, 5);
        assertNull(lone(dash, line, false));
        assertNotNull(lone(dash, line, true));

        // Alternate fingerings
        final ByteProcessor fraction = image();
        fill(fraction, 100, 100, 24, 5);
        fill(fraction, 103, 70, 18, 24);
        fill(fraction, 103, 112, 18, 24);
        assertNotNull(lone(fraction, line, false));

        // Two dashes
        final ByteProcessor dashes = image();
        fill(dashes, 100, 100, 24, 5);
        fill(dashes, 101, 125, 26, 4);
        assertNotNull(lone(dashes, line, false));

        // Too short for a tenuto
        final ByteProcessor small = image();
        fill(small, 100, 100, 18, 5);
        assertNotNull(lone(small, new Rectangle(100, 100, 18, 5), false));
    }

    /** The "p" of a word, compared with a <i>p</i>, perhaps followed by a word. */
    @Test
    public void testWord ()
    {
        // più: 3 letters
        final ByteProcessor word = image();
        fill(word, 100, 100, 20, 34);
        fill(word, 124, 100, 9, 23);
        fill(word, 137, 100, 14, 23);
        assertTrue(inWord(word, new Rectangle(100, 100, 20, 34)));
        assertTrue(inWord(word, new Rectangle(124, 100, 9, 23)));
        assertTrue(inWord(word, new Rectangle(137, 100, 14, 23)));

        // The sign may be made of several letters
        fill(word, 155, 100, 14, 23);
        assertTrue(inWord(word, new Rectangle(100, 100, 33, 34)));

        // p dolce
        final ByteProcessor sign = image();
        fill(sign, 100, 100, 47, 40);
        fill(sign, 161, 98, 20, 35);
        fill(sign, 184, 110, 12, 23);
        assertFalse(inWord(sign, new Rectangle(100, 100, 47, 40)));

        // mf, where just the f was recognized
        final ByteProcessor mf = image();
        fill(mf, 100, 100, 28, 23);
        fill(mf, 131, 90, 30, 40);
        assertFalse(inWord(mf, new Rectangle(131, 90, 30, 40)));
    }

    /** A <i>p</i> right before a word, compared with a word that starts with p. */
    @Test
    public void testSignThenWord ()
    {
        final Rectangle p = new Rectangle(100, 100, 24, 34);

        // p slentando
        final ByteProcessor sign = image();
        fill(sign, 100, 100, 24, 34);
        fill(sign, 131, 100, 12, 23); // Gap 7
        fill(sign, 145, 92, 6, 31);
        fill(sign, 153, 100, 14, 23);
        assertFalse(inWord(sign, p));

        // più lento
        final ByteProcessor word = image();
        fill(word, 100, 100, 24, 34);
        fill(word, 126, 100, 6, 23); // Gap 2
        fill(word, 134, 100, 14, 23);
        assertTrue(inWord(word, p));

        // The same gap, before other letters just as spaced
        final ByteProcessor spaced = image();
        fill(spaced, 100, 100, 24, 34);
        fill(spaced, 131, 100, 6, 23);
        fill(spaced, 144, 100, 14, 23);
        fill(spaced, 165, 100, 14, 23);
        assertTrue(inWord(spaced, p));
    }

    /** A sign between two parentheses, compared with three letters. */
    @Test
    public void testParentheses ()
    {
        final Rectangle p = new Rectangle(100, 100, 24, 30);
        final ByteProcessor sign = image();
        fill(sign, 100, 100, 24, 30);
        fill(sign, 86, 95, 9, 34);
        fill(sign, 129, 95, 9, 34);
        assertFalse(inWord(sign, p));

        final ByteProcessor word = image();
        fill(word, 100, 100, 24, 30);
        fill(word, 80, 100, 15, 23);
        fill(word, 129, 100, 15, 23);
        assertTrue(inWord(word, p));
    }

    /** Two letters of a word, and the high f of a sign next to a word. */
    @Test
    public void testHighLetter ()
    {
        final ByteProcessor image = image();
        fill(image, 100, 80, 30, 50);
        fill(image, 133, 100, 14, 23);
        fill(image, 150, 100, 14, 23);
        assertFalse(inWord(image, new Rectangle(100, 80, 30, 50), Shape.DYNAMICS_F));
    }

    /** Two fingering digits, compared with two letters side by side. */
    @Test
    public void testDigitStack ()
    {
        final ByteProcessor stack = image();
        fill(stack, 100, 60, 15, 24);
        fill(stack, 101, 88, 16, 24);
        final Rectangle box = new Rectangle(100, 60, 17, 52);
        assertTrue(FalseMarks.isDigitStack(box, around(stack, box, 5 * IL, IL), IL));

        final ByteProcessor row = image();
        fill(row, 100, 60, 15, 24);
        fill(row, 118, 60, 16, 24);
        final Rectangle line = new Rectangle(100, 60, 34, 24);
        assertFalse(FalseMarks.isDigitStack(line, around(row, line, 5 * IL, IL), IL));
    }

    /** The ball of a "3" in one piece, a true dot that touches a digit, and a dot alone. */
    @Test
    public void testInDigit ()
    {
        // Ball on the left
        final ByteProcessor three = image();
        fill(three, 100, 100, 8, 8);
        fill(three, 108, 95, 8, 24);
        final Rectangle ball = new Rectangle(100, 100, 8, 8);
        assertTrue(inDigit(three, ball, null));
        assertFalse(inDigit(three, ball, new Rectangle(98, 105, 28, 90)));

        // Dot in the middle, below the digit
        final ByteProcessor joined = image();
        fill(joined, 100, 80, 16, 20);
        fill(joined, 103, 100, 9, 9);
        assertFalse(inDigit(joined, new Rectangle(103, 100, 9, 9), null));

        final ByteProcessor dot = image();
        fill(dot, 100, 100, 9, 9);
        assertFalse(inDigit(dot, new Rectangle(100, 100, 9, 9), null));
    }

    /** The top of a "5", in the middle of the digit, and a whole digit. */
    @Test
    public void testTopOfDigit ()
    {
        final ByteProcessor image = image();
        fill(image, 101, 100, 14, 6);
        fill(image, 101, 106, 3, 5);
        fill(image, 100, 111, 16, 12);
        assertTrue(inDigit(image, new Rectangle(101, 100, 14, 8), null));
        assertTrue(inDigit(image, new Rectangle(100, 100, 16, 23), null));
    }

    /** A dot right above or below a black head belongs to this head, whatever its link says. */
    @Test
    public void testNextToHead ()
    {
        final Rectangle dot = new Rectangle(100, 100, 7, 7);
        final ByteProcessor below = image();
        fill(below, 100, 100, 7, 7);
        fill(below, 91, 72, 26, 18);
        assertTrue(FalseMarks.isNextToHead(below, dot, IL));

        final ByteProcessor above = image();
        fill(above, 100, 100, 7, 7);
        fill(above, 91, 118, 26, 18);
        assertTrue(FalseMarks.isNextToHead(above, dot, IL));

        final ByteProcessor far = image();
        fill(far, 100, 100, 7, 7);
        fill(far, 91, 140, 26, 18);
        assertFalse(FalseMarks.isNextToHead(far, dot, IL));

        // Just a beam
        final ByteProcessor beam = image();
        fill(beam, 100, 100, 7, 7);
        fill(beam, 50, 115, 100, 11);
        assertFalse(FalseMarks.isNextToHead(beam, dot, IL));

        // Just a staff line
        final ByteProcessor line = image();
        fill(line, 100, 100, 7, 7);
        fill(line, 0, 115, 300, 3);
        assertFalse(FalseMarks.isNextToHead(line, dot, IL));
    }

    /** A "2" in three pieces, compared with a tenuto below a dot and with a speck near a dot. */
    @Test
    public void testBrokenDigit ()
    {
        final ByteProcessor digit = image();
        fill(digit, 100, 100, 8, 9);
        fill(digit, 109, 98, 6, 11);
        fill(digit, 100, 111, 15, 9);
        assertTrue(FalseMarks.isBrokenDigit(dotBlobs(digit, 100, 100, 8, 9), IL));

        final ByteProcessor portato = image();
        fill(portato, 107, 100, 10, 10);
        fill(portato, 100, 116, 26, 5);
        assertFalse(FalseMarks.isBrokenDigit(dotBlobs(portato, 107, 100, 10, 10), IL));

        final ByteProcessor speck = image();
        fill(speck, 100, 100, 10, 10);
        fill(speck, 112, 104, 3, 3);
        assertFalse(FalseMarks.isBrokenDigit(dotBlobs(speck, 100, 100, 10, 10), IL));
    }

    /** A narrow p sign is high and slanted. */
    @Test
    public void testNarrowPiano ()
    {
        assertTrue(FalseMarks.isNarrowPiano(MarkShapeTest.glyph(NARROW_P), 20));
        assertFalse(FalseMarks.isNarrowPiano(MarkShapeTest.glyph(LETTER_B), 20));
        assertFalse(FalseMarks.isNarrowPiano(MarkShapeTest.glyph(LETTER_P), 20));
        assertFalse(FalseMarks.isNarrowPiano(null, 20));
    }

    /** The right stroke of a worn digit 2, next to its left ball. */
    @Test
    public void testStroke ()
    {
        final ByteProcessor digit = image();
        fill(digit, 100, 100, 7, 11);
        fill(digit, 92, 101, 5, 8);
        assertTrue(FalseMarks.isStroke(dotBlobs(digit, 100, 100, 7, 11), IL));

        // Two round dots, side by side
        final ByteProcessor dots = image();
        fill(dots, 100, 100, 8, 9);
        fill(dots, 88, 100, 8, 9);
        assertFalse(FalseMarks.isStroke(dotBlobs(dots, 100, 100, 8, 9), IL));

        // A high dot, all alone
        final ByteProcessor alone = image();
        fill(alone, 100, 100, 6, 10);
        assertFalse(FalseMarks.isStroke(dotBlobs(alone, 100, 100, 6, 10), IL));
    }

    /** A wedge is convex, while a digit is not. */
    @Test
    public void testSolidity ()
    {
        final ByteProcessor wedge = image();
        final ByteProcessor angle = image();

        for (int i = 0; i < 24; i++) {
            final int half = (24 - i) / 4;
            fill(wedge, 100 - half, 100 + i, (2 * half) + 1, 1);
        }

        fill(angle, 100, 100, 3, 24);
        fill(angle, 100, 121, 15, 3);

        assertEquals(0.8715, FalseMarks.solidity(wedge, new Rectangle(94, 100, 13, 24)), 0.0001);
        assertEquals(0.4615, FalseMarks.solidity(angle, new Rectangle(100, 100, 15, 24)), 0.0001);

        final ByteProcessor square = image();
        fill(square, 100, 100, 10, 10);
        assertEquals(1, FalseMarks.solidity(square, new Rectangle(95, 95, 20, 20)), 0);
    }

    private static boolean beforeHead (ByteProcessor image,
                                       Rectangle line,
                                       boolean above)
    {
        return FalseMarks.isBeforeHead(image, line, around(image, line, 2 * IL, 2 * IL), above, IL);
    }

    private static List<Blob> around (ByteProcessor image,
                                      Rectangle box,
                                      int dx,
                                      int dy)
    {
        return FalseMarks.blobsAround(image, box, dx, dy);
    }

    private static boolean digitPiece (List<Blob> blobs)
    {
        return FalseMarks.isDigitPiece(blobs, 0.25, IL);
    }

    private static List<Blob> dotBlobs (ByteProcessor image,
                                        int x,
                                        int y,
                                        int width,
                                        int height)
    {
        return around(image, new Rectangle(x, y, width, height), 3 * IL, 2 * IL);
    }

    private static void fill (ByteProcessor image,
                              int x0,
                              int y0,
                              int width,
                              int height)
    {
        for (int x = x0; x < (x0 + width); x++) {
            for (int y = y0; y < (y0 + height); y++) {
                image.set(x, y, 0);
            }
        }
    }

    private static ByteProcessor image ()
    {
        final ByteProcessor image = new ByteProcessor(300, 200);
        image.setValue(255);
        image.fill();

        return image;
    }

    private static boolean inWord (ByteProcessor image,
                                   Rectangle box)
    {
        return inWord(image, box, Shape.DYNAMICS_P);
    }

    private static boolean inWord (ByteProcessor image,
                                   Rectangle box,
                                   Shape shape)
    {
        return FalseMarks.isInWord(box, around(image, box, 5 * IL, IL), shape, IL);
    }

    private static boolean inDigit (ByteProcessor image,
                                    Rectangle dot,
                                    Rectangle chord)
    {
        return FalseMarks.isInDigit(dot, around(image, dot, 3 * IL, 2 * IL), chord, IL);
    }

    private static String lone (ByteProcessor image,
                                Rectangle line,
                                boolean isFar)
    {
        return FalseMarks.checkLoneLine(line, around(image, line, 2 * IL, 2 * IL), isFar, IL);
    }
}
