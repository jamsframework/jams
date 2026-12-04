/*
 * CatchmentMapPanel.java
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
import jams.workspace.JAMSWorkspace;
import jams.workspace.stores.InputDataStore;
import jams.workspace.stores.ShapeFileDataStore;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.io.File;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ExecutionException;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.SwingWorker;

/**
 * Catchment map of JADE: the outline of the HRUs on a selectable background
 * map, with the stations of selectable time series input datastores and a
 * quick view of the data of the selected stations.
 */
public class CatchmentMapPanel extends JPanel {

    private static final Color[] LAYER_COLORS = {
        new Color(228, 26, 28), new Color(255, 127, 0), new Color(152, 78, 163),
        new Color(77, 175, 74), new Color(166, 86, 40), new Color(247, 129, 191),
        new Color(55, 126, 184), new Color(0, 160, 160), new Color(120, 120, 0),
        new Color(90, 90, 90)};

    private final JAMSWorkspace ws;
    private final MapPanel map = new MapPanel();
    private final StationChartPanel chart = new StationChartPanel();
    private final JLabel status = new JLabel(" ");
    private final JComboBox<String> hruCombo = new JComboBox<String>();
    private final Map<String, JCheckBox> storeBoxes = new HashMap<String, JCheckBox>();
    private final Map<String, Color> storeColors = new HashMap<String, Color>();
    private final Map<String, GeoData.Series> series = new HashMap<String, GeoData.Series>();
    private final Set<String> seriesLoading = new HashSet<String>();
    private GeoData.Catchment catchment;
    private int generation;
    // datastores opened from outside (e.g. the model tree): once their
    // stations are loaded, the map zooms to them
    private final Set<String> zoomStores = new HashSet<String>();
    private final Set<String> zoomPending = new HashSet<String>();

