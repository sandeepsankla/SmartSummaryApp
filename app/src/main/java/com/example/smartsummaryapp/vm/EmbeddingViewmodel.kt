package com.example.smartsummaryapp.vm

import android.preference.DialogPreference
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.smartsummaryapp.entity.SummaryDao
import com.example.smartsummaryapp.entity.SummaryEntity
import com.example.smartsummaryapp.repo.SummaryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class EmbeddingViewModel @Inject constructor(
    private val repository: SummaryRepository,
    private val dao: SummaryDao
) : ViewModel() {

    private val geminiApiKey = "AIzaSyCFkZn5i208_0bv_M6J1EHMyIfg9g-Hm-s"

    // Save summary
    fun saveSummary(text: String) {
        viewModelScope.launch {
            repository.saveSummary(text, geminiApiKey, dao)
        }
    }

    // Find similar
    val similarResults = MutableStateFlow<List<Pair<SummaryEntity, Float>>>(emptyList())

    fun findSimilar(query: String) {
        viewModelScope.launch {
            val results = repository.findSimilar(query, geminiApiKey, dao)
            Log.d("sasa", results.toString())
            similarResults.value = results
        }
    }
}