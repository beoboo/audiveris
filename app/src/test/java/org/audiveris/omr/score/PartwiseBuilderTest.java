//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                             P a r t w i s e B u i l d e r T e s t                              //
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

import org.audiveris.omr.math.Rational;
import org.audiveris.omr.score.PartwiseBuilder.ChordSpot;
import org.audiveris.omr.score.PartwiseBuilder.OctaveShiftEnds;
import org.audiveris.proxymusic.Direction;
import org.audiveris.proxymusic.DirectionType;
import org.audiveris.proxymusic.ScorePartwise;
import org.audiveris.proxymusic.util.Marshalling;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import org.w3c.dom.Document;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Arrays;
import java.util.Collections;

import javax.xml.parsers.DocumentBuilderFactory;

/**
 * Unit tests for the clef that {@link PartwiseBuilder} takes as the clef which opens a system,
 * when it was not retrieved as a header clef: it must stand before any chord of its measure;
 * for the chords where the start and the stop of an octave shift are written;
 * and for the words of a direction, such as D.C.
 */
public class PartwiseBuilderTest
{
    //~ Methods ------------------------------------------------------------------------------------

    /** A clef on the left of all the chords of the first measure opens the system. */
    @Test
    public void testIsLeading_beforeChords ()
    {
        assertTrue(PartwiseBuilder.isLeading(224, Arrays.asList(317, 561, 804)));
        assertTrue(PartwiseBuilder.isLeading(224, Collections.emptyList()));
    }

    /** A clef found after a chord is a change within the measure. */
    @Test
    public void testIsLeading_afterChord ()
    {
        assertFalse(PartwiseBuilder.isLeading(700, Arrays.asList(317, 561, 804)));
    }

    /** All voices under the shift are written between start and stop, with their true times. */
    @Test
    public void testOctaveShiftEnds_severalVoices ()
    {
        final ChordSpot a = spot(1, 1, Rational.ZERO, Rational.QUARTER, false);
        final ChordSpot b = spot(1, 1, Rational.HALF, Rational.ONE, true);
        final ChordSpot c = spot(1, 2, Rational.QUARTER, Rational.HALF, true);
        final ChordSpot d = spot(2, 1, Rational.QUARTER, Rational.HALF, true);
        final ChordSpot e = spot(2, 2, Rational.ZERO, Rational.QUARTER, true);
        final ChordSpot f = spot(3, 1, Rational.ZERO, Rational.QUARTER, false);

        assertEquals(
                new OctaveShiftEnds(b, e, Rational.QUARTER.opposite(), Rational.QUARTER),
                OctaveShiftEnds.of(Arrays.asList(a, b, c, d, e, f)));
    }

    /** The start is never written after the stop. */
    @Test
    public void testOctaveShiftEnds_startInLaterVoice ()
    {
        final ChordSpot a = spot(1, 1, Rational.ZERO, Rational.QUARTER, false);
        final ChordSpot b = spot(1, 1, Rational.HALF, Rational.ONE, true);
        final ChordSpot c = spot(1, 2, Rational.ZERO, Rational.QUARTER, false);
        final ChordSpot d = spot(1, 2, Rational.QUARTER, Rational.HALF, true);
        final OctaveShiftEnds ends = OctaveShiftEnds.of(Arrays.asList(a, b, c, d));

        assertEquals(b, ends.start());
        assertEquals(d, ends.stop());
    }

    /** With no written chord under the shift, there is nothing to write. */
    @Test
    public void testOctaveShiftEnds_nothing ()
    {
        assertNull(
                OctaveShiftEnds.of(
                        Arrays.asList(spot(1, 1, Rational.ZERO, Rational.QUARTER, false))));
    }

    /** The words D.C. are written as a words element, in a file that can be read again. */
    @Test
    public void testAddWords ()
        throws Exception
    {
        final DirectionType directionType = new DirectionType();
        PartwiseBuilder.addWords(directionType, "D.C.");

        final Direction direction = new Direction();
        direction.getDirectionType().add(directionType);

        final ScorePartwise.Part.Measure measure = new ScorePartwise.Part.Measure();
        measure.getNoteOrBackupOrForward().add(direction);

        final ScorePartwise.Part part = new ScorePartwise.Part();
        part.getMeasure().add(measure);

        final ScorePartwise score = new ScorePartwise();
        score.getPart().add(part);

        final ByteArrayOutputStream os = new ByteArrayOutputStream();
        Marshalling.marshal(score, os, false, 2);

        // No access to the DTD on the web
        final DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);

        final Document document = factory.newDocumentBuilder().parse(
                new ByteArrayInputStream(os.toByteArray()));
        assertEquals(1, document.getElementsByTagName("words").getLength());
        assertEquals("D.C.", document.getElementsByTagName("words").item(0).getTextContent());
    }

    private static ChordSpot spot (int measure,
                                   int voice,
                                   Rational begin,
                                   Rational end,
                                   boolean inside)
    {
        return new ChordSpot(measure, voice, begin, end, inside, false, null);
    }
}
