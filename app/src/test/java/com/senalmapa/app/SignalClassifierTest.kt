package com.senalmapa.app

import com.senalmapa.app.data.SignalClassifier
import com.senalmapa.app.data.SignalStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class SignalClassifierTest {
    @Test
    fun noServiceAlwaysMapsToRedStatus() {
        assertEquals(
            SignalStatus.NO_SERVICE,
            SignalClassifier.classify(false, -60, -80, true)
        )
    }

    @Test
    fun strongLteUsesRsrpThreshold() {
        assertEquals(
            SignalStatus.STRONG,
            SignalClassifier.classify(true, -90, -90, true)
        )
    }

    @Test
    fun weakLteUsesRsrpThreshold() {
        assertEquals(
            SignalStatus.WEAK,
            SignalClassifier.classify(true, -70, -105, true)
        )
    }

    @Test
    fun weakLegacySignalIsYellow() {
        assertEquals(
            SignalStatus.WEAK,
            SignalClassifier.classify(true, -100, null, false)
        )
    }

    @Test
    fun missingMeasurementIsNoService() {
        assertEquals(
            SignalStatus.NO_SERVICE,
            SignalClassifier.classify(true, null, null, false)
        )
    }
}
