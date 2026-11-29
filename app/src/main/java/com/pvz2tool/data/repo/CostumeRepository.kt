package com.pvz2tool.data.repo

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.pvz2tool.data.entity.PlantColor
import com.pvz2tool.domain.CostumePlant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private val Context.costumeDataStore by preferencesDataStore(name = "pvz2tool_costumes")

/** 转基因装扮目录（打包在 assets）与「已拥有」状态（DataStore）。 */
class CostumeRepository(private val context: Context) {

    private object Keys {
        val OWNED = stringSetPreferencesKey("owned_costumes")
    }

    private val json = Json { ignoreUnknownKeys = true }

    /** 已拥有装扮的 id 集合。 */
    val ownedIds: Flow<Set<String>> = context.costumeDataStore.data.map { prefs ->
        prefs[Keys.OWNED] ?: emptySet()
    }

    suspend fun toggleOwned(id: String) {
        context.costumeDataStore.edit { prefs ->
            val current = prefs[Keys.OWNED] ?: emptySet()
            prefs[Keys.OWNED] = if (id in current) current - id else current + id
        }
    }

    /** 导入覆盖模式：整体替换为备份里的集合。 */
    suspend fun replaceOwned(ids: Set<String>) {
        context.costumeDataStore.edit { prefs -> prefs[Keys.OWNED] = ids }
    }

    /** 导入合并模式：与现有集合取并集。 */
    suspend fun addOwned(ids: Set<String>) {
        context.costumeDataStore.edit { prefs ->
            prefs[Keys.OWNED] = (prefs[Keys.OWNED] ?: emptySet()) + ids
        }
    }

    suspend fun loadCatalog(): List<CostumePlant> = withContext(Dispatchers.IO) {
        val text = context.assets.open("preload_costumes.json")
            .bufferedReader()
            .use { it.readText() }
        json.decodeFromString<List<CostumeEntryDto>>(text).mapNotNull { dto ->
            val color = runCatching { PlantColor.valueOf(dto.color) }.getOrNull()
                ?: return@mapNotNull null
            CostumePlant(plant = dto.plant, color = color, costumes = dto.costumes)
        }
    }

    @Serializable
    private data class CostumeEntryDto(
        val plant: String,
        val color: String,
        val costumes: List<String>
    )
}
