//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                S t e m R e p a i r e r T e s t                                 //
//                                                                                                //
//------------------------------------------------------------------------------------------------//
package org.audiveris.omr.sheet.stem;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

import ij.process.ByteProcessor;

import java.awt.Dimension;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.geom.Line2D;
import java.util.ArrayList;
import java.util.List;

/**
 * Tests for the repair of stems printed with cuts: twin stems, and signs next to a stem.
 * <p>
 * Values come from a page with interline 19: a stem is 3 pixels wide, a black head 25 x 21.
 */
public class StemRepairerTest
{
    //~ Methods ------------------------------------------------------------------------------------

    /** The same stem, found from the first head of a chord then from the second one. */
    @Test
    public void sameStemFoundTwice ()
    {
        assertTrue(twins(line(2104, 2875, 2981), line(2105, 2861, 2981)));
        assertTrue(twins(line(1577, 2276, 2363), line(1578, 2300, 2346)));
    }

    /** Stems of a second, on each side of the heads. */
    @Test
    public void stemsAtDifferentAbscissae ()
    {
        assertFalse(twins(line(1577, 2276, 2363), line(1600, 2276, 2363)));
    }

    /** One stem up and one stem down for two voices, in the same column. */
    @Test
    public void stemsOneAboveTheOther ()
    {
        assertFalse(twins(line(1577, 2200, 2270), line(1577, 2280, 2350)));
        assertFalse(twins(line(1577, 2200, 2270), line(1577, 2250, 2320)));
    }

    /** A finger number is isolated, and wider than a stem. */
    @Test
    public void fingerNumber ()
    {
        final ByteProcessor image = blank();
        ink(image, 50, 20, 4, 22); // Vertical bar of the digit 1
        ink(image, 44, 40, 15, 2); // Its foot

        assertEquals(
                new Rectangle(44, 20, 15, 22),
                StemsRetriever.isolatedInk(image, new Rectangle(50, 20, 4, 22), 22, 30));
    }

    /** The end of a stem with its flag is too high for a finger number. */
    @Test
    public void stemWithFlag ()
    {
        final ByteProcessor image = blank();
        ink(image, 50, 20, 3, 60);
        ink(image, 53, 30, 12, 8);

        assertNull(StemsRetriever.isolatedInk(image, new Rectangle(50, 20, 3, 60), 22, 30));
    }

    /** What touches a staff line is not isolated. */
    @Test
    public void touchingStaffLine ()
    {
        final ByteProcessor image = blank();
        ink(image, 50, 20, 4, 22);
        ink(image, 0, 41, 100, 2);

        assertNull(StemsRetriever.isolatedInk(image, new Rectangle(50, 20, 4, 22), 22, 30));
    }

    /** A blotted finger number is higher than wide, a head is wider than high. */
    @Test
    public void digitOrHead ()
    {
        final ByteProcessor digit = blank();
        ink(digit, 40, 20, 19, 25);

        assertEquals(new Dimension(19, 25), size(digit));

        // With a piece of stem
        final ByteProcessor head = blank();
        ink(head, 40, 28, 22, 18);
        ink(head, 40, 20, 3, 8);

        assertEquals(new Dimension(22, 18), size(head));
    }

    /** The next numbers and a ledger are cut at the border of the strip. */
    @Test
    public void digitBetweenDigits ()
    {
        final ByteProcessor digits = blank();
        ink(digits, 40, 20, 19, 25);
        ink(digits, 59, 35, 30, 4);

        assertEquals(new Dimension(23, 25), size(digits));

        final ByteProcessor head = blank();
        ink(head, 40, 28, 22, 18);
        ink(head, 33, 36, 36, 3);

        assertEquals(new Dimension(24, 18), size(head));
    }

    private static Dimension size (ByteProcessor image)
    {
        return StemRepairer.inkSize(
                image,
                new Rectangle(39, 0, 24, 80),
                new Rectangle(46, 33, 10, 8),
                7);
    }

    /** The end of a cut stem, with its flag on the right side, is not a finger number. */
    @Test
    public void flagOrDigit ()
    {
        final Rectangle ink = new Rectangle(50, 20, 12, 20);
        final Rectangle stem = new Rectangle(50, 20, 4, 20);
        final List<Point> flag = new ArrayList<>(); // Going up from the bottom of the stem
        final List<Point> digit = new ArrayList<>(); // Something like a 6 or an 8

        for (int x = 50; x < 62; x++) {
            for (int y = 20; y < 40; y++) {
                if ((x < 54) || (Math.abs((y - 39) + (1.5 * (x - 54))) < 3)) {
                    flag.add(new Point(x, y));
                }

                if ((x < 54) || (x >= 58) || (y < 23) || (y >= 37)) {
                    digit.add(new Point(x, y));
                }
            }
        }

        assertTrue(StemsRetriever.isFlagLike(ink, flag, stem, 4));
        assertFalse(StemsRetriever.isFlagLike(ink, digit, stem, 4));

        // Not the stem, but a piece in the middle, or just the lower part of the left side
        assertFalse(StemsRetriever.isFlagLike(ink, flag, new Rectangle(54, 20, 4, 20), 4));
        assertFalse(StemsRetriever.isFlagLike(ink, flag, new Rectangle(50, 30, 4, 10), 4));
    }

    private static boolean twins (Line2D one,
                                  Line2D two)
    {
        return StemRepairer.areTwins(one, two, 3.8, 0.75)
                && StemRepairer.areTwins(two, one, 3.8, 0.75);
    }

    private static Line2D line (double x,
                                double top,
                                double bottom)
    {
        return new Line2D.Double(x, top, x, bottom);
    }

    private static ByteProcessor blank ()
    {
        final ByteProcessor image = new ByteProcessor(100, 100);
        image.setValue(255);
        image.fill();

        return image;
    }

    private static void ink (ByteProcessor image,
                             int x,
                             int y,
                             int width,
                             int height)
    {
        for (int i = x; i < (x + width); i++) {
            for (int j = y; j < (y + height); j++) {
                image.set(i, j, 0);
            }
        }
    }
}
