package com.thief.detector

import android.os.Bundle
import android.widget.ImageView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.bumptech.glide.Glide
import com.google.android.material.button.MaterialButton
import java.io.File

class FullScreenImageActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            setContentView(R.layout.activity_full_screen_image)

            val imageView = findViewById<ImageView>(R.id.fullScreenImageView)
            val closeButton = findViewById<MaterialButton>(R.id.closeButton)

            val imagePath = intent.getStringExtra("IMAGE_PATH")
            if (!imagePath.isNullOrEmpty()) {
                val file = File(imagePath)
                if (file.exists()) {
                    Glide.with(this)
                        .load(file)
                        .placeholder(android.R.drawable.ic_menu_report_image)
                        .error(android.R.drawable.stat_notify_error)
                        .into(imageView)
                } else {
                    Toast.makeText(this, "Image file not found", Toast.LENGTH_SHORT).show()
                    finish()
                }
            } else {
                Toast.makeText(this, "No image path provided", Toast.LENGTH_SHORT).show()
                finish()
            }

            closeButton.setOnClickListener {
                finish()
            }
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(this, "Error opening image: ${e.message}", Toast.LENGTH_LONG).show()
            finish()
        }
    }
}
