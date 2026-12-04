package com.cse489.smartlandmarks.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.cse489.smartlandmarks.MainActivity
import com.cse489.smartlandmarks.data.LandmarkRepository
import com.cse489.smartlandmarks.databinding.FragmentMapBinding
import com.cse489.smartlandmarks.network.Landmark
import kotlinx.coroutines.launch
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.overlay.Marker

class MapFragment : Fragment() {

    private var _binding: FragmentMapBinding? = null
    private val binding get() = _binding!!
    private lateinit var repository: LandmarkRepository
    private var selectedLandmark: Landmark? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        Configuration.getInstance().userAgentValue = requireContext().packageName
        _binding = FragmentMapBinding.inflate(inflater, container, false)
        repository = LandmarkRepository(requireContext())
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.mapView.setTileSource(TileSourceFactory.MAPNIK)
        binding.mapView.setMultiTouchControls(true)
        binding.mapView.controller.setZoom(7.2)
        // Center map on Bangladesh
        binding.mapView.controller.setCenter(GeoPoint(23.6850, 90.3563))

        binding.btnMapClose.setOnClickListener {
            selectedLandmark = null
            binding.cardSelectedLandmark.visibility = View.GONE
        }

        binding.btnMapVisit.setOnClickListener {
            val landmark = selectedLandmark ?: return@setOnClickListener
            (activity as? MainActivity)?.requestLocation { lat, lon ->
                repository.queueVisit(landmark, lat, lon)
                (activity as? MainActivity)?.showMessage(
                    "Visit queued for '${landmark.title}'. Polling in background..."
                )
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                repository.landmarks.collect { list ->
                    renderMarkers(list)
                }
            }
        }
    }

    private fun renderMarkers(landmarks: List<Landmark>) {
        val map = binding.mapView
        map.overlays.clear()

        if (landmarks.isEmpty()) {
            map.invalidate()
            return
        }

        val minScore = landmarks.minOf { it.score }
        val maxScore = landmarks.maxOf { it.score }
        val range = (maxScore - minScore).takeIf { it > 0.0001 } ?: 1.0

        for (item in landmarks) {
            val ratio = ((item.score - minScore) / range).coerceIn(0.0, 1.0)
            val color = when {
                ratio < 0.34 -> Color.parseColor("#E53935") // Low -> Red
                ratio < 0.67 -> Color.parseColor("#FB8C00") // Mid -> Orange
                else -> Color.parseColor("#43A047")         // High -> Green
            }

            val marker = Marker(map).apply {
                position = GeoPoint(item.lat, item.lon)
                title = item.title
                snippet = "Score: %.1f | Visits: ${item.visitCount}".format(item.score)
                icon = createColoredPinDrawable(color)
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                setOnMarkerClickListener { _, _ ->
                    selectedLandmark = item
                    binding.cardSelectedLandmark.visibility = View.VISIBLE
                    binding.tvMapTitle.text = "#${item.id}  ${item.title}"
                    binding.tvMapDetails.text =
                        "Score: %.1f  |  Visits: ${item.visitCount}  |  Avg Dist: %.1fm\nCoords: %.4f, %.4f"
                            .format(item.score, item.avgDistance, item.lat, item.lon)
                    true
                }
            }
            map.overlays.add(marker)
        }
        map.invalidate()
    }

    private fun createColoredPinDrawable(color: Int): BitmapDrawable {
        val size = 54
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.FILL
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 6f
        }
        val radius = size / 2f - 4f
        canvas.drawCircle(size / 2f, size / 2f, radius, fillPaint)
        canvas.drawCircle(size / 2f, size / 2f, radius, strokePaint)
        return BitmapDrawable(resources, bitmap)
    }

    override fun onResume() {
        super.onResume()
        binding.mapView.onResume()
    }

    override fun onPause() {
        super.onPause()
        binding.mapView.onPause()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}