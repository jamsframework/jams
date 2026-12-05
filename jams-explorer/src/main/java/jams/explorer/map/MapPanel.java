/*
 * MapPanel.java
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

import jams.JAMS;
import jams.gui.tools.GUIHelper;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.text.MessageFormat;
import java.util.Locale;
import java.util.Set;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.ToolTipManager;

/**
 * Map in the Web Mercator projection with a tile background, the outline of
 * the catchment and stations. Drag to move, mouse wheel or double click to
 * zoom. Moving the mouse over a station shows its tooltip, a click selects
 * it, Cmd/Ctrl+click or Shift+click adds it to the selection or removes it,
 * Shift+drag adds all stations in a rectangle.
 */
public class MapPanel extends JPanel {

    public interface SelectionListener {

        void selectionChanged(List<Station> selection);
    }

    private static final int TILE = 256;
    private static final int MIN_ZOOM = 1;
    private static final int HIT_RADIUS = 8;
    private static final Color HULL_FILL = new Color(30, 100, 220, 45);
    private static final Color HULL_LINE = new Color(20, 70, 180);
    private static final Color EMPTY = new Color(235, 235, 235);

    private final TileLoader tiles = new TileLoader(this::repaint);
    private TileSource source = TileSource.OSM;
    private int zoom = 2;
    // view center in world pixels of the current zoom level
    private double centerX = TILE * 2, centerY = TILE * 2;
    private double[] pendingFit;

    private GeoData.Catchment catchment;
    private final List<StationLayer> layers = new ArrayList<StationLayer>();
    private final Set<Station> selection = new LinkedHashSet<Station>();
    private final List<SelectionListener> listeners = new ArrayList<SelectionListener>();
    private Station hover;
    private Point mouse;
    private double wheelRotation;
    private Rectangle band;

    public MapPanel() {
        setBackground(EMPTY);
        setOpaque(true);

        // zoom buttons in the upper left corner of the map
        setLayout(null);
        JButton zoomIn = zoomButton("+", JAMS.i18n("Map_Zoom_In"), 1);
        JButton zoomOut = zoomButton("\u2212", JAMS.i18n("Map_Zoom_Out"), -1);
        zoomIn.setBounds(10, 10, 30, 30);
        zoomOut.setBounds(10, 42, 30, 30);
        add(zoomIn);
        add(zoomOut);
        ToolTipManager.sharedInstance().registerComponent(this);

        MouseAdapter mouseHandler = new MouseAdapter() {

            private Point dragStart, bandStart;
            private boolean dragged;

            @Override
            public void mousePressed(MouseEvent e) {
                dragStart = e.getPoint();
                // Shift+drag selects the stations in a rectangle
                bandStart = e.isShiftDown() ? e.getPoint() : null;
                dragged = false;
            }

            @Override
            public void mouseDragged(MouseEvent e) {
                if (bandStart != null) {
                    band = new Rectangle(Math.min(bandStart.x, e.getX()), Math.min(bandStart.y, e.getY()),
                            Math.abs(e.getX() - bandStart.x), Math.abs(e.getY() - bandStart.y));
                    dragged = true;
                    repaint();
                    return;
                }
                if (dragStart == null) {
                    return;
                }
                centerX -= e.getX() - dragStart.x;
                centerY -= e.getY() - dragStart.y;
                clampCenter();
                dragStart = e.getPoint();
                dragged = true;
                mouse = e.getPoint();
                repaint();
            }

            @Override
            public void mouseReleased(MouseEvent e) {
                if (band != null) {
                    selectInBand();
                } else if (!dragged && !GUIHelper.isPopupClick(e) && e.getClickCount() == 1) {
                    click(e);
                }
                dragStart = null;
                bandStart = null;
                band = null;
            }

            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && stationAt(e.getPoint()) == null) {
                    zoomTo(zoom + 1, e.getPoint());
                }
            }

            @Override
            public void mouseMoved(MouseEvent e) {
                mouse = e.getPoint();
                Station s = stationAt(mouse);
                if (s != hover) {
                    hover = s;
                }
                repaint();
            }

