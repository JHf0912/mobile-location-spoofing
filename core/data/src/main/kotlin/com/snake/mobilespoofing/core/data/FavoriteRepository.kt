package com.snake.mobilespoofing.core.data

import com.snake.mobilespoofing.core.model.CoordType
import com.snake.mobilespoofing.core.model.FavoriteItem
import com.snake.mobilespoofing.core.model.GeoPoint
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class FavoriteRepository @Inject constructor(private val dao: FavoriteDao) {

    fun observeAll(): Flow<List<FavoriteItem>> =
        dao.observeAll().map { rows ->
            rows.map { row ->
                FavoriteItem(
                    id = row.id,
                    name = row.name,
                    point = GeoPoint(
                        latitude = row.latitude,
                        longitude = row.longitude,
                        coordType = parseCoordType(row.coordType),
                    ),
                    groupName = row.groupName,
                )
            }
        }

    suspend fun save(name: String, point: GeoPoint, groupName: String = "") {
        dao.insert(
            FavoriteLocationEntity(
                name = name,
                latitude = point.latitude,
                longitude = point.longitude,
                coordType = point.coordType.name,
                groupName = groupName,
            ),
        )
    }

    suspend fun setGroup(id: Long, groupName: String) {
        dao.setGroup(id, groupName)
    }

    suspend fun delete(id: Long) {
        dao.deleteById(id)
    }
}

/**
 * Deliberately forgiving about the *value*, but not about the datum.
 *
 * `CoordType.valueOf` throws on an unrecognised string, and this runs inside a `Flow.map` — so a
 * single corrupt row would terminate the favorites stream permanently and silently, leaving the
 * UI stuck on stale data with no error surfaced anywhere. The database's canonical datum is WGS84
 * (see [save]), so an unknown string is treated as WGS84; the old GCJ02 fallback shifted the
 * position by hundreds of metres when the row was injected.
 */
internal fun parseCoordType(raw: String?): CoordType =
    CoordType.entries.firstOrNull { it.name == raw } ?: CoordType.WGS84
