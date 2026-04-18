package com.example.smartsummaryapp

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.material3.MaterialTheme
import com.example.smartsummaryapp.vm.EmbeddingViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class RAGActivity : AppCompatActivity() {

    private val viewModel: EmbeddingViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val query = intent.getStringExtra("query") ?: ""

        setContent {
            MaterialTheme {
                RAGScreen()
            }
        }
    }
}