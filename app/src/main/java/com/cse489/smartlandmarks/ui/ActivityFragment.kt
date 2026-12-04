package com.cse489.smartlandmarks.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.cse489.smartlandmarks.MainActivity
import com.cse489.smartlandmarks.data.LandmarkRepository
import com.cse489.smartlandmarks.databinding.FragmentActivityBinding
import kotlinx.coroutines.launch

class ActivityFragment : Fragment() {

    private var _binding: FragmentActivityBinding? = null
    private val binding get() = _binding!!
    private lateinit var repository: LandmarkRepository
    private lateinit var adapter: VisitAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentActivityBinding.inflate(inflater, container, false)
        repository = LandmarkRepository(requireContext())
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        adapter = VisitAdapter()
        binding.recyclerVisits.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerVisits.adapter = adapter

        binding.btnDrainQueue.setOnClickListener {
            repository.enqueueSyncWorker()
            (activity as? MainActivity)?.showMessage("Background queue sync triggered")
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                repository.visits.collect { visits ->
                    adapter.submitList(visits)
                    binding.tvEmptyVisits.visibility =
                        if (visits.isEmpty()) View.VISIBLE else View.GONE
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}