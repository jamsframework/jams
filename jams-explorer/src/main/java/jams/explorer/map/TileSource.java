/*
 * TileSource.java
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

/**
 * Background maps of the catchment map: web map tiles in the Web Mercator
 * projection, 256 x 256 pixels, addressed by zoom level, column and row.
 */
public enum TileSource {

    NONE(null, null, 19, ""),
    OSM("OpenStreetMap",
            "https://tile.openstreetmap.org/{z}/{x}/{y}.png", 19,
            "© OpenStreetMap contributors"),
    OPENTOPOMAP("OpenTopoMap",
            "https://tile.opentopomap.org/{z}/{x}/{y}.png", 17,
            "© OpenStreetMap contributors, SRTM | © OpenTopoMap (CC-BY-SA)"),
    ESRI_IMAGERY("Esri World Imagery",
            "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}", 19,
            "Tiles © Esri, Maxar, Earthstar Geographics, GIS User Community"),
    ESRI_TOPO("Esri World Topo",
            "https://server.arcgisonline.com/ArcGIS/rest/services/World_Topo_Map/MapServer/tile/{z}/{y}/{x}", 19,
            "Tiles © Esri");

    private final String title;
    private final String urlPattern;
    private final int maxZoom;
    private final String attribution;

    TileSource(String title, String urlPattern, int maxZoom, String attribution) {
        this.title = title;
        this.urlPattern = urlPattern;
        this.maxZoom = maxZoom;
        this.attribution = attribution;
    }

    public boolean hasTiles() {
        return urlPattern != null;
    }

    public String getUrl(int z, int x, int y) {
        return urlPattern.replace("{z}", Integer.toString(z))
                .replace("{x}", Integer.toString(x))
                .replace("{y}", Integer.toString(y));
    }

    public int getMaxZoom() {
        return maxZoom;
    }

    public String getAttribution() {
        return attribution;
    }

    @Override
    public String toString() {
        return title != null ? title : JAMS.i18n("Map_No_Background");
    }
}
