/*
 * DataFlowIcon.java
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
package jamsui.juice.gui;

import jams.gui.tools.VectorIcon;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;

/**
 * Toolbar icon of the data flow view: a component box that passes data to two
 * others, in the Tango style of the JUICE toolbar icons (gradients, darker
 * outlines, highlight, soft shadow).
 */
public class DataFlowIcon extends VectorIcon {

    // Tango colors (light, dark, outline), toned down to fit the mostly gray
    // toolbar icons
    private static final float SATURATION = 0.5f;
    private static final Color[] BLUE = muted(new Color(114, 159, 207), new Color(52, 101, 164), new Color(32, 74, 135));
    private static final Color[] GREEN = muted(new Color(170, 230, 100), new Color(115, 210, 22), new Color(78, 154, 6));
    private static final Color[] ORANGE = muted(new Color(252, 190, 90), new Color(245, 121, 0), new Color(206, 92, 0));
    private static final Color LINE = new Color(85, 87, 83);

    public DataFlowIcon(int size) {
        super(size);
    }

    private static Color[] muted(Color... colors) {
        Color[] result = new Color[colors.length];
        for (int i = 0; i < colors.length; i++) {
            float[] hsb = Color.RGBtoHSB(colors[i].getRed(), colors[i].getGreen(), colors[i].getBlue(), null);
            result[i] = Color.getHSBColor(hsb[0], hsb[1] * SATURATION, hsb[2]);
        }
        return result;
    }

    private static void box(Graphics2D g, double x, double y, double w, double h, Color[] colors) {
        // soft shadow
        for (int i = 0; i < 3; i++) {
            g.setColor(new Color(0, 0, 0, 22));
            g.fill(new RoundRectangle2D.Double(x + 0.2 - i * 0.3, y + 1.3 - i * 0.2, w + i * 0.6, h + i * 0.4, 3.5 + i, 3.5 + i));
        }
        RoundRectangle2D r = new RoundRectangle2D.Double(x, y, w, h, 3.5, 3.5);
        g.setPaint(new GradientPaint(0, (float) y, colors[0], 0, (float) (y + h), colors[1]));
        g.fill(r);
        // highlight along the upper edge
        g.setColor(new Color(255, 255, 255, 110));
        g.setStroke(new BasicStroke(1f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new RoundRectangle2D.Double(x + 1, y + 1, w - 2, h - 2, 2.5, 2.5));
        g.setColor(colors[2]);
        g.draw(r);
    }

    @Override
    protected void paint32(Graphics2D g) {
        // connections from the source to both targets
        Path2D flow = new Path2D.Double();
        flow.moveTo(13.5, 16);
        flow.curveTo(17, 16, 15, 8.5, 18.5, 8.5);
        flow.moveTo(13.5, 16);
        flow.curveTo(17, 16, 15, 23.5, 18.5, 23.5);
        g.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(LINE);
        g.draw(flow);

        box(g, 1.5, 11, 12, 10, BLUE);
        box(g, 18.5, 3.5, 12, 10, GREEN);
        box(g, 18.5, 18.5, 12, 10, ORANGE);
    }
}
