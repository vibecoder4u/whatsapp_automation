package com.leadkall.app.engine

import androidx.room.withTransaction
import com.leadkall.app.data.ActivityEventEntity
import com.leadkall.app.data.AutomationSettingsEntity
import com.leadkall.app.data.CustomerEntity
import com.leadkall.app.data.FollowUpTaskEntity
import com.leadkall.app.data.LeadKallDatabase
import java.util.UUID

enum class EventSource(val value: String) {
    ANDROID("ANDROID"),
    APP("APP"),
    TEST("TEST")
}

data class EngineResult(
    val customerId: String,
    val createdCustomer: Boolean,
    val followUpTaskId: String?
)

data class AutomationDecision(
    val createFollowUp: Boolean,
    val delayMinutes: Int,
    val reason: String
)

/** Deterministic business rules that work offline and do not depend on an AI service. */
class AutomationDecisionEngine {
    fun decideAfterMissedCall(
        settings: AutomationSettingsEntity,
        hasPendingFollowUp: Boolean
    ): AutomationDecision {
        if (!settings.missedCallFollowUpEnabled) {
            return AutomationDecision(false, 0, "Missed-call follow-up is disabled.")
        }
        if (hasPendingFollowUp) {
            return AutomationDecision(false, 0, "An open follow-up already exists.")
        }
        return AutomationDecision(
            createFollowUp = true,
            delayMinutes = settings.followUpDelayMinutes.coerceIn(5, 30 * 24 * 60),
            reason = "Create one follow-up so this missed call is not forgotten."
        )
    }
}

