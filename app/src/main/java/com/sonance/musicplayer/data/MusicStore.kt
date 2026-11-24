package com.sonance.musicplayer.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch

/**
 * Stats Store: manages play counts, recent plays, and favorites.
 * Persists data inside SharedPreferences so counts are counted and retained
 * even when the app is swiped away from recents.
 */
class MusicStore(private val ctx: Context) {
    private val appContext = ctx.applicationContext
    private val sp: SharedPreferences by lazy { appContext.getSharedPreferences("music_store", Context.MODE_PRIVATE) }
    private val repoPlayCountPrefs: SharedPreferences by lazy { appContext.getSharedPreferences("sonance_play_counts", Context.MODE_PRIVATE) }
    private val repoLastPlayedPrefs: SharedPreferences by lazy { appContext.getSharedPreferences("sonance_last_played", Context.MODE_PRIVATE) }
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _recentFlow = MutableStateFlow<List<String>>(emptyList())
    val recentFlow: StateFlow<List<String>> = _recentFlow.asStateFlow()

    @Volatile
    private var versionChecked = false

    init {
        ioScope.launch {
            ensureVersionMigration()
            _recentFlow.value = readRecentFromPrefs()
        }
    }

    @Synchronized
    private fun ensureVersionMigration() {
        if (versionChecked) return
        versionChecked = true
        if (sp.getInt("ver", 0) < 2) {
            sp.edit()
                .remove("counts")
                .remove("lastId")
                .remove("lastAt")
                .putInt("ver", 2)
                .apply()
            repoPlayCountPrefs.edit().clear().apply()
        }
    }

    fun playCounts(): Map<String, Int> {
        ensureVersionMigration()
        val map = mutableMapOf<String, Int>()

        (sp.getString("counts", "") ?: "").split(",").forEach {
            val p = it.split(":")
            if (p.size == 2 && p[0].isNotBlank()) {
                val c = p[1].toIntOrNull() ?: 0
                if (c > 0) map[p[0]] = c
            }
        }

        repoPlayCountPrefs.all.forEach { (k, v) ->
            if (v is Int && v > 0) {
                val existing = map[k] ?: 0
                map[k] = maxOf(existing, v)
            }
        }

        return map
    }

    fun playCountsLong(): Map<Long, Int> =
        playCounts().mapNotNull { (k, v) -> k.toLongOrNull()?.let { it to v } }.toMap()

    fun getCount(id: String): Int = playCounts()[id] ?: 0
    fun getCount(id: Long): Int = getCount(id.toString())

    /**
     * +1 for one finished play. If the SAME song is reported again within 5 seconds it is a
     * duplicate event and is ignored, so one finished song can never be counted multiple times.
     */
    @Synchronized
    fun incrementPlay(id: String): Map<String, Int> {
        ensureVersionMigration()
        val now = System.currentTimeMillis()
        val m = playCounts().toMutableMap()
        val lastId = sp.getString("lastId", "") ?: ""
        val lastAt = sp.getLong("lastAt", 0L)
        if (lastId == id && (now - lastAt) < 5000L) {
            return m
        }
        val current = m[id] ?: 0
        val newCount = current + 1
        m[id] = newCount
        sp.edit()
            .putString("counts", m.entries.joinToString(",") { "${it.key}:${it.value}" })
            .putString("lastId", id)
            .putLong("lastAt", now)
            .apply()
        repoPlayCountPrefs.edit().putInt(id, newCount).apply()
        repoLastPlayedPrefs.edit().putLong(id, now).apply()
        return m
    }

    fun incrementPlay(id: Long): Map<String, Int> = incrementPlay(id.toString())

    private fun readRecentFromPrefs(): List<String> =
        (sp.getString("recent", "") ?: "").split(",").filter { it.isNotBlank() }

    fun recent(): List<String> =
        _recentFlow.value.ifEmpty { readRecentFromPrefs().also { _recentFlow.value = it } }

    fun recentLong(): List<Long> =
        recent().mapNotNull { it.toLongOrNull() }

    fun addRecent(id: String): List<String> {
        val current = _recentFlow.value.ifEmpty { readRecentFromPrefs() }
        val updated = (listOf(id) + current.filter { it != id }).take(100)
        _recentFlow.value = updated
        ioScope.launch {
            sp.edit().putString("recent", updated.joinToString(",")).apply()
            repoLastPlayedPrefs.edit().putLong(id, System.currentTimeMillis()).apply()
        }
        return updated
    }

    fun addRecent(id: Long): List<String> = addRecent(id.toString())

    fun favorites(): Set<String> =
        (sp.getString("favs", "") ?: "").split(",").filter { it.isNotBlank() }.toSet()

    fun favoritesLong(): Set<Long> =
        favorites().mapNotNull { it.toLongOrNull() }.toSet()

    fun toggleFavorite(id: String): Set<String> {
        val f = favorites().toMutableSet()
        if (!f.add(id)) f.remove(id)
        ioScope.launch {
            sp.edit().putString("favs", f.joinToString(",")).apply()
        }
        return f
    }

    fun toggleFavorite(id: Long): Set<String> = toggleFavorite(id.toString())

    /**
     * Emits now and whenever counts, recents, or favorites change.
     */
    fun changes(): Flow<Unit> = callbackFlow {
        val l = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> trySend(Unit) }
        sp.registerOnSharedPreferenceChangeListener(l)
        repoPlayCountPrefs.registerOnSharedPreferenceChangeListener(l)
        trySend(Unit)
        awaitClose {
            sp.unregisterOnSharedPreferenceChangeListener(l)
            repoPlayCountPrefs.unregisterOnSharedPreferenceChangeListener(l)
        }
    }
}

class PlayStatsTracker(private val store: MusicStore) {
    private var currentId: String? = null
    private var counted = false

    fun onTrackStarted(trackId: String) {
        currentId = trackId
        counted = false
        store.addRecent(trackId)
    }

    fun onTrackFinished(trackId: String? = null) {
        val targetId = trackId ?: currentId
        if (!counted && targetId != null) {
            store.incrementPlay(targetId)
            counted = true
        }
    }

    fun resetCountedForRepeat() {
        counted = false
    }
}
