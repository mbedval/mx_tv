package com.bindsol.mxtv.data

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

class ChannelRepository(private val context: Context) {

    private val gson = Gson()
    var categories: List<Category> = ChannelsData.ALL_CATEGORIES
        private set

    var currentCategoryIndex: Int = 0
        private set

    var currentChannelIndex: Int = 0
        private set

    // Remembers last played channel index for each category
    private val categoryChannelMemory = mutableMapOf<Int, Int>()

    var onChannelsUpdated: (() -> Unit)? = null

    init {
        loadChannels()
        syncChannelsFromNetwork()
    }

    private fun loadChannels() {
        var loaded: List<Category>? = null

        // Clean up legacy unversioned cache from earlier app versions
        try {
            val legacyCache = File(context.filesDir, LEGACY_CACHE_FILE_NAME)
            if (legacyCache.exists()) {
                legacyCache.delete()
                Log.i(TAG, "Removed legacy unversioned channels cache")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error removing legacy channels cache", e)
        }

        // 1. Try reading from versioned local cache if >= bundled config version
        try {
            val cacheFile = File(context.filesDir, CACHE_FILE_NAME)
            if (cacheFile.exists() && cacheFile.length() > 0) {
                FileInputStream(cacheFile).use { fis ->
                    InputStreamReader(fis).use { reader ->
                        val config = gson.fromJson(reader, TelevisionConfig::class.java)
                        if (config != null &&
                            config.version >= BUNDLED_CONFIG_VERSION &&
                            config.categories.isNotEmpty()
                        ) {
                            val valid = config.categories.filter { it.channels.isNotEmpty() }
                            if (valid.size >= ChannelsData.ALL_CATEGORIES.size) {
                                loaded = valid
                                Log.i(TAG, "Loaded channels from versioned cache v${config.version} (${valid.size} categories)")
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error reading cached channels file", e)
        }

        // 2. Fall back to bundled assets channels.json
        if (loaded == null) {
            try {
                context.assets.open("channels.json").use { inputStream ->
                    InputStreamReader(inputStream).use { reader ->
                        val config = gson.fromJson(reader, TelevisionConfig::class.java)
                        if (config?.categories != null && config.categories.isNotEmpty()) {
                            val valid = config.categories.filter { it.channels.isNotEmpty() }
                            if (valid.size >= ChannelsData.ALL_CATEGORIES.size) {
                                loaded = valid
                                Log.i(TAG, "Loaded channels from assets (${valid.size} categories)")
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error reading channels.json from assets", e)
            }
        }

        // 3. Fall back to built-in ChannelsData
        categories = loaded ?: ChannelsData.ALL_CATEGORIES

        Log.i(TAG, "ChannelRepository initialized with ${categories.size} categories:")
        categories.forEachIndexed { i, cat ->
            Log.i(TAG, " - [$i] ${cat.name} (${cat.channels.size} channels)")
        }
    }

    private fun syncChannelsFromNetwork() {
        thread(isDaemon = true, name = "MXTV_ChannelSync") {
            val syncEndpoints = listOf(
                "http://192.168.1.14:3000/config/channels.json",
                "http://192.168.1.14:3000/channels.json"
            )

            for (endpoint in syncEndpoints) {
                try {
                    val url = URL(endpoint)
                    val conn = (url.openConnection() as HttpURLConnection).apply {
                        connectTimeout = 2500
                        readTimeout = 2500
                        requestMethod = "GET"
                        setRequestProperty("User-Agent", "MX-TV-AndroidTV")
                    }

                    if (conn.responseCode == HttpURLConnection.HTTP_OK) {
                        val jsonText = conn.inputStream.bufferedReader().use { it.readText() }
                        val config = gson.fromJson(jsonText, TelevisionConfig::class.java)
                        if (config != null &&
                            config.version >= BUNDLED_CONFIG_VERSION &&
                            config.categories.isNotEmpty()
                        ) {
                            val valid = config.categories.filter { it.channels.isNotEmpty() }
                            if (valid.size >= ChannelsData.ALL_CATEGORIES.size) {
                                val cacheFile = File(context.filesDir, CACHE_FILE_NAME)
                                FileOutputStream(cacheFile).use { fos ->
                                    fos.write(jsonText.toByteArray())
                                }

                                categories = valid
                                currentCategoryIndex = currentCategoryIndex.coerceIn(0, valid.lastIndex)
                                val currentChannels = valid[currentCategoryIndex].channels
                                currentChannelIndex = if (currentChannels.isEmpty()) {
                                    0
                                } else {
                                    currentChannelIndex.coerceIn(0, currentChannels.lastIndex)
                                }
                                Log.i(TAG, "Dynamic channel sync succeeded from $endpoint v${config.version} (${valid.size} categories)")
                                onChannelsUpdated?.invoke()
                                break
                            }
                        } else {
                            Log.i(TAG, "Ignored remote channel config from $endpoint (version=${config?.version ?: 0} < $BUNDLED_CONFIG_VERSION)")
                        }
                    }
                } catch (e: Exception) {
                    Log.d(TAG, "Channel sync check on $endpoint: ${e.message}")
                }
            }
        }
    }

    fun getCurrentCategory(): Category? {
        if (categories.isEmpty()) return null
        return categories.getOrNull(currentCategoryIndex)
    }

    fun getCurrentChannel(): Channel? {
        val cat = getCurrentCategory() ?: return null
        if (cat.channels.isEmpty()) return null
        val safeIndex = currentChannelIndex.coerceIn(0, cat.channels.size - 1)
        return cat.channels[safeIndex]
    }

    fun nextChannel(): Channel? {
        val cat = getCurrentCategory() ?: return null
        if (cat.channels.isEmpty()) return null
        currentChannelIndex = (currentChannelIndex + 1) % cat.channels.size
        categoryChannelMemory[currentCategoryIndex] = currentChannelIndex
        return cat.channels[currentChannelIndex]
    }

    fun previousChannel(): Channel? {
        val cat = getCurrentCategory() ?: return null
        if (cat.channels.isEmpty()) return null
        currentChannelIndex = if (currentChannelIndex - 1 < 0) {
            cat.channels.size - 1
        } else {
            currentChannelIndex - 1
        }
        categoryChannelMemory[currentCategoryIndex] = currentChannelIndex
        return cat.channels[currentChannelIndex]
    }

    fun nextCategory(): Pair<Category, Channel>? {
        if (categories.isEmpty()) return null
        currentCategoryIndex = (currentCategoryIndex + 1) % categories.size
        val cat = categories[currentCategoryIndex]
        val savedIndex = categoryChannelMemory[currentCategoryIndex] ?: 0
        currentChannelIndex = if (cat.channels.isEmpty()) 0 else savedIndex.coerceIn(0, cat.channels.size - 1)
        val ch = cat.channels.getOrNull(currentChannelIndex) ?: return null
        return Pair(cat, ch)
    }

    fun previousCategory(): Pair<Category, Channel>? {
        if (categories.isEmpty()) return null
        currentCategoryIndex = if (currentCategoryIndex - 1 < 0) {
            categories.size - 1
        } else {
            currentCategoryIndex - 1
        }
        val cat = categories[currentCategoryIndex]
        val savedIndex = categoryChannelMemory[currentCategoryIndex] ?: 0
        currentChannelIndex = if (cat.channels.isEmpty()) 0 else savedIndex.coerceIn(0, cat.channels.size - 1)
        val ch = cat.channels.getOrNull(currentChannelIndex) ?: return null
        return Pair(cat, ch)
    }

    fun setCategory(index: Int): Pair<Category, Channel>? {
        if (index !in categories.indices) return null
        currentCategoryIndex = index
        val cat = categories[currentCategoryIndex]
        val savedIndex = categoryChannelMemory[currentCategoryIndex] ?: 0
        currentChannelIndex = if (cat.channels.isEmpty()) 0 else savedIndex.coerceIn(0, cat.channels.size - 1)
        val ch = cat.channels.getOrNull(currentChannelIndex) ?: return null
        return Pair(cat, ch)
    }

    fun setChannel(index: Int): Channel? {
        val cat = getCurrentCategory() ?: return null
        if (index !in cat.channels.indices) return null
        currentChannelIndex = index
        categoryChannelMemory[currentCategoryIndex] = currentChannelIndex
        return cat.channels[currentChannelIndex]
    }

    /**
     * Returns the adjacent channel (1-based number, Channel) for [offset] without mutating state.
     */
    fun peekChannel(offset: Int): Pair<Int, Channel>? {
        val cat = getCurrentCategory() ?: return null
        if (cat.channels.isEmpty()) return null
        val targetIndex = if (offset > 0) {
            (currentChannelIndex + 1) % cat.channels.size
        } else {
            if (currentChannelIndex - 1 < 0) cat.channels.size - 1 else currentChannelIndex - 1
        }
        return Pair(targetIndex + 1, cat.channels[targetIndex])
    }

    /**
     * Returns the adjacent category (1-based number, Category) for [offset] without mutating state.
     */
    fun peekCategory(offset: Int): Pair<Int, Category>? {
        if (categories.isEmpty()) return null
        val targetIndex = if (offset > 0) {
            (currentCategoryIndex + 1) % categories.size
        } else {
            if (currentCategoryIndex - 1 < 0) categories.size - 1 else currentCategoryIndex - 1
        }
        return Pair(targetIndex + 1, categories[targetIndex])
    }

    companion object {
        private const val TAG = "ChannelRepository"
        private const val BUNDLED_CONFIG_VERSION = 2
        private const val LEGACY_CACHE_FILE_NAME = "channels_cache.json"
        private const val CACHE_FILE_NAME = "channels_cache_v2.json"
    }
}
