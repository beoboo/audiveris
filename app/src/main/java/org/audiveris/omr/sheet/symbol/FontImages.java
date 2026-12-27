//------------------------------------------------------------------------------------------------//
//                                                                                                //
//                                      F o n t I m a g e s                                       //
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

import org.audiveris.omr.glyph.Shape;
import org.audiveris.omr.ui.symbol.MusicFamily;
import org.audiveris.omr.ui.symbol.MusicFont;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.font.TextLayout;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/**
 * Class <code>FontImages</code> provides the reduced images of a symbol in several music fonts,
 * and compares them with the ink of a sheet.
 * <p>
 * A reduced image is an array of cells, row after row.
 * A cell contains the ratio of ink in the related area of the symbol bounds.
 * All images are blurred, to allow for slight differences between engravings.
 */
public abstract class FontImages
{
    //~ Static fields/initializers -----------------------------------------------------------------

    /** The fonts which provide the models. */
    private static final MusicFamily[] FAMILIES = new MusicFamily[] {
            MusicFamily.Bravura,
            MusicFamily.Leland,
            MusicFamily.FinaleJazz };

    /** Size of a cell when a symbol is painted. */
    private static final int ZOOM = 8;

    //~ Constructors -------------------------------------------------------------------------------

    /** Not meant to be instantiated. */
    private FontImages ()
    {
    }

    //~ Static Methods -----------------------------------------------------------------------------

    //-----------//
    // correlate //
    //-----------//
    /**
     * Report the correlation between two images of the same size.
     *
     * @param one first image
     * @param two second image
     * @return the correlation, from -1 to 1
     */
    public static double correlate (double[] one,
                                    double[] two)
    {
        double mean1 = 0;
        double mean2 = 0;

        for (int i = 0; i < one.length; i++) {
            mean1 += one[i] / one.length;
            mean2 += two[i] / one.length;
        }

        double s11 = 0;
        double s22 = 0;
        double s12 = 0;

        for (int i = 0; i < one.length; i++) {
            final double d1 = one[i] - mean1;
            final double d2 = two[i] - mean2;
            s11 += d1 * d1;
            s22 += d2 * d2;
            s12 += d1 * d2;
        }

        return ((s11 == 0) || (s22 == 0)) ? 0 : (s12 / Math.sqrt(s11 * s22));
    }

    //-----------//
    // getImages //
    //-----------//
    /**
     * Report the reduced images of the provided shape in the known fonts.
     *
     * @param shape the shape to paint
     * @param cols  width of the reduced images
     * @param rows  height of the reduced images
     * @return the list of images, one per font
     */
    public static List<double[]> getImages (Shape shape,
                                            int cols,
                                            int rows)
    {
        return getImages(shape, cols, rows, new Insets(0, 0, 0, 0));
    }

    /**
     * Report the reduced images of the provided shape in the known fonts, with a white margin.
     *
     * @param shape  the shape to paint
     * @param cols   width of the shape in the reduced images
     * @param rows   height of the shape in the reduced images
     * @param margin number of white cells to be added on each side
     * @return the list of images, one per font
     */
    public static List<double[]> getImages (Shape shape,
                                            int cols,
                                            int rows,
                                            Insets margin)
    {
        final int fullCols = margin.left + cols + margin.right;
        final int fullRows = margin.top + rows + margin.bottom;
        final List<double[]> images = new ArrayList<>();

        for (MusicFamily family : FAMILIES) {
            final double[] cells = paint(shape, family, cols, rows);
            final double[] full = new double[fullCols * fullRows];

            for (int r = 0; r < rows; r++) {
                System.arraycopy(
                        cells,
                        r * cols,
                        full,
                        ((margin.top + r) * fullCols) + margin.left,
                        cols);
            }

            images.add(smooth(full, fullCols, fullRows));
        }

        return images;
    }

    //-------//
    // paint //
    //-------//
    /**
     * Paint a shape with the provided font, to fill the reduced image.
     *
     * @param shape  the shape to paint
     * @param family the music family
     * @param cols   width of the reduced image
     * @param rows   height of the reduced image
     * @return ink ratio for each cell of the reduced image
     */
    private static double[] paint (Shape shape,
                                   MusicFamily family,
                                   int cols,
                                   int rows)
    {
        final TextLayout layout = MusicFont.getBaseFontBySize(family, 200).layoutShapeByCode(shape);
        final java.awt.Shape outline = layout.getOutline(null);
        final Rectangle2D box = outline.getBounds2D();
        final int width = cols * ZOOM;
        final int height = rows * ZOOM;
        final BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_BYTE_GRAY);
        final Graphics2D g = img.createGraphics();
        final AffineTransform at = AffineTransform.getScaleInstance(
                width / box.getWidth(),
                height / box.getHeight());
        at.translate(-box.getX(), -box.getY());
        g.setColor(Color.WHITE);
        g.fill(at.createTransformedShape(outline));
        g.dispose();

        final double[] cells = new double[cols * rows];

        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (img.getRaster().getSample(x, y, 0) >= 128) {
                    cells[((y / ZOOM) * cols) + (x / ZOOM)] += 1.0 / (ZOOM * ZOOM);
                }
            }
        }

        return cells;
    }

    //--------//
    // smooth //
    //--------//
    /**
     * Blur the provided image, to allow for slight differences between engravings.
     *
     * @param cells the image, row after row
     * @param cols  image width
     * @param rows  image height
     * @return the blurred image
     */
    public static double[] smooth (double[] cells,
                                   int cols,
                                   int rows)
    {
        final double[] kernel = { 0.054, 0.244, 0.404, 0.244, 0.054 }; // Gaussian, sigma = 1 cell
        final double[] temp = new double[cells.length];
        final double[] result = new double[cells.length];

        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                for (int k = -2; k <= 2; k++) {
                    final int col = Math.max(0, Math.min(cols - 1, c + k));
                    temp[(r * cols) + c] += kernel[k + 2] * cells[(r * cols) + col];
                }
            }
        }

        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                for (int k = -2; k <= 2; k++) {
                    final int row = Math.max(0, Math.min(rows - 1, r + k));
                    result[(r * cols) + c] += kernel[k + 2] * temp[(row * cols) + c];
                }
            }
        }

        return result;
    }
}
