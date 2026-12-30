package com.fang.hotspotpilot.ui

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import com.fang.hotspotpilot.R
import com.fang.hotspotpilot.data.Geofence
import com.fang.hotspotpilot.data.Store
import com.fang.hotspotpilot.databinding.FragmentGeofencesBinding
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.UUID

class GeofencesFragment : Fragment() {
    private var _binding: FragmentGeofencesBinding? = null
    private val binding get() = _binding!!
    private lateinit var adapter: GeofenceAdapter
    private var pendingLatEt: EditText? = null
    private var pendingLngEt: EditText? = null

    private val mapPickerLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                val data = result.data ?: return@registerForActivityResult
                val lat = data.getDoubleExtra(MapPickerActivity.EXTRA_LAT, Double.NaN)
                val lng = data.getDoubleExtra(MapPickerActivity.EXTRA_LNG, Double.NaN)
                if (!lat.isNaN() && !lng.isNaN()) {
                    pendingLatEt?.setText("%.6f".format(lat))
                    pendingLngEt?.setText("%.6f".format(lng))
                }
            }
        }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentGeofencesBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        adapter = GeofenceAdapter(
            onEdit = { g -> showEditDialog(g) },
            onDelete = { g -> confirmDelete(g) }
        )
        binding.recycler.layoutManager = LinearLayoutManager(requireContext())
        binding.recycler.adapter = adapter
        binding.fab.setOnClickListener { showEditDialog(null) }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        val list = Store.geofences()
        adapter.submit(list)
        binding.empty.setVisible(list.isEmpty())
        binding.recycler.setVisible(list.isNotEmpty())
    }

    private fun showEditDialog(existing: Geofence?) {
        val ctx = requireContext()
        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(8))
        }
        val etName = EditText(ctx).apply {
            hint = "围栏名称（如：家、公司）"
            setSingleLine(true)
            setText(existing?.name ?: "")
        }
        val etLat = EditText(ctx).apply {
            hint = "纬度（WGS-84，如 31.8206）"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED
            setSingleLine(true)
            setText(existing?.lat?.takeIf { it != 0.0 }?.let { "%.6f".format(it) } ?: "")
        }
        val etLng = EditText(ctx).apply {
            hint = "经度（WGS-84，如 117.2272）"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED
            setSingleLine(true)
            setText(existing?.lng?.takeIf { it != 0.0 }?.let { "%.6f".format(it) } ?: "")
        }
        val etRadius = EditText(ctx).apply {
            hint = "半径（公里）"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setSingleLine(true)
            setText((existing?.radiusKm ?: 1.0).toString())
        }
        val btnMap = MaterialButton(ctx).apply {
            text = "在地图上选点"
            setOnClickListener {
                val lat = etLat.text?.toString()?.trim()?.toDoubleOrNull()
                val lng = etLng.text?.toString()?.trim()?.toDoubleOrNull()
                val radius = etRadius.text?.toString()?.trim()?.toDoubleOrNull() ?: 1.0
                pendingLatEt = etLat
                pendingLngEt = etLng
                val intent = Intent(ctx, MapPickerActivity::class.java)
                    .putExtra(MapPickerActivity.EXTRA_LAT, lat ?: Double.NaN)
                    .putExtra(MapPickerActivity.EXTRA_LNG, lng ?: Double.NaN)
                    .putExtra(MapPickerActivity.EXTRA_RADIUS_KM, radius)
                    .putExtra(MapPickerActivity.EXTRA_PROVIDER, Store.mapProvider)
                mapPickerLauncher.launch(intent)
            }
        }
        root.addView(etName)
        root.addView(etLat)
        root.addView(etLng)
        root.addView(etRadius)
        root.addView(btnMap)
        root.addView(TextView(ctx).apply {
            text = "坐标使用 WGS-84（GPS 原始坐标）。高德地图会自动转换显示，无需手动换算。"
            textSize = 12f
            setTextColor(color(R.color.on_surface_variant))
            setPadding(0, dp(8), 0, 0)
        })

        val dialog = MaterialAlertDialogBuilder(ctx)
            .setTitle(if (existing == null) "新建围栏" else "编辑围栏")
            .setView(ScrollView(ctx).apply { addView(root) })
            .setPositiveButton("保存", null)
            .setNegativeButton("取消", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val name = etName.text?.toString()?.trim().orEmpty().ifEmpty { "未命名围栏" }
                val lat = etLat.text?.toString()?.trim()?.toDoubleOrNull()
                val lng = etLng.text?.toString()?.trim()?.toDoubleOrNull()
                val radius = etRadius.text?.toString()?.trim()?.toDoubleOrNull()
                if (lat == null || lng == null || lat !in -90.0..90.0 || lng !in -180.0..180.0) {
                    toast("请输入有效的经纬度，或在地图上选点")
                    return@setOnClickListener
                }
                if (radius == null || radius <= 0.0) {
                    toast("请输入大于 0 的半径")
                    return@setOnClickListener
                }
                val geofence = Geofence(
                    id = existing?.id ?: UUID.randomUUID().toString(),
                    name = name,
                    lat = lat,
                    lng = lng,
                    radiusKm = radius
                )
                Store.saveGeofence(geofence)
                refresh()
                dialog.dismiss()
            }
        }
        dialog.setOnDismissListener {
            pendingLatEt = null
            pendingLngEt = null
        }
        dialog.show()
    }

    private fun confirmDelete(geofence: Geofence) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("删除围栏")
            .setMessage("确定删除「${geofence.name}」吗？引用它的规则条件也会一并移除。")
            .setNegativeButton("取消", null)
            .setPositiveButton("删除") { _, _ ->
                Store.deleteGeofence(geofence.id)
                refresh()
            }
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
