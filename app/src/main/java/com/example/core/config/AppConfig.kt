package com.example.core.config

import com.example.BuildConfig

enum class ConfigIssue {
    NONE,
    MISSING,
    PLACEHOLDER,
    INVALID_URL
}

data class SupabaseConfig(
    val url: String,
    val anonKey: String
)

sealed interface ConfigState {
    data class Ready(val config: SupabaseConfig) : ConfigState
    data class SetupRequired(
        val urlIssue: ConfigIssue,
        val anonKeyIssue: ConfigIssue
    ) : ConfigState
}

object AppConfig {
    fun resolve(
        rawUrl: String = BuildConfig.SUPABASE_URL,
        rawAnonKey: String = BuildConfig.SUPABASE_ANON_KEY
    ): ConfigState {
        val url = rawUrl.trim().trimEnd('/')
        val key = rawAnonKey.trim()

        val urlIssue = validateUrl(url)
        val keyIssue = validateAnonKey(key)

        return if (urlIssue == ConfigIssue.NONE && keyIssue == ConfigIssue.NONE) {
            ConfigState.Ready(SupabaseConfig(url = url, anonKey = key))
        } else {
            ConfigState.SetupRequired(urlIssue = urlIssue, anonKeyIssue = keyIssue)
        }
    }

    private fun validateUrl(url: String): ConfigIssue {
        if (url.isEmpty()) return ConfigIssue.MISSING
        if (url.contains("YOUR_PROJECT_REF", ignoreCase = true) ||
            url.contains("PLACEHOLDER", ignoreCase = true) ||
            url.contains("example.com", ignoreCase = true)
        ) {
            return ConfigIssue.PLACEHOLDER
        }
        val lower = url.lowercase()
        if (!lower.startsWith("https://") || url.length < 16) {
            return ConfigIssue.INVALID_URL
        }
        return ConfigIssue.NONE
    }

    private fun validateAnonKey(key: String): ConfigIssue {
        if (key.isEmpty()) return ConfigIssue.MISSING
        if (key.startsWith("sb_secret_", ignoreCase = true) ||
            key.contains("service_role", ignoreCase = true)
        ) {
            return ConfigIssue.PLACEHOLDER
        }
        if (key.contains("YOUR_SUPABASE", ignoreCase = true) ||
            key.contains("PLACEHOLDER", ignoreCase = true) ||
            key.length < 20
        ) {
            return ConfigIssue.PLACEHOLDER
        }
        return ConfigIssue.NONE
    }
}
