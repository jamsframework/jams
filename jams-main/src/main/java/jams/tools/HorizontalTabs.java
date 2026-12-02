/*
 * HorizontalTabs.java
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

import java.awt.Color;
import java.awt.Graphics;
import java.awt.Insets;
import java.awt.Rectangle;
import javax.swing.JTabbedPane;
import javax.swing.UIManager;
import javax.swing.plaf.basic.BasicTabbedPaneUI;

/**
 * Horizontal tab titles for tabbed panes with tabs on the left or right.
 * The macOS look and feel (Aqua) always rotates the titles of such tabs by
 * 90 degrees; on macOS the pane therefore gets a flat basic UI that draws
 * the titles horizontally, as on Windows. Other platforms are unchanged.
 */
public class HorizontalTabs {

    private static final Color BORDER = new Color(188, 188, 188);

    private HorizontalTabs() {
    }

    /**
     * Call after setTabPlacement(JTabbedPane.LEFT or RIGHT).
     *
     * @param pane the tabbed pane
     */
    public static void apply(JTabbedPane pane) {
        if (System.getProperty("os.name", "").startsWith("Mac")
                && "Aqua".equals(UIManager.getLookAndFeel().getID())) {
            pane.setUI(new FlatTabbedPaneUI());
        }
    }

    private static class FlatTabbedPaneUI extends BasicTabbedPaneUI {

        private Color selectedBg;
        private Color tabBg;

        @Override
        protected void installDefaults() {
            super.installDefaults();
            Color panel = UIManager.getColor("Panel.background");
            selectedBg = panel != null ? new Color(panel.getRGB()) : new Color(238, 238, 238);
            tabBg = new Color(Math.max(0, selectedBg.getRed() - 18),
                    Math.max(0, selectedBg.getGreen() - 18),
                    Math.max(0, selectedBg.getBlue() - 18));
            highlight = BORDER;
            lightHighlight = BORDER;
            shadow = BORDER;
            darkShadow = BORDER;
            tabInsets = new Insets(4, 10, 4, 10);
            selectedTabPadInsets = new Insets(0, 0, 0, 0);
            tabAreaInsets = new Insets(4, 4, 4, 0);
            contentBorderInsets = new Insets(1, 1, 1, 1);
            tabRunOverlay = 0;
        }

        @Override
        protected void paintTabBackground(Graphics g, int tabPlacement, int tabIndex,
                int x, int y, int w, int h, boolean isSelected) {
            g.setColor(isSelected ? selectedBg : tabBg);
            g.fillRect(x, y, w, h);
        }

        @Override
        protected void paintTabBorder(Graphics g, int tabPlacement, int tabIndex,
                int x, int y, int w, int h, boolean isSelected) {
            g.setColor(BORDER);
            int x2 = x + w - 1;
            int y2 = y + h - 1;
            // the selected tab stays open towards the content area
            if (!isSelected || tabPlacement != RIGHT) {
                g.drawLine(x, y, x, y2);
            }
            if (!isSelected || tabPlacement != LEFT) {
                g.drawLine(x2, y, x2, y2);
            }
            if (!isSelected || tabPlacement != BOTTOM) {
                g.drawLine(x, y, x2, y);
            }
            if (!isSelected || tabPlacement != TOP) {
                g.drawLine(x, y2, x2, y2);
            }
        }

        @Override
        protected void paintFocusIndicator(Graphics g, int tabPlacement, Rectangle[] rects,
                int tabIndex, Rectangle iconRect, Rectangle textRect, boolean isSelected) {
        }

        @Override
        protected void paintContentBorder(Graphics g, int tabPlacement, int selectedIndex) {
            int width = tabPane.getWidth();
            int height = tabPane.getHeight();
            Insets insets = tabPane.getInsets();
            int x = insets.left;
            int y = insets.top;
            int w = width - insets.right - insets.left;
            int h = height - insets.top - insets.bottom;
            switch (tabPlacement) {
                case LEFT:
                    x += calculateTabAreaWidth(tabPlacement, runCount, maxTabWidth);
                    w -= (x - insets.left);
                    break;
                case RIGHT:
                    w -= calculateTabAreaWidth(tabPlacement, runCount, maxTabWidth);
                    break;
                case BOTTOM:
                    h -= calculateTabAreaHeight(tabPlacement, runCount, maxTabHeight);
                    break;
                default:
                    y += calculateTabAreaHeight(tabPlacement, runCount, maxTabHeight);
                    h -= (y - insets.top);
            }
            g.setColor(BORDER);
            g.drawRect(x, y, w - 1, h - 1);

            // open the border towards the selected tab
            if (selectedIndex >= 0 && selectedIndex < rects.length) {
                Rectangle r = rects[selectedIndex];
                g.setColor(selectedBg);
                switch (tabPlacement) {
                    case LEFT:
                        g.drawLine(x, r.y + 1, x, r.y + r.height - 2);
                        break;
                    case RIGHT:
                        g.drawLine(x + w - 1, r.y + 1, x + w - 1, r.y + r.height - 2);
                        break;
                    case BOTTOM:
                        g.drawLine(r.x + 1, y + h - 1, r.x + r.width - 2, y + h - 1);
                        break;
                    default:
                        g.drawLine(r.x + 1, y, r.x + r.width - 2, y);
                }
            }
        }
    }
}
