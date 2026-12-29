package com.thief.detector

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.util.Patterns
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.thief.detector.databinding.ActivityProfileBinding
import java.io.File
import java.io.FileOutputStream

class ProfileActivity : AppCompatActivity() {

    private lateinit var binding: ActivityProfileBinding
    private var selectedImageUri: Uri? = null

    // Launcher for picking images from the gallery
    private val pickImageLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            selectedImageUri = result.data?.data
            try {
                selectedImageUri?.let { uri ->
                    binding.profileImageView.setImageURI(uri)
                }
            } catch (e: Exception) {
                Toast.makeText(this, "Failed to load image", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityProfileBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setSupportActionBar(binding.profileToolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        binding.profileToolbar.setNavigationOnClickListener { finish() }

        loadProfileData()

        binding.changePhotoButton.setOnClickListener {
            openImageBrowser()
        }

        binding.saveProfileButton.setOnClickListener {
            saveProfileData()
        }
    }

    /**
     * Opens the system gallery to pick an image.
     */
    private fun openImageBrowser() {
        val intent = Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
        pickImageLauncher.launch(intent)
    }

    private fun loadProfileData() {
        val prefs = getSharedPreferences("user_profile", Context.MODE_PRIVATE)
        binding.nameEditText.setText(prefs.getString("user_name", ""))
        binding.phoneEditText.setText(prefs.getString("user_phone", ""))
        binding.emailEditText.setText(prefs.getString("user_email", ""))

        val photoPath = prefs.getString("user_photo_path", null)
        if (photoPath != null) {
            val file = File(photoPath)
            if (file.exists()) {
                val bitmap = BitmapFactory.decodeFile(photoPath)
                binding.profileImageView.setImageBitmap(bitmap)
            }
        }
    }

    private fun saveProfileData() {
        val name = binding.nameEditText.text.toString().trim()
        val phone = binding.phoneEditText.text.toString().trim()
        val email = binding.emailEditText.text.toString().trim()

        if (name.isEmpty()) {
            Toast.makeText(this, "Please enter your name", Toast.LENGTH_SHORT).show()
            return
        }

        if (phone.isEmpty()) {
            Toast.makeText(this, "Please enter your phone number", Toast.LENGTH_SHORT).show()
            return
        }

        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            Toast.makeText(this, "Please enter a valid email address", Toast.LENGTH_SHORT).show()
            return
        }

        val prefs = getSharedPreferences("user_profile", Context.MODE_PRIVATE)
        val editor = prefs.edit()
        editor.putString("user_name", name)
        editor.putString("user_phone", phone)
        editor.putString("user_email", email)

        selectedImageUri?.let { uri ->
            try {
                val photoPath = saveImageToInternalStorage(uri)
                editor.putString("user_photo_path", photoPath)
            } catch (e: Exception) {
                Toast.makeText(this, "Failed to save image locally", Toast.LENGTH_SHORT).show()
            }
        }

        editor.apply()
        Toast.makeText(this, "Profile saved successfully", Toast.LENGTH_SHORT).show()
        finish()
    }

    private fun saveImageToInternalStorage(uri: Uri): String {
        val inputStream = contentResolver.openInputStream(uri)
        val bitmap = BitmapFactory.decodeStream(inputStream)
        val file = File(filesDir, "profile_photo.jpg")
        
        FileOutputStream(file).use { outputStream ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, outputStream)
        }
        
        inputStream?.close()
        return file.absolutePath
    }
}
