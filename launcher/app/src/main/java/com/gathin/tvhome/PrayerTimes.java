package com.gathin.tvhome;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * Today's prayer times and sunrise from JAKIM's e-solat service, shown as one small line under the clock.
 *
 * <p>The times for a zone (a JAKIM code such as SGR01 or JHR02) are fetched at most once a day, kept
 * in preferences so they show with no internet, and the next prayer is the one highlighted. Nothing is
 * fetched unless the theme names a zone ({@code "prayer_zone": "SGR01"}).
 */
final class PrayerTimes {

    private static final String URL =
            "https://www.e-solat.gov.my/index.php?r=esolatApi/TakwimSolat&period=today&zone=";
    private static final String[] NAMES = {"Fajr", "Sunrise", "Dhuhr", "Asr", "Maghrib", "Isha"};
    private static final String[] KEYS = {"fajr", "syuruk", "dhuhr", "asr", "maghrib", "isha"};
    private static final int BRIGHT = 0xFFFFFFFF, DIM = 0x80FFFFFF;

    private PrayerTimes() {}

    /** Minutes after midnight for each of the five prayers, or null when nothing is known for today. */
    static int[] today(Context ctx, String zone) {
        SharedPreferences p = prefs(ctx);
        if (!zone.equals(p.getString("zone", "")) || !dayKey().equals(p.getString("day", ""))) return null;
        int[] m = new int[KEYS.length];
        for (int i = 0; i < m.length; i++) {
            m[i] = p.getInt(KEYS[i], -1);
            if (m[i] < 0) return null;
        }
        return m;
    }

    /** Fetches today's times for the zone and stores them; true when they were stored. Blocks: call off the UI thread. */
    static boolean fetch(Context ctx, String zone) {
        if (!zone.matches("[A-Z]{3}\\d{2}")) return false;   // a JAKIM code: three letters, two digits
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(URL + zone).openConnection();
            c.setConnectTimeout(15000);
            c.setReadTimeout(20000);
            c.setRequestProperty("Accept", "application/json");
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 10; TV) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/120.0 Safari/537.36");
            String body;
            try {
                if (c.getResponseCode() != 200) return false;
                try (InputStream in = c.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                    byte[] buf = new byte[4096];
                    int r;
                    while ((r = in.read(buf)) > 0) {
                        out.write(buf, 0, r);
                        if (out.size() > 64 * 1024) return false;
                    }
                    body = out.toString("UTF-8");
                }
            } finally {
                c.disconnect();
            }
            JSONObject day = new JSONObject(body).getJSONArray("prayerTime").getJSONObject(0);
            SharedPreferences.Editor e = prefs(ctx).edit();
            for (String key : KEYS) {
                int m = minutes(day.getString(key));
                if (m < 0) return false;
                e.putInt(key, m);
            }
            e.putString("zone", zone).putString("day", dayKey()).apply();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** "05:51:00" to minutes after midnight, or -1. */
    static int minutes(String hhmmss) {
        String[] t = hhmmss.split(":");
        if (t.length < 2) return -1;
        try {
            int h = Integer.parseInt(t[0].trim()), m = Integer.parseInt(t[1].trim());
            return h >= 0 && h < 24 && m >= 0 && m < 60 ? h * 60 + m : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    /** Index of the next prayer at this minute of the day; the count when all of today's have passed. */
    static int next(int[] times, int nowMinutes) {
        for (int i = 0; i < times.length; i++) if (times[i] > nowMinutes) return i;
        return times.length;
    }

    /** "Fajr 5:51am   Sunrise 7:00am ..." with the next prayer bright and the rest dim. */
    static CharSequence line(int[] times, int nowMinutes, boolean is24h) {
        int next = next(times, nowMinutes);
        SpannableStringBuilder sb = new SpannableStringBuilder();
        for (int i = 0; i < times.length; i++) {
            if (i > 0) sb.append("   ");
            int start = sb.length();
            sb.append(NAMES[i]).append(' ').append(clock(times[i], is24h));
            sb.setSpan(new ForegroundColorSpan(i == next ? BRIGHT : DIM), start, sb.length(),
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return sb;
    }

    static int nowMinutes() {
        Calendar c = Calendar.getInstance();
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
    }

    private static String clock(int minutes, boolean is24h) {
        int h = minutes / 60, m = minutes % 60;
        if (is24h) return String.format(Locale.ROOT, "%02d:%02d", h, m);
        int h12 = h % 12 == 0 ? 12 : h % 12;
        return String.format(Locale.ROOT, "%d:%02d%s", h12, m, h < 12 ? "am" : "pm");
    }

    private static String dayKey() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(new Date());
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences("prayer_times", Context.MODE_PRIVATE);
    }
}
