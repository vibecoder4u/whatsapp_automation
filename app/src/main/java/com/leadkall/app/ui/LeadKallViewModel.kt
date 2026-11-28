package com.leadkall.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.leadkall.app.data.ActivityEventEntity
import com.leadkall.app.data.CustomerEntity
import com.leadkall.app.data.DashboardStats
import com.leadkall.app.data.FollowUpTaskEntity
import com.leadkall.app.data.LeadKallDatabaseProvider
import com.leadkall.app.engine.EventSource
import com.leadkall.app.engine.FollowUpNotificationWorker
import com.leadkall.app.engine.LeadKallEngine
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LeadKallViewModel(application: Application) : AndroidViewModel(application) {
    private val database = LeadKallDatabaseProvider.get(application)
    private val engine = LeadKallEngine(database)
    private val dayStart = LocalDate.now()
        .atStartOfDay(ZoneId.systemDefault())
        .toInstant()
        .toEpochMilli()

    val customers: StateFlow<List<CustomerEntity>> = database.customerDao()
        .observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val events: StateFlow<List<ActivityEventEntity>> = database.activityEventDao()
        .observeRecent()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val pendingTasks: StateFlow<List<FollowUpTaskEntity>> = database.followUpTaskDao()
        .observePending()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val stats: StateFlow<DashboardStats> = database.customerDao()
        .observeDashboardStats(dayStart)
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            DashboardStats(0, 0, 0, 0)
        )

    init {
        viewModelScope.launch(Dispatchers.IO) {
            database.followUpTaskDao().getPending()
                .filter { it.notifiedAt == null }
                .forEach { FollowUpNotificationWorker.schedule(getApplication(), it.id, it.dueAt) }
        }
    }

    fun addLead(name: String, phone: String, onDone: (String?) -> Unit = {}) {
        viewModelScope.launch(Dispatchers.IO) {
            val error = runCatching { engine.addManualLead(name, phone) }
                .fold(
                    onSuccess = { null },
                    onFailure = { it.message ?: "Unable to save this customer." }
                )
            withContext(Dispatchers.Main.immediate) { onDone(error) }
        }
    }

    fun simulateMissedCall(phone: String, onDone: (String?) -> Unit = {}) {
        viewModelScope.launch(Dispatchers.IO) {
            val outcome = runCatching { engine.recordMissedCall(phone, EventSource.TEST) }
            outcome.onSuccess { result ->
                result.followUpTaskId?.let { taskId ->
                    val task = database.followUpTaskDao().findById(taskId)
                    if (task != null) {
                        FollowUpNotificationWorker.schedule(getApplication(), task.id, task.dueAt)
                    }
                }
            }
            withContext(Dispatchers.Main.immediate) { onDone(outcome.exceptionOrNull()?.message) }
        }
    }

    fun completeFollowUp(taskId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { engine.completeFollowUp(taskId) }
        }
    }

    fun updateStatus(customerId: String, status: String) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { engine.updateCustomerStatus(customerId, status) }
        }
    }
}
