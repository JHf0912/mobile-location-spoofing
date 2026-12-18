package com.snake.mobilespoofing.core.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "chat_messages",
    foreignKeys = [
        ForeignKey(
            entity = ChatConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversation_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("conversation_id")],
)
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "conversation_id") val conversationId: Long,
    val role: String, // "USER" | "ASSISTANT"
    val content: String,
    val kind: String = "TEXT", // "TEXT" | "SCENARIO_DRAFT"
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "attachments_json") val attachmentsJson: String? = null,
)
