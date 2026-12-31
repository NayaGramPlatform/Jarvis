package org.nayagram.mirahai.browser

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Lightweight local SharedPreferences storage for browser bookmarks, history,
 * and search provider choice. Never stores passwords, cookies, or tokens.
 */
class BrowserStorage(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadBookmarks(): List<BrowserBookmark> {
        val raw = prefs.getString(KEY_BOOKMARKS, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val url = obj.optString("url").trim()
                    if (url.isNotEmpty()) {
                        add(BrowserBookmark(url, obj.optString("title").ifBlank { url }, obj.optLong("ts")))
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveBookmarks(items: List<BrowserBookmark>) {
        val arr = JSONArray()
        items.take(80).forEach { b ->
            arr.put(JSONObject().apply {
                put("url", b.url)
                put("title", b.title)
                put("ts", b.savedAtMs)
            })
        }
        prefs.edit().putString(KEY_BOOKMARKS, arr.toString()).apply()
    }

    fun loadHistory(): List<BrowserHistoryEntry> {
        val raw = prefs.getString(KEY_HISTORY, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val url = obj.optString("url").trim()
                    if (url.isNotEmpty()) {
                        add(BrowserHistoryEntry(url, obj.optString("title").ifBlank { url }, obj.optLong("ts")))
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveHistory(items: List<BrowserHistoryEntry>) {
        val arr = JSONArray()
        items.take(150).forEach { h ->
            arr.put(JSONObject().apply {
                put("url", h.url)
                put("title", h.title)
                put("ts", h.visitedAtMs)
            })
        }
        prefs.edit().putString(KEY_HISTORY, arr.toString()).apply()
    }

    fun loadSearchProvider(): SearchProvider {
        val name = prefs.getString(KEY_SEARCH_PROVIDER, SearchProvider.GOOGLE.name).orEmpty()
        return runCatching { SearchProvider.valueOf(name) }.getOrDefault(SearchProvider.GOOGLE)
    }

    fun saveSearchProvider(provider: SearchProvider) {
        prefs.edit().putString(KEY_SEARCH_PROVIDER, provider.name).apply()
    }

    fun clearHistory() {
        prefs.edit().remove(KEY_HISTORY).apply()
    }

    companion object {
        private const val PREFS_NAME = "mirah_ai_browser_prefs"
        private const val KEY_BOOKMARKS = "bookmarks_json"
        private const val KEY_HISTORY = "history_json"
        private const val KEY_SEARCH_PROVIDER = "search_provider"
    }
}
