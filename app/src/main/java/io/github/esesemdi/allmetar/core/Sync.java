package io.github.esesemdi.allmetar.core;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * Downloads weather and NOTAMs and writes them to the {@link Store}.
 *
 * METAR history works like this: every refresh asks for the last few hours for all saved
 * locations in one request. A location whose stored history has a gap (just added, or the phone
 * was offline for a while) gets its missing days fetched separately, a day per request, up to a week.
 */
public final class Sync {
    public static final int HISTORY_DAYS = 7;

    public interface Listener {
        void onChanged();

        /** A location's forecast newly meets one of its watch targets. */
        void onAlert(String id, String text);
    }

    /** Knows the aerodromes around a location. */
    public interface Nearby {
        /** Aerodromes that may have an upper wind forecast, nearest first. */
        List<String> windSites(Station s);
    }

    public interface Clock {
        long nowSec();
    }

    private static final long HOUR = 3600L;
    private static final long DAY = 86400L;
    /** Window of the "latest" request, hours. */
    private static final int LATEST_HOURS = 4;
    /** History is treated as gap-free when the previous fetch is no older than this. */
    private static final long CONTIGUOUS = LATEST_HOURS * HOUR - 1800;
    private static final long KEEP_METARS = (HISTORY_DAYS + 1) * DAY;
    private static final long KEEP_TAFS = 36 * HOUR;
    private static final long KEEP_AREA = HISTORY_DAYS * DAY;
    /** Fires are looked up again only after this many seconds. */
    private static final long FIRES_EVERY = 10 * 60;
    /** An ATIS is re-recorded about every hour, and whenever something changes. */
    private static final long ATIS_EVERY = 5 * 60;
    /** How often an airport without a readable ATIS is asked again. */
    private static final long NO_ATIS_EVERY = DAY;
    /** How often a location without reports of its own is checked for a nearby station. */
    private static final long NEAR_EVERY = 7 * DAY;
    private static final double NEAR_METAR_NM = 60;
    private static final double NEAR_TAF_NM = 100;

    /** One download at a time for the whole process. */
    private static final Object LOCK = new Object();
    private static final java.util.concurrent.atomic.AtomicInteger BUSY =
            new java.util.concurrent.atomic.AtomicInteger();

    private final Store store;
    private final Fetcher http;
    private final Clock clock;
    private final long pauseMs;
    private volatile Listener listener;
    private volatile Nearby nearby;
    /** The national SIGMET and AIRMET lists serve every US location of one refresh. */
    private String sigmets;
    private String gairmets;
    private long nationalAt;

    public void setNearby(Nearby n) {
        nearby = n;
    }

    public Sync(Store store, Fetcher http, Clock clock, long pauseMs) {
        this.store = store;
        this.http = http;
        this.clock = clock;
        this.pauseMs = pauseMs;
    }

    public void setListener(Listener l) {
        this.listener = l;
    }

    public static boolean isBusy() {
        return BUSY.get() > 0;
    }

    // ------------------------------------------------------------ entry points

    /** Latest METARs for every saved location, in a single request. */
    public boolean refreshLatest() {
        BUSY.incrementAndGet();
        changed();
        try {
            synchronized (LOCK) {
                List<String> ids = store.ids();
                return ids.isEmpty() || latest(ids);
            }
        } finally {
            BUSY.decrementAndGet();
            changed();
        }
    }

    /** METARs (with any missing history), TAFs and NOTAMs for every saved location. */
    public boolean refreshAll() {
        BUSY.incrementAndGet();
        changed();
        try {
            synchronized (LOCK) {
                List<String> ids = store.ids();
                if (ids.isEmpty()) {
                    return true;
                }
                boolean ok = latest(ids);
                changed();
                ok &= tafs(ids);
                for (String id : ids) {
                    if (nearby(id)) {
                        List<String> one = Collections.singletonList(id);
                        ok &= latest(one);
                        ok &= tafs(one);
                    }
                    alert(id);
                }
                changed();
                for (String id : ids) {
                    ok &= history(id);
                }
                changed();
                for (String id : ids) {
                    ok &= notams(id);
                    ok &= area(id);
                    ok &= winds(id);
                    atis(id);
                    fires(id);
                }
                return ok;
            }
        } finally {
            BUSY.decrementAndGet();
            changed();
        }
    }

