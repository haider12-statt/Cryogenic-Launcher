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

package com.russoviller.cryogenic.game.launch

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.Process
import com.russoviller.cryogenic.ui.activities.SplashActivity
import com.russoviller.cryogenic.ui.activities.VMActivity
import com.russoviller.cryogenic.utils.logging.Logger

/**
 * O caminho de volta do jogo para o Launcher.
 *
 * O jogo roda em outro processo, que morre junto com ele. Antes, quem abria o Launcher era esse processo, já de saída: num celular que
 * descarta a abertura quando quem pediu morre, a pessoa caía na tela inicial do aparelho. Agora o Launcher já fica guardado embaixo da
 * tela do jogo desde o começo (sem ocupar memória: o Android só cria a tela quando ela aparece). Fechou o jogo, ou o jogo caiu, o
 * próprio Android mostra o que está embaixo, e é o Launcher quem encerra o processo que sobrou.
 */
object GameReturn {
    private const val TAG = "GameReturn"
    private const val EXTRA_AFTER_GAME = "CRYO_AFTER_GAME"
    /** o Launcher precisa estar de pé antes de o processo do jogo morrer */
    private const val SETTLE_MS = 700L

    fun launcherIntent(context: Context): Intent = Intent(context, SplashActivity::class.java).putExtra(EXTRA_AFTER_GAME, true)

    /** Abre a tela do jogo com o Launcher guardado embaixo dela. */
    fun openGame(context: Context, game: Intent) = context.startActivities(arrayOf(launcherIntent(context), game))

    /** O Launcher apareceu: se foi por causa do fim do jogo, encerra o processo que ele deixou. */
    fun onLauncherOpened(activity: Activity) {
        if (!activity.intent.getBooleanExtra(EXTRA_AFTER_GAME, false)) return
        val context = activity.applicationContext
        Thread({
            Thread.sleep(SETTLE_MS)
            runCatching {
                val manager = context.getSystemService(ActivityManager::class.java) ?: return@runCatching
                //a tela do jogo ainda está na frente: ele não acabou
                if (manager.appTasks.any { it.taskInfo?.topActivity?.className == VMActivity::class.java.name }) return@runCatching
                val left = manager.runningAppProcesses.orEmpty().filter { it.processName == "${context.packageName}:game" }
                left.forEach { Process.killProcess(it.pid) }
                Logger.info(TAG, "Back from the game, leftover processes ended: ${left.size}")
            }.onFailure { Logger.warning(TAG, "Could not end the game process", it) }
        }, "CryoGameReturn").start()
    }
}
