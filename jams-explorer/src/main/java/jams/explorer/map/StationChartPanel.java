/*
 * StationChartPanel.java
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

import java.awt.BorderLayout;
import java.awt.Color;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import org.jfree.chart.ChartPanel;
import org.jfree.chart.JFreeChart;
import org.jfree.chart.axis.DateAxis;
import org.jfree.chart.axis.NumberAxis;
import org.jfree.chart.plot.CombinedDomainXYPlot;
import org.jfree.chart.plot.XYPlot;
import org.jfree.chart.renderer.xy.XYLineAndShapeRenderer;
import org.jfree.data.xy.XYSeries;
import org.jfree.data.xy.XYSeriesCollection;

/**
 * Quick view of the data of the selected stations: one plot per datastore,
 * with a common time axis.
 */
class StationChartPanel extends JPanel {

    private static final Color[] SERIES_COLORS = {
        new Color(31, 119, 180), new Color(214, 39, 40), new Color(44, 160, 44),
        new Color(255, 127, 14), new Color(148, 103, 189), new Color(140, 86, 75),
        new Color(227, 119, 194), new Color(127, 127, 127), new Color(188, 189, 34),
        new Color(23, 190, 207)};

    private final JLabel message = new JLabel("", SwingConstants.CENTER);

    StationChartPanel() {
        super(new BorderLayout());
        message.setForeground(Color.GRAY);
        add(message, BorderLayout.CENTER);
    }

    void showMessage(String text) {
        removeAll();
        message.setText(text);
        add(message, BorderLayout.CENTER);
        revalidate();
        repaint();
    }

    /**
     * @param series the data of the datastores of all stations
     */
    void showStations(List<Station> stations, Map<String, GeoData.Series> series) {

        Map<StationLayer, XYSeriesCollection> plots = new LinkedHashMap<StationLayer, XYSeriesCollection>();
        for (Station s : stations) {
            GeoData.Series data = series.get(s.layer.storeId);
            if (data == null || s.column >= data.values.length) {
                continue;
            }
            XYSeries xy = new XYSeries(s.name + " (" + s.layer.storeId + ")", false, true);
            double[] v = data.values[s.column];
            for (int i = 0; i < data.time.length; i++) {
                // gaps for missing values
                xy.add(data.time[i], Double.isNaN(v[i]) ? null : v[i], false);
            }
            plots.computeIfAbsent(s.layer, k -> new XYSeriesCollection()).addSeries(xy);
        }

        DateAxis timeAxis = new DateAxis();
        timeAxis.setLowerMargin(0.01);
        timeAxis.setUpperMargin(0.01);
        CombinedDomainXYPlot combined = new CombinedDomainXYPlot(timeAxis);
        combined.setGap(8);
        int colorIndex = 0;
        for (Map.Entry<StationLayer, XYSeriesCollection> e : plots.entrySet()) {
            NumberAxis axis = new NumberAxis(e.getKey().parameter);
            axis.setAutoRangeIncludesZero(false);
            XYLineAndShapeRenderer renderer = new XYLineAndShapeRenderer(true, false);
            for (int i = 0; i < e.getValue().getSeriesCount(); i++) {
                renderer.setSeriesPaint(i, SERIES_COLORS[colorIndex++ % SERIES_COLORS.length]);
            }
            XYPlot plot = new XYPlot(e.getValue(), null, axis, renderer);
            plot.setBackgroundPaint(Color.WHITE);
            plot.setDomainGridlinePaint(Color.LIGHT_GRAY);
            plot.setRangeGridlinePaint(Color.LIGHT_GRAY);
            combined.add(plot);
        }

        JFreeChart chart = new JFreeChart(null, JFreeChart.DEFAULT_TITLE_FONT, combined, true);
        chart.setBackgroundPaint(getBackground());
        ChartPanel panel = new ChartPanel(chart, false, true, false, true, true);
        panel.setMouseWheelEnabled(true);
        panel.setMaximumDrawWidth(4000);
        panel.setMaximumDrawHeight(3000);

        removeAll();
        add(panel, BorderLayout.CENTER);
        revalidate();
        repaint();
    }
}
