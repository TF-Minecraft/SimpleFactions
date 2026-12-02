package net.tfminecraft.simplefactions.economy.settlement;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class NewDayScheduleTest {
    private static long at(String instant) {
        return Instant.parse(instant).toEpochMilli();
    }

    @Test void aNewDayStartsAtNoonCetInWinter() {
        assertEquals(at("2026-12-01T11:00:00Z"), NewDaySchedule.latestAtOrBefore(at("2026-12-02T10:59:59.999Z")));
        assertEquals(at("2026-12-02T11:00:00Z"), NewDaySchedule.latestAtOrBefore(at("2026-12-02T11:00:00Z")));
        assertEquals(at("2026-12-02T11:00:00Z"), NewDaySchedule.nextAfter(at("2026-12-01T22:54:03Z")));
        assertEquals(at("2026-12-03T11:00:00Z"), NewDaySchedule.nextAfter(at("2026-12-02T11:00:00Z")));
    }

    @Test void aNewDayStartsAtNoonCestInSummerAndAcrossTheClockChange() {
        assertEquals(at("2026-07-01T10:00:00Z"), NewDaySchedule.latestAtOrBefore(at("2026-07-01T10:30:00Z")));
        // Clocks go forward on 2026-03-29: noon CET, then noon CEST 23 hours later.
        assertEquals(at("2026-03-29T10:00:00Z"), NewDaySchedule.nextAfter(at("2026-03-28T11:00:00Z")));
        // Clocks go back on 2026-10-25: noon CEST, then noon CET 25 hours later.
        assertEquals(at("2026-10-25T11:00:00Z"), NewDaySchedule.nextAfter(at("2026-10-24T10:00:00Z")));
    }
}
