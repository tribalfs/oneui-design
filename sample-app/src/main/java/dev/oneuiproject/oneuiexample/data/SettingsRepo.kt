package dev.oneuiproject.oneuiexample.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.oneuiproject.oneuiexample.data.util.DarkMode
import dev.oneuiproject.oneuiexample.data.util.determineDarkMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class SettingsRepo @Inject constructor(@ApplicationContext appCtx: Context) {
    val dataStore = appCtx.sampleAppPreferences

    companion object {
        private const val PREF_AUTO_DARK_MODE = "darkModeAuto"
        private const val PREF_DARK_MODE = "darkMode"
        const val PREF_IS_DRAWER_MODE = "drawerMode"
        val darkModePrefKey = stringPreferencesKey(PREF_DARK_MODE)
        private val autoDarkModePrefKey = booleanPreferencesKey(PREF_AUTO_DARK_MODE)
        private val isDrawerModePrefKey = booleanPreferencesKey(PREF_IS_DRAWER_MODE)
    }

    fun getDarkModeFlow(): Flow<DarkMode> {
        return dataStore.data.map {
            determineDarkMode(
                it[darkModePrefKey] ?: "0",
                it[autoDarkModePrefKey] != false
            )
        }
    }


    fun isDrawerModeFlow(): Flow<Boolean> = dataStore.data.map { it[isDrawerModePrefKey] ?: true }

    suspend fun setDrawerMode(isDrawerMode: Boolean) {
        dataStore.edit {
            it[isDrawerModePrefKey] = isDrawerMode
        }

    }
}