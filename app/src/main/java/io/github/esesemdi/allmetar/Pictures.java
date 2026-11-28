package io.github.esesemdi.allmetar;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.LruCache;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import io.github.esesemdi.allmetar.core.HttpFetcher;
import io.github.esesemdi.allmetar.core.Imagery;
import io.github.esesemdi.allmetar.core.Station;

/**
 * Radar and forecast chart pictures: finds out which ones exist for a location, downloads them
 * when they are looked at and keeps copies so they still show without a connection.
 * Everything public is called on the main thread.
 */
final class Pictures {
    /** The list of pictures is asked for again when it is older than this (seconds). */
    private static final long LIST_MAX_AGE = 5 * 60;
    /** A failed download is not tried again on its own before this many seconds have passed. */
    private static final long RETRY_AFTER = 60;
    private static final long KEEP_FILES = 3 * 86400L;
    private static final int MAX_IMAGE_BYTES = 6 * 1024 * 1024;
    private static final String PREFS = "pictures";

    /** What is known about the pictures of one location. */
    static final class Index {
        List<Imagery.Pic> pics = Collections.emptyList();
        /** Epoch seconds of the last successful look-up, 0 when never. */
        long at;
        boolean busy;
        /** Why the last look-up failed, or null. */
        String error;
    }

    private static Pictures instance;

    static synchronized Pictures get(Context c) {
        if (instance == null) {
            instance = new Pictures(c.getApplicationContext());
        }
        return instance;
    }

