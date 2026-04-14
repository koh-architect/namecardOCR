package com.example.namecardocr

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.namecardocr.data.entity.Project

class ProjectAdapter(
    private var projects: List<Project>,
    private val onEditClick: (Project) -> Unit,
    private val onDeleteClick: (Project) -> Unit
) : RecyclerView.Adapter<ProjectAdapter.ProjectViewHolder>() {

    class ProjectViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val textProjectName: TextView = itemView.findViewById(R.id.textProjectName)
        val textProjectAddress: TextView = itemView.findViewById(R.id.textProjectAddress)
        val textProjectNote: TextView = itemView.findViewById(R.id.textProjectNote)
        val buttonEditProject: Button = itemView.findViewById(R.id.buttonEditProject)
        val buttonDeleteProject: Button = itemView.findViewById(R.id.buttonDeleteProject)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ProjectViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_project, parent, false)
        return ProjectViewHolder(view)
    }

    override fun onBindViewHolder(holder: ProjectViewHolder, position: Int) {
        val project = projects[position]

        holder.textProjectName.text = project.projectName
        holder.textProjectAddress.text = project.address ?: ""
        holder.textProjectNote.text = project.note ?: ""

        holder.buttonEditProject.setOnClickListener {
            onEditClick(project)
        }

        holder.buttonDeleteProject.setOnClickListener {
            onDeleteClick(project)
        }
    }

    override fun getItemCount(): Int = projects.size

    fun updateData(newProjects: List<Project>) {
        projects = newProjects
        notifyDataSetChanged()
    }
}