
package com.senalmapa.app.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.CellSignalStrengthLte
import android.telephony.CellSignalStrengthNr
import android.telephony.PhoneStateListener
import android.telephony.ServiceState
import android.telephony.SignalStrength
import android.telephony.TelephonyCallback
import android.telephony.TelephonyDisplayInfo
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.senalmapa.app.data.SignalReading
import java.util.concurrent.Executor

class SignalMonitor(
    private val context: Context,
    private val onReading: (SignalReading) -> Unit
) {
    private val manager = context.getSystemService(TelephonyManager::class.java)
    private var callback: TelephonyCallback? = null
    private var legacyListener: PhoneStateListener? = null
    private var inService = false
    private var latestSignal: SignalStrength? = null
    private var displayNetwork: String? = null

    fun start() {
        if (ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_PHONE_STATE
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            onReading(SignalReading())
            return
        }

        inService = manager.serviceState?.state == ServiceState.STATE_IN_SERVICE

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val executor: Executor = ContextCompat.getMainExecutor(context)

            val cb = object : TelephonyCallback(),
                TelephonyCallback.SignalStrengthsListener,
                TelephonyCallback.ServiceStateListener,
                TelephonyCallback.DisplayInfoListener {

                override fun onSignalStrengthsChanged(signalStrength: SignalStrength) {
                    latestSignal = signalStrength
                    publish()
                }

                override fun onServiceStateChanged(serviceState: ServiceState) {
                    inService = serviceState.state == ServiceState.STATE_IN_SERVICE
                    publish()
                }

                override fun onDisplayInfoChanged(
                    telephonyDisplayInfo: TelephonyDisplayInfo
                ) {
                    displayNetwork =
                        if (telephonyDisplayInfo.overrideNetworkType !=
                            TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NONE
                        ) {
                            "5G/NR"
                        } else {
                            null
                        }
                    publish()
                }
            }

            callback = cb
            manager.registerTelephonyCallback(executor, cb)

        } else {
            @Suppress("DEPRECATION")
            val listener = object : PhoneStateListener() {

                override fun onSignalStrengthsChanged(
                    signalStrength: SignalStrength
                ) {
                    latestSignal = signalStrength
                    publish()
                }

                override fun onServiceStateChanged(serviceState: ServiceState) {
                    inService = serviceState.state == ServiceState.STATE_IN_SERVICE
                    publish()
                }
            }

            legacyListener = listener

            @Suppress("DEPRECATION")
            manager.listen(
                listener,
                PhoneStateListener.LISTEN_SIGNAL_STRENGTHS or
                    PhoneStateListener.LISTEN_SERVICE_STATE
            )
        }

        publish()
    }

    fun stop() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            callback?.let {
                manager.unregisterTelephonyCallback(it)
            }
            callback = null
        } else {
            @Suppress("DEPRECATION")
            legacyListener?.let {
                manager.listen(it, PhoneStateListener.LISTEN_NONE)
            }
            legacyListener = null
        }
    }

    private fun publish() {
        val signal = latestSignal

        // Obtener dBm desde CellSignalStrength, no desde SignalStrength.
        var dbm: Int? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            signal?.cellSignalStrengths
                ?.firstOrNull()
                ?.dbm
                ?.takeIf { it < 0 && it > -200 }
        } else {
            null
        }

        var rsrp: Int? = null
        var rsrq: Int? = null
        var sinr: Int? = null

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && signal != null) {
            try {
                val cells = signal.cellSignalStrengths

                val lte = cells
                    .filterIsInstance<CellSignalStrengthLte>()
                    .firstOrNull()

                val nr = cells
                    .filterIsInstance<CellSignalStrengthNr>()
                    .firstOrNull()

                if (nr != null) {
                    rsrp = nr.ssRsrp.takeIf { it < 0 && it > -200 }
                    rsrq = nr.ssRsrq.takeIf { it < 0 && it > -100 }
                    sinr = nr.ssSinr.takeIf { it > -100 && it < 500 }

                } else if (lte != null) {
                    rsrp = lte.rsrp.takeIf { it < 0 && it > -200 }
                    rsrq = lte.rsrq.takeIf { it < 0 && it > -100 }
                    sinr = lte.rssnr.takeIf { it > -100 && it < 500 }
                }

            } catch (_: RuntimeException) {
                // Algunos módems no proporcionan todos los datos.
            }
        }

        val network = displayNetwork ?: networkName(manager.dataNetworkType)

        val operator = manager.networkOperatorName
            ?.takeIf { it.isNotBlank() }
            ?: "Desconocida"

        val service = inService && (dbm != null || rsrp != null)

        onReading(
            SignalReading(
                inService = service,
                dbm = if (service) dbm else null,
                rsrp = if (service) rsrp else null,
                rsrq = if (service) rsrq else null,
                sinr = if (service) sinr else null,
                networkType = if (service) network else "Sin servicio",
                operatorName = operator
            )
        )
    }

    private fun networkName(type: Int): String = when (type) {
        TelephonyManager.NETWORK_TYPE_LTE -> "LTE"
        TelephonyManager.NETWORK_TYPE_NR -> "5G/NR"

        TelephonyManager.NETWORK_TYPE_UMTS,
        TelephonyManager.NETWORK_TYPE_HSPA,
        TelephonyManager.NETWORK_TYPE_HSPAP,
        TelephonyManager.NETWORK_TYPE_HSDPA,
        TelephonyManager.NETWORK_TYPE_HSUPA -> "3G/UMTS"

        TelephonyManager.NETWORK_TYPE_GPRS,
        TelephonyManager.NETWORK_TYPE_EDGE,
        TelephonyManager.NETWORK_TYPE_GSM,
        TelephonyManager.NETWORK_TYPE_CDMA,
        TelephonyManager.NETWORK_TYPE_1xRTT -> "2G/GSM"

        else -> "Desconocida"
    }
}
