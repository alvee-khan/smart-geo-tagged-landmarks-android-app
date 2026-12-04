package com.cse489.smartlandmarks.ui

import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.cse489.smartlandmarks.MainActivity
import com.cse489.smartlandmarks.data.DeletedLandmark
import com.cse489.smartlandmarks.data.LandmarkRepository
import com.cse489.smartlandmarks.databinding.FragmentAddManageBinding
import com.cse489.smartlandmarks.network.MultipartHelper
import com.cse489.smartlandmarks.network.RetrofitClient
import com.google.android.material.button.MaterialButton
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AddManageFragment : Fragment() {

    private var _binding: FragmentAddManageBinding? = null
    private val binding get() = _binding!!
    private lateinit var repository: LandmarkRepository
    private var selectedImageUri: Uri? = null
    private val dateFormat = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())

    private val imagePickerLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        selectedImageUri = uri
        binding.tvImageStatus.text = uri?.lastPathSegment ?: "No image selected"
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAddManageBinding.inflate(inflater, container, false)
        repository = LandmarkRepository(requireContext())
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnFetchGps.setOnClickListener {
            (activity as? MainActivity)?.requestLocation { lat, lon ->
                binding.etLat.setText(lat.toString())
                binding.etLon.setText(lon.toString())
            }
        }

        binding.btnPickImage.setOnClickListener {
            imagePickerLauncher.launch("image/*")
        }

        binding.btnCreateLandmark.setOnClickListener {
            val title = binding.etTitle.text.toString().trim()
            val lat = binding.etLat.text.toString().toDoubleOrNull()
            val lon = binding.etLon.text.toString().toDoubleOrNull()

            if (title.isEmpty() || lat == null || lon == null) {
                (activity as? MainActivity)?.showMessage("Title, Latitude, and Longitude are required")
                return@setOnClickListener
            }

            createLandmark(title, lat, lon, selectedImageUri)
        }

        binding.btnRestoreLandmark.setOnClickListener {
            val id = binding.etRestoreId.text.toString().trim().toIntOrNull()
            if (id == null) {
                (activity as? MainActivity)?.showMessage("Enter a valid numeric Landmark ID")
                return@setOnClickListener
            }
            restoreLandmark(id)
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                repository.deletedLandmarks.collect { deletedList ->
                    renderDeletedHistory(deletedList)
                }
            }
        }
    }

    private fun renderDeletedHistory(items: List<DeletedLandmark>) {
        val b = _binding ?: return
        b.layoutDeletedList.removeAllViews()
        b.tvNoDeletedHistory.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE

        for (item in items) {
            val row = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, 12, 0, 12)
                setOnClickListener {
                    b.etRestoreId.setText(item.id.toString())
                }
            }

            val infoLayout = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f
                )
            }

            val tvTitle = TextView(requireContext()).apply {
                text = "#${item.id}  ${item.title}"
                textSize = 14f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            }

            val tvMeta = TextView(requireContext()).apply {
                text = "Coords: %.4f, %.4f • Deleted: %s".format(
                    item.lat,
                    item.lon,
                    dateFormat.format(Date(item.deletedAt))
                )
                textSize = 11.5f
            }

            infoLayout.addView(tvTitle)
            infoLayout.addView(tvMeta)

            val btnQuickRestore = MaterialButton(
                requireContext(),
                null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle
            ).apply {
                text = "Restore"
                textSize = 12f
                setOnClickListener {
                    b.etRestoreId.setText(item.id.toString())
                    restoreLandmark(item.id)
                }
            }

            row.addView(infoLayout)
            row.addView(btnQuickRestore)
            b.layoutDeletedList.addView(row)
        }
    }

    private fun createLandmark(title: String, lat: Double, lon: Double, imageUri: Uri?) {
        binding.btnCreateLandmark.isEnabled = false
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val res = if (imageUri == null) {
                    RetrofitClient.api.createLandmarkNoImage(
                        title = title,
                        lat = lat,
                        lon = lon
                    )
                } else {
                    val multipartBody = MultipartHelper.buildCreateLandmarkBody(
                        context = requireContext(),
                        title = title,
                        lat = lat,
                        lon = lon,
                        imageUri = imageUri
                    )
                    RetrofitClient.api.createLandmark(body = multipartBody)
                }

                if (res.isSuccessful) {
                    binding.etTitle.setText("")
                    binding.etLat.setText("")
                    binding.etLon.setText("")
                    selectedImageUri = null
                    binding.tvImageStatus.text = "No image selected"
                    repository.syncLandmarks()
                    (activity as? MainActivity)?.showMessage(
                        "Created Landmark ID: ${res.body()?.id}"
                    )
                } else {
                    val serverMsg = res.errorBody()?.string()?.take(300) ?: "No details returned"
                    AlertDialog.Builder(requireContext())
                        .setTitle("Create Failed (HTTP ${res.code()})")
                        .setMessage(serverMsg)
                        .setPositiveButton("OK", null)
                        .show()
                }
            } catch (e: Exception) {
                AlertDialog.Builder(requireContext())
                    .setTitle("Upload Error")
                    .setMessage(e.message ?: "Upload failed")
                    .setPositiveButton("OK", null)
                    .show()
            } finally {
                binding.btnCreateLandmark.isEnabled = true
            }
        }
    }

    private fun restoreLandmark(id: Int) {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val res = RetrofitClient.api.restoreLandmark(id = id)
                if (res.isSuccessful && res.body()?.status == "restored") {
                    binding.etRestoreId.setText("")
                    repository.removeFromDeletedHistory(id)
                    repository.syncLandmarks()
                    (activity as? MainActivity)?.showMessage("Restored Landmark #$id")
                } else {
                    val serverMsg = res.errorBody()?.string()?.take(200) ?: "HTTP ${res.code()}"
                    AlertDialog.Builder(requireContext())
                        .setTitle("Restore Failed (HTTP ${res.code()})")
                        .setMessage(serverMsg)
                        .setPositiveButton("OK", null)
                        .show()
                }
            } catch (e: Exception) {
                (activity as? MainActivity)?.showMessage("Offline: cannot restore right now")
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}