package com.thief.detector

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import java.io.File

class GalleryActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_gallery)

        val recyclerView = findViewById<RecyclerView>(R.id.galleryRecyclerView)
        val emptyTextView = findViewById<TextView>(R.id.emptyTextView)

        val imageFiles = getIntruderImages()

        if (imageFiles.isEmpty()) {
            emptyTextView.visibility = View.VISIBLE
            recyclerView.visibility = View.GONE
        } else {
            emptyTextView.visibility = View.GONE
            recyclerView.visibility = View.VISIBLE
            recyclerView.layoutManager = GridLayoutManager(this, 2)
            recyclerView.adapter = GalleryAdapter(imageFiles)
        }
    }

    private fun getIntruderImages(): List<File> {
        val mediaDir = externalMediaDirs.firstOrNull()
        return mediaDir?.listFiles { file ->
            file.isFile && file.name.startsWith("Intruder_") && file.name.endsWith(".jpg")
        }?.toList()?.sortedByDescending { it.lastModified() } ?: emptyList()
    }

    inner class GalleryAdapter(private val images: List<File>) : RecyclerView.Adapter<GalleryAdapter.ViewHolder>() {
        
        inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val imageView: ImageView = view.findViewById(R.id.itemImageView)
            val timeTextView: TextView = view.findViewById(R.id.itemTimeTextView)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.item_gallery, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val file = images[position]
            Glide.with(holder.imageView).load(file).into(holder.imageView)
            holder.timeTextView.text = java.text.SimpleDateFormat("MMM dd, HH:mm", java.util.Locale.getDefault()).format(file.lastModified())
            
            holder.itemView.setOnClickListener {
                val intent = Intent(this@GalleryActivity, FullScreenImageActivity::class.java).apply {
                    putExtra("IMAGE_PATH", file.absolutePath)
                }
                startActivity(intent)
            }

            holder.itemView.setOnLongClickListener {
                file.delete()
                recreate()
                true
            }
        }

        override fun getItemCount() = images.size
    }
}
