package com.senalmapa.app.data

enum class SignalStatus(val label: String) {
    STRONG("Fuerte"),
    WEAK("Débil"),
    NO_SERVICE("Sin señal")
}

object SignalClassifier {
    fun classify(
        inService: Boolean,
        dbm: Int?,
        rsrp: Int?,
        usesLteOrNr: Boolean
    ): SignalStatus {
        if (!inService) return SignalStatus.NO_SERVICE

        if (usesLteOrNr && rsrp != null) {
            return when {
                rsrp >= -95 -> SignalStatus.STRONG
                rsrp >= -115 -> SignalStatus.WEAK
                else -> SignalStatus.NO_SERVICE
            }
        }

        val value = dbm ?: return SignalStatus.NO_SERVICE
        return when {
            value >= -85 -> SignalStatus.STRONG
            value >= -109 -> SignalStatus.WEAK
            else -> SignalStatus.NO_SERVICE
        }
    }
}