            @Override
            public void mouseExited(MouseEvent e) {
                mouse = null;
                hover = null;
                repaint();
            }

            @Override
            public void mouseWheelMoved(MouseWheelEvent e) {
                // trackpads send many small steps
                wheelRotation += e.getPreciseWheelRotation();
                if (Math.abs(wheelRotation) >= 1) {
                    int steps = (int) wheelRotation;
                    wheelRotation -= steps;
                    zoomTo(zoom - steps, e.getPoint());
                }
            }
        };
        addMouseListener(mouseHandler);
        addMouseMotionListener(mouseHandler);
        addMouseWheelListener(mouseHandler);

        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentResized(ComponentEvent e) {
                if (pendingFit != null) {
                    double[] b = pendingFit;
                    fit(b[0], b[1], b[2], b[3]);
                }
            }
        });
    }

    // ---------------------------------------------------------------------
    // Web Mercator
    private static double worldSize(int z) {
        return TILE * Math.pow(2, z);
    }

    private static double lonToWorld(double lon, int z) {
        return (lon + 180) / 360 * worldSize(z);
    }

    private static double latToWorld(double lat, int z) {
        double s = Math.sin(Math.toRadians(Math.max(-85.0511, Math.min(85.0511, lat))));
        return (0.5 - Math.log((1 + s) / (1 - s)) / (4 * Math.PI)) * worldSize(z);
    }

    private static double worldToLon(double x, int z) {
        return x / worldSize(z) * 360 - 180;
    }

    private static double worldToLat(double y, int z) {
        double n = Math.PI - 2 * Math.PI * y / worldSize(z);
        return Math.toDegrees(Math.atan(Math.sinh(n)));
    }

    private double screenX(double lon) {
        return lonToWorld(lon, zoom) - centerX + getWidth() / 2.0;
    }

    private double screenY(double lat) {
        return latToWorld(lat, zoom) - centerY + getHeight() / 2.0;
    }

    private void clampCenter() {
        double size = worldSize(zoom);
        centerY = Math.max(0, Math.min(size, centerY));
        centerX = ((centerX % size) + size) % size;
    }

    // ---------------------------------------------------------------------
    // public interface
    public void setTileSource(TileSource source) {
        this.source = source;
        tiles.clearQueue();
        if (zoom > source.getMaxZoom()) {
            zoomTo(source.getMaxZoom(), new Point(getWidth() / 2, getHeight() / 2));
        }
        repaint();
    }

    public TileSource getTileSource() {
        return source;
    }

    void setCatchment(GeoData.Catchment catchment) {
        this.catchment = catchment;
        repaint();
    }

    void addLayer(StationLayer layer) {
        layers.add(layer);
        repaint();
    }

    void removeLayer(String storeId) {
        layers.removeIf(l -> l.storeId.equals(storeId));
        if (selection.removeIf(s -> s.layer.storeId.equals(storeId))) {
            fireSelection();
        }
        if (hover != null && hover.layer.storeId.equals(storeId)) {
            hover = null;
        }
        repaint();
    }

    public void addSelectionListener(SelectionListener l) {
        listeners.add(l);
    }

    public List<Station> getSelection() {
        return new ArrayList<Station>(selection);
    }

    /**
     * Shows the catchment, or all stations if there is no catchment.
     */
    public void zoomToData() {
        double minLon = Double.MAX_VALUE, minLat = Double.MAX_VALUE;
        double maxLon = -Double.MAX_VALUE, maxLat = -Double.MAX_VALUE;
        if (catchment != null && !catchment.rings.isEmpty()) {
            minLon = catchment.minLon;
            maxLon = catchment.maxLon;
            minLat = catchment.minLat;
            maxLat = catchment.maxLat;
        } else {
            for (StationLayer l : layers) {
                for (Station s : l.stations) {
                    minLon = Math.min(minLon, s.lon);
                    maxLon = Math.max(maxLon, s.lon);
                    minLat = Math.min(minLat, s.lat);
                    maxLat = Math.max(maxLat, s.lat);
                }
            }
        }
        if (minLon <= maxLon) {
            fit(minLon, minLat, maxLon, maxLat);
        }
    }

    /**
     * Shows the selected stations, or all stations of the shown datastores
     * if none is selected.
     *
     * @return false if there is no station to show
     */
    public boolean zoomToStations() {
        List<Station> stations = new ArrayList<Station>(selection);
        if (stations.isEmpty()) {
            for (StationLayer l : layers) {
                stations.addAll(l.stations);
            }
        }
        return fitStations(stations);
    }

    /**
     * Shows all stations of the given datastores.
     *
     * @return false if there is no station to show
     */
    public boolean zoomToStations(java.util.Collection<String> storeIds) {
        List<Station> stations = new ArrayList<Station>();
        for (StationLayer l : layers) {
            if (storeIds.contains(l.storeId)) {
                stations.addAll(l.stations);
            }
        }
        return fitStations(stations);
    }

    private boolean fitStations(List<Station> stations) {
        if (stations.isEmpty()) {
            return false;
        }
        double minLon = Double.MAX_VALUE, minLat = Double.MAX_VALUE;
        double maxLon = -Double.MAX_VALUE, maxLat = -Double.MAX_VALUE;
        for (Station s : stations) {
            minLon = Math.min(minLon, s.lon);
            maxLon = Math.max(maxLon, s.lon);
            minLat = Math.min(minLat, s.lat);
            maxLat = Math.max(maxLat, s.lat);
        }
        // a single station: show some surroundings
        double pad = 0.01;
        fit(minLon - pad, minLat - pad, maxLon + pad, maxLat + pad);
        return true;
    }

    private void fit(double minLon, double minLat, double maxLon, double maxLat) {
        int w = getWidth() - 60, h = getHeight() - 60;
        if (w <= 0 || h <= 0) {
            pendingFit = new double[]{minLon, minLat, maxLon, maxLat};
            return;
        }
        pendingFit = null;
        int z = source.getMaxZoom();
        while (z > MIN_ZOOM
                && (lonToWorld(maxLon, z) - lonToWorld(minLon, z) > w
                || latToWorld(minLat, z) - latToWorld(maxLat, z) > h)) {
            z--;
        }
        z = Math.min(z, 15);
        zoom = z;
        centerX = (lonToWorld(minLon, z) + lonToWorld(maxLon, z)) / 2;
        centerY = (latToWorld(minLat, z) + latToWorld(maxLat, z)) / 2;
        repaint();
    }

    private JButton zoomButton(String text, String tooltip, int step) {
        JButton b = new JButton(text);
        b.setToolTipText(tooltip);
        b.setFocusable(false);
        b.setMargin(new Insets(0, 0, 0, 0));
        b.setFont(b.getFont().deriveFont(Font.BOLD, 16f));
        b.putClientProperty("JButton.buttonType", "square");
        b.addActionListener(e -> zoomTo(zoom + step, new Point(getWidth() / 2, getHeight() / 2)));
        return b;
    }

    private void zoomTo(int newZoom, Point p) {
        newZoom = Math.max(MIN_ZOOM, Math.min(source.getMaxZoom(), newZoom));
        if (newZoom == zoom) {
            return;
        }
        double f = Math.pow(2, newZoom - zoom);
        double dx = p.x - getWidth() / 2.0, dy = p.y - getHeight() / 2.0;
        centerX = (centerX + dx) * f - dx;
        centerY = (centerY + dy) * f - dy;
        zoom = newZoom;
        clampCenter();
        tiles.clearQueue();
        repaint();
    }

    // ---------------------------------------------------------------------
    // stations
    private Station stationAt(Point p) {
        Station best = null;
        double bestDist = HIT_RADIUS * HIT_RADIUS;
        for (StationLayer l : layers) {
            for (Station s : l.stations) {
                double dx = screenX(s.lon) - p.x, dy = screenY(s.lat) - p.y;
                double d = dx * dx + dy * dy;
                if (d <= bestDist) {
                    bestDist = d;
                    best = s;
                }
            }
        }
        return best;
    }

    private void click(MouseEvent e) {
        Station s = stationAt(e.getPoint());
        boolean add = GUIHelper.isSelectionModifierDown(e) || e.isShiftDown();
        if (s == null) {
            if (add || selection.isEmpty()) {
                return;
            }
            selection.clear();
        } else if (add) {
            if (!selection.remove(s)) {
                selection.add(s);
            }
        } else {
            selection.clear();
            selection.add(s);
        }
        repaint();
        fireSelection();
    }

    /**
     * Adds the stations in the rectangle to the selection.
     */
    private void selectInBand() {
        boolean changed = false;
        for (StationLayer l : layers) {
            for (Station s : l.stations) {
                if (band.contains(screenX(s.lon), screenY(s.lat))) {
                    changed |= selection.add(s);
                }
            }
        }
        repaint();
        if (changed) {
            fireSelection();
        }
    }

    private void fireSelection() {
        List<Station> list = getSelection();
        for (SelectionListener l : listeners) {
            l.selectionChanged(list);
        }
    }

    @Override
    public String getToolTipText(MouseEvent e) {
        Station s = stationAt(e.getPoint());
        if (s == null) {
            return null;
        }
        StringBuilder b = new StringBuilder("<html><b>").append(escape(s.name)).append("</b>");
        b.append("<br>").append(escape(s.layer.storeId));
        if (!s.layer.parameter.equals(s.layer.storeId)) {
            b.append(" (").append(escape(s.layer.parameter)).append(")");
        }
        b.append("<br>ID: ").append(escape(s.id));
        if (!Double.isNaN(s.elevation)) {
            b.append("<br>").append(JAMS.i18n("Map_Elevation")).append(": ")
                    .append(String.format(Locale.ENGLISH, "%.0f", s.elevation));
        }
        b.append("<br>x/y: ").append(String.format(Locale.ENGLISH, "%.2f / %.2f", s.x, s.y));
        b.append("<br>").append(String.format(Locale.ENGLISH, "%.5f° / %.5f°", s.lon, s.lat));
        return b.append("</html>").toString();
    }

    private static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    // ---------------------------------------------------------------------
    // painting
    @Override
    protected void paintComponent(Graphics g0) {
        super.paintComponent(g0);
        Graphics2D g = (Graphics2D) g0.create();
        try {
            paintTiles(g);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            paintCatchment(g);
            paintStations(g);
            if (band != null) {
                g.setColor(new Color(0, 0, 0, 30));
                g.fill(band);
                g.setColor(Color.BLACK);
                g.setStroke(new BasicStroke(1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, new float[]{4f, 3f}, 0f));
                g.draw(band);
            }
            paintInfo(g);
        } finally {
            g.dispose();
        }
    }

    private void paintTiles(Graphics2D g) {
        if (!source.hasTiles()) {
            return;
        }
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        int n = 1 << zoom;
        double left = centerX - getWidth() / 2.0, top = centerY - getHeight() / 2.0;
        int tx0 = (int) Math.floor(left / TILE), tx1 = (int) Math.floor((left + getWidth()) / TILE);
        int ty0 = Math.max(0, (int) Math.floor(top / TILE)), ty1 = Math.min(n - 1, (int) Math.floor((top + getHeight()) / TILE));
        for (int ty = ty0; ty <= ty1; ty++) {
            for (int tx = tx0; tx <= tx1; tx++) {
                int x = ((tx % n) + n) % n;
                int dx = (int) Math.round(tx * TILE - left), dy = (int) Math.round(ty * TILE - top);
                BufferedImage image = tiles.get(source, zoom, x, ty);
                if (image != null) {
                    g.drawImage(image, dx, dy, TILE, TILE, null);
                } else {
                    paintCoarserTile(g, x, ty, dx, dy);
                }
            }
        }
    }

    /**
     * While a tile is loading, the enlarged part of a tile of a lower zoom
     * level is shown if there is one in memory.
     */
    private void paintCoarserTile(Graphics2D g, int x, int y, int dx, int dy) {
        for (int dz = 1; dz <= 4 && zoom - dz >= 0; dz++) {
            BufferedImage parent = tiles.getCached(source, zoom - dz, x >> dz, y >> dz);
            if (parent != null) {
                int part = TILE >> dz;
                int sx = (x - ((x >> dz) << dz)) * part, sy = (y - ((y >> dz) << dz)) * part;
                g.drawImage(parent, dx, dy, dx + TILE, dy + TILE, sx, sy, sx + part, sy + part, null);
                return;
            }
        }
    }

    private void paintCatchment(Graphics2D g) {
        if (catchment == null || catchment.rings.isEmpty()) {
            return;
        }
        Path2D path = new Path2D.Double(Path2D.WIND_EVEN_ODD);
        for (double[] ring : catchment.rings) {
            for (int i = 0; i < ring.length; i += 2) {
                double x = screenX(ring[i]), y = screenY(ring[i + 1]);
                if (i == 0) {
                    path.moveTo(x, y);
                } else {
                    path.lineTo(x, y);
                }
            }
            path.closePath();
        }
        g.setColor(HULL_FILL);
        g.fill(path);
        g.setColor(HULL_LINE);
        g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(path);
    }

    private void paintStations(Graphics2D g) {
        for (StationLayer l : layers) {
            for (Station s : l.stations) {
                if (!selection.contains(s) && s != hover) {
                    paintStation(g, s, 5, false);
                }
            }
        }
        // selected and hovered stations on top
        for (Station s : selection) {
            paintStation(g, s, 7, true);
        }
        if (hover != null && !selection.contains(hover)) {
            paintStation(g, hover, 7, false);
        }
    }

    private void paintStation(Graphics2D g, Station s, double r, boolean selected) {
        double x = screenX(s.lon), y = screenY(s.lat);
        Ellipse2D dot = new Ellipse2D.Double(x - r, y - r, 2 * r, 2 * r);
        g.setColor(s.layer.color);
        g.fill(dot);
        g.setStroke(new BasicStroke(selected ? 2.5f : 1.5f));
        g.setColor(selected ? Color.BLACK : Color.WHITE);
        g.draw(dot);
        if (selected) {
            g.setColor(Color.WHITE);
            g.setStroke(new BasicStroke(1f));
            g.draw(new Ellipse2D.Double(x - r - 2, y - r - 2, 2 * r + 4, 2 * r + 4));
        }
    }

    private void paintInfo(Graphics2D g) {
        g.setFont(getFont().deriveFont(Font.PLAIN, 10f));
        FontMetrics fm = g.getFontMetrics();
        int h = fm.getHeight() + 2;

        String attribution = source.getAttribution();
        if (!attribution.isEmpty()) {
            int w = fm.stringWidth(attribution) + 8;
            g.setColor(new Color(255, 255, 255, 190));
            g.fillRect(getWidth() - w, getHeight() - h, w, h);
            g.setColor(Color.DARK_GRAY);
            g.drawString(attribution, getWidth() - w + 4, getHeight() - fm.getDescent() - 1);
        }

        String error = source.hasTiles() ? tiles.getLastError() : null;
        if (error != null) {
            String text = MessageFormat.format(JAMS.i18n("Map_Tiles_Error"), error);
            int w = Math.min(fm.stringWidth(text) + 8, getWidth() - 60);
            g.setColor(new Color(255, 255, 255, 220));
            g.fillRect(50, 10, w, h);
            g.setColor(new Color(180, 0, 0));
            g.drawString(text, 54, 10 + fm.getAscent() + 1);
        }

        if (mouse != null) {
            double wx = centerX + mouse.x - getWidth() / 2.0, wy = centerY + mouse.y - getHeight() / 2.0;
            String pos = String.format(Locale.ENGLISH, "%.5f° / %.5f°   z%d",
                    worldToLon(wx, zoom), worldToLat(wy, zoom), zoom);
            int w = fm.stringWidth(pos) + 8;
            g.setColor(new Color(255, 255, 255, 190));
            g.fillRect(0, getHeight() - h, w, h);
            g.setColor(Color.DARK_GRAY);
            g.drawString(pos, 4, getHeight() - fm.getDescent() - 1);
        }
    }

    @Override
    public void removeNotify() {
        super.removeNotify();
        tiles.clearQueue();
    }
}