class LeadKallEngine(
    private val database: LeadKallDatabase,
    private val decisionEngine: AutomationDecisionEngine = AutomationDecisionEngine()
) {
    suspend fun addManualLead(name: String, phone: String): EngineResult {
        val cleanName = name.trim()
        val cleanPhone = phone.trim()
        require(cleanName.isNotBlank()) { "Enter the customer's name." }
        val normalizedPhone = normalizeIndianPhone(cleanPhone)
        require(normalizedPhone.length >= 7) { "Enter a valid phone number." }

        return database.withTransaction {
            val now = System.currentTimeMillis()
            val existing = database.customerDao().findByNormalizedPhone(normalizedPhone)
            val created = existing == null
            val customer = if (existing == null) {
                CustomerEntity(
                    id = UUID.randomUUID().toString(),
                    name = cleanName,
                    phone = cleanPhone,
                    normalizedPhone = normalizedPhone,
                    source = "Manual entry",
                    status = "New",
                    createdAt = now,
                    updatedAt = now,
                    lastContactAt = now
                ).also { database.customerDao().insert(it) }
            } else {
                existing.copy(
                    name = if (existing.name == "Unknown caller") cleanName else existing.name,
                    phone = cleanPhone,
                    updatedAt = now,
                    lastContactAt = now
                ).also { database.customerDao().update(it) }
            }

            database.activityEventDao().insert(
                ActivityEventEntity(
                    id = UUID.randomUUID().toString(),
                    customerId = customer.id,
                    type = if (created) "LEAD_CREATED" else "ENQUIRY_UPDATED",
                    title = if (created) "New customer added" else "Existing customer updated",
                    details = "Customer record saved from the app.",
                    source = EventSource.APP.value,
                    occurredAt = now
                )
            )
            EngineResult(customer.id, created, null)
        }
    }

    suspend fun recordMissedCall(
        phone: String,
        source: EventSource = EventSource.TEST
    ): EngineResult {
        val cleanPhone = phone.trim()
        val normalizedPhone = normalizeIndianPhone(cleanPhone)
        require(normalizedPhone.length >= 7) { "The call number is not valid." }

        return database.withTransaction {
            val now = System.currentTimeMillis()
            val existing = database.customerDao().findByNormalizedPhone(normalizedPhone)
            val created = existing == null
            val customer = if (existing == null) {
                CustomerEntity(
                    id = UUID.randomUUID().toString(),
                    name = "Unknown caller",
                    phone = cleanPhone,
                    normalizedPhone = normalizedPhone,
                    source = "Missed call",
                    status = "New",
                    createdAt = now,
                    updatedAt = now,
                    lastContactAt = now
                ).also { database.customerDao().insert(it) }
            } else {
                existing.copy(
                    phone = cleanPhone,
                    updatedAt = now,
                    lastContactAt = now
                ).also { database.customerDao().update(it) }
            }

            database.activityEventDao().insert(
                ActivityEventEntity(
                    id = UUID.randomUUID().toString(),
                    customerId = customer.id,
                    type = "MISSED_CALL",
                    title = if (created) "Missed call created a new lead" else "Repeat missed call received",
                    details = if (source == EventSource.TEST) {
                        "Test event triggered manually. No real call log was read and no message was sent."
                    } else {
                        "Missed call event captured on this device."
                    },
                    source = source.value,
                    occurredAt = now
                )
            )

            val settings = database.automationSettingsDao().get()
                ?: AutomationSettingsEntity().also { database.automationSettingsDao().save(it) }
            val hasPending = database.followUpTaskDao().countPendingForCustomer(customer.id) > 0
            val decision = decisionEngine.decideAfterMissedCall(settings, hasPending)
            var taskId: String? = null

            if (decision.createFollowUp) {
                val id = UUID.randomUUID().toString()
                val dueAt = now + decision.delayMinutes * 60_000L
                database.followUpTaskDao().insert(
                    FollowUpTaskEntity(
                        id = id,
                        customerId = customer.id,
                        title = "Return missed call",
                        details = "Review this enquiry and contact the customer.",
                        dueAt = dueAt,
                        status = "PENDING",
                        createdAt = now
                    )
                )
                database.activityEventDao().insert(
                    ActivityEventEntity(
                        id = UUID.randomUUID().toString(),
                        customerId = customer.id,
                        type = "FOLLOW_UP_SCHEDULED",
                        title = "Follow-up scheduled",
                        details = "A reminder was scheduled for \${decision.delayMinutes} minutes later.",
                        source = "ENGINE",
                        occurredAt = now
                    )
                )
                taskId = id
            }

            EngineResult(customer.id, created, taskId)
        }
    }

    suspend fun completeFollowUp(taskId: String) {
        database.withTransaction {
            val task = database.followUpTaskDao().findById(taskId) ?: return@withTransaction
            if (task.status != "PENDING") return@withTransaction
            val now = System.currentTimeMillis()
            database.followUpTaskDao().update(
                task.copy(status = "COMPLETED", completedAt = now)
            )
            database.activityEventDao().insert(
                ActivityEventEntity(
                    id = UUID.randomUUID().toString(),
                    customerId = task.customerId,
                    type = "FOLLOW_UP_COMPLETED",
                    title = "Follow-up marked complete",
                    details = task.title,
                    source = EventSource.APP.value,
                    occurredAt = now
                )
            )
        }
    }

    suspend fun updateCustomerStatus(customerId: String, status: String) {
        val allowed = setOf("New", "Interested", "Follow-up", "Booked", "Converted", "Lost")
        require(status in allowed) { "Unsupported lead status." }

        database.withTransaction {
            val customer = database.customerDao().findById(customerId)
                ?: error("Customer record was not found.")
            val now = System.currentTimeMillis()
            database.customerDao().update(customer.copy(status = status, updatedAt = now))
            database.activityEventDao().insert(
                ActivityEventEntity(
                    id = UUID.randomUUID().toString(),
                    customerId = customerId,
                    type = if (status == "Booked") "BOOKING_MARKED" else "STATUS_CHANGED",
                    title = "Lead status changed",
                    details = "Status updated to $status.",
                    source = EventSource.APP.value,
                    occurredAt = now
                )
            )
        }
    }

    private fun normalizeIndianPhone(phone: String): String {
        val digits = phone.filter(Char::isDigit)
        return when {
            digits.length == 10 -> "91$digits"
            digits.length == 11 && digits.startsWith("0") -> "91\${digits.drop(1)}"
            digits.length == 12 && digits.startsWith("91") -> digits
            else -> digits
        }
    }
}
