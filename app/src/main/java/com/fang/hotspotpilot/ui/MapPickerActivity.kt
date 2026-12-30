package com.fang.hotspotpilot.ui

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.fang.hotspotpilot.R
import com.fang.hotspotpilot.data.CoordTransform
import com.fang.hotspotpilot.data.Geo
import com.fang.hotspotpilot.data.LatLng
import com.fang.hotspotpilot.data.Store
import com.fang.hotspotpilot.databinding.ActivityMapPickerBinding
import com.fang.hotspotpilot.service.LocationHelper
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon

class MapPickerActivity : AppCompatActivity() {
    companion object {
        const val EXTRA_LAT = "lat"
        const val EXTRA_LNG = "lng"
        const val EXTRA_RADIUS_KM = "radius_km"
        const val EXTRA_PROVIDER = "provider"
    }

    private lateinit var binding: ActivityMapPickerBinding
    private var wgsLat = Double.NaN
    private var wgsLng = Double.NaN
    private var radiusKm = 1.0
    private var provider = Store.MAP_GAODE
    private var marker: Marker? = null
    private var circle: Polygon? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.init(this)
        binding = ActivityMapPickerBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applyEdgeToEdgeWithInsets(binding.root, binding.toolbar, binding.bottomBar)
        binding.toolbar.setNavigationOnClickListener { finish() }
        radiusKm = intent.getDoubleExtra(EXTRA_RADIUS_KM, 1.0).coerceAtLeast(0.05)
        provider = intent.getIntExtra(EXTRA_PROVIDER, Store.mapProvider)
        wgsLat = intent.getDoubleExtra(EXTRA_LAT, Double.NaN)
        wgsLng = intent.getDoubleExtra(EXTRA_LNG, Double.NaN)
        setupMap()
        binding.btnConfirm.setOnClickListener {
            if (wgsLat.isNaN() || wgsLng.isNaN()) {
                toast("请先在地图上点选位置")
                return@setOnClickListener
            }
            setResult(
                Activity.RESULT_OK,
                Intent().putExtra(EXTRA_LAT, wgsLat).putExtra(EXTRA_LNG, wgsLng)
            )
            finish()
        }
        binding.btnMyLocation.setOnClickListener { locateMe() }
    }

    private fun setupMap() {
        val map = binding.mapView
        map.setTileSource(TileSources.create(provider))
        map.setMultiTouchControls(true)
        map.zoomController.setVisibility(CustomZoomButtonsController.Visibility.SHOW_AND_FADEOUT)
        map.controller.setZoom(15.0)
        val events = MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                if (p == null) return false
                val wgs = if (provider == Store.MAP_GAODE) {
                    CoordTransform.gcj02ToWgs84(p.latitude, p.longitude)
                } else {
                    LatLng(p.latitude, p.longitude)
                }
                setPoint(wgs.lat, wgs.lng, recenter = false)
                return true
            }

            override fun longPressHelper(p: GeoPoint?): Boolean = false
        })
        map.overlays.add(events)
        if (!wgsLat.isNaN() && !wgsLng.isNaN()) {
            setPoint(wgsLat, wgsLng, recenter = true)
        } else {
            val last = LocationHelper.lastKnown(this)
            if (last != null) {
                setPoint(last.first.lat, last.first.lng, recenter = true)
            } else {
                val gcj = CoordTransform.wgs84ToGcj02(31.8206, 117.2272)
                map.controller.setCenter(GeoPoint(gcj.lat, gcj.lng))
                binding.tvCoord.text = "点击地图选择位置"
            }
        }
    }

    private fun toDisplay(lat: Double, lng: Double): LatLng =
        if (provider == Store.MAP_GAODE) CoordTransform.wgs84ToGcj02(lat, lng) else LatLng(lat, lng)

    private fun setPoint(lat: Double, lng: Double, recenter: Boolean) {
        wgsLat = lat
        wgsLng = lng
        val map = binding.mapView
        val disp = toDisplay(lat, lng)
        val gp = GeoPoint(disp.lat, disp.lng)
        marker?.let { map.overlays.remove(it) }
        circle?.let { map.overlays.remove(it) }
        val m = Marker(map).apply {
            position = gp
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            title = "所选位置"
        }
        val pts = Geo.circlePoints(disp.lat, disp.lng, radiusKm, 64).map { GeoPoint(it.lat, it.lng) }
        val c = color(R.color.primary)
        val poly = Polygon(map).apply {
            setPoints(pts)
            fillPaint.color = Color.argb(56, Color.red(c), Color.green(c), Color.blue(c))
            outlinePaint.color = c
            outlinePaint.strokeWidth = 3f
        }
        map.overlays.add(poly)
        map.overlays.add(m)
        marker = m
        circle = poly
        if (recenter) map.controller.setCenter(gp)
        binding.tvCoord.text = "纬度 %.6f  经度 %.6f（WGS-84）· 半径 %.2f km".format(lat, lng, radiusKm)
        map.invalidate()
    }

    private fun locateMe() {
        if (!LocationHelper.hasPermission(this)) {
            toast("请先在「状态」页授予定位权限")
            return
        }
        val last = LocationHelper.lastKnown(this)
        if (last != null) {
            setPoint(last.first.lat, last.first.lng, recenter = true)
            return
        }
        Thread {
            val loc = LocationHelper.requestSingle(this, 6000)
            runOnUiThread {
                if (loc != null) {
                    setPoint(loc.first.lat, loc.first.lng, recenter = true)
                } else {
                    toast("暂时无法获取当前位置")
                }
            }
        }.start()
    }

    override fun onResume() {
        super.onResume()
        binding.mapView.onResume()
    }

    override fun onPause() {
        super.onPause()
        binding.mapView.onPause()
    }

    override fun onDestroy() {
        binding.mapView.onDetach()
        super.onDestroy()
    }
}
