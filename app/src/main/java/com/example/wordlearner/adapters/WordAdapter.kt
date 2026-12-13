package com.example.wordlearner.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.wordlearner.R

class WordAdapter(
    private val items: List<String>,
    private var selectedItem: String? = null,
    private val onItemLongClick: ((String) -> Unit)? = null,
    private val onItemClick: (String) -> Unit
) : RecyclerView.Adapter<WordAdapter.ViewHolder>() {

    class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val textView: TextView = itemView.findViewById(android.R.id.text1)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(android.R.layout.simple_list_item_1, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        holder.textView.text = item
        holder.itemView.setBackgroundColor(if (item == selectedItem) android.graphics.Color.parseColor("#20504D") else android.graphics.Color.TRANSPARENT)
        holder.itemView.isSelected = item == selectedItem
        holder.textView.setTextColor(android.graphics.Color.WHITE)
        holder.itemView.setOnLongClickListener {
            onItemLongClick?.invoke(item)
            onItemLongClick != null
        }
        holder.itemView.setOnClickListener {
            onItemClick(item)
        }
    }

    fun selectItem(item: String) {
        if (selectedItem == item) return
        val old = items.indexOf(selectedItem)
        selectedItem = item
        val next = items.indexOf(item)
        if (old >= 0) notifyItemChanged(old)
        if (next >= 0) notifyItemChanged(next)
    }

    override fun getItemCount() = items.size
}