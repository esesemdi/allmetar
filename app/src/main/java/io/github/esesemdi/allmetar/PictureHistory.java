package io.github.esesemdi.allmetar;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.esesemdi.allmetar.core.HttpFetcher;
import io.github.esesemdi.allmetar.core.Imagery;
import io.github.esesemdi.allmetar.core.Json;
import io.github.esesemdi.allmetar.core.Station;
import io.github.esesemdi.allmetar.core.Store;

/**
 * Radar pictures and charts of the past week, for the history of a location: one radar picture per
 * three hours and one chart of each kind per valid time. A picture is kept when it is looked at,
 * and, on a connection that is not metered, with every update in the background.
 */
final class PictureHistory {
    static final long KEEP = 7 * 86400L;
    private static final int MAX_BYTES = 6 * 1024 * 1024;

    static final class Entry {
        final long time;
        final String section;
        final String kind;
        final String slot;
        final String file;

        Entry(long time, String section, String kind, String slot, String file) {
            this.time = time;
            this.section = section;
            this.kind = kind;
            this.slot = slot;
            this.file = file;
        }

        /** "RADAR SNOW", "GFA CLOUDS & WX" */
        String label() {
            return kind.isEmpty() ? section : section + " " + kind;
        }
    }

    private static PictureHistory instance;

    static synchronized PictureHistory get(Context c) {
        if (instance == null) {
            instance = new PictureHistory(c.getApplicationContext());
        }
        return instance;
    }

    private final Context app;
    private final File dir;
    private Map<String, List<Entry>> index;

    private PictureHistory(Context app) {
        this.app = app;
        this.dir = new File(app.getFilesDir(), "history");
    }

    File file(Entry e) {
        return new File(dir, e.file);
    }

    /** The pictures kept for a location that are not older than a week, newest first. */
    synchronized List<Entry> of(String id, long now) {
        List<Entry> out = new ArrayList<>();
        List<Entry> all = load().get(id);
        if (all != null) {
            for (Entry e : all) {
                if (now - e.time <= KEEP) {
                    out.add(e);
                }
            }
        }
        Collections.sort(out, (a, b) -> Long.compare(b.time, a.time));
        return out;
    }

    /** True when this picture, or another one for the same stretch of time, is kept already. */
    synchronized boolean has(String id, Imagery.Pic pic, long now) {
        List<Entry> all = load().get(id);
        if (all == null) {
            return false;
        }
        String slot = Imagery.historySlot(pic, now);
        for (Entry e : all) {
            if (e.slot.equals(slot)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Keeps a copy of a picture that has been downloaded. Does nothing for a forecast chart whose
     * time has not come, for a picture already kept, or for a file that is not a picture.
     */
    synchronized boolean keep(String id, Imagery.Pic pic, File downloaded, long now) {
        if (!Imagery.isHistoryYet(pic, now) || has(id, pic, now) || !isPicture(downloaded)) {
            return false;
        }
        long time = Imagery.historyTime(pic, now);
        String slot = Imagery.historySlot(pic, now);
        String name = (slot + "_" + pic.key).replaceAll("[^A-Za-z0-9._-]", "_");
        File out = new File(dir, name);
        try {
            if (!out.isFile()) {
                dir.mkdirs();
                File part = new File(dir, name + ".part");
                try (InputStream in = new FileInputStream(downloaded); OutputStream to = new FileOutputStream(part)) {
                    byte[] buf = new byte[16 * 1024];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        to.write(buf, 0, n);
                    }
                }
                if (!part.renameTo(out)) {
                    part.delete();
                    return false;
                }
            }
        } catch (IOException e) {
            return false;
        }
        List<Entry> all = load().get(id);
        if (all == null) {
            all = new ArrayList<>();
            index.put(id, all);
        }
        all.add(new Entry(time, pic.section, pic.kind, slot, name));
        save();
        return true;
    }

    /** Forgets what is older than a week or belongs to a location that is no longer saved. */
    synchronized void prune(Collection<String> ids, long now) {
        Map<String, List<Entry>> all = load();
        Set<String> used = new HashSet<>();
        boolean changed = all.keySet().retainAll(new HashSet<>(ids));
        for (List<Entry> list : all.values()) {
            for (int i = list.size() - 1; i >= 0; i--) {
                if (now - list.get(i).time > KEEP) {
                    list.remove(i);
                    changed = true;
                } else {
                    used.add(list.get(i).file);
                }
            }
        }
        if (changed) {
            save();
        }
        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                if (!f.getName().equals("index.json") && !used.contains(f.getName())) {
                    f.delete();
                }
            }
        }
    }

    private static boolean isPicture(File f) {
        if (f == null || !f.isFile() || f.length() < 100) {
            return false;
        }
        try (InputStream in = new FileInputStream(f)) {
            int a = in.read();
            int b = in.read();
            return (a == 0x89 && b == 'P') || (a == 'G' && b == 'I') || (a == 0xFF && b == 0xD8);
        } catch (IOException e) {
            return false;
        }
    }