    /** Everything for one location. */
    public boolean refreshStation(String id) {
        BUSY.incrementAndGet();
        changed();
        try {
            synchronized (LOCK) {
                if (store.get(id) == null) {
                    return true;
                }
                List<String> ids = Collections.singletonList(id);
                boolean ok = latest(ids);
                changed();
                ok &= tafs(ids);
                if (nearby(id)) {
                    ok &= latest(ids);
                    ok &= tafs(ids);
                }
                alert(id);
                atis(id);
                changed();
                ok &= notams(id);
                ok &= area(id);
                changed();
                ok &= winds(id);
                fires(id);
                changed();
                ok &= history(id);
                return ok;
            }
        } finally {
            BUSY.decrementAndGet();
            changed();
        }
    }

    // ------------------------------------------------------------ METAR

    private boolean latest(List<String> ids) {
        final long now = clock.nowSec();
        try {
            final Feeds.MetarBatch b = Feeds.parseMetars(http.get(Feeds.metarUrl(sources(ids, true), LATEST_HOURS, 0)));
            for (final String id : ids) {
                store.update(id, new Store.Change() {
                    @Override
                    public void apply(Station.Edit e) {
                        merge(e, b.byStation.get(e.near == null || e.near.isEmpty() ? id : e.near));
                        prune(e, now);
                        e.metarAt = now;
                        e.wxError = null;
                        if (e.histTo > 0 && e.histTo >= now - CONTIGUOUS) {
                            e.histTo = now;
                        }
                        String name = e.near == null || e.near.isEmpty() ? b.names.get(id) : null;
                        if ((e.name == null || e.name.isEmpty()) && name != null) {
                            e.name = name;
                        }
                    }
                });
            }
            store.setLastRefresh(now);
            return true;
        } catch (IOException | RuntimeException ex) {
            wxFailed(ids, describe(ex));
            return false;
        }
    }

    /** Fills the gap between what is stored and now, at most a week back. */
    private boolean history(final String id) {
        Station st = store.get(id);
        if (st == null) {
            return true;
        }
        final long now = clock.nowSec();
        if (st.histTo > 0 && st.histTo >= now - CONTIGUOUS) {
            return true;
        }
        final boolean firstLoad = st.histTo == 0;
        final String source = st.metarSource();
        long from = now - HISTORY_DAYS * DAY;
        if (!firstLoad) {
            from = Math.max(from, st.histTo - HOUR);
        }
        final List<Metar> got = new ArrayList<>();
        boolean ok = true;
        String error = null;
        try {
            long end = now;
            boolean first = true;
            while (end > from) {
                int hours = (int) Math.min(24, (end - from + HOUR - 1) / HOUR);
                if (!first) {
                    pause();
                }
                int before = got.size();
                window(source, end, hours, got, 0);
                if (first && firstLoad && got.size() == before) {
                    break; // nothing in the last day: this location does not report METARs
                }
                first = false;
                end -= hours * HOUR;
            }
        } catch (IOException | RuntimeException ex) {
            ok = false;
            error = describe(ex);
        }
        final boolean complete = ok;
        final String err = error;
        store.update(id, new Store.Change() {
            @Override
            public void apply(Station.Edit e) {
                merge(e, got);
                prune(e, now);
                if (complete) {
                    e.histTo = now;
                    e.wxError = null;
                } else {
                    e.wxError = err;
                }
            }
        });
        changed();
        return ok;
    }

    /** One history request; splits the window when the feed's entry limit may have cut it short. */
    private void window(String id, long end, int hours, List<Metar> out, int depth) throws IOException {
        Feeds.MetarBatch b = Feeds.parseMetars(
                http.get(Feeds.metarUrl(Collections.singletonList(id), hours, end)));
        if (b.count >= Feeds.AWC_MAX_ENTRIES && hours > 1 && depth < 5) {
            int half = hours / 2;
            pause();
            window(id, end, half, out, depth + 1);
            pause();
            window(id, end - half * HOUR, hours - half, out, depth + 1);
            return;
        }
        List<Metar> list = b.byStation.get(id);
        if (list != null) {
            out.addAll(list);
        }
    }

    private void wxFailed(List<String> ids, final String message) {
        for (String id : ids) {
            store.update(id, new Store.Change() {
                @Override
                public void apply(Station.Edit e) {
                    e.wxError = message;
                }
            });
        }
    }

    static void merge(Station.Edit e, List<Metar> more) {
        if (more == null || more.isEmpty()) {
            return;
        }
        LinkedHashSet<Metar> set = new LinkedHashSet<>(e.metars);
        set.addAll(more);
        List<Metar> all = new ArrayList<>(set);
        Collections.sort(all, new Comparator<Metar>() {
            @Override
            public int compare(Metar a, Metar b) {
                return Long.compare(b.obs, a.obs);
            }
        });
        e.metars = all;
    }

