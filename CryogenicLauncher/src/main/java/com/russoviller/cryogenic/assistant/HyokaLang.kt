/*
 * Cryogenic Launcher
 * Copyright (C) 2026 RussoViller
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, version 3 of the License.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 *
 * Additional terms under Section 7 of the License: see RVCLapk1.2.md, Section 3.
 */

package com.russoviller.cryogenic.assistant

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import java.util.Locale

/**
 * O idioma em que a Hyoka fala, escreve e entende: português, chinês ou inglês (que vale para todos os outros). O chinês é um só
 * por dentro: ela pensa e fala mandarim, e quem usa o tradicional lê o mesmo texto convertido (ver [ZhScript]).
 */
enum class Lang {
    PT, EN, ZH;

    fun <T> of(pt: T, en: T, zh: T): T = when (this) { PT -> pt; EN -> en; ZH -> zh }

    companion object {
        /** o idioma de agora, para as mensagens de quem não tem a tela à mão (provedores de IA, downloads...) */
        @Volatile var now = EN
        fun say(pt: String, en: String, zh: String): String = now.of(pt, en, zh)

        /** o idioma escolhido no Launcher; sem escolha, o do aparelho */
        private fun locale(context: Context): Locale =
            runCatching { AppCompatDelegate.getApplicationLocales()[0] }.getOrNull() ?: context.resources.configuration.locales[0]

        fun of(context: Context): Lang = when (locale(context).language.lowercase(Locale.ROOT)) { "pt" -> PT; "zh" -> ZH; else -> EN }.also { now = it }

        /** O contexto no idioma do Launcher (o do app inteiro pode estar no do aparelho). */
        fun localized(context: Context): Context =
            context.createConfigurationContext(android.content.res.Configuration(context.resources.configuration).apply { setLocale(locale(context)) })

        /** Chinês tradicional (Taiwan, Hong Kong, Macau)? */
        fun traditional(context: Context): Boolean = locale(context).let { l ->
            l.language == "zh" && (l.script == "Hant" || (l.script.isEmpty() && l.country in setOf("TW", "HK", "MO")))
        }
    }
}
