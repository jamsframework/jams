/*
 * GeoData.java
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
import jams.data.Attribute;
import jams.workspace.DataSetDefinition;
import jams.workspace.DataValue;
import jams.workspace.DefaultDataSet;
import jams.workspace.JAMSWorkspace;
import jams.workspace.stores.InputDataStore;
import jams.workspace.stores.TSDataStore;
import java.awt.Color;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import org.geotools.api.feature.simple.SimpleFeature;
import org.geotools.api.referencing.crs.CoordinateReferenceSystem;
import org.geotools.api.referencing.operation.MathTransform;
import org.geotools.data.shapefile.ShapefileDataStore;
import org.geotools.data.simple.SimpleFeatureIterator;
import org.geotools.geometry.jts.JTS;
import org.geotools.referencing.CRS;
import org.geotools.referencing.crs.DefaultGeographicCRS;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.Geometry;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.operation.union.UnaryUnionOp;
import org.locationtech.jts.simplify.TopologyPreservingSimplifier;

/**
 * Reads the geodata of the catchment map: the outline of the HRUs, the
 * stations of time series datastores and their data.
 */
public class GeoData {

    private GeoData() {
    }

    /**
     * Outline of all HRUs, in geographic coordinates (WGS 84).
     */
    public static class Catchment {

        /**
         * Outer rings as lon, lat, lon, lat, ...
         */
        final List<double[]> rings = new ArrayList<double[]>();
        double minLon = Double.MAX_VALUE, minLat = Double.MAX_VALUE;
        double maxLon = -Double.MAX_VALUE, maxLat = -Double.MAX_VALUE;
        int hruCount;
        CoordinateReferenceSystem crs;
        /**
         * Transformation from the CRS of the HRUs to WGS 84, null if that
         * CRS is WGS 84
         */
        MathTransform toWgs84;

        String getCrsName() {
            return crs.getName().getCode();
        }
    }

    /**
     * Data of all columns of a time series datastore
     */
    public static class Series {

        final long[] time;
        final double[][] values;

        Series(long[] time, double[][] values) {
            this.time = time;
            this.values = values;
        }
    }

    /**
     * Reads the HRU polygons, merges them and keeps the outer boundaries of
     * the result. Small parts (slivers between HRUs) and holes are dropped.
     * The CRS comes only from the .prj file of the shapefile.
     */
    static Catchment readCatchment(File shapeFile) throws Exception {

        ShapefileDataStore ds = new ShapefileDataStore(shapeFile.toURI().toURL());
        try {
            Catchment c = new Catchment();
            c.crs = ds.getSchema().getCoordinateReferenceSystem();
            if (c.crs == null) {
                throw new IllegalStateException(JAMS.i18n("Map_No_Projection"));
            }
            if (!CRS.equalsIgnoreMetadata(c.crs, DefaultGeographicCRS.WGS84)) {
                c.toWgs84 = CRS.findMathTransform(c.crs, DefaultGeographicCRS.WGS84, true);
            }

            List<Geometry> geoms = new ArrayList<Geometry>();
            try (SimpleFeatureIterator it = ds.getFeatureSource().getFeatures().features()) {
                while (it.hasNext()) {
                    SimpleFeature f = it.next();
                    Object g = f.getDefaultGeometry();
                    if (g instanceof Geometry && !((Geometry) g).isEmpty()) {
                        geoms.add((Geometry) g);
                    }
                }
            }
            c.hruCount = geoms.size();
            if (geoms.isEmpty()) {
                return c;
            }

            Geometry union;
            try {
                union = UnaryUnionOp.union(geoms);
            } catch (RuntimeException ex) {
                // invalid polygons: repair them first
                List<Geometry> fixed = new ArrayList<Geometry>();
                for (Geometry g : geoms) {
                    fixed.add(g.buffer(0));
                }
                union = UnaryUnionOp.union(fixed);
            }

            double total = union.getArea();
            for (int i = 0; i < union.getNumGeometries(); i++) {
                Geometry part = union.getGeometryN(i);
                if (!(part instanceof Polygon) || part.getArea() < total * 1e-4) {
                    continue;
                }
                Geometry ring = ((Polygon) part).getExteriorRing();
                if (c.toWgs84 != null) {
                    ring = JTS.transform(ring, c.toWgs84);
                }
                double[] coords = new double[ring.getNumPoints() * 2];
                Coordinate[] cs = ring.getCoordinates();
                for (int j = 0; j < cs.length; j++) {
                    coords[2 * j] = cs[j].x;
                    coords[2 * j + 1] = cs[j].y;
                    c.minLon = Math.min(c.minLon, cs[j].x);
                    c.maxLon = Math.max(c.maxLon, cs[j].x);
                    c.minLat = Math.min(c.minLat, cs[j].y);
                    c.maxLat = Math.max(c.maxLat, cs[j].y);
                }
                c.rings.add(coords);
            }
            // fewer points for drawing, about 1/5000 of the extent
            double tolerance = Math.max(c.maxLon - c.minLon, c.maxLat - c.minLat) / 5000;
            for (int i = 0; i < c.rings.size(); i++) {
                c.rings.set(i, simplify(c.rings.get(i), tolerance));
            }
            return c;
        } finally {
            ds.dispose();
        }
    }

    private static double[] simplify(double[] ring, double tolerance) {
        Coordinate[] cs = new Coordinate[ring.length / 2];
        for (int i = 0; i < cs.length; i++) {
            cs[i] = new Coordinate(ring[2 * i], ring[2 * i + 1]);
        }
        org.locationtech.jts.geom.GeometryFactory gf = new org.locationtech.jts.geom.GeometryFactory();
        Geometry g = TopologyPreservingSimplifier.simplify(gf.createLinearRing(cs), tolerance);
        Coordinate[] out = g.getCoordinates();
        double[] result = new double[out.length * 2];
        for (int i = 0; i < out.length; i++) {
            result[2 * i] = out[i].x;
            result[2 * i + 1] = out[i].y;
        }
        return result;
    }

    /**
     * Finds an attribute of the datastore header regardless of its case.
     */
    private static List<Object> attribute(DataSetDefinition def, String name) {
        for (String a : def.getAttributeNames()) {
            if (a.equalsIgnoreCase(name)) {
                return def.getAttributeValues(a);
            }
        }
        return null;
    }

    private static double number(List<Object> values, int i) {
        if (values == null || i >= values.size() || values.get(i) == null) {
            return Double.NaN;
        }
        Object v = values.get(i);
        if (v instanceof Number) {
            return ((Number) v).doubleValue();
        }
        try {
            return Double.parseDouble(v.toString());
        } catch (NumberFormatException ex) {
            return Double.NaN;
        }
    }

    private static String text(List<Object> values, int i, String fallback) {
        if (values == null || i >= values.size() || values.get(i) == null) {
            return fallback;
        }
        return values.get(i).toString();
    }

    private static TSDataStore openTS(JAMSWorkspace ws, String storeId) {
        InputDataStore store = ws.getInputDataStore(storeId);
        if (store instanceof TSDataStore) {
            return (TSDataStore) store;
        }
        if (store != null) {
            try {
                store.close();
            } catch (Exception ex) {
            }
        }
        return null;
    }

    /**
     * Reads the station locations of a time series datastore. The
     * coordinates are always taken in the CRS of the HRU shapefile; CRS
     * information in the datastore itself is ignored.
     *
     * @param catchment the HRUs, null if there are none: then no station can
     * be placed
     */
    static StationLayer readStations(JAMSWorkspace ws, String storeId, Catchment catchment,
            Color color) throws Exception {

        TSDataStore store = openTS(ws, storeId);
        if (store == null) {
            return null;
        }
        try {
            DataSetDefinition def = store.getDataSetDefinition();
            List<Object> xs = attribute(def, "X");
            List<Object> ys = attribute(def, "Y");
            List<Object> names = attribute(def, "NAME");
            List<Object> ids = attribute(def, "ID");
            List<Object> elevations = attribute(def, "ELEVATION");
            List<Object> parameter = attribute(def, "PARAMETER");

            StationLayer layer = new StationLayer(storeId,
                    text(parameter, 0, storeId), color);

            int n = def.getColumnCount();
            double[] point = new double[2];
            for (int i = 0; i < n; i++) {
                double x = number(xs, i), y = number(ys, i);
                if (Double.isNaN(x) || Double.isNaN(y) || catchment == null) {
                    layer.unplaced++;
                    continue;
                }
                point[0] = x;
                point[1] = y;
                if (catchment.toWgs84 != null) {
                    catchment.toWgs84.transform(point, 0, point, 0, 1);
                }
                layer.stations.add(new Station(layer, i,
                        text(names, i, "#" + (i + 1)), text(ids, i, Integer.toString(i + 1)),
                        number(elevations, i), x, y, point[0], point[1]));
            }
            return layer;
        } finally {
            store.close();
        }
    }

    /**
     * Reads all values of a time series datastore. Missing values are NaN.
     */
    static Series readSeries(JAMSWorkspace ws, String storeId) {

        TSDataStore store = openTS(ws, storeId);
        if (store == null) {
            return null;
        }
        try {
            int n = store.getDataSetDefinition().getColumnCount();
            double missing = JAMS.getMissingDataValue();
            double storeMissing;
            try {
                storeMissing = Double.parseDouble(store.getMissingDataValue());
            } catch (RuntimeException ex) {
                storeMissing = missing;
            }

            long[] time = new long[1024];
            double[][] values = new double[n][1024];
            int count = 0;
            while (store.hasNext()) {
                DefaultDataSet ds = store.getNext();
                if (ds == null) {
                    break;
                }
                DataValue[] data = ds.getData();
                if (count == time.length) {
                    time = java.util.Arrays.copyOf(time, count * 2);
                    for (int c = 0; c < n; c++) {
                        values[c] = java.util.Arrays.copyOf(values[c], count * 2);
                    }
                }
                Object date = data[0] == null ? null : data[0].getObject();
                time[count] = date instanceof Attribute.Calendar
                        ? ((Attribute.Calendar) date).getTimeInMillis()
                        : data[0].getLong() * 1000;
                for (int c = 0; c < n; c++) {
                    double v = c + 1 < data.length && data[c + 1] != null ? data[c + 1].getDouble() : Double.NaN;
                    if (v == missing || v == storeMissing) {
                        v = Double.NaN;
                    }
                    values[c][count] = v;
                }
                count++;
            }
            time = java.util.Arrays.copyOf(time, count);
            for (int c = 0; c < n; c++) {
                values[c] = java.util.Arrays.copyOf(values[c], count);
            }
            return new Series(time, values);
        } finally {
            store.close();
        }
    }
}