    /**
     * @param storeIds time series datastores whose stations are shown at once
     */
    public CatchmentMapPanel(JAMSWorkspace ws, String... storeIds) {
        super(new BorderLayout());
        this.ws = ws;

        // toolbar
        JComboBox<TileSource> backgroundCombo = new JComboBox<TileSource>(TileSource.values());
        backgroundCombo.setSelectedItem(map.getTileSource());
        backgroundCombo.addActionListener(e -> map.setTileSource((TileSource) backgroundCombo.getSelectedItem()));

        String none = JAMS.i18n("Map_None");
        hruCombo.addItem(none);
        String preferred = null;
        for (String id : new TreeSet<String>(Arrays.asList(ws.getDataStoreIDs(InputDataStore.TYPE_SHAPEFILEDATASTORE)))) {
            hruCombo.addItem(id);
            if (preferred == null || (!preferred.toLowerCase().contains("hru") && id.toLowerCase().contains("hru"))) {
                preferred = id;
            }
        }
        if (preferred != null) {
            hruCombo.setSelectedItem(preferred);
        }
        hruCombo.addActionListener(e -> loadCatchment());

        JButton zoomButton = new JButton(JAMS.i18n("Map_Zoom_To_Catchment"));
        zoomButton.addActionListener(e -> map.zoomToData());

        JPanel toolbar = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        toolbar.add(new JLabel(JAMS.i18n("Map_Background")));
        toolbar.add(backgroundCombo);
        toolbar.add(Box.createHorizontalStrut(10));
        toolbar.add(new JLabel(JAMS.i18n("Map_HRUs")));
        toolbar.add(hruCombo);
        toolbar.add(Box.createHorizontalStrut(10));
        toolbar.add(zoomButton);
        JButton zoomStationsButton = new JButton(JAMS.i18n("Map_Zoom_To_Stations"));
        zoomStationsButton.setToolTipText(JAMS.i18n("Map_Zoom_To_Stations_Tip"));
        zoomStationsButton.addActionListener(e -> {
            if (!map.zoomToStations()) {
                setStatus(JAMS.i18n("Map_No_Stations"), false);
            }
        });
        toolbar.add(zoomStationsButton);
        toolbar.add(Box.createHorizontalStrut(10));
        toolbar.add(status);

        // input datastores
        JPanel storeList = new JPanel();
        storeList.setLayout(new BoxLayout(storeList, BoxLayout.Y_AXIS));
        storeList.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
        List<String> tsIds = new ArrayList<String>();
        tsIds.addAll(Arrays.asList(ws.getDataStoreIDs(InputDataStore.TYPE_J2KTSDATASTORE)));
        tsIds.addAll(Arrays.asList(ws.getDataStoreIDs(InputDataStore.TYPE_TSDATASTORE)));
        int colorIndex = 0;
        for (String id : new TreeSet<String>(tsIds)) {
            Color color = LAYER_COLORS[colorIndex++ % LAYER_COLORS.length];
            storeColors.put(id, color);
            JCheckBox box = new JCheckBox(id, new DotIcon(color, false));
            box.setSelectedIcon(new DotIcon(color, true));
            // no focus ring: the list is used with the mouse only
            box.setFocusable(false);
            box.setFocusPainted(false);
            box.addActionListener(e -> {
                if (box.isSelected()) {
                    loadStations(id);
                } else {
                    map.removeLayer(id);
                }
            });
            storeBoxes.put(id, box);
            storeList.add(box);
        }
        JPanel storePanel = new JPanel(new BorderLayout());
        JLabel storeTitle = new JLabel(JAMS.i18n("Map_Input_Data"));
        storeTitle.setBorder(BorderFactory.createEmptyBorder(4, 6, 2, 4));
        JButton allButton = new JButton(JAMS.i18n("Map_Select_All"));
        allButton.setFocusable(false);
        allButton.addActionListener(e -> {
            for (String id : new TreeSet<String>(storeBoxes.keySet())) {
                JCheckBox box = storeBoxes.get(id);
                if (!box.isSelected()) {
                    box.setSelected(true);
                    loadStations(id);
                }
            }
        });
        JButton noneButton = new JButton(JAMS.i18n("Map_Select_None"));
        noneButton.setFocusable(false);
        noneButton.addActionListener(e -> {
            for (Map.Entry<String, JCheckBox> entry : storeBoxes.entrySet()) {
                if (entry.getValue().isSelected()) {
                    entry.getValue().setSelected(false);
                    map.removeLayer(entry.getKey());
                }
            }
            setStatus(null, false);
        });
        JPanel selectButtons = new JPanel(new java.awt.GridLayout(1, 2, 4, 0));
        selectButtons.setBorder(BorderFactory.createEmptyBorder(0, 4, 4, 4));
        selectButtons.add(allButton);
        selectButtons.add(noneButton);
        JPanel storeHeader = new JPanel(new BorderLayout());
        storeHeader.add(storeTitle, BorderLayout.NORTH);
        storeHeader.add(selectButtons, BorderLayout.SOUTH);
        storePanel.add(storeHeader, BorderLayout.NORTH);
        JPanel storeListTop = new JPanel(new BorderLayout());
        storeListTop.add(storeList, BorderLayout.NORTH);
        JScrollPane storeScroll = new JScrollPane(storeListTop);
        storeScroll.getVerticalScrollBar().setUnitIncrement(16);
        storePanel.add(storeScroll, BorderLayout.CENTER);
        storePanel.setPreferredSize(new Dimension(200, 100));

        // map and quick view
        map.setPreferredSize(new Dimension(700, 450));
        map.addSelectionListener(this::showSelection);
        chart.setPreferredSize(new Dimension(700, 220));
        chart.showMessage(selectionHint());
        JSplitPane mapSplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT, map, chart);
        mapSplit.setResizeWeight(0.7);
        mapSplit.setContinuousLayout(true);
        JSplitPane mainSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, storePanel, mapSplit);
        mainSplit.setContinuousLayout(true);

        add(toolbar, BorderLayout.NORTH);
        add(mainSplit, BorderLayout.CENTER);

        // the stations are loaded once the HRUs are there
        selectStores(storeIds);
        requestZoom(storeIds, Arrays.asList(storeIds));
        loadCatchment();
    }

    public JAMSWorkspace getWorkspace() {
        return ws;
    }

    /**
     * Ticks the given datastores in the list.
     *
     * @return the ids that were not ticked before
     */
    private List<String> selectStores(String... storeIds) {
        List<String> added = new ArrayList<String>();
        List<String> unknown = new ArrayList<String>();
        for (String id : storeIds) {
            JCheckBox box = storeBoxes.get(id);
            if (box == null) {
                unknown.add(id);
            } else {
                if (!box.isSelected()) {
                    box.setSelected(true);
                    added.add(id);
                }
                // the list is long: make the ticked datastore visible
                javax.swing.SwingUtilities.invokeLater(() -> box.scrollRectToVisible(
                        new java.awt.Rectangle(0, 0, box.getWidth(), box.getHeight())));
            }
        }
        if (!unknown.isEmpty()) {
            setStatus(MessageFormat.format(JAMS.i18n("Map_Store_Not_Found"), String.join(", ", unknown)), true);
        }
        return added;
    }

    /**
     * Shows the stations of the given datastores in addition to those already
     * shown.
     */
    public void showStores(String... storeIds) {
        List<String> added = selectStores(storeIds);
        requestZoom(storeIds, added);
        for (String id : added) {
            loadStations(id);
        }
        zoomIfLoaded();
    }

    /**
     * @param storeIds the datastores to zoom to
     * @param loading those of them whose stations are still to be loaded
     */
    private void requestZoom(String[] storeIds, List<String> loading) {
        zoomStores.clear();
        zoomPending.clear();
        for (String id : storeIds) {
            if (storeBoxes.containsKey(id)) {
                zoomStores.add(id);
            }
        }
        for (String id : loading) {
            if (zoomStores.contains(id)) {
                zoomPending.add(id);
            }
        }
    }

    private void zoomIfLoaded() {
        if (!zoomStores.isEmpty() && zoomPending.isEmpty()) {
            map.zoomToStations(zoomStores);
            zoomStores.clear();
        }
    }

    private static String selectionHint() {
        boolean mac = System.getProperty("os.name", "").startsWith("Mac");
        return MessageFormat.format(JAMS.i18n("Map_Select_Station_Hint"), mac ? "Cmd" : JAMS.i18n("Map_Ctrl"));
    }

    private void setStatus(String text, boolean error) {
        status.setForeground(error ? new Color(180, 0, 0) : Color.DARK_GRAY);
        status.setText(text == null || text.isEmpty() ? " " : text);
    }

    // ---------------------------------------------------------------------
    // HRUs
    private void loadCatchment() {
        final int gen = ++generation;
        String id = (String) hruCombo.getSelectedItem();
        InputDataStore store = id == null ? null : ws.getInputDataStore(id);
        if (!(store instanceof ShapeFileDataStore)) {
            catchment = null;
            map.setCatchment(null);
            reloadStations();
            setStatus(JAMS.i18n("Map_No_HRUs"), false);
            return;
        }
        final File file = ((ShapeFileDataStore) store).getShapeFile();
        setStatus(MessageFormat.format(JAMS.i18n("Map_Loading"), file.getName()), false);
        new SwingWorker<GeoData.Catchment, Void>() {
            @Override
            protected GeoData.Catchment doInBackground() throws Exception {
                return GeoData.readCatchment(file);
            }

            @Override
            protected void done() {
                if (gen != generation) {
                    return;
                }
                try {
                    catchment = get();
                    map.setCatchment(catchment);
                    map.zoomToData();
                    setStatus(MessageFormat.format(JAMS.i18n("Map_HRU_Info"),
                            catchment.hruCount, catchment.getCrsName()), false);
                } catch (InterruptedException | ExecutionException ex) {
                    catchment = null;
                    map.setCatchment(null);
                    Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                    setStatus(file.getName() + ": " + cause.getMessage(), true);
                }
                reloadStations();
            }
        }.execute();
    }

    // ---------------------------------------------------------------------
    // stations
    /**
     * Places the shown stations again, after the CRS of the HRUs changed.
     */
    private void reloadStations() {
        for (Map.Entry<String, JCheckBox> e : storeBoxes.entrySet()) {
            if (e.getValue().isSelected()) {
                map.removeLayer(e.getKey());
                loadStations(e.getKey());
            }
        }
    }

    private void loadStations(String id) {
        final GeoData.Catchment c = catchment;
        final int gen = generation;
        final JCheckBox box = storeBoxes.get(id);
        setStatus(MessageFormat.format(JAMS.i18n("Map_Loading"), id), false);
        new SwingWorker<StationLayer, Void>() {
            @Override
            protected StationLayer doInBackground() throws Exception {
                return GeoData.readStations(ws, id, c, storeColors.get(id));
            }

            @Override
            protected void done() {
                if (gen != generation || !box.isSelected()) {
                    return;
                }
                try {
                    zoomPending.remove(id);
                    StationLayer layer = get();
                    if (layer == null) {
                        setStatus(id + ": " + JAMS.i18n("Map_Not_Time_Series"), true);
                        box.setSelected(false);
                        return;
                    }
                    map.removeLayer(id);
                    map.addLayer(layer);
                    if (c == null && !layer.stations.isEmpty()) {
                        map.zoomToData();
                    }
                    zoomIfLoaded();
                    int far = countFarAway(layer, c);
                    if (layer.unplaced > 0) {
                        setStatus(MessageFormat.format(JAMS.i18n("Map_Stations_Not_Placed"),
                                id, layer.unplaced), true);
                    } else if (far > 0) {
                        setStatus(MessageFormat.format(JAMS.i18n("Map_Stations_Far_Away"),
                                id, far, layer.stations.size(), c.getCrsName()), true);
                    } else {
                        setStatus(MessageFormat.format(JAMS.i18n("Map_Stations_Shown"),
                                id, layer.stations.size()), false);
                    }
                } catch (InterruptedException | ExecutionException ex) {
                    Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                    setStatus(id + ": " + cause.getMessage(), true);
                    box.setSelected(false);
                }
            }
        }.execute();
    }

    /**
     * Stations further from the HRUs than five times the size of the
     * catchment. They mean the coordinates do not fit the CRS of the HRU
     * shapefile; stations of the surrounding region are closer.
     */
    private static int countFarAway(StationLayer layer, GeoData.Catchment c) {
        if (c == null || c.rings.isEmpty()) {
            return 0;
        }
        double dLon = 5 * Math.max(c.maxLon - c.minLon, 0.05), dLat = 5 * Math.max(c.maxLat - c.minLat, 0.05);
        int far = 0;
        for (Station s : layer.stations) {
            if (s.lon < c.minLon - dLon || s.lon > c.maxLon + dLon
                    || s.lat < c.minLat - dLat || s.lat > c.maxLat + dLat) {
                far++;
            }
        }
        return far;
    }

    // ---------------------------------------------------------------------
    // quick view
    private void showSelection(List<Station> selection) {
        if (selection.isEmpty()) {
            chart.showMessage(selectionHint());
            return;
        }
        Set<String> missing = new TreeSet<String>();
        for (Station s : selection) {
            if (!series.containsKey(s.layer.storeId)) {
                missing.add(s.layer.storeId);
            }
        }
        if (missing.isEmpty()) {
            chart.showStations(selection, series);
            return;
        }
        chart.showMessage(MessageFormat.format(JAMS.i18n("Map_Loading"), String.join(", ", missing)));
        for (String id : missing) {
            if (!seriesLoading.add(id)) {
                continue;
            }
            new SwingWorker<GeoData.Series, Void>() {
                @Override
                protected GeoData.Series doInBackground() {
                    return GeoData.readSeries(ws, id);
                }

                @Override
                protected void done() {
                    seriesLoading.remove(id);
                    try {
                        GeoData.Series s = get();
                        if (s != null) {
                            series.put(id, s);
                        }
                    } catch (InterruptedException | ExecutionException ex) {
                        Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                        setStatus(id + ": " + cause.getMessage(), true);
                    }
                    // the selection may have changed in the meantime
                    List<Station> current = map.getSelection();
                    for (Station st : current) {
                        if (!series.containsKey(st.layer.storeId) && seriesLoading.contains(st.layer.storeId)) {
                            return;
                        }
                    }
                    if (current.isEmpty()) {
                        chart.showMessage(selectionHint());
                    } else {
                        chart.showStations(current, series);
                    }
                }
            }.execute();
        }
    }

    /**
     * Colored dot of a datastore in the list, with a check mark if shown.
     */
    private static class DotIcon implements Icon {

        private final Color color;
        private final boolean checked;

        DotIcon(Color color, boolean checked) {
            this.color = color;
            this.checked = checked;
        }

        @Override
        public void paintIcon(Component c, Graphics g0, int x, int y) {
            java.awt.Graphics2D g = (java.awt.Graphics2D) g0.create();
            g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
            if (checked) {
                g.setColor(color);
                g.fillOval(x + 2, y + 2, 12, 12);
                g.setColor(Color.WHITE);
                g.setStroke(new java.awt.BasicStroke(2f));
                g.drawPolyline(new int[]{x + 5, x + 7, x + 11}, new int[]{y + 8, y + 10, y + 5}, 3);
            } else {
                g.setColor(color);
                g.setStroke(new java.awt.BasicStroke(1.5f));
                g.drawOval(x + 2, y + 2, 12, 12);
            }
            g.dispose();
        }

        @Override
        public int getIconWidth() {
            return 16;
        }

        @Override
        public int getIconHeight() {
            return 16;
        }
    }
}
