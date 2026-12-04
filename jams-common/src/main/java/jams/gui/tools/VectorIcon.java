/*
 * VectorIcon.java
 *
 * This file is part of JAMS
 * Copyright (C) FSU Jena
 *
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU Lesser General Public License
 * as published by the Free Software Foundation; either version 3
 * of the License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with this program; if not, see <http://www.gnu.org/licenses/>.
 *
 */
package jams.gui.tools;

import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import javax.swing.Icon;
import javax.swing.ImageIcon;
import javax.swing.JComponent;
import javax.swing.UIManager;

/**
 * Icon drawn as vector graphics, so it stays sharp on high resolution
 * displays. Subclasses draw on a 32 x 32 grid. The disabled state is made by
 * the look and feel from the normal icon, exactly as for image icons, so it
 * looks like the other disabled toolbar icons.
 */
public abstract class VectorIcon implements Icon {

    private final int size;

    protected VectorIcon(int size) {
        this.size = size;
    }

    @Override
    public int getIconWidth() {
        return size;
    }

    @Override
    public int getIconHeight() {
        return size;
    }

    /**
     * Draws the icon on a 32 x 32 grid, antialiasing is switched on.
     */
    protected abstract void paint32(Graphics2D g);

    private void paintScaled(Graphics2D g, double scale) {
        g.scale(scale * size / 32.0, scale * size / 32.0);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        paint32(g);
    }

    @Override
    public void paintIcon(Component c, Graphics g0, int x, int y) {
        Graphics2D g = (Graphics2D) g0.create();
        try {
            g.translate(x, y);
            if (c == null || c.isEnabled()) {
                paintScaled(g, 1);
                return;
            }
            // disabled: let the look and feel filter the normal icon, drawn in
            // the resolution of the screen
            double scale = Math.max(1, g.getTransform().getScaleX());
            int px = (int) Math.ceil(size * scale);
            BufferedImage image = new BufferedImage(px, px, BufferedImage.TYPE_INT_ARGB);
            Graphics2D ig = image.createGraphics();
            paintScaled(ig, scale);
            ig.dispose();
            Icon disabled = UIManager.getLookAndFeel().getDisabledIcon(
                    c instanceof JComponent ? (JComponent) c : null, new ImageIcon(image));
            if (disabled instanceof ImageIcon) {
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g.drawImage(((ImageIcon) disabled).getImage(), 0, 0, size, size, null);
            } else {
                paintScaled(g, 1);
            }
        } finally {
            g.dispose();
        }
    }
}
