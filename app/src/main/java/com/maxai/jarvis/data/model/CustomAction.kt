package com.maxai.jarvis.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "custom_actions")
data class CustomAction(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val command: String,
    val type: ActionType,
    val steps: List<CustomStep>? = null,
    val instruction: String? = null,
    val timestamp: Long = System.currentTimeMillis()
)

enum class ActionType {
    RECORDED, TEXT_INSTRUCTION
}

data class CustomStep(
    val packageName: String?,
    val className: String?,
    val resourceId: String?,
    val text: String?,
    val contentDescription: String?,
    val x: Int,
    val y: Int,
    val actionType: String = "CLICK",
    val typeText: String? = null
)
