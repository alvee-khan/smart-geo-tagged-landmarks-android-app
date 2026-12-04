package com.cse489.smartlandmarks.ui

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.cse489.smartlandmarks.LandmarkAdapter
import com.cse489.smartlandmarks.MainActivity
import com.cse489.smartlandmarks.data.LandmarkRepository
import com.cse489.smartlandmarks.databinding.FragmentLandmarksBinding
import com.cse489.smartlandmarks.network.Landmark
import com.cse489.smartlandmarks.network.RetrofitClient
import kotlinx.coroutines.launch

class LandmarksFragment : Fragment() {

    private var _binding: FragmentLandmarksBinding? = null
    private val binding get() = _binding!!
    private lateinit var repository: LandmarkRepository
    private lateinit var adapter: LandmarkAdapter

    private var allLandmarks: List<Landmark> = emptyList()
    private var sortMode: Int = 0 // 0 = Default, 1 = Score High->Low, 2 = Score Low->High
    private var minScoreFilter: Double? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentLandmarksBinding.inflate(inflater, container, false)
        repository = LandmarkRepository(requireContext())
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        adapter = LandmarkAdapter(
            onVisitClick = { landmark ->
                (activity as? MainActivity)?.requestLocation { lat, lon ->
                    repository.queueVisit(landmark, lat, lon)
                    (activity as? MainActivity)?.showMessage(
                        "Visit queued for '${landmark.title}'. Syncing in background..."
                    )
                }
            },
            onDeleteClick = { landmark -> softDeleteLandmark(landmark) }
        )

        binding.recyclerLandmarks.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerLandmarks.adapter = adapter

        val sortOptions = listOf("Sort: Default", "Score: High → Low", "Score: Low → High")
        binding.spinnerSort.adapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_spinner_dropdown_item,
            sortOptions
        )
        binding.spinnerSort.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                sortMode = pos
                applySortAndFilter()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        binding.etMinScore.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                minScoreFilter = s?.toString()?.trim()?.toDoubleOrNull()
                applySortAndFilter()
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        binding.btnClearFilter.setOnClickListener {
            binding.etMinScore.setText("")
            binding.spinnerSort.setSelection(0)
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                repository.landmarks.collect { list ->
                    allLandmarks = list
                    applySortAndFilter()
                }
            }
        }
    }

    private fun applySortAndFilter() {
        var filtered = allLandmarks
        minScoreFilter?.let { min ->
            filtered = filtered.filter { it.score >= min }
        }
        filtered = when (sortMode) {
            1 -> filtered.sortedByDescending { it.score }
            2 -> filtered.sortedBy { it.score }
            else -> filtered
        }
        adapter.submitList(filtered)
        binding.tvFilterCount.text = "Showing ${filtered.size} of ${allLandmarks.size} landmark(s)"
    }

    private fun softDeleteLandmark(landmark: Landmark) {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val res = RetrofitClient.api.deleteLandmark(id = landmark.id)
                if (res.isSuccessful && res.body()?.status == "deleted") {
                    repository.markAsDeleted(landmark)
                    (activity as? MainActivity)?.showMessage(
                        msg = "Deleted '${landmark.title}' (ID #${landmark.id})",
                        actionLabel = "UNDO"
                    ) {
                        restoreLandmark(landmark.id)
                    }
                } else {
                    (activity as? MainActivity)?.showMessage("Delete failed (HTTP ${res.code()})")
                }
            } catch (e: Exception) {
                (activity as? MainActivity)?.showMessage("Offline: cannot delete right now")
            }
        }
    }

    private fun restoreLandmark(id: Int) {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val res = RetrofitClient.api.restoreLandmark(id = id)
                if (res.isSuccessful && res.body()?.status == "restored") {
                    repository.removeFromDeletedHistory(id)
                    repository.syncLandmarks()
                    (activity as? MainActivity)?.showMessage("Landmark #$id restored")
                }
            } catch (e: Exception) {
                (activity as? MainActivity)?.showMessage("Restore error: ${e.message}")
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}