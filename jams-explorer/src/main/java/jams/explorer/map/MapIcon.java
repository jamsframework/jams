/*
 * MapIcon.java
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
package jams.explorer.map;

import jams.gui.tools.VectorIcon;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;

/**
 * Toolbar icon of the catchment map: a folded map with a river and a location
 * pin, in the Tango style of the JUICE/JADE toolbar icons (gradients, darker
 * outlines, soft shadow).
 */
public class MapIcon extends VectorIcon {

    public MapIcon(int size) {
        super(size);
    }

    private static Path2D polygon(double... p) {
        Path2D path = new Path2D.Double();
        path.moveTo(p[0], p[1]);
        for (int i = 2; i < p.length; i += 2) {
            path.lineTo(p[i], p[i + 1]);
        }
        path.closePath();
        return path;
    }

    @Override
    protected void paint32(Graphics2D g) {

        // soft shadow below the map
        for (int i = 0; i < 4; i++) {
            g.setColor(new Color(0, 0, 0, 13));
            g.fill(new Ellipse2D.Double(2.5 + i, 26.5 + i * 0.4, 27 - 2 * i, 5 - i * 0.8));
        }

        // three map panels, light - dark - light
        double[][] panels = {
            {2.5, 8.5, 11, 5.5, 11, 27.5, 2.5, 30},
            {11, 5.5, 21, 8.5, 21, 30, 11, 27.5},
            {21, 8.5, 29.5, 5.5, 29.5, 27.5, 21, 30}};
        Color[][] fills = {
            {new Color(255, 255, 255), new Color(222, 224, 218)},
            {new Color(232, 234, 228), new Color(206, 209, 202)},
            {new Color(255, 255, 255), new Color(222, 224, 218)}};
        Path2D outline = new Path2D.Double();
        for (int i = 0; i < panels.length; i++) {
            Path2D p = polygon(panels[i]);
            g.setPaint(new GradientPaint(0, 5, fills[i][0], 0, 30, fills[i][1]));
            g.fill(p);
            outline.append(p, false);
        }

        // land: green patches, clipped to the map
        Shape oldClip = g.getClip();
        g.clip(outline);
        Path2D land = new Path2D.Double();
        land.moveTo(2, 13);
        land.curveTo(8, 11, 12, 15, 17, 12);
        land.curveTo(21, 10, 25, 13, 30, 10);
        land.lineTo(30, 4);
        land.lineTo(2, 4);
        land.closePath();
        g.setPaint(new GradientPaint(0, 5, new Color(208, 230, 186), 0, 15, new Color(168, 202, 138)));
        g.fill(land);

        // river with a dark edge
        Path2D river = new Path2D.Double();
        river.moveTo(2, 23);
        river.curveTo(8, 18.5, 13, 26, 18, 20.5);
        river.curveTo(22, 16.5, 25, 19.5, 31, 15);
        g.setStroke(new BasicStroke(3.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(84, 122, 172));
        g.draw(river);
        g.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(152, 184, 218));
        g.draw(river);
        g.setClip(oldClip);

        // panel outlines, darker around the map
        g.setStroke(new BasicStroke(1f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(164, 166, 161));
        g.draw(outline);
        g.setColor(new Color(124, 126, 121));
        g.draw(polygon(2.5, 8.5, 11, 5.5, 21, 8.5, 29.5, 5.5, 29.5, 27.5, 21, 30, 11, 27.5, 2.5, 30));

        // shadow of the pin on the map
        g.setColor(new Color(0, 0, 0, 38));
        g.fill(new Ellipse2D.Double(14, 18.2, 6, 2.2));

        // location pin with gradient, dark outline and highlight
        Path2D pin = new Path2D.Double();
        pin.moveTo(16, 19.5);
        pin.curveTo(12.8, 14.8, 10.5, 12.6, 10.5, 9.5);
        pin.curveTo(10.5, 6.2, 13, 3.8, 16, 3.8);
        pin.curveTo(19, 3.8, 21.5, 6.2, 21.5, 9.5);
        pin.curveTo(21.5, 12.6, 19.2, 14.8, 16, 19.5);
        pin.closePath();
        g.setPaint(new GradientPaint(11, 4, new Color(232, 96, 90), 20, 17, new Color(184, 62, 56)));
        g.fill(pin);
        g.setStroke(new BasicStroke(0.9f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(156, 54, 48));
        g.draw(pin);
        g.setColor(Color.WHITE);
        g.fill(new Ellipse2D.Double(14, 7.5, 4, 4));
        g.setColor(new Color(255, 255, 255, 110));
        g.fill(new Ellipse2D.Double(12, 5.2, 4.5, 3));
    }
}
