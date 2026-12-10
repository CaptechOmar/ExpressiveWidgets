package com.captechomar.widgets.data

import org.json.JSONArray

/** The apps a folder widget shows, as package names in the order they were picked. */
data class FolderConfig(val apps: List<String> = emptyList()) {
    fun toJson(): String = JSONArray(apps).toString()

    companion object {
        fun fromJson(s: String?): FolderConfig {
            if (s == null) return FolderConfig()
            return try {
                val arr = JSONArray(s)
                FolderConfig((0 until arr.length()).map { arr.getString(it) }.distinct())
            } catch (_: Throwable) {
                FolderConfig()
            }
        }
    }
}
