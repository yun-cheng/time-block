package dev.timeblock.core

import java.io.File
import java.nio.file.Files
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Days, schedules and files out of the ordinary. */
class EdgeCaseTest {
    private val schedule = Schedule.standard
    private val zone = ZoneId.of("Europe/London")

    /** 12:00–12:30. */
    private val lunch = Template(id = "lunch", categoryID = "lunch", startMinute = 12 * 60, length = 6)

    /** 2026-10-26 is a Monday. */
    private fun at(hour: Int, minute: Int = 0, day: Int = 26): Instant =
        ZonedDateTime.of(2026, 10, day, hour, minute, 0, 0, zone).toInstant()

    private fun monday() = DayLog("2026-10-26", schedule.wakeMinute)

    @Test fun aDayLastsToABedtimeCloseToWaking() {
        // Bed at 06:30, half an hour before waking: 05:30 is still the night before.
        val short = Schedule(wakeMinute = 7 * 60, bedMinute = 6 * 60 + 30)
        assertEquals("2026-10-25", short.dayID(at(5, 30), zone))
        assertEquals("2026-10-26", short.dayID(at(6, 30), zone))
        // The same time for both is a day round the clock, each block of which comes.
        val whole = Schedule(wakeMinute = 7 * 60, bedMinute = 7 * 60)
        assertEquals(288, whole.awakeBlocks)
        assertEquals("2026-10-25", whole.dayID(at(6, 59), zone))
        assertEquals(287, whole.blockIndex(6 * 60 + 59))
        // A usual night leaves the day rolling over two hours before waking.
        assertEquals(5 * 60, Schedule(wakeMinute = 7 * 60, bedMinute = 60).rolloverMinute)
        assertEquals(0, Schedule(wakeMinute = 60, bedMinute = 17 * 60).rolloverMinute)
    }

    @Test fun nothingSaysItsPastBedtimeOnceTheNextDayHasCome() {
        // Bed at 04:00 and up at 07:00: the day is over at 05:00, before it's two hours past.
        val late = AppSettings(schedule = Schedule(wakeMinute = 7 * 60, bedMinute = 4 * 60), notifiesWindDown = false)
        assertEquals(
            listOf("It's bedtime", "30 minutes past bedtime"), late.reminders(monday(), at(12), zone).map { it.title })
    }

    @Test fun aNoteOnARoutineStaysWhenItsLaidOutAgain() {
        val log = monday().plan(listOf(lunch), schedule = schedule)
            .setNote("With Ana", Span(60, 66), Track.ACTIVITY, schedule)
            .plan(listOf(lunch.copy(startMinute = 13 * 60)), schedule = schedule)
        assertEquals(listOf(Span(72, 78)), log.logs.map { it.range })
        assertEquals(listOf<String?>("With Ana"), log.logs.map { it.note })
    }

    @Test fun aNoteOnWhatFollowsAnActivityMovesWithIt() {
        val shower = Template(
            id = "shower", categoryID = "shower", anchor = Template.Anchor.AFTER, afterCategoryID = "gym", length = 3)
        val before = monday().set(Span(24, 36), "gym", Track.ACTIVITY, schedule)
            .plan(listOf(shower), schedule = schedule)
            .setNote("Cold", Span(36, 39), Track.ACTIVITY, schedule)
        val log = before.move(Span(24, 36), 24, Track.ACTIVITY, schedule)
            .follow(listOf(shower), from = 0, before = before, schedule = schedule)
        val showers = log.logs.filter { it.categoryID == "shower" }
        assertEquals(listOf(Span(60, 63)), showers.map { it.range })
        assertEquals(listOf<String?>("Cold"), showers.map { it.note })
    }

    @Test fun logsThatCoverNothingAreLeftOut() {
        val log = { start: Int, length: Int ->
            """{"id":"${UUID.randomUUID()}","startIndex":$start,"length":$length,"categoryID":"work","source":"manual"}"""
        }
        val logs = listOf(log(0, -3), log(5, 0), log(6, 4), log(0, Int.MAX_VALUE), log(Int.MAX_VALUE, 2))
        val store = LogStore(Files.createTempDirectory("days").toFile())
        File(store.directory, "2026-10-26.json")
            .writeText("""{"day":"2026-10-26","wakeMinute":420,"logs":$logs}""")
        assertEquals(listOf(Span(6, 10)), store.load("2026-10-26", 420).logs.map { it.range })
    }

    @Test fun aFileOfAnotherDayIsKeptAside() {
        val store = LogStore(Files.createTempDirectory("days").toFile())
        store.save(monday().set(Span(0, 6), "work", Track.ACTIVITY, schedule))
        File(store.directory, "2026-10-26.json").copyTo(File(store.directory, "2026-10-27.json"))
        assertEquals(DayLog("2026-10-27", 420), store.load("2026-10-27", 420))
        assertEquals(listOf("2026-10-26"), store.savedDays())
    }

    @Test fun settingsOutOfRangeDontBreakTheGrid() {
        assertNull(GridMarks(gapMinutes = 3).blocksPerGroup)
        assertTrue(lunch.copy(length = -4).range(schedule).isEmpty)
    }
}