    private Map<String, List<Entry>> load() {
        if (index != null) {
            return index;
        }
        index = new LinkedHashMap<>();
        try {
            File f = new File(dir, "index.json");
            if (f.isFile()) {
                Map<String, Object> root = Json.obj(Json.parse(new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8)));
                for (Map.Entry<String, Object> station : Json.obj(root.get("stations")).entrySet()) {
                    List<Entry> list = new ArrayList<>();
                    for (Object o : Json.arr(station.getValue())) {
                        Map<String, Object> m = Json.obj(o);
                        String file = Json.str(m, "f", "");
                        if (!file.isEmpty() && new File(dir, file).isFile()) {
                            list.add(new Entry(Json.lng(m, "t", 0), Json.str(m, "s", ""), Json.str(m, "k", ""),
                                    Json.str(m, "slot", ""), file));
                        }
                    }
                    index.put(station.getKey(), list);
                }
            }
        } catch (IOException | RuntimeException e) {
            // starts empty
        }
        return index;
    }

    private void save() {
        Map<String, Object> stations = new LinkedHashMap<>();
        for (Map.Entry<String, List<Entry>> station : index.entrySet()) {
            List<Object> list = new ArrayList<>();
            for (Entry e : station.getValue()) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("t", e.time);
                m.put("s", e.section);
                m.put("k", e.kind);
                m.put("slot", e.slot);
                m.put("f", e.file);
                list.add(m);
            }
            stations.put(station.getKey(), list);
        }
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("stations", stations);
        try {
            dir.mkdirs();
            File part = new File(dir, "index.json.part");
            Files.write(part.toPath(), Json.write(root).getBytes(StandardCharsets.UTF_8));
            File f = new File(dir, "index.json");
            if (!part.renameTo(f)) {
                Files.write(f.toPath(), Json.write(root).getBytes(StandardCharsets.UTF_8));
                part.delete();
            }
        } catch (IOException e) {
            // kept in memory; written with the next picture
        }
    }

    // ------------------------------------------------------------ keeping pictures in the background

    /**
     * Fetches and keeps the current radar picture and charts of every saved location. Only on a
     * connection that is not metered: a week of pictures is several megabytes per region.
     * Runs on the calling (background) thread.
     */
    static void archive(Context c) {
        final Context app = c.getApplicationContext();
        ConnectivityManager cm = app.getSystemService(ConnectivityManager.class);
        PictureHistory history = get(app);
        Store store = App.store(app);
        long now = App.now();
        try {
            if (cm != null && !cm.isActiveNetworkMetered()) {
                HttpFetcher http = new HttpFetcher(App.USER_AGENT, 10000, 20000);
                SharedPreferences prefs = app.getSharedPreferences("pictures", Context.MODE_PRIVATE);
                for (Station s : store.stations()) {
                    try {
                        history.archive(s, http, prefs, now);
                    } catch (IOException | RuntimeException e) {
                        // next time
                    }
                }
            }
            history.prune(store.ids(), now);
        } catch (RuntimeException e) {
            // never lets an update fail
        }
    }

    private void archive(Station s, HttpFetcher http, SharedPreferences prefs, long now) throws IOException {
        String country = s.country();
        double[] at = s.position();
        double lat = at == null ? Double.NaN : at[0];
        double lon = at == null ? Double.NaN : at[1];
        List<Imagery.Pic> pics;
        if ("CA".equals(country)) {
            pics = Imagery.parseCfps(http.get(Imagery.cfpsUrl(s.id)), lat, lon);
        } else if ("US".equals(country) && at != null) {
            String radar = prefs.getString("nws-" + s.id, "");
            if (radar.isEmpty()) {
                radar = Imagery.parseNwsRadar(http.get(Imagery.nwsPointsUrl(lat, lon)));
                if (!radar.isEmpty()) {
                    prefs.edit().putString("nws-" + s.id, radar).apply();
                }
            }
            pics = Imagery.us(radar, lat, lon);
        } else {
            return;
        }
        for (Imagery.Pic p : Imagery.toKeep(pics, DetailActivity.defaultRadarKind(s), now)) {
            if (has(s.id, p, now) || !Imagery.isHistoryYet(p, now)) {
                continue;
            }
            File cache = new File(new File(app.getCacheDir(), "pictures"), p.key);
            boolean fresh = cache.isFile() && cache.length() > 0
                    && (p.maxAge == 0 || System.currentTimeMillis() - cache.lastModified() < p.maxAge * 1000L);
            if (!fresh) {
                download(p.url, cache);
            }
            keep(s.id, p, cache, now);
        }
    }

    private static void download(String address, File to) throws IOException {
        File folder = to.getParentFile();
        if (folder != null) {
            folder.mkdirs();
        }
        File part = new File(to.getPath() + ".history.part");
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
                    if (total > MAX_BYTES) {
                        throw new IOException("Picture too large");
                    }
                    out.write(buf, 0, n);
                }
            }
            if (!part.renameTo(to)) {
                throw new IOException("Could not save the picture");
            }
        } finally {
            part.delete();
            c.disconnect();
        }
    }
}
