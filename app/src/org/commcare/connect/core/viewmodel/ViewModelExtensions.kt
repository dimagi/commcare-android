package org.commcare.connect.core.viewmodel

import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import org.commcare.connect.core.repository.DataState

fun <T> ViewModel.collectInto(
    flow: Flow<DataState<T>>,
    liveData: MutableLiveData<DataState<T>>,
): Job =
    viewModelScope.launch {
        flow.collect { dataState ->
            liveData.value = dataState
        }
    }