    private final Context app;
    private final File dir;
    private final ExecutorService pool = Executors.newFixedThreadPool(3);
    private final HttpFetcher http = new HttpFetcher(App.USER_AGENT, 10000, 20000);
    private final Map<String, Index> indexes = new HashMap<>();
    private final Set<String> loading = new HashSet<>();
    private final Map<String, Long> loadedAt = new HashMap<>();
    private final Map<String, Long> failedAt = new HashMap<>();
    private final Map<String, String> errors = new HashMap<>();
    private final List<Runnable> listeners = new CopyOnWriteArrayList<>();
    private final LruCache<String, Bitmap> bitmaps = new LruCache<String, Bitmap>(48 * 1024 * 1024) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return value.getByteCount();
        }
    };

    private Pictures(Context app) {
        this.app = app;
        this.dir = new File(app.getCacheDir(), "pictures");
        pool.execute(this::prune);
    }

    void addListener(Runnable r) {
        listeners.add(r);
    }

    void removeListener(Runnable r) {
        listeners.remove(r);
    }

    private void changed() {
        for (Runnable r : listeners) {
            r.run();
        }
    }

    // ------------------------------------------------------------ which pictures exist

    /** What is known now; starts a look-up in the background when that is missing or old. */
    Index index(Station s) {
        Index ix = peek(s);
        if (!ix.busy && App.now() - ix.at > LIST_MAX_AGE
                && (ix.error == null || App.now() - failed(s.id) > RETRY_AFTER)) {
            lookUp(s, ix);
        }
        return ix;
    }

    /** What is known now, without starting any download. */
    Index peek(Station s) {
        Index ix = indexes.get(s.id);
        if (ix == null) {
            ix = new Index();
            indexes.put(s.id, ix);
            restore(s, ix);
        }
        return ix;
    }

    /** Asks again now and lets failed downloads be retried. */
    void refresh(Station s) {
        failedAt.clear();
        errors.clear();
        Index ix = index(s);
        if (!ix.busy) {
            lookUp(s, ix);
        }
        // pictures whose address stays the same are fetched again when next shown
        for (Imagery.Pic p : ix.pics) {
            if (p.maxAge > 0) {
                loadedAt.remove(p.key);
            }
        }
    }

    private long failed(String key) {
        Long t = failedAt.get(key);
        return t == null ? 0 : t;
    }

    private static double number(String s) {
        try {
            return Double.parseDouble(s);
        } catch (RuntimeException e) {
            return Double.NaN;
        }
    }

    private File listFile(String id) {
        return new File(dir, "list-" + id + ".json");
    }

    /** Shows what was known last time straight away, before anything is downloaded. */
    private void restore(Station s, Index ix) {
        double lat = s.airport == null ? Double.NaN : number(s.airport.lat);
        double lon = s.airport == null ? Double.NaN : number(s.airport.lon);
        String country = s.country();
        try {
            if ("CA".equals(country)) {
                File f = listFile(s.id);
                if (f.isFile()) {
                    ix.pics = Imagery.parseCfps(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8),
                            lat, lon);
                }
            } else if ("US".equals(country)) {
                String radar = prefs().getString("nws-" + s.id, "");
                ix.pics = Imagery.us(radar, lat, lon);
                if (!radar.isEmpty() || Double.isNaN(lat)) {
                    ix.at = App.now(); // nothing to ask: the addresses are fixed
                }
            } else {
                ix.at = App.now();
            }
        } catch (IOException | RuntimeException e) {
            ix.pics = Collections.emptyList();
        }
    }

    private SharedPreferences prefs() {
        return app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private void lookUp(final Station s, final Index ix) {
        final String country = s.country();
        final double lat = s.airport == null ? Double.NaN : number(s.airport.lat);
        final double lon = s.airport == null ? Double.NaN : number(s.airport.lon);
        if (!"CA".equals(country) && !"US".equals(country)) {
            ix.at = App.now();
            return;
        }
        ix.busy = true;
        pool.execute(() -> {
            List<Imagery.Pic> pics = null;
            String error = null;
            try {
                if ("CA".equals(country)) {
                    String json = http.get(Imagery.cfpsUrl(s.id));
                    pics = Imagery.parseCfps(json, lat, lon);
                    dir.mkdirs();
                    Files.write(listFile(s.id).toPath(), json.getBytes(StandardCharsets.UTF_8));
                } else {
                    String radar = prefs().getString("nws-" + s.id, "");
                    if (radar.isEmpty() && !Double.isNaN(lat) && !Double.isNaN(lon)) {
                        radar = Imagery.parseNwsRadar(http.get(Imagery.nwsPointsUrl(lat, lon)));
                        if (!radar.isEmpty()) {
                            prefs().edit().putString("nws-" + s.id, radar).apply();
                        }
                    }
                    pics = Imagery.us(radar, lat, lon);
                }
            } catch (IOException | RuntimeException e) {
                error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            }
            final List<Imagery.Pic> found = pics;
            final String problem = error;
            App.ui(() -> {
                ix.busy = false;
                if (found != null) {
                    ix.pics = found;
                    ix.at = App.now();
                    ix.error = null;
                } else {
                    ix.error = problem;
                    failedAt.put(s.id, App.now());
                }
                changed();
            });
        });
    }

    // ------------------------------------------------------------ the pictures themselves

    File file(Imagery.Pic p) {
        return new File(dir, p.key);
    }

    boolean isLoading(String key) {
        return loading.contains(key);
    }

    /** Why the picture could not be fetched, or null. */
    String error(String key) {
        return errors.get(key);
    }

    /** The picture when it is in memory; otherwise null, and it is fetched in the background. */
    Bitmap bitmap(final Imagery.Pic p) {
        Bitmap b = bitmaps.get(p.key);
        long now = App.now();
        Long at = loadedAt.get(p.key);
        boolean stale = p.maxAge > 0 && (at == null || now - at > p.maxAge);
        if ((b == null || stale) && !loading.contains(p.key) && now - failed(p.key) > RETRY_AFTER) {
            load(p.key, file(p), p.url, p.maxAge, false);
        }
        return b;
    }

    /** The picture only if it is in memory already; never starts a download. */
    Bitmap cached(Imagery.Pic p) {
        return bitmaps.get(p.key);
    }

    /** A picture that is already a file on this device (an imported chart). */
    Bitmap bitmap(File f) {
        String key = "file:" + f.getName() + ":" + f.lastModified();
        Bitmap b = bitmaps.get(key);
        if (b == null && !loading.contains(key) && !errors.containsKey(key)) {
            load(key, f, null, 0, true);
        }
        return b;
    }

    String keyOf(File f) {
        return "file:" + f.getName() + ":" + f.lastModified();
    }

    private void load(final String key, final File f, final String url, final long maxAge, final boolean lineArt) {
        loading.add(key);
        pool.execute(() -> {
            Bitmap b = null;
            String error = null;
            try {
                boolean fresh = f.isFile() && f.length() > 0
                        && (maxAge == 0 || System.currentTimeMillis() - f.lastModified() < maxAge * 1000L);
                if (!fresh && url != null) {
                    try {
                        download(url, f);
                    } catch (IOException e) {
                        if (!f.isFile()) {
                            throw e; // an older copy is better than nothing
                        }
                    }
                }
                b = decode(f, lineArt);
                if (b == null) {
                    error = "Could not be read";
                    if (url != null) {
                        f.delete();
                    }
                }
            } catch (IOException | RuntimeException | OutOfMemoryError e) {
                error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            }
            final Bitmap result = b;
            final String problem = error;
            App.ui(() -> {
                loading.remove(key);
                if (result != null) {
                    bitmaps.put(key, result);
                    loadedAt.put(key, App.now());
                    errors.remove(key);
                    failedAt.remove(key);
                } else {
                    errors.put(key, problem);
                    failedAt.put(key, App.now());
                }
                changed();
            });
        });
    }

    /** Black-and-white line art is decoded at half the memory per pixel. */
    private static Bitmap decode(File f, boolean lineArt) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getPath(), bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return null;
        }
        BitmapFactory.Options o = new BitmapFactory.Options();
        int sample = 1;
        while ((long) (bounds.outWidth / sample) * (bounds.outHeight / sample) > 12_000_000L) {
            sample *= 2;
        }
        o.inSampleSize = sample;
        if (lineArt) {
            o.inPreferredConfig = Bitmap.Config.RGB_565;
        }
        return BitmapFactory.decodeFile(f.getPath(), o);
    }

    private void download(String address, File to) throws IOException {
        dir.mkdirs();
        File part = new File(to.getPath() + ".part");
        HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
        try {
            c.setConnectTimeout(10000);
            c.setReadTimeout(25000);
            c.setRequestProperty("User-Agent", App.USER_AGENT);
            c.setRequestProperty("Accept", "image/*");
            int code = c.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK) {
                throw new IOException("Server answered HTTP " + code);
            }
            try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(part)) {
                byte[] buf = new byte[16 * 1024];
                int total = 0;
                int n;
                while ((n = in.read(buf)) > 0) {
                    total += n;
                    if (total > MAX_IMAGE_BYTES) {
                        throw new IOException("Picture too large");
                    }
                    out.write(buf, 0, n);
                }
            }
            if (!part.renameTo(to)) {
                throw new IOException("Could not save the picture");
            }
            to.setLastModified(System.currentTimeMillis());
        } finally {
            c.disconnect();
            if (part.isFile()) {
                part.delete();
            }
        }
    }

    /** Removes saved pictures that have not been refreshed for days. */
    private void prune() {
        File[] files = dir.listFiles();
        if (files == null) {
            return;
        }
        long cutoff = System.currentTimeMillis() - KEEP_FILES * 1000L;
        List<File> old = new ArrayList<>();
        for (File f : files) {
            if (f.isFile() && f.lastModified() < cutoff && !f.getName().startsWith("list-")) {
                old.add(f);
            }
        }
        for (File f : old) {
            f.delete();
        }
    }
}
