package com.delaynore.fitty.domain

import com.delaynore.fitty.data.workouts.SetResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HistorySetDraftTest {
    @Test
    fun distanceSavedInHistoryCanBeAcceptedAsAnActiveSuggestionAtFullPrecision() {
        val draft = HistorySetDraft.from(SetResult.Distance(10.0)).copy(measure = "10,12345")
        val saved = requireNotNull(draft.result())
        assertEquals(SetResult.Distance(10.12345), saved)
        for (unit in DistanceUnit.entries) {
            assertEquals(saved, saved.toInput(unit).toLoggedSet(1)?.result)
        }
    }

    @Test
    fun distanceSelectsUnitsAndConvertsWithoutRoundingMeters() {
        val draft = HistorySetDraft.from(SetResult.Distance(1_234.56789))
        assertEquals(DistanceUnit.KILOMETERS, draft.distanceUnit)
        assertEquals("1,23456789", draft.measure)
        val meters = draft.changeDistanceUnit(DistanceUnit.METERS)
        assertEquals("1234,56789", meters.measure)
        assertEquals(SetResult.Distance(1_234.56789), meters.result())
        assertEquals(draft, meters.changeDistanceUnit(DistanceUnit.KILOMETERS))

        val short = HistorySetDraft.from(SetResult.Distance(999.99999))
        assertEquals(DistanceUnit.METERS, short.distanceUnit)
        assertEquals(SetResult.Distance(999.99999), short.changeDistanceUnit(DistanceUnit.KILOMETERS).result())
    }

    @Test
    fun distanceRequiresAPositiveNumberAndChipsKeepFractionalMeters() {
        val draft = HistorySetDraft.from(SetResult.Distance(250.1234))
        assertNull(draft.copy(measure = "0").result())
        assertEquals("Введи расстояние больше 0", draft.copy(measure = "2 км").errors().measure)
        assertEquals(SetResult.Distance(255.1234), draft.adjustDistance(5.0).result())
        assertEquals(SetResult.Distance(750.1234), draft.changeDistanceUnit(DistanceUnit.KILOMETERS).adjustDistance(0.5).result())
    }

    @Test
    fun durationStepsCarryAcrossMinutesAndStopAtOneSecond() {
        val draft = HistorySetDraft.from(SetResult.Duration(58))
        val increased = draft.adjustDuration(5)
        assertEquals("1", increased.minutes)
        assertEquals("03", increased.measure)
        assertEquals(SetResult.Duration(63), increased.result())
        assertEquals(SetResult.Duration(3), increased.adjustDuration(-60).result())
        assertEquals(SetResult.Duration(1), increased.adjustDuration(-60).adjustDuration(-5).result())
        assertNull(draft.copy(measure = "60").result())
        assertNull(draft.copy(measure = "0").result())
        assertEquals(SetResult.Duration(1), HistorySetDraft.from(SetResult.Duration(0)).result())
    }
}