    private static void prune(Station.Edit e, long now) {
        long cutoff = now - KEEP_METARS;
        List<Metar> keep = new ArrayList<>(e.metars.size());
        for (Metar m : e.metars) {
            if (m.obs >= cutoff) {
                keep.add(m);
            }
        }
        e.metars = keep;
    }

    // ------------------------------------------------------------ TAF

    private boolean tafs(List<String> ids) {
        final long now = clock.nowSec();
        try {
            final Map<String, List<Taf>> all = Feeds.parseTafs(http.get(Feeds.tafUrl(sources(ids, false))));
            for (final String id : ids) {
                store.update(id, new Store.Change() {
                    @Override
                    public void apply(Station.Edit e) {
                        List<Taf> list = new ArrayList<>(e.tafs);
                        List<Taf> got = all.get(e.nearTaf == null || e.nearTaf.isEmpty() ? id : e.nearTaf);
                        if (got != null) {
                            for (Taf t : got) {
                                boolean known = false;
                                for (Taf x : list) {
                                    if (x.issued == t.issued && x.raw.equals(t.raw)) {
                                        known = true;
                                        break;
                                    }
                                }
                                if (!known) {
                                    list.add(t);
                                }
                            }
                        }
                        Collections.sort(list, new Comparator<Taf>() {
                            @Override
                            public int compare(Taf a, Taf b) {
                                int c = Long.compare(b.issued, a.issued);
                                return c != 0 ? c : Long.compare(b.validFrom, a.validFrom);
                            }
                        });
                        List<Taf> keep = new ArrayList<>();
                        for (int i = 0; i < list.size(); i++) {
                            if (i == 0 || list.get(i).issued >= now - KEEP_TAFS) {
                                keep.add(list.get(i));
                            }
                        }
                        e.tafs = keep;
                        e.tafAt = now;
                    }
                });
            }
            return true;
        } catch (IOException | RuntimeException ex) {
            wxFailed(ids, describe(ex));
            return false;
        }
    }

    // ------------------------------------------------------------ NOTAM

    /** NOTAMs come from NAV CANADA, so only Canadian aerodromes are fetched. */
    private boolean notams(final String id) {
        Station st = store.get(id);
        if (st == null || !"CA".equals(st.country())) {
            return true;
        }
        final long now = clock.nowSec();
        try {
            pause();
            final List<Notam> list = Feeds.parseNotams(http.get(Feeds.notamUrl(id)), id);
            store.update(id, new Store.Change() {
                @Override
                public void apply(Station.Edit e) {
                    e.notams = list;
                    e.notamAt = now;
                    e.notamError = null;
                }
            });
            return true;
        } catch (IOException | RuntimeException ex) {
            final String msg = describe(ex);
            store.update(id, new Store.Change() {
                @Override
                public void apply(Station.Edit e) {
                    e.notamError = msg;
                }
            });
            return false;
        }
    }

    // ------------------------------------------------------------ nearby stations

    /** The stations to ask for: each location itself, or the nearby station standing in for it. */
    private List<String> sources(List<String> ids, boolean metar) {
        List<String> out = new ArrayList<>();
        for (String id : ids) {
            Station st = store.get(id);
            String src = st == null ? id : metar ? st.metarSource() : st.tafSource();
            if (!out.contains(src)) {
                out.add(src);
            }
        }
        return out;
    }

    /**
     * For a location that has no METAR or no TAF of its own: finds the closest station that has.
     * Returns true when a station was newly chosen, so its reports should be fetched now.
     */
    private boolean nearby(final String id) {
        Station st = store.get(id);
        final long now = clock.nowSec();
        if (st == null || st.metarAt == 0 || st.tafAt == 0) {
            return false;
        }
        final double[] at = st.position();
        Metar newest = st.latestMetar();
        final boolean needMetar = newest == null || (!st.near.isEmpty() && newest.obs < now - DAY);
        final boolean needTaf = st.tafs.isEmpty();
        if (at == null || (!needMetar && !needTaf) || now - st.nearAt < NEAR_EVERY) {
            return false;
        }
        String[] metar = null;
        String[] taf = null;
        try {
            if (needMetar) {
                pause();
                metar = Feeds.parseNearest(http.get(Feeds.boxUrl("metar", at[0], at[1], 1.2)), at[0], at[1], id, NEAR_METAR_NM);
            }
            if (needTaf) {
                pause();
                taf = Feeds.parseNearest(http.get(Feeds.boxUrl("taf", at[0], at[1], 2.0)), at[0], at[1], id, NEAR_TAF_NM);
            }
        } catch (IOException | RuntimeException ex) {
            return false; // tried again at the next refresh
        }
        final String[] m = metar;
        final String[] t = taf;
        store.update(id, new Store.Change() {
            @Override
            public void apply(Station.Edit e) {
                e.nearAt = now;
                if (needMetar) {
                    String before = e.near == null ? "" : e.near;
                    e.near = m == null ? "" : m[0];
                    e.nearInfo = m == null ? "" : m[1];
                    if (!before.equals(e.near)) {
                        e.metars = new ArrayList<>();
                        e.histTo = 0;
                    }
                }
                if (needTaf) {
                    e.nearTaf = t == null ? "" : t[0];
                    e.nearTafInfo = t == null ? "" : t[1];
                }
            }
        });
        return m != null || t != null;
    }

