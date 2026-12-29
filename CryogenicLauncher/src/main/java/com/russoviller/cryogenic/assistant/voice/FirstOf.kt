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

package com.russoviller.cryogenic.assistant.voice

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Pede, e se em [hedgeMs] não veio nada pede de novo por outro caminho ([ask] recebe o número da tentativa): vale a que responder
 * primeiro, e a outra é cortada. Só falha quando todas as que saíram falharam.
 */
internal suspend fun <T> firstOf(hedgeMs: Long, attempts: Int = 2, ask: suspend (Int) -> T): T = coroutineScope {
    val answers = Channel<Result<T>>(Channel.UNLIMITED); val jobs = ArrayList<Job>()
    fun start() {
        val n = jobs.size
        jobs += launch { answers.trySend(try { Result.success(ask(n)) } catch (e: CancellationException) { throw e } catch (e: Throwable) { Result.failure(e) }) }
    }
    start()
    var failed = 0; var won: Result<T>? = null
    while (won == null) {
        val r = if (jobs.size < attempts) withTimeoutOrNull(hedgeMs) { answers.receive() } else answers.receive()
        when {
            r == null -> start()
            r.isSuccess || ++failed == jobs.size -> won = r
        }
    }
    jobs.forEach { it.cancel() }
    won.getOrThrow()
}
