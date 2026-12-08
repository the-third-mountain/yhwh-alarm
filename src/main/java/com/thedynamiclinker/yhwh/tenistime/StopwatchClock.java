package com.thedynamiclinker.yhwh.tenistime;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.provider.Settings;

import org.json.JSONArray;
import org.json.JSONException;

import java.util.ArrayList;
import java.util.List;

final class StopwatchClock {
    private static final int MAX_LAPS = 100;
    private final SharedPreferences prefs;
    private final int bootCount;

    StopwatchClock(Context context) {
        prefs = context.getSharedPreferences("stopwatch", Context.MODE_PRIVATE);
        bootCount = Settings.Global.getInt(context.getContentResolver(), Settings.Global.BOOT_COUNT, -1);
    }

    boolean running() { return prefs.contains("start"); }

    long elapsed() {
        long total = prefs.getLong("elapsed", 0);
        if (!running()) return total;
        long now = SystemClock.elapsedRealtime();
        if (prefs.getInt("boot", -1) != bootCount) {
            total += Math.max(0, System.currentTimeMillis() - prefs.getLong("wallStart", System.currentTimeMillis()));
            prefs.edit().putLong("elapsed", total).putLong("start", now)
                    .putLong("wallStart", System.currentTimeMillis()).putInt("boot", bootCount).apply();
            return total;
        }
        return total + Math.max(0, now - prefs.getLong("start", now));
    }

    void start() {
        if (!running()) prefs.edit().putLong("start", SystemClock.elapsedRealtime())
                .putLong("wallStart", System.currentTimeMillis()).putInt("boot", bootCount).apply();
    }

    void pause() {
        if (running()) prefs.edit().putLong("elapsed", elapsed()).remove("start").remove("wallStart").apply();
    }

    void reset() { prefs.edit().clear().apply(); }

    void lap() {
        if (!running()) return;
        List<Long> laps = laps();
        if (laps.size() >= MAX_LAPS) return;
        laps.add(elapsed());
        prefs.edit().putString("laps", new JSONArray(laps).toString()).apply();
    }

    List<Long> laps() {
        List<Long> result = new ArrayList<>();
        try {
            JSONArray saved = new JSONArray(prefs.getString("laps", "[]"));
            for (int i = 0; i < saved.length() && i < MAX_LAPS; i++) result.add(saved.getLong(i));
        } catch (JSONException ignored) {
            // Keep any laps decoded before a malformed entry.
        }
        return result;
    }

    void updateWallAnchor() {
        if (!running() || prefs.getInt("boot", -1) != bootCount) return;
        long sinceStart = SystemClock.elapsedRealtime() - prefs.getLong("start", 0);
        prefs.edit().putLong("wallStart", System.currentTimeMillis() - sinceStart).apply();
    }
}
