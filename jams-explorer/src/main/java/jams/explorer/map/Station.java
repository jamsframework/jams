/*
 * Station.java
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

/**
 * One station (data column) of a time series input datastore.
 */
public class Station {

    final StationLayer layer;
    final int column;
    final String name;
    final String id;
    final double elevation;
    final double x, y;
    final double lon, lat;

    Station(StationLayer layer, int column, String name, String id, double elevation,
            double x, double y, double lon, double lat) {
        this.layer = layer;
        this.column = column;
        this.name = name;
        this.id = id;
        this.elevation = elevation;
        this.x = x;
        this.y = y;
        this.lon = lon;
        this.lat = lat;
    }

    public StationLayer getLayer() {
        return layer;
    }

    public String getName() {
        return name;
    }

    @Override
    public String toString() {
        return name;
    }
}
