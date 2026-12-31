package com.doubaohsk.overlay

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class TranscriptAdapter(
    private val onSuggestReply: (TranscriptItem) -> Unit,
    private val onSaveWord: (TranscriptItem) -> Unit,
    private val onSaveError: (TranscriptItem) -> Unit
) : RecyclerView.Adapter<TranscriptAdapter.VH>() {

    private val items = mutableListOf<TranscriptItem>()
    var showPinyin: Boolean = true
    var showVi: Boolean = true
    var showHanzi: Boolean = true

    fun submitList(newItems: List<TranscriptItem>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    fun refreshVisibility() {
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_transcript_bubble, parent, false)
        return VH(v)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        val lp = holder.container.layoutParams as ViewGroup.MarginLayoutParams
        if (item.isUser) {
            holder.tvSpeaker.text = "Bạn"
            holder.tvSpeaker.setTextColor(Color.parseColor("#90CAF9"))
            lp.marginStart = 42
            lp.marginEnd = 0
            holder.container.alpha = 0.90f
            holder.btnSuggestReply.visibility = View.GONE
            holder.btnSaveWord.visibility = View.GONE
        } else {
            holder.tvSpeaker.text = "Doubao"
            holder.tvSpeaker.setTextColor(Color.parseColor("#7BE3C6"))
            lp.marginStart = 0
            lp.marginEnd = 24
            holder.container.alpha = 1.0f
            holder.btnSuggestReply.visibility = View.VISIBLE
            holder.btnSaveWord.visibility = View.VISIBLE
        }
        holder.container.layoutParams = lp

        holder.tvPinyin.visibility = if (showPinyin) View.VISIBLE else View.GONE
        holder.tvPinyin.text = item.pinyin

        holder.tvHanzi.visibility = if (showHanzi) View.VISIBLE else View.GONE
        holder.tvHanzi.text = item.hanzi

        if (item.isUser) {
            holder.tvVi.visibility = View.GONE
        } else {
            holder.tvVi.visibility = if (showVi) View.VISIBLE else View.GONE
            holder.tvVi.text = when {
                item.isTranslating -> "Đang dịch (Edge)..."
                item.vietnamese.isNotBlank() -> item.vietnamese
                else -> ""
            }
        }

        holder.btnSuggestReply.setOnClickListener { onSuggestReply(item) }
        holder.btnSaveWord.setOnClickListener { onSaveWord(item) }
        holder.btnSaveError.setOnClickListener { onSaveError(item) }
    }

    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val container: LinearLayout = view.findViewById(R.id.bubbleContainer)
        val tvSpeaker: TextView = view.findViewById(R.id.tvSpeaker)
        val tvPinyin: TextView = view.findViewById(R.id.tvPinyin)
        val tvHanzi: TextView = view.findViewById(R.id.tvHanzi)
        val tvVi: TextView = view.findViewById(R.id.tvVietnamese)
        val btnSuggestReply: TextView = view.findViewById(R.id.btnSuggestReply)
        val btnSaveWord: TextView = view.findViewById(R.id.btnSaveWord)
        val btnSaveError: TextView = view.findViewById(R.id.btnSaveError)
    }
}
