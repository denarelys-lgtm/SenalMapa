package com.senalmapa.app

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.location.Location
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.ContextCompat.registerReceiver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.gms.location.LocationServices
import com.senalmapa.app.data.CsvExporter
import com.senalmapa.app.data.SignalDatabase
import com.senalmapa.app.data.SignalPointEntity
import com.senalmapa.app.databinding.ActivityMainBinding
import com.senalmapa.app.service.SignalTrackingService
import com.senalmapa.app.util.PermissionHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.overlay.Marker
import java.io.File

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private val dao by lazy { SignalDatabase.getInstance(this).signalPointDao() }
    private val fused by lazy { LocationServices.getFusedLocationProviderClient(this) }
    private val pointMarkers = mutableListOf<Marker>()
    private var latestPoints: List<SignalPointEntity> = emptyList()
    private var pendingPermissionAction: (() -> Unit)? = null

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            val denied = result.filterValues { !it }.keys
            if (denied.isNotEmpty()) {
                Toast.makeText(
                    this,
                    "Algunos permisos fueron denegados. La función correspondiente puede no estar disponible.",
                    Toast.LENGTH_LONG
                ).show()
            }
            continuePermissionFlow()
        }

    private val telemetryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != SignalTrackingService.ACTION_TELEMETRY) return
            val status = intent.getStringExtra(SignalTrackingService.EXTRA_STATUS) ?: "Desconocido"
            val dbm = intent.getIntExtra(SignalTrackingService.EXTRA_DBM, Int.MIN_VALUE)
            val rsrp = intent.getIntExtra(SignalTrackingService.EXTRA_RSRP, Int.MIN_VALUE)
            val network = intent.getStringExtra(SignalTrackingService.EXTRA_NETWORK) ?: "Desconocida"
            val operator = intent.getStringExtra(SignalTrackingService.EXTRA_OPERATOR) ?: "Desconocida"
            val color = when (status) {
                "Fuerte" -> Color.rgb(22, 132, 71)
                "Débil" -> Color.rgb(229, 138, 32)
                else -> Color.rgb(198, 40, 40)
            }
            binding.tvSignalStatus.setTextColor(color)
            binding.tvSignalStatus.text = "Estado: $status"
            val values = buildList {
                if (dbm != Int.MIN_VALUE) add("$dbm dBm")
                if (rsrp != Int.MIN_VALUE) add("RSRP $rsrp dBm")
            }.joinToString(" · ").ifBlank { "Sin medición de potencia" }
            binding.tvTelemetry.text = "$values\nRed: $network · Operadora: $operator"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        configureOfflineMap()
        configureMap()
        configureButtons()
        observeDatabase()

        val filter = IntentFilter(SignalTrackingService.ACTION_TELEMETRY)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(telemetryReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            registerReceiver(telemetryReceiver, filter)
        }
    }

    private fun configureOfflineMap() {
        val base = File(filesDir, "osmdroid").apply { mkdirs() }
        val tiles = File(base, "tiles").apply { mkdirs() }
        Configuration.getInstance().load(
            applicationContext,
            getSharedPreferences("osmdroid_preferences", MODE_PRIVATE)
        )
        Configuration.getInstance().userAgentValue = packageName
        Configuration.getInstance().osmdroidBasePath = base
        Configuration.getInstance().osmdroidTileCache = tiles
    }

    private fun configureMap() {
        binding.mapView.setTileSource(TileSourceFactory.MAPNIK)
        binding.mapView.setMultiTouchControls(true)
        binding.mapView.controller.setZoom(5.0)
        binding.mapView.controller.setCenter(GeoPoint(8.0, -66.0))
    }

    private fun configureButtons() {
        binding.btnStart.setOnClickListener {
            pendingPermissionAction = { startTracking() }
            requestPermissionsInOrder()
        }

        binding.btnStop.setOnClickListener {
            val intent = Intent(this, SignalTrackingService::class.java).apply {
                action = SignalTrackingService.ACTION_STOP
            }
            startService(intent)
            Toast.makeText(this, "Rastreo detenido", Toast.LENGTH_SHORT).show()
        }

        binding.btnCenter.setOnClickListener { centerOnCurrentLocation() }

        binding.btnExport.setOnClickListener {
            if (latestPoints.isEmpty()) {
                toast("No hay registros para exportar")
            } else {
                CsvExporter.shareCsv(this, latestPoints)
            }
        }

        binding.btnExportJson.setOnClickListener {
            if (latestPoints.isEmpty()) toast("No hay registros para exportar")
            else CsvExporter.shareJson(this, latestPoints)
        }

        binding.btnClear.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Borrar historial")
                .setMessage("Se eliminarán permanentemente todos los puntos guardados en este dispositivo.")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Borrar") { _, _ ->
                    lifecycleScope.launch(Dispatchers.IO) { dao.deleteAll() }
                }
                .show()
        }
    }

    private fun requestPermissionsInOrder() {
        val missingLocation = PermissionHelper.locationPermissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missingLocation.isNotEmpty()) {
            AlertDialog.Builder(this)
                .setTitle("Permiso de ubicación")
                .setMessage("Se necesita la ubicación precisa para asociar cada medición de cobertura a coordenadas GPS.")
                .setPositiveButton("Continuar") { _, _ ->
                    permissionLauncher.launch(missingLocation.toTypedArray())
                }
                .setNegativeButton("Cancelar", null)
                .show()
            return
        }
        continuePermissionFlow()
    }

    private fun continuePermissionFlow() {
        val missingPhone = PermissionHelper.phonePermissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missingPhone.isNotEmpty()) {
            AlertDialog.Builder(this)
                .setTitle("Permiso de telefonía")
                .setMessage("Se necesita para leer el estado de servicio y las mediciones de señal que Android permita consultar.")
                .setPositiveButton("Continuar") { _, _ ->
                    permissionLauncher.launch(missingPhone.toTypedArray())
                }
                .setNegativeButton("Omitir") { _, _ -> continueNotificationPermission() }
                .show()
            return
        }
        continueNotificationPermission()
    }

    private fun continueNotificationPermission() {
        val missing = PermissionHelper.notificationPermissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            AlertDialog.Builder(this)
                .setTitle("Notificaciones")
                .setMessage("Android 13 o posterior solicita permiso para mostrar la notificación del rastreo en primer plano.")
                .setPositiveButton("Permitir") { _, _ ->
                    permissionLauncher.launch(missing.toTypedArray())
                }
                .setNegativeButton("Continuar sin permiso") { _, _ -> performPendingAction() }
                .show()
        } else {
            performPendingAction()
        }
    }

    private fun performPendingAction() {
        pendingPermissionAction?.invoke()
        pendingPermissionAction = null
    }

    private fun startTracking() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED
        ) {
            toast("La ubicación es necesaria para iniciar el rastreo")
            return
        }
        val intent = Intent(this, SignalTrackingService::class.java).apply {
            action = SignalTrackingService.ACTION_START
        }
        ContextCompat.startForegroundService(this, intent)
        toast("Rastreo iniciado")
    }

    private fun observeDatabase() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                dao.observeAll().collect { points ->
                    latestPoints = points
                    renderPoints(points)
                    val strong = points.count { it.status == "Fuerte" }
                    val weak = points.count { it.status == "Débil" }
                    val noService = points.count { it.status == "Sin señal" }
                    val total = points.size.coerceAtLeast(1)
                    val outagePercent = noService * 100 / total
                    binding.tvStats.text =
                        "Muestras: ${points.size} · Fuerte: $strong (${strong * 100 / total}%) · " +
                        "Débil: $weak (${weak * 100 / total}%) · Sin señal: $noService ($outagePercent%)" 
                    binding.tvTelemetry.text =
                        "${points.size} puntos guardados localmente · Datos disponibles sin conexión"
                }
            }
        }
    }

    private fun renderPoints(points: List<SignalPointEntity>) {
        pointMarkers.forEach { binding.mapView.overlays.remove(it) }
        pointMarkers.clear()

        points.forEach { point ->
            val marker = Marker(binding.mapView).apply {
                position = GeoPoint(point.latitude, point.longitude)
                title = point.status
                snippet = buildString {
                    append("Red: ${point.networkType}\n")
                    append("Potencia: ${point.signalDbm?.let { "$it dBm" } ?: "No disponible"}\n")
                    append("RSRP: ${point.rsrpDbm?.let { "$it dBm" } ?: "No disponible"}\n")
                    append("Operadora: ${point.operatorName}\n")
                    append("GPS: ±${point.accuracyMeters} m\n")
                    append("Hora: ${java.text.DateFormat.getDateTimeInstance().format(java.util.Date(point.timestamp))}")
                }
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                icon = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(
                        when (point.status) {
                            "Fuerte" -> Color.rgb(22, 132, 71)
                            "Débil" -> Color.rgb(242, 194, 48)
                            else -> Color.rgb(198, 40, 40)
                        }
                    )
                    setStroke(3, Color.WHITE)
                    setSize(34, 34)
                }
                setOnMarkerClickListener { selected, map ->
                    selected.showInfoWindow()
                    map.controller.animateTo(selected.position)
                    true
                }
            }
            pointMarkers.add(marker)
            binding.mapView.overlays.add(marker)
        }
        binding.mapView.invalidate()
    }

    private fun centerOnCurrentLocation() {
        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            toast("Concede permiso de ubicación primero")
            return
        }
        try {
            fused.lastLocation.addOnSuccessListener { location ->
                if (location != null) {
                    binding.mapView.controller.animateTo(GeoPoint(location.latitude, location.longitude))
                    binding.mapView.controller.setZoom(17.0)
                } else {
                    toast("Ubicación todavía no disponible. Activa el GPS.")
                }
            }.addOnFailureListener { toast("No se pudo obtener la ubicación") }
        } catch (_: SecurityException) {
            toast("Permiso de ubicación no disponible")
        }
    }

    private fun toast(message: String) =
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    override fun onResume() {
        super.onResume()
        binding.mapView.onResume()
    }

    override fun onPause() {
        binding.mapView.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        try {
            unregisterReceiver(telemetryReceiver)
        } catch (_: IllegalArgumentException) {
        }
        super.onDestroy()
    }
}
