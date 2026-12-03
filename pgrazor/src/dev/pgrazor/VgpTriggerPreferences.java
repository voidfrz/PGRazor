package dev.pgrazor;

import java.util.Locale;
import java.util.Properties;

/**
 * VGP+ auto off triggers. Pure Java. VGP+ is held off once any enabled rolling count (encounters,
 * catches or PokéStops spun over the last 24 hours or 7 days, from Session stats) reaches its max
 * value, and runs again once all enabled counts drop below their max values.
 */
public final class VgpTriggerPreferences {
    public static final int ENCOUNTERS = 0, CATCHES = 1, STOPS = 2, METRICS = 3;
    public static final int DAY = 0, WEEK = 1, WINDOWS = 2;
    public static final int MAX = 100000;
    static final String[] METRIC_NAMES = {"Encounters", "Catches", "PokéStops spun"};
    static final String[] METRIC_KEYS = {"Encounters", "Catches", "Stops"};
    static final String[] WINDOW_NAMES = {"24 h", "7 d"};
    static final String[] WINDOW_KEYS = {"Day", "Week"};
    private static final String[] NOUNS = {"encounters", "catches", "PokéStops spun"}, NOUN = {"encounter", "catch", "PokéStop spun"};
    private static final String[] SPANS = {"the last 24 h", "the last 7 d"}, SHORT_SPANS = {"24 h", "7 d"};
    private boolean enabled;
    private final boolean[][] metricEnabled = new boolean[METRICS][WINDOWS];
    private final int[][] off = {{1000, 1000}, {1000, 1000}, {1000, 1000}};

    private static int number(Properties p, String key, int fallback, int min, int max) {
        try { int n = Integer.parseInt(p.getProperty("vgpTrigger" + key, "")); return n >= min && n <= max ? n : fallback; }
        catch (NumberFormatException e) { return fallback; }
    }
    public synchronized void read(Properties p) {
        enabled = "true".equals(p.getProperty("vgpTriggerEnabled"));
        for (int i = 0; i < METRICS; i++) {
            for (int w = 0; w < WINDOWS; w++) {
                String prefix = METRIC_KEYS[i] + WINDOW_KEYS[w];
                metricEnabled[i][w] = "true".equals(p.getProperty("vgpTrigger" + prefix + "Enabled"));
                off[i][w] = number(p, prefix + "Off", 1000, 1, MAX);
            }
        }
    }
    public synchronized void write(Properties p) {
        p.setProperty("vgpTriggerEnabled", String.valueOf(enabled));
        for (int i = 0; i < METRICS; i++) {
            for (int w = 0; w < WINDOWS; w++) {
                String prefix = METRIC_KEYS[i] + WINDOW_KEYS[w];
                p.setProperty("vgpTrigger" + prefix + "Enabled", String.valueOf(metricEnabled[i][w]));
                p.setProperty("vgpTrigger" + prefix + "Off", String.valueOf(off[i][w]));
            }
        }
    }
    /** Sets one value (e.g. "Enabled", "EncountersDayEnabled", "StopsWeekOff"). */
    public synchronized void set(String suffix, String value) {
        if (suffix == null || value == null) throw new IllegalArgumentException("Setting key and value are required.");
        Properties p = new Properties(); write(p);
        if (!p.containsKey("vgpTrigger" + suffix)) throw new IllegalArgumentException("Unknown trigger setting " + suffix);
        String v = value.trim();
        p.setProperty("vgpTrigger" + suffix, v);
        VgpTriggerPreferences candidate = new VgpTriggerPreferences(); candidate.read(p);
        Properties normalized = new Properties(); candidate.write(normalized);
        if (!v.equals(normalized.getProperty("vgpTrigger" + suffix))) {
            if (suffix.endsWith("Off")) throw new IllegalArgumentException("Enter a whole number from 1 to " + MAX + ".");
            throw new IllegalArgumentException("Invalid trigger " + suffix);
        }
        read(normalized);
    }
    public synchronized void set(int metric, int window, String field, String value) {
        if (metric < 0 || metric >= METRICS || window < 0 || window >= WINDOWS || field == null) {
            throw new IllegalArgumentException("Unknown trigger metric or window");
        }
        set(METRIC_KEYS[metric] + WINDOW_KEYS[window] + field, value);
    }
    public synchronized boolean enabled() { return enabled; }
    public synchronized boolean anyMetricEnabled() {
        for (int i = 0; i < METRICS; i++) for (int w = 0; w < WINDOWS; w++) if (metricEnabled[i][w]) return true;
        return false;
    }
    public synchronized boolean active() { return enabled && anyMetricEnabled(); }
    public synchronized boolean metricEnabled(int metric, int window) {
        return metric >= 0 && metric < METRICS && window >= 0 && window < WINDOWS && metricEnabled[metric][window];
    }
    public synchronized int off(int metric, int window) { return off[metric][window]; }
    /** The Session stats counter this metric watches. */
    public synchronized int counter(int metric) { return metric == CATCHES ? SessionStatsHistory.CAUGHT : metric == STOPS ? SessionStatsHistory.STOPS : SessionStatsHistory.SEEN; }
    public long windowMs(int window) { return window == WEEK ? SessionStatsHistory.WEEK_MS : SessionStatsHistory.DAY_MS; }
    /** Identifies the settings, so a change starts the decision again. */
    public synchronized String key() {
        StringBuilder sb = new StringBuilder().append(enabled);
        for (int i = 0; i < METRICS; i++) for (int w = 0; w < WINDOWS; w++) sb.append('|').append(metricEnabled[i][w]).append(':').append(off[i][w]);
        return sb.toString();
    }
    /** Whether VGP+ is held off for {@code metric}/{@code window} at {@code count}. */
    public synchronized boolean holds(int metric, int window, long count) { return metricEnabled(metric, window) && count >= off[metric][window]; }
    private String counted(int metric, long count) { return String.format(Locale.US, "%,d %s", count, (count == 1 ? NOUN : NOUNS)[metric]); }
    /** "1,000 encounters in the last 24 h". */
    public synchronized String describe(int metric, int window, long count) { return counted(metric, count) + " in " + SPANS[window]; }
    /** The VGP status while held off, short enough for the overlay: "Auto off: 1,000 encounters in 24 h". */
    public synchronized String heldStatus(int metric, int window, long count) {
        return "Auto off: " + counted(metric, count) + " in " + SHORT_SPANS[window];
    }
}