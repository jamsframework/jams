/*
 * TileLoader.java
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

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.LinkedBlockingDeque;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;

/**
 * Loads map tiles in the background and keeps them in memory and in a disk
 * cache in the user's home directory. All methods except the download itself
 * run on the event dispatch thread.
 */
class TileLoader {

    private static final int MEMORY_TILES = 500;
    private static final long MAX_AGE = 30L * 24 * 3600 * 1000;
    private static final long RETRY_AFTER = 60 * 1000;
    private static final String USER_AGENT = "JAMS-DataExplorer";

    private final Map<String, BufferedImage> memory = new LinkedHashMap<String, BufferedImage>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, BufferedImage> eldest) {
            return size() > MEMORY_TILES;
        }
    };
    private final Set<String> pending = new HashSet<String>();
    private final Map<String, Long> failed = new HashMap<String, Long>();
    private final ThreadPoolExecutor executor;
    private final File cacheDir;
    private final Runnable onLoaded;
    private volatile String lastError;

    /**
     * @param onLoaded called on the event dispatch thread when a tile has
     * arrived
     */
    TileLoader(Runnable onLoaded) {
        this.onLoaded = onLoaded;
        this.cacheDir = new File(System.getProperty("user.home"), ".jams" + File.separator + "tilecache");
        // newest requests first: after zooming or panning the visible tiles
        // come before those of the old view
        LinkedBlockingDeque<Runnable> queue = new LinkedBlockingDeque<Runnable>() {
            @Override
            public boolean offer(Runnable r) {
                return super.offerFirst(r);
            }
        };
        executor = new ThreadPoolExecutor(4, 4, 30, TimeUnit.SECONDS, queue, r -> {
            Thread t = new Thread(r, "map tile loader");
            t.setDaemon(true);
            return t;
        });
        executor.allowCoreThreadTimeOut(true);
    }

    private static String key(TileSource source, int z, int x, int y) {
        return source.name() + "/" + z + "/" + x + "/" + y;
    }

    /**
     * @return the tile if it is in memory, otherwise null; then it is loaded
     */
    BufferedImage get(TileSource source, int z, int x, int y) {
        String key = key(source, z, x, y);
        BufferedImage image = memory.get(key);
        if (image == null && !pending.contains(key)) {
            Long failedAt = failed.get(key);
            if (failedAt == null || System.currentTimeMillis() - failedAt > RETRY_AFTER) {
                pending.add(key);
                executor.execute(() -> load(source, z, x, y, key));
            }
        }
        return image;
    }

    /**
     * @return the tile if it is in memory, without loading it
     */
    BufferedImage getCached(TileSource source, int z, int x, int y) {
        return memory.get(key(source, z, x, y));
    }

    void clearQueue() {
        executor.getQueue().clear();
        pending.clear();
    }

    void dispose() {
        executor.shutdownNow();
    }

    private void load(TileSource source, int z, int x, int y, String key) {
        BufferedImage image = null;
        File file = new File(cacheDir, key.replace('/', File.separatorChar) + ".tile");
        try {
            boolean fresh = file.exists() && System.currentTimeMillis() - file.lastModified() < MAX_AGE;
            if (fresh) {
                image = ImageIO.read(file);
            }
            if (image == null) {
                try {
                    byte[] data = download(source.getUrl(z, x, y));
                    image = ImageIO.read(new ByteArrayInputStream(data));
                    if (image != null) {
                        file.getParentFile().mkdirs();
                        Files.write(file.toPath(), data);
                    }
                } catch (IOException ex) {
                    reportError(ex);
                    // offline: an old tile is better than none
                    if (file.exists()) {
                        image = ImageIO.read(file);
                    }
                }
            }
        } catch (IOException ex) {
            image = null;
        }
        final BufferedImage result = image;
        SwingUtilities.invokeLater(() -> {
            pending.remove(key);
            if (result != null) {
                memory.put(key, result);
                failed.remove(key);
                lastError = null;
                onLoaded.run();
            } else {
                failed.put(key, System.currentTimeMillis());
            }
        });
    }

    /**
     * @return the reason why the last tile could not be downloaded, null if
     * the last download worked
     */
    String getLastError() {
        return lastError;
    }

    private synchronized void reportError(IOException ex) {
        String msg = ex.getClass().getSimpleName() + (ex.getMessage() != null ? ": " + ex.getMessage() : "");
        if (!msg.equals(lastError)) {
            java.util.logging.Logger.getLogger(TileLoader.class.getName()).warning("Map tile download failed: " + msg);
        }
        lastError = msg;
        SwingUtilities.invokeLater(onLoaded);
    }

    private static byte[] download(String url) throws IOException {
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        con.setConnectTimeout(10000);
        con.setReadTimeout(20000);
        con.setRequestProperty("User-Agent", USER_AGENT);
        try {
            if (con.getResponseCode() != HttpURLConnection.HTTP_OK) {
                throw new IOException("HTTP " + con.getResponseCode() + " for " + url);
            }
            try (InputStream in = con.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int n;
                while ((n = in.read(buffer)) > 0) {
                    out.write(buffer, 0, n);
                }
                return out.toByteArray();
            }
        } finally {
            con.disconnect();
        }
    }
}
