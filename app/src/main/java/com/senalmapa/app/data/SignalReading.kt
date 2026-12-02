package com.senalmapa.app.data

data class SignalReading(
    val inService: Boolean = false,
    val dbm: Int? = null,
    val rsrp: Int? = null,
    val rsrq: Int? = null,
    val sinr: Int? = null,
    val networkType: String = "Sin servicio",
    val operatorName: String = "Desconocida"
) {
    val status: SignalStatus
        get() = SignalClassifier.classify(
            inService = inService,
            dbm = dbm,
            rsrp = rsrp,
            usesLteOrNr = networkType == "LTE" || networkType == "5G/NR"
        )
}
