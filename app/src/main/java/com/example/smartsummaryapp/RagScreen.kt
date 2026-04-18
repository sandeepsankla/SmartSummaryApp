package com.example.smartsummaryapp

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.smartsummaryapp.vm.EmbeddingViewModel

@Composable
fun RAGScreen(viewModel: EmbeddingViewModel = hiltViewModel()) {
    val results by viewModel.similarResults.collectAsState()
    Column(modifier = Modifier.padding(16.dp)) {

        // Save karo
        Button(onClick = {
            viewModel.saveSummary("Book a cab from airport")
            viewModel.saveSummary("Taxi service 24/7")
            viewModel.saveSummary("Best biryani in Gurugram")
        }) {
            Text("Save Test Summaries")
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Search karo
        Button(onClick = {
            viewModel.findSimilar("I need a ride from airport")
        }) {
            Text("Find Similar ↗")
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Results dikhao
        results.forEach { (entity, score) ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = "Score: ${"%.2f".format(score)}",
                        fontWeight = FontWeight.Bold
                    )
                    Text(text = entity.text)
                    Text(
                        text = "Category: ${entity.category}",
                        fontSize = 12.sp,
                        color = Color.Gray
                    )
                }
            }
        }
    }
}

