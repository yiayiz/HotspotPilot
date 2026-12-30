package com.fang.hotspotpilot.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import com.fang.hotspotpilot.R
import com.fang.hotspotpilot.data.Store
import com.fang.hotspotpilot.databinding.ActivityMainBinding
import com.fang.hotspotpilot.service.ShizukuHelper

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private var currentTag: String? = null

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.init(this)
        ShizukuHelper.init(this)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        applyEdgeToEdgeWithInsets(binding.root, binding.toolbar, binding.bottomNav)
        binding.bottomNav.setOnItemSelectedListener { item ->
            showTab(item.itemId)
            true
        }
        if (savedInstanceState == null) {
            binding.bottomNav.selectedItemId = R.id.nav_rules
        } else {
            currentTag = savedInstanceState.getString("tab")
            showTab(binding.bottomNav.selectedItemId)
        }
        requestNotificationPermissionIfNeeded()
        ShizukuHelper.ensureBound()
    }

    override fun onResume() {
        super.onResume()
        ShizukuHelper.ensureBound()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("tab", currentTag)
    }

    private fun showTab(itemId: Int) {
        val tag = when (itemId) {
            R.id.nav_rules -> "rules"
            R.id.nav_geofences -> "geofences"
            R.id.nav_status -> "status"
            R.id.nav_logs -> "logs"
            R.id.nav_settings -> "settings"
            else -> "rules"
        }
        if (tag == currentTag) return
        currentTag = tag
        val fragment: Fragment = when (tag) {
            "rules" -> RulesFragment()
            "geofences" -> GeofencesFragment()
            "status" -> StatusFragment()
            "logs" -> LogsFragment()
            else -> SettingsFragment()
        }
        supportFragmentManager.beginTransaction()
            .replace(R.id.container, fragment, tag)
            .commitAllowingStateLoss()
    }

    fun selectTab(itemId: Int) {
        binding.bottomNav.selectedItemId = itemId
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
