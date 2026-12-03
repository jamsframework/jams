/*
 * MacFileChooser.java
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
package jams.tools;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import javax.swing.Icon;
import javax.swing.UIManager;
import javax.swing.plaf.IconUIResource;

/**
 * File chooser with a file name field on macOS. The open dialog of the macOS
 * look and feel (Aqua) has no text field, so a complete path cannot be typed
 * in. On macOS with Aqua, JFileChooser therefore uses the cross-platform
 * (Metal) file chooser UI, which has a file name field that also accepts
 * absolute paths. Only the file chooser is affected, all other components
 * keep the Aqua look. Aqua has no matching icons for the toolbar of that UI,
 * so simple line icons are drawn here. Other platforms are unchanged.
 */
public class MacFileChooser {

    private MacFileChooser() {
    }

    /**
     * Call after the look and feel has been set.
     */
    public static void install() {
        if (!System.getProperty("os.name", "").startsWith("Mac")
                || !"Aqua".equals(UIManager.getLookAndFeel().getID())) {
            return;
        }
        UIManager.put("FileChooserUI", "javax.swing.plaf.metal.MetalFileChooserUI");
        UIManager.put("FileChooser.upFolderIcon", new IconUIResource(new LineIcon(UP)));
        UIManager.put("FileChooser.homeFolderIcon", new IconUIResource(new LineIcon(HOME)));
        UIManager.put("FileChooser.newFolderIcon", new IconUIResource(new LineIcon(NEW_FOLDER)));
        UIManager.put("FileChooser.listViewIcon", new IconUIResource(new LineIcon(LIST)));
        UIManager.put("FileChooser.detailsViewIcon", new IconUIResource(new LineIcon(DETAILS)));
    }

    private static final int UP = 0, HOME = 1, NEW_FOLDER = 2, LIST = 3, DETAILS = 4;

    /**
     * 16x16 line icon in the gray of macOS toolbar symbols. Drawn as vector
     * graphics, so it stays sharp on high resolution displays.
     */
    private static class LineIcon implements Icon {

        private static final Color COLOR = new Color(90, 90, 90);
        private static final Color DISABLED = new Color(180, 180, 180);
        private final int type;

        LineIcon(int type) {
            this.type = type;
        }

        @Override
        public int getIconWidth() {
            return 16;
        }

        @Override
        public int getIconHeight() {
            return 16;
        }

        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D g2 = (Graphics2D) g.create();
            try {
                g2.translate(x, y);
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
                g2.setColor(c != null && !c.isEnabled() ? DISABLED : COLOR);
                g2.setStroke(new BasicStroke(1.3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                switch (type) {
                    case UP:
                        // arrow pointing up
                        g2.draw(line(8, 13.5, 8, 2.5));
                        g2.draw(polyline(3.5, 7, 8, 2.5, 12.5, 7));
                        break;
                    case HOME:
                        // house
                        g2.draw(polyline(1.5, 8, 8, 2, 14.5, 8));
                        g2.draw(polyline(3.5, 6.5, 3.5, 14, 12.5, 14, 12.5, 6.5));
                        g2.draw(polyline(6.5, 14, 6.5, 10, 9.5, 10, 9.5, 14));
                        break;
                    case NEW_FOLDER:
                        // folder with a plus sign
                        g2.draw(polyline(1.5, 13.5, 1.5, 3, 6, 3, 7.5, 4.5, 14.5, 4.5, 14.5, 13.5, 1.5, 13.5));
                        g2.draw(line(8, 7, 8, 12));
                        g2.draw(line(5.5, 9.5, 10.5, 9.5));
                        break;
                    case LIST:
                        // bullets with lines
                        for (double ly : new double[]{3.5, 8, 12.5}) {
                            g2.fill(new Ellipse2D.Double(1.3, ly - 1.2, 2.4, 2.4));
                            g2.draw(line(6, ly, 14.5, ly));
                        }
                        break;
                    default:
                        // table: frame, header line and column
                        g2.draw(new RoundRectangle2D.Double(1.5, 2.5, 13, 11, 2, 2));
                        g2.draw(line(1.5, 6, 14.5, 6));
                        g2.draw(line(1.5, 9.75, 14.5, 9.75));
                        g2.draw(line(6, 2.5, 6, 13.5));
                }
            } finally {
                g2.dispose();
            }
        }

        private static Path2D line(double x1, double y1, double x2, double y2) {
            return polyline(x1, y1, x2, y2);
        }

        private static Path2D polyline(double... p) {
            Path2D path = new Path2D.Double();
            path.moveTo(p[0], p[1]);
            for (int i = 2; i < p.length; i += 2) {
                path.lineTo(p[i], p[i + 1]);
            }
            return path;
        }
    }
}
