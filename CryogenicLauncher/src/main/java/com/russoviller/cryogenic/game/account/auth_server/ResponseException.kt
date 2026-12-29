/*
 * Zalith Launcher 2
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.russoviller.cryogenic.game.account.auth_server

/**
 * O que o servidor de autenticação quis dizer ao recusar um pedido
 */
enum class AuthRejection {
    /** E-mail/nome ou senha errados */
    WRONG_CREDENTIALS,
    /** A senha está certa, mas a conta tem verificação em duas etapas */
    TWO_FACTOR,
    /** O código da verificação em duas etapas não foi aceito */
    WRONG_CODE,
    /** Conta suspensa no servidor */
    SUSPENDED,
    /** O token guardado venceu ou foi revogado */
    TOKEN,
    /** Tentativas demais em pouco tempo */
    TOO_MANY_REQUESTS,
    OTHER;

    companion object {
        fun of(statusCode: Int?, serverMessage: String?): AuthRejection {
            val message = serverMessage.orEmpty().lowercase()
            return when {
                statusCode == 429 -> TOO_MANY_REQUESTS
                "two factor" in message || "two-factor" in message -> TWO_FACTOR
                "suspended" in message || "banned" in message -> SUSPENDED
                message.startsWith("invalid credentials. invalid") -> WRONG_CREDENTIALS
                message.startsWith("token expired") || message.startsWith("invalid token") -> TOKEN
                else -> OTHER
            }
        }
    }
}

class ResponseException(
    val responseMessage: String,
    val statusCode: Int? = null,
    val rejection: AuthRejection = AuthRejection.OTHER,
    /** Endereço do servidor que recusou, para dar a dica certa de cada um */
    val serverUrl: String? = null
) : RuntimeException(
    responseMessage
) {
    val isElyBy: Boolean get() = serverUrl?.contains("ely.by", ignoreCase = true) == true

    /** O servidor recusou a credencial em si (a Mojang usa 403, o Ely.by usa 401) */
    val isCredentialRejected: Boolean
        get() = statusCode == 403 || (statusCode == 401 && rejection != AuthRejection.SUSPENDED)
}

/** A senha foi aceita e só falta o código da verificação em duas etapas */
fun Throwable?.needsTwoFactorCode(): Boolean =
    this is ResponseException && (rejection == AuthRejection.TWO_FACTOR || rejection == AuthRejection.WRONG_CODE)