    // ------------------------------------------------------------ watch

    /** Tells the listener when the current TAF meets a watch target it did not meet before. */
    private void alert(final String id) {
        Station st = store.get(id);
        if (st == null) {
            return;
        }
        long now = clock.nowSec();
        Taf taf = st.latestTaf();
        List<Watch.Hit> hits = taf == null || (taf.validTo > 0 && taf.validTo < now)
                ? new ArrayList<Watch.Hit>() : st.watch.forecast(taf, now);
        final int mask = Watch.mask(hits);
        if (mask == st.alerted) {
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (Watch.Hit h : hits) {
            if ((st.alerted & (1 << h.parameter)) == 0) {
                sb.append(sb.length() > 0 ? " \u00b7 " : "").append(Watch.name(h.parameter)).append(' ').append(h.words)
                        .append(h.from <= now ? " NOW" : " FROM " + DAY_HOUR.format(java.time.Instant.ofEpochSecond(h.from)));
            }
        }
        store.update(id, new Store.Change() {
            @Override
            public void apply(Station.Edit e) {
                e.alerted = mask;
            }
        });
        Listener l = listener;
        if (sb.length() > 0 && l != null) {
            try {
                l.onAlert(id, "TAF " + st.tafSource() + ": " + sb);
            } catch (RuntimeException ignored) {
                // a notification problem must never break a download
            }
        }
    }

    private static final java.time.format.DateTimeFormatter DAY_HOUR =
            java.time.format.DateTimeFormatter.ofPattern("dd HHmm'Z'").withZone(java.time.ZoneOffset.UTC);

    // ------------------------------------------------------------ area weather

    /** SIGMETs, AIRMETs and pilot reports around the location. */
    private boolean area(final String id) {
        Station st = store.get(id);
        String country = st == null ? "" : st.country();
        if (!"CA".equals(country) && !"US".equals(country)) {
            return true;
        }
        final long now = clock.nowSec();
        try {
            pause();
            final List<Area.Item> got = new ArrayList<>();
            if ("CA".equals(country)) {
                got.addAll(Area.parseCfps(http.get(Area.cfpsUrl(id)), now));
            } else {
                got.addAll(Area.parseAwcPireps(http.get(Area.awcPirepUrl(id)), now));
                double[] at = st.position();
                if (at != null) {
                    if (sigmets == null || now - nationalAt > 300) {
                        sigmets = http.get(Area.awcSigmetUrl());
                        gairmets = http.get(Area.awcGairmetUrl());
                        nationalAt = now;
                    }
                    got.addAll(Area.parseAwcSigmets(sigmets, at[0], at[1], now));
                    got.addAll(Area.parseAwcGairmets(gairmets, at[0], at[1], now));
                }
            }
            store.update(id, new Store.Change() {
                @Override
                public void apply(Station.Edit e) {
                    e.area = Area.merge(e.area, got, now, KEEP_AREA);
                    e.areaAt = now;
                    e.areaError = null;
                }
            });
            return true;
        } catch (IOException | RuntimeException ex) {
            final String msg = describe(ex);
            store.update(id, new Store.Change() {
                @Override
                public void apply(Station.Edit e) {
                    e.areaError = msg;
                }
            });
            return false;
        }
    }

    /** Upper winds: from the nearest aerodrome that has a forecast (Canada). */
    private boolean winds(final String id) {
        Station st = store.get(id);
        if (st == null || !"CA".equals(st.country())) {
            return true;
        }
        final long now = clock.nowSec();
        Nearby n = nearby;
        List<String> sites = n == null ? null : n.windSites(st);
        if (sites == null || sites.isEmpty()) {
            sites = Collections.singletonList(id);
        }
        try {
            pause();
            Map<String, List<Area.Winds>> all = Area.parseCfpsWinds(http.get(Area.cfpsWindsUrl(sites)));
            List<Area.Winds> pick = null;
            for (String site : sites) {
                if (all.containsKey(site)) {
                    pick = all.get(site);
                    break;
                }
            }
            final List<Area.Winds> found = pick == null ? new ArrayList<Area.Winds>() : pick;
            store.update(id, new Store.Change() {
                @Override
                public void apply(Station.Edit e) {
                    e.winds = found;
                    e.windsAt = now;
                }
            });
            return true;
        } catch (IOException | RuntimeException ex) {
            return false; // the last forecast stays
        }
    }

    /**
     * The ATIS text, for the airports that publish it as data. A side dish like the fires: when
     * the service does not answer, what was read before stays and the update still counts as done.
     */
    private void atis(final String id) {
        Station st = store.get(id);
        if (st == null || !Atis.covered(id, st.country())) {
            return;
        }
        final long now = clock.nowSec();
        long every = st.atis.isEmpty() ? NO_ATIS_EVERY : ATIS_EVERY;
        if (st.atisAt > 0 && now - st.atisAt < every) {
            return;
        }
        List<Atis.Item> read;
        try {
            pause();
            read = Atis.parse(http.get(Atis.url(id)));
        } catch (IOException | RuntimeException ex) {
            String why = String.valueOf(ex.getMessage());
            if (!why.contains("HTTP 404")) {
                return; // stays as it was
            }
            read = new ArrayList<>(); // the service knows no ATIS for this airport
        }
        final List<Atis.Item> found = read;
        store.update(id, new Store.Change() {
            @Override
            public void apply(Station.Edit e) {
                e.atis = found;
                e.atisAt = now;
            }
        });
    }

    /**
     * Wildfires near the location: what the satellites saw and what the fire agencies report.
     * A side dish: when a fire service does not answer, what was known stays and the update as
     * a whole still counts as done.
     */
    private void fires(final String id) {
        Station st = store.get(id);
        String country = st == null ? "" : st.country();
        final double[] at = st == null ? null : st.position();
        if (at == null || (!"CA".equals(country) && !"US".equals(country))) {
            return;
        }
        final long now = clock.nowSec();
        if (st.hotspotsAt > 0 && now - st.hotspotsAt < FIRES_EVERY) {
            return; // refreshing twice in a row need not ask the fire services twice
        }
        try {
            pause();
            final FireMap.Hotspots found = FireMap.parseHotspots(http.get(FireMap.hotspotsUrl(at[0], at[1])), at[0], at[1]);
            store.update(id, new Store.Change() {
                @Override
                public void apply(Station.Edit e) {
                    e.hotspots = found.count;
                    e.hotspotNear = found.nearest();
                    e.hotspotsAt = now;
                }
            });
        } catch (IOException | RuntimeException ex) {
            // stays as it was
        }
        // the fire lists of both countries: an aerodrome near the border has fires on either side
        final List<FireMap.Fire> all = new ArrayList<>();
        boolean answered = false;
        try {
            pause();
            all.addAll(FireMap.parseReported(http.get(FireMap.reportedUrl(at[0], at[1])), at[0], at[1]));
            answered = true;
        } catch (IOException | RuntimeException ex) {
            // the other list may still answer
        }
        try {
            pause();
            all.addAll(FireMap.parseReportedUs(http.get(FireMap.reportedUsUrl(at[0], at[1])), at[0], at[1], now));
            answered = true;
        } catch (IOException | RuntimeException ex) {
            // as above
        }
        if (!answered) {
            return; // stays as it was
        }
        FireMap.sort(all);
        store.update(id, new Store.Change() {
            @Override
            public void apply(Station.Edit e) {
                e.fireCount = all.size();
                e.fires = new ArrayList<>(all.subList(0, Math.min(all.size(), FireMap.MAX_FIRES)));
            }
        });
    }

    // ------------------------------------------------------------ helpers

    private void pause() {
        if (pauseMs <= 0) {
            return;
        }
        try {
            Thread.sleep(pauseMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void changed() {
        Listener l = listener;
        if (l != null) {
            try {
                l.onChanged();
            } catch (RuntimeException ignored) {
                // a display problem must never break a download
            }
        }
    }

    static String describe(Exception ex) {
        if (ex instanceof UnknownHostException || ex instanceof java.net.ConnectException
                || ex instanceof java.net.NoRouteToHostException) {
            return "No internet connection";
        }
        if (ex instanceof SocketTimeoutException) {
            return "Server timed out";
        }
        if (ex instanceof javax.net.ssl.SSLException) {
            return "Secure connection failed";
        }
        String m = ex.getMessage();
        if (m == null || m.isEmpty()) {
            m = ex.getClass().getSimpleName();
        }
        return m.length() > 120 ? m.substring(0, 120) : m;
    }
}
