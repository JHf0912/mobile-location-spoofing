package com.snake.mobilespoofing.core.data

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

@Singleton
class RunRecordRepository @Inject constructor(private val dao: RunRecordDao) {
    fun observeAll(): Flow<List<RunRecordEntity>> = dao.observeAll()

    suspend fun getById(id: Long): RunRecordEntity? = dao.getById(id)

    suspend fun add(entity: RunRecordEntity): Long = dao.insert(entity)

    suspend fun delete(id: Long) = dao.deleteById(id)

    suspend fun clearAll() = dao.clearAll()
}
