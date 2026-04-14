package com.example.namecardocr

import android.content.Intent
import android.net.Uri
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup

class ContactAdapter(
    // 表示したい連絡先一覧です
    private var items: List<ContactListItem>,

    // 行タップ時の処理です
    private val onItemClick: (ContactListItem) -> Unit,

    // 削除ボタン押下時の処理です
    private val onDeleteClick: (ContactListItem) -> Unit
) : RecyclerView.Adapter<ContactAdapter.ContactViewHolder>() {

    class ContactViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val imageFaceThumb: ImageView = itemView.findViewById(R.id.imageFaceThumb)
        val textName: TextView = itemView.findViewById(R.id.textName)
        val textCompany: TextView = itemView.findViewById(R.id.textCompany)
        val textTitle: TextView = itemView.findViewById(R.id.textTitle)
        val textEmail: TextView = itemView.findViewById(R.id.textEmail)
        val textPhone1: TextView = itemView.findViewById(R.id.textPhone1)
        val textPhone2: TextView = itemView.findViewById(R.id.textPhone2)
        val textPhone3: TextView = itemView.findViewById(R.id.textPhone3)
        val chipGroupProjects: ChipGroup = itemView.findViewById(R.id.chipGroupProjects)
        val buttonDeleteContact: ImageButton = itemView.findViewById(R.id.buttonDeleteContact)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ContactViewHolder {
        // item_contact.xml を読み込んで1件分の見た目を作ります
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_contact, parent, false)

        return ContactViewHolder(view)
    }

    override fun onBindViewHolder(holder: ContactViewHolder, position: Int) {
        // 現在位置の表示用データを取り出します
        val item = items[position]

        // Contact 本体を取り出します
        val contact = item.contact

        // Context を取り出します
        val context = holder.itemView.context

        // 名前を表示します
        holder.textName.text = contact.nameKanji

        // 会社名を表示します
        holder.textCompany.text = if (contact.companyName.isNullOrBlank()) {
            "会社名未設定"
        } else {
            contact.companyName
        }

        // 肩書きを表示します
        holder.textTitle.text = if (contact.title.isNullOrBlank()) {
            "肩書き未設定"
        } else {
            contact.title
        }

        // メールを表示します
        holder.textEmail.text = if (contact.email.isNullOrBlank()) {
            "メール未設定"
        } else {
            contact.email
        }

        // 電話1を表示します
        holder.textPhone1.text = if (contact.phone1.isNullOrBlank()) {
            "電話1未設定"
        } else {
            contact.phone1
        }

        // 電話2を表示します
        holder.textPhone2.text = if (contact.phone2.isNullOrBlank()) {
            ""
        } else {
            contact.phone2
        }

        // 電話3を表示します
        holder.textPhone3.text = if (contact.phone3.isNullOrBlank()) {
            ""
        } else {
            contact.phone3
        }

        // 電話2が空なら非表示にします
        holder.textPhone2.visibility = if (contact.phone2.isNullOrBlank()) {
            View.GONE
        } else {
            View.VISIBLE
        }

        // 電話3が空なら非表示にします
        holder.textPhone3.visibility = if (contact.phone3.isNullOrBlank()) {
            View.GONE
        } else {
            View.VISIBLE
        }

        // 顔写真を表示します
        if (!contact.faceImagePath.isNullOrBlank()) {
            holder.imageFaceThumb.setImageURI(Uri.parse(contact.faceImagePath))
        } else {
            holder.imageFaceThumb.setImageResource(android.R.drawable.ic_menu_camera)
        }

        // プロジェクトタグをいったん全部消します
        holder.chipGroupProjects.removeAllViews()

        // プロジェクト名一覧を Chip で表示します
        if (item.projectNames.isEmpty()) {
            val chip = Chip(context)
            chip.text = "未設定"
            chip.isClickable = false
            chip.isCheckable = false
            holder.chipGroupProjects.addView(chip)
        } else {
            for (projectName in item.projectNames) {
                val chip = Chip(context)
                chip.text = projectName
                chip.isClickable = false
                chip.isCheckable = false
                holder.chipGroupProjects.addView(chip)
            }
        }

        // 行全体をタップしたら詳細画面を開きます
        holder.itemView.setOnClickListener {
            onItemClick(item)
        }

        // 削除ボタンです
        holder.buttonDeleteContact.setOnClickListener {
            onDeleteClick(item)
        }

        // -----------------------------
        // ここから電話・メールのタップ処理です
        // -----------------------------

        // メールが設定されている場合だけタップ可能にします
        if (!contact.email.isNullOrBlank()) {
            holder.textEmail.setOnClickListener {
                // mailto: 形式の URI を作ります
                val mailUri = Uri.parse("mailto:${contact.email}")

                // メールアプリの作成画面を開く Intent を作ります
                val intent = Intent(Intent.ACTION_SENDTO, mailUri)

                // 起動します
                context.startActivity(intent)
            }
        } else {
            holder.textEmail.setOnClickListener(null)
        }

        // 電話1が設定されている場合だけタップ可能にします
        if (!contact.phone1.isNullOrBlank()) {
            holder.textPhone1.setOnClickListener {
                openDialer(context, contact.phone1!!)
            }
        } else {
            holder.textPhone1.setOnClickListener(null)
        }

        // 電話2が設定されている場合だけタップ可能にします
        if (!contact.phone2.isNullOrBlank()) {
            holder.textPhone2.setOnClickListener {
                openDialer(context, contact.phone2!!)
            }
        } else {
            holder.textPhone2.setOnClickListener(null)
        }

        // 電話3が設定されている場合だけタップ可能にします
        if (!contact.phone3.isNullOrBlank()) {
            holder.textPhone3.setOnClickListener {
                openDialer(context, contact.phone3!!)
            }
        } else {
            holder.textPhone3.setOnClickListener(null)
        }
    }

    override fun getItemCount(): Int = items.size

    fun updateData(newItems: List<ContactListItem>) {
        items = newItems
        notifyDataSetChanged()
    }

    // 電話アプリのダイヤル画面を開く関数です
    private fun openDialer(context: android.content.Context, phoneNumber: String) {
        // tel: 形式の URI を作ります
        val phoneUri = Uri.parse("tel:$phoneNumber")

        // ダイヤル画面を開く Intent を作ります
        val intent = Intent(Intent.ACTION_DIAL, phoneUri)

        // 起動します
        context.startActivity(intent)
    }
}