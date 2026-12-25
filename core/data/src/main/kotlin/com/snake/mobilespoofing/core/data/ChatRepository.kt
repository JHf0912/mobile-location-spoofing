package com.snake.mobilespoofing.core.data

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

@Singleton
class ChatRepository @Inject constructor(private val dao: ChatDao) {
    fun observeConversations(): Flow<List<ChatConversationEntity>> = dao.observeConversations()

    suspend fun getConversation(id: Long): ChatConversationEntity? = dao.getConversation(id)

    suspend fun insertConversation(c: ChatConversationEntity): Long = dao.insertConversation(c)

    suspend fun renameConversation(id: Long, title: String, updatedAt: Long) =
        dao.renameConversation(id, title, updatedAt)

    suspend fun touchConversation(id: Long, updatedAt: Long) = dao.touchConversation(id, updatedAt)

    suspend fun deleteConversation(id: Long) = dao.deleteConversation(id)

    fun observeMessages(conversationId: Long): Flow<List<ChatMessageEntity>> =
        dao.observeMessages(conversationId)

    suspend fun insertMessage(m: ChatMessageEntity): Long = dao.insertMessage(m)

    suspend fun deleteMessages(conversationId: Long) = dao.deleteMessages(conversationId)

    suspend fun deleteAllChats() = dao.deleteAllChats()
}
