package com.snake.mobilespoofing.core.data

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow

@Singleton
class ScenarioRepository @Inject constructor(private val dao: ScenarioDao) {
    fun observeAll(): Flow<List<ScenarioEntity>> = dao.observeAll()

    suspend fun getById(id: Long): ScenarioEntity? = dao.getById(id)

    suspend fun add(entity: ScenarioEntity): Long = dao.insert(entity)

    suspend fun update(entity: ScenarioEntity) = dao.update(entity)

    suspend fun delete(id: Long) = dao.deleteById(id)

    suspend fun deleteAll() = dao.deleteAll()
}
