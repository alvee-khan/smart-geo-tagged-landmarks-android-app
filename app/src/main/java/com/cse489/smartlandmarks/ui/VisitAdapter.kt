package com.cse489.smartlandmarks.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.cse489.smartlandmarks.data.VisitRecord
import com.cse489.smartlandmarks.databinding.ItemVisitBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class VisitAdapter : RecyclerView.Adapter<VisitAdapter.ViewHolder>() {

    private var items: List<VisitRecord> = emptyList()
    private val dateFormat = SimpleDateFormat("dd MMM yyyy, hh:mm:ss a", Locale.getDefault())

    fun submitList(newItems: List<VisitRecord>) {
        items = newItems
        notifyDataSetChanged()
    }

    inner class ViewHolder(val binding: ItemVisitBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemVisitBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        with(holder.binding) {
            tvVisitLandmark.text = "#${item.landmarkId}  ${item.landmarkTitle}"
            tvVisitTime.text = "Visited: ${dateFormat.format(Date(item.visitTime))}"
            tvVisitDistance.text = when (item.status) {
                "DONE" -> "Distance: %.2f m  (Completed)".format(item.distance ?: 0.0)
                "POLLING" -> "Status: Polling Job #${item.jobId} in background..."
                "OFFLINE_QUEUED" -> "Status: Queued Offline (Will sync when online)"
                else -> "Status: Failed (${item.errorMsg ?: "Error"})"
            }
        }
    }

    override fun getItemCount(): Int = items.size
}