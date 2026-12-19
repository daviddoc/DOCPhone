package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.designsystem.InkFontOption
import com.example.designsystem.InkShapeStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.docPhoneDataStore: DataStore<Preferences> by preferencesDataStore(name = "docphone_prefs")

enum class ThemeMode(val label: String) {
    SYSTEM("Sistema"),
    LIGHT("Claro (Tinta sobre papel)"),
    DARK("Oscuro (Papel sobre tinta)")
}

enum class InCallExtraField(val label: String, val subtitle: String) {
    ORGANIZATION("Empresa / Centro", "Nombre de empresa, hospital o centro"),
    JOB_TITLE("Cargo / Puesto", "Puesto, especialidad o cargo"),
    CATEGORY("Categorías", "Etiquetas asignadas (Médicos, Familia…)"),
    NOTES("Notas", "Notas guardadas en la ficha del contacto"),
    EMAIL("Correo electrónico", "Dirección de correo principal"),
    ADDRESS("Dirección", "Dirección postal del contacto")
}

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val fontOption: InkFontOption = InkFontOption.PUBLIC_SANS,
    val shapeStyle: InkShapeStyle = InkShapeStyle.ROUNDED,
    val baseFontSizeSp: Float = 17f,
    val preferredSimId: String = SIM_ASK_OR_DEFAULT,
    val autoRejectBlocked: Boolean = true,
    val showInCallPhoto: Boolean = true,
    val inCallExtraFields: List<InCallExtraField> = listOf(
        InCallExtraField.ORGANIZATION,
        InCallExtraField.JOB_TITLE,
        InCallExtraField.CATEGORY
    )
) {
    companion object {
        const val SIM_ASK_OR_DEFAULT = "AUTO"
        const val SIM_ASK_ALWAYS = "ASK_ALWAYS"
        const val MAX_INCALL_EXTRA_FIELDS = 3
    }
}

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val FONT_ID = stringPreferencesKey("font_id")
        val SHAPE_STYLE = stringPreferencesKey("shape_style")
        val BASE_FONT_SIZE = floatPreferencesKey("base_font_size")
        val PREFERRED_SIM_ID = stringPreferencesKey("preferred_sim_id")
        val AUTO_REJECT_BLOCKED = booleanPreferencesKey("auto_reject_blocked")
        val SHOW_IN_CALL_PHOTO = booleanPreferencesKey("show_in_call_photo")
        val IN_CALL_EXTRA_FIELDS = stringPreferencesKey("in_call_extra_fields")
    }

    val preferencesFlow: Flow<UserPreferences> = context.docPhoneDataStore.data.map { prefs ->
        val savedFieldsRaw = prefs[Keys.IN_CALL_EXTRA_FIELDS]
        val parsedFields = if (savedFieldsRaw == null) {
            listOf(
                InCallExtraField.ORGANIZATION,
                InCallExtraField.JOB_TITLE,
                InCallExtraField.CATEGORY
            )
        } else if (savedFieldsRaw.isBlank()) {
            emptyList()
        } else {
            savedFieldsRaw.split(",")
                .mapNotNull { token -> runCatching { InCallExtraField.valueOf(token.trim()) }.getOrNull() }
                .distinct()
                .take(UserPreferences.MAX_INCALL_EXTRA_FIELDS)
        }

        UserPreferences(
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.SYSTEM,
            fontOption = InkFontOption.fromId(prefs[Keys.FONT_ID]),
            shapeStyle = prefs[Keys.SHAPE_STYLE]?.let { runCatching { InkShapeStyle.valueOf(it) }.getOrNull() }
                ?: InkShapeStyle.ROUNDED,
            baseFontSizeSp = prefs[Keys.BASE_FONT_SIZE] ?: 17f,
            preferredSimId = prefs[Keys.PREFERRED_SIM_ID] ?: UserPreferences.SIM_ASK_OR_DEFAULT,
            autoRejectBlocked = prefs[Keys.AUTO_REJECT_BLOCKED] ?: true,
            showInCallPhoto = prefs[Keys.SHOW_IN_CALL_PHOTO] ?: true,
            inCallExtraFields = parsedFields
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.docPhoneDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setFontOption(font: InkFontOption) {
        context.docPhoneDataStore.edit { it[Keys.FONT_ID] = font.id }
    }

    suspend fun setShapeStyle(style: InkShapeStyle) {
        context.docPhoneDataStore.edit { it[Keys.SHAPE_STYLE] = style.name }
    }

    suspend fun setBaseFontSize(sizeSp: Float) {
        context.docPhoneDataStore.edit { it[Keys.BASE_FONT_SIZE] = sizeSp.coerceIn(14f, 22f) }
    }

    suspend fun setPreferredSimId(simId: String) {
        context.docPhoneDataStore.edit { it[Keys.PREFERRED_SIM_ID] = simId }
    }

    suspend fun setAutoRejectBlocked(enabled: Boolean) {
        context.docPhoneDataStore.edit { it[Keys.AUTO_REJECT_BLOCKED] = enabled }
    }

    suspend fun setShowInCallPhoto(enabled: Boolean) {
        context.docPhoneDataStore.edit { it[Keys.SHOW_IN_CALL_PHOTO] = enabled }
    }

    suspend fun setInCallExtraFields(fields: List<InCallExtraField>) {
        val limited = fields.distinct().take(UserPreferences.MAX_INCALL_EXTRA_FIELDS)
        context.docPhoneDataStore.edit { it[Keys.IN_CALL_EXTRA_FIELDS] = limited.joinToString(",") { f -> f.name } }
    }
}
