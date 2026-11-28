package io.github.esesemdi.allmetar;

import android.content.Context;
import android.net.Uri;
import android.widget.Toast;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import io.github.esesemdi.allmetar.core.Json;

/**
 * Aerodrome charts the user brought in as a chart pack: a zip file with pictures and a
 * "pack.json" that says which pictures belong to which aerodrome. Nothing is bundled with the app.
 *
 * pack.json: {"edition": "...", "charts": {"CYWG": [["CYWG.png", "AERODROME SKETCH"], ...], ...}}
 */
final class Charts {
    private static final long MAX_TOTAL_BYTES = 800L * 1024 * 1024;
    private static final int MAX_FILES = 20000;

    /** A problem worth telling the user about in its own words. */
    private static final class Problem extends IOException {
        Problem(String message) {
            super(message);
        }
    }

    static final class Chart {
        final File file;
        final String title;

        Chart(File file, String title) {
            this.file = file;
            this.title = title;
        }
    }

    private static Map<String, List<String[]>> index;
    private static String edition = "";
    private static volatile String progress;
    private static volatile int changes;

    private Charts() {
    }

    private static File dir(Context c) {
        return new File(c.getApplicationContext().getFilesDir(), "charts");
    }

    private static synchronized void load(Context c) {
        if (index != null) {
            return;
        }
        Map<String, List<String[]>> found = new HashMap<>();
        String name = "";
        try {
            File f = new File(dir(c), "pack.json");
            if (f.isFile()) {
                Map<String, Object> root = Json.obj(Json.parse(
                        new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8)));
                name = Json.str(root, "edition", "");
                for (Map.Entry<String, Object> e : Json.obj(root.get("charts")).entrySet()) {
                    List<String[]> list = new ArrayList<>();
                    for (Object o : Json.arr(e.getValue())) {
                        List<Object> pair = Json.arr(o);
                        if (!pair.isEmpty() && pair.get(0) instanceof String && safeName((String) pair.get(0))) {
                            list.add(new String[]{(String) pair.get(0),
                                    pair.size() > 1 && pair.get(1) instanceof String ? (String) pair.get(1) : ""});
                        }
                    }
                    found.put(e.getKey(), list);
                }
            }
        } catch (IOException | RuntimeException e) {
            found.clear();
        }
        index = found;
        edition = name;
    }

    /** True once a chart pack has been imported. */
    static synchronized boolean installed(Context c) {
        load(c);
        return !index.isEmpty();
    }

    static synchronized String edition(Context c) {
        load(c);
        return edition;
    }

    /** The charts of one aerodrome, in the pack's order; empty when there are none. */
    static synchronized List<Chart> of(Context c, String ident) {
        load(c);
        List<String[]> list = index.get(ident);
        if (list == null) {
            return Collections.emptyList();
        }
        List<Chart> out = new ArrayList<>();
        for (String[] e : list) {
            File f = new File(dir(c), e[0]);
            if (f.isFile()) {
                out.add(new Chart(f, e[1]));
            }
        }
        return out;
    }

    /** A short text while a pack is being imported, otherwise null. */
    static String progress() {
        return progress;
    }

    /** Goes up every time an import ends, so screens know to look at the charts again. */
    static int changes() {
        return changes;
    }

    private static boolean safeName(String name) {
        return name.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,99}") && (name.endsWith(".png") || name.equals("pack.json"));
    }

    /** Replaces the installed charts with those in the chosen file. Works in the background. */
    static void importPack(Context c, final Uri uri) {
        final Context app = c.getApplicationContext();
        if (progress != null) {
            return;
        }
        progress = "IMPORTING CHARTS…";
        App.notifyChanged(app);
        new Thread(() -> {
            String result;
            File incoming = new File(app.getFilesDir(), "charts.new");
            try {
                delete(incoming);
                if (!incoming.mkdirs()) {
                    throw new Problem("no room to unpack it.");
                }
                int files = 0;
                long total = 0;
                long lastNote = 0;
                try (InputStream in = app.getContentResolver().openInputStream(uri)) {
                    if (in == null) {
                        throw new Problem("the file could not be opened.");
                    }
                    ZipInputStream zip = new ZipInputStream(new BufferedInputStream(in, 64 * 1024));
                    byte[] buf = new byte[64 * 1024];
                    ZipEntry entry;
                    while ((entry = zip.getNextEntry()) != null) {
                        String name = entry.getName();
                        int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
                        name = slash >= 0 ? name.substring(slash + 1) : name;
                        if (entry.isDirectory() || !safeName(name)) {
                            continue;
                        }
                        if (++files > MAX_FILES) {
                            throw new Problem("the pack has too many files.");
                        }
                        try (OutputStream out = new FileOutputStream(new File(incoming, name))) {
                            int n;
                            while ((n = zip.read(buf)) > 0) {
                                total += n;
                                if (total > MAX_TOTAL_BYTES) {
                                    throw new Problem("the pack is too large.");
                                }
                                out.write(buf, 0, n);
                            }
                        }
                        long now = System.currentTimeMillis();
                        if (now - lastNote > 400) {
                            lastNote = now;
                            progress = "IMPORTING CHARTS · " + files;
                            App.notifyChanged(app);
                        }
                    }
                }
                Map<String, Object> root = Json.obj(Json.parse(new String(
                        Files.readAllBytes(new File(incoming, "pack.json").toPath()), StandardCharsets.UTF_8)));
                int aerodromes = Json.obj(root.get("charts")).size();
                if (aerodromes == 0) {
                    throw new IOException("empty");
                }
                synchronized (Charts.class) {
                    File current = dir(app);
                    delete(current);
                    if (!incoming.renameTo(current)) {
                        throw new Problem("the charts could not be stored.");
                    }
                    index = null;
                }
                result = "Charts imported for " + aerodromes + " aerodromes.";
            } catch (Problem e) {
                delete(incoming);
                result = "Not imported: " + e.getMessage();
            } catch (IOException | RuntimeException e) {
                delete(incoming);
                result = "Not imported: this is not an AllMetar chart pack.";
            }
            progress = null;
            changes++;
            final String message = result;
            App.ui(() -> Toast.makeText(app, message, Toast.LENGTH_LONG).show());
            App.notifyChanged(app);
        }, "chart-import").start();
    }

    private static void delete(File f) {
        File[] children = f.listFiles();
        if (children != null) {
            for (File child : children) {
                delete(child);
            }
        }
        f.delete();
    }
}
