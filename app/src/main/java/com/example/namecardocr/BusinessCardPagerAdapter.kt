package com.example.namecardocr

import android.net.Uri
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class BusinessCardPagerAdapter(
    // 表と裏のURI文字列を保持します
    private var imagePaths: MutableList<String?>,

    // 画像タップ時に呼ばれる関数です
    private val onImageClick: (position: Int, imagePath: String?) -> Unit
) : RecyclerView.Adapter<BusinessCardPagerAdapter.CardPageViewHolder>() {

    class CardPageViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val imageBusinessCard: ImageView = itemView.findViewById(R.id.imageBusinessCard)
        val textPlaceholder: TextView = itemView.findViewById(R.id.textPlaceholder)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CardPageViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_business_card_page, parent, false)
        return CardPageViewHolder(view)
    }

    override fun onBindViewHolder(holder: CardPageViewHolder, position: Int) {
        val imagePath = imagePaths[position]

        if (imagePath.isNullOrBlank()) {
            holder.imageBusinessCard.setImageResource(android.R.drawable.ic_menu_report_image)
            holder.textPlaceholder.visibility = View.VISIBLE
        } else {
            holder.imageBusinessCard.setImageURI(Uri.parse(imagePath))
            holder.textPlaceholder.visibility = View.GONE
        }

        holder.imageBusinessCard.setOnClickListener {
            onImageClick(position, imagePath)
        }
    }

    override fun getItemCount(): Int = imagePaths.size

    fun updateImage(position: Int, imagePath: String?) {
        imagePaths[position] = imagePath
        notifyItemChanged(position)
    }

    fun getImagePath(position: Int): String? {
        return imagePaths[position]
    }
}