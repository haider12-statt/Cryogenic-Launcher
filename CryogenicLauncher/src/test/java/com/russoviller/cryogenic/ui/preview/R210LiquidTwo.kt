/*
 * Cryogenic Launcher — GPL-3.0
 */
package com.russoviller.cryogenic.ui.preview

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.setting.AllSettings
import com.russoviller.cryogenic.ui.components.CryoTab
import com.russoviller.cryogenic.ui.components.CryoTabStrip
import com.russoviller.cryogenic.ui.components.CryoTheme
import com.russoviller.cryogenic.ui.screens.content.settings.CryoSettingsEntryCard
import com.russoviller.cryogenic.ui.screens.content.settings.layouts.CardPosition
import com.russoviller.cryogenic.ui.screens.content.settings.layouts.ListSettingsCard
import com.russoviller.cryogenic.ui.screens.content.settings.layouts.SettingsCardColumn
import com.russoviller.cryogenic.ui.screens.content.settings.layouts.SwitchSettingsCard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** As Configs no Liquid Glass 2.0 (fumê), sobre o pior fundo: branco puro e um wallpaper claro. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "pt-rBR-w820dp-h460dp-land-xhdpi", shadows = [ShadowMMKV::class], instrumentedPackages = ["com.tencent.mmkv"])
class R210LiquidTwo {
    @get:Rule val rule = createComposeRule()

    private fun page(name: String, white: Boolean): Bitmap {
        val wall = File("/tmp/wall_claro.jpg").takeIf { it.exists() && !white }?.let { BitmapFactory.decodeFile(it.path) }?.asImageBitmap()
        CryoTheme.spec = CryoTheme.spec.copy(iceSoft = Color(0xFFB6FF4A), ice = Color(0xFF9BFF2E), aurora = Color(0xFF7DFFC0), frost = Color(0xFFF1FFE0), deep = Color(0xFF10190A), navy = Color(0xFF22341A))
        AllSettings.cryoInterface2.save(true); AllSettings.launcherBackgroundOpacity.save(20)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Box(Modifier.fillMaxSize().background(Color.White)) {
                    if (wall != null) Image(wall, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        CryoTabStrip(listOf("Aparência" to R.drawable.ic_image_outlined, "Jogo" to R.drawable.ic_rocket_launch_filled, "Launcher" to R.drawable.ic_extension_outlined, "Gráficos" to R.drawable.ic_video_settings).mapIndexed { i, (l, ic) -> CryoTab({ Icon(painterResource(ic), null) }, l, i == 0, {}) })
                        SettingsCardColumn(Modifier.fillMaxWidth()) {
                            ListSettingsCard(items = listOf("Seguir o sistema"), currentId = "Seguir o sistema", defaultId = "Seguir o sistema", title = "Idioma", summary = "Idioma da interface do launcher. Por padrão, segue o idioma do sistema.", position = CardPosition.Top, getItemText = { it }, getItemId = { it })
                            SwitchSettingsCard(modifier = Modifier.fillMaxWidth(), position = CardPosition.Middle, checked = true, onCheckedChange = {}, title = "Modo Tela cheia", summary = "Coloque as páginas do launcher em tela cheia, ignorando áreas seguras como entalhes e furos na tela")
                            SwitchSettingsCard(modifier = Modifier.fillMaxWidth(), position = CardPosition.Bottom, unit = AllSettings.cryoLiquidSkipCutscene, title = "Pular cutscene", summary = "Liga o Liquid Glass na hora, sem a animação da estrela.")
                        }
                        CryoSettingsEntryCard(R.drawable.ic_settings_filled, "Discord", "Mostra no seu perfil do Discord quando você está no Launcher ou jogando, com versão e loader.", {})
                    }
                }
            }
        }
        repeat(12) { rule.mainClock.advanceTimeBy(64L); org.robolectric.shadows.ShadowLooper.idleMainLooper() }
        val shot = rule.onRoot().captureToImage().asAndroidBitmap()
        System.getProperty("cryo.previewDir")?.let { File(it).mkdirs(); File(it, name).outputStream().use { o -> shot.compress(Bitmap.CompressFormat.PNG, 100, o) } }
        AllSettings.cryoInterface2.save(false); AllSettings.launcherBackgroundOpacity.save(80)
        return shot
    }

    /** contraste do texto branco com o fundo mais claro da linha y (em dp), na faixa livre de texto */
    private fun contrast(b: Bitmap, x: Float, y: Float): Float { val l = Color(b.getPixel((x * 2).toInt(), (y * 2).toInt())).luminance(); return 1.05f / (l + 0.05f) }

    @Test fun smokedOnWhite() { val b = page("two_white.png", white = true); for (y in floatArrayOf(100f, 225f, 300f, 390f)) assertTrue("$y: ${contrast(b, 640f, y)}", contrast(b, 640f, y) > 4f) }
    @Test fun smokedOnWallpaper() { page("two_wall.png", white = false) }
    /** Sem OpenGL (como aqui), a abertura espera um pouco e troca a interface mesmo assim: ninguém fica preso numa tela preta. */
    @Test fun openingNeverGetsStuck() {
        AllSettings.cryoInterface2.save(false); AllSettings.cryoLiquidSkipCutscene.save(false); rule.mainClock.autoAdvance = false
        val face = com.russoviller.cryogenic.ui.components.CryoInterface2
        rule.setContent { MaterialTheme(colorScheme = darkColorScheme()) { com.russoviller.cryogenic.ui.components.Interface2Cutscene(Modifier.fillMaxSize()) } }
        face.toggle(); assertTrue(face.playing); assertFalse(AllSettings.cryoInterface2.getValue())
        repeat(100) { rule.mainClock.advanceTimeBy(50L); org.robolectric.shadows.ShadowLooper.idleMainLooper() }
        assertTrue(face.playing); assertFalse(face.covered); assertEquals(1f, face.time.floatValue, 0.1f); assertEquals(0f, face.audioScale.floatValue, 0.01f)
        repeat(120) { rule.mainClock.advanceTimeBy(50L); org.robolectric.shadows.ShadowLooper.idleMainLooper() }
        repeat(20) { Thread.sleep(50); org.robolectric.shadows.ShadowLooper.idleMainLooper() }
        assertFalse(face.playing); assertTrue(AllSettings.cryoInterface2.getValue()); assertEquals(1f, face.audioScale.floatValue, 0.01f); face.endMorph(); AllSettings.cryoInterface2.save(false)
    }
}
