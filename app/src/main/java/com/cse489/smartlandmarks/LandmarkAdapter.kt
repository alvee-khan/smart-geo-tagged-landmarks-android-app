package com.cse489.smartlandmarks

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.cse489.smartlandmarks.databinding.ItemLandmarkBinding
import com.cse489.smartlandmarks.network.Landmark
import com.cse489.smartlandmarks.network.RetrofitClient

class LandmarkAdapter(
    private val onVisitClick: (Landmark) -> Unit,
    private val onDeleteClick: (Landmark) -> Unit
) : RecyclerView.Adapter<LandmarkAdapter.ViewHolder>() {

    private var items: List<Landmark> = emptyList()

    fun submitList(newItems: List<Landmark>) {
        items = newItems
        notifyDataSetChanged()
    }

    inner class ViewHolder(val binding: ItemLandmarkBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemLandmarkBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        with(holder.binding) {
            tvTitle.text = "#${item.id}  ${item.title}"
            tvCoords.text = "Lat: %.4f, Lon: %.4f".format(item.lat, item.lon)
            tvStats.text = "Score: %.1f  |  Visits: ${item.visitCount}  |  Avg Dist: %.1fm"
                .format(item.score, item.avgDistance)

            if (!item.image.isNullOrBlank()) {
                ivLandmark.visibility = View.VISIBLE
                val fullUrl = if (item.image.startsWith("http")) {
                    item.image
                } else {
                    RetrofitClient.BASE_URL + item.image.trimStart('/')
                }
                ivLandmark.load(fullUrl) { crossfade(true) }
            } else {
                ivLandmark.visibility = View.GONE
            }

            btnVisit.setOnClickListener { onVisitClick(item) }
            btnDelete.setOnClickListener { onDeleteClick(item) }
        }
    }

    override fun getItemCount(): Int = items.size
}