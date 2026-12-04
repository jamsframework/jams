/*
 * StationLayer.java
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

import java.awt.Color;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The stations of one time series input datastore.
 */
public class StationLayer {

    final String storeId;
    final String parameter;
    final Color color;
    final List<Station> stations = new ArrayList<Station>();
    /**
     * Stations without valid coordinates, not drawn
     */
    int unplaced;

    StationLayer(String storeId, String parameter, Color color) {
        this.storeId = storeId;
        this.parameter = parameter;
        this.color = color;
    }

    public String getStoreId() {
        return storeId;
    }

    public String getParameter() {
        return parameter;
    }

    public Color getColor() {
        return color;
    }

    public List<Station> getStations() {
        return Collections.unmodifiableList(stations);
    }
}
