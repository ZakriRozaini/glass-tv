package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class PrayerTimesTest {
    @Test
    public void parsesJakimClockStrings() {
        assertEquals(5 * 60 + 51, PrayerTimes.minutes("05:51:00"));
        assertEquals(19 * 60 + 1, PrayerTimes.minutes("19:01:00"));
        assertEquals(-1, PrayerTimes.minutes("25:00:00"));
        assertEquals(-1, PrayerTimes.minutes("nonsense"));
    }

    @Test
    public void nextPrayerIsTheFirstOneStillToCome() {
        int[] t = {351, 420, 784, 986, 1141, 1215};
        assertEquals(0, PrayerTimes.next(t, 0));
        assertEquals(1, PrayerTimes.next(t, 351));
        assertEquals(4, PrayerTimes.next(t, 1000));
        assertEquals(6, PrayerTimes.next(t, 1300));
    }
}
