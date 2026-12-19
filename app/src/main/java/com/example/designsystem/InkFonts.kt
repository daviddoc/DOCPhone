package com.example.designsystem

import androidx.annotation.FontRes
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import com.example.R

enum class InkFontOption(
    val id: String,
    val displayName: String,
    val category: String,
    @FontRes val fontRes: Int
) {
    PUBLIC_SANS("publicsans", "Public Sans", "Sans moderna", R.font.publicsans),
    SPACE_GROTESK("spacegrotesk", "Space Grotesk", "Sans geométrica", R.font.spacegrotesk),
    MANROPE("manropemedium", "Manrope", "Sans equilibrada", R.font.manropemedium),
    ZALANDO_SANS("zalandosansexpandedregular", "Zalando Expanded", "Sans ancha", R.font.zalandosansexpandedregular),
    PLUS_JAKARTA_ITALIC("plusjakartasansaitalic", "Plus Jakarta Italic", "Sans cursiva", R.font.plusjakartasansaitalic),
    MERRIWEATHER("merriweather", "Merriweather", "Editorial serif", R.font.merriweather),
    VOLLKORN("vollkorn", "Vollkorn", "Editorial serif", R.font.vollkorn),
    IOSEVKA("iosevka", "Iosevka", "Monoespaciada", R.font.iosevka),
    DEJAVU_MONO("dejavusansmono", "DejaVu Mono", "Monoespaciada", R.font.dejavusansmono),
    SHORT_STACK("shortstack", "Short Stack", "Manuscrita", R.font.shortstack),
    HOOG("hoog", "Hoog", "Carácter", R.font.hoog);

    fun toFontFamily(): FontFamily = FontFamily(Font(fontRes))

    companion object {
        fun fromId(id: String?): InkFontOption =
            entries.firstOrNull { it.id == id } ?: PUBLIC_SANS
    }
}
