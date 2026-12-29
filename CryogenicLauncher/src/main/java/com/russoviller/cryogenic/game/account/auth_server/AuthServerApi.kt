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

import android.content.Context
import com.google.gson.Gson
import com.russoviller.cryogenic.BuildKeys
import com.russoviller.cryogenic.R
import com.russoviller.cryogenic.game.account.Account
import com.russoviller.cryogenic.game.account.auth_server.models.AuthRequest
import com.russoviller.cryogenic.game.account.auth_server.models.AuthResult
import com.russoviller.cryogenic.game.account.auth_server.models.Refresh
import com.russoviller.cryogenic.path.AUTH_CLIENT
import com.russoviller.cryogenic.utils.logging.Logger
import com.russoviller.cryogenic.utils.network.safeBodyAsJson
import com.russoviller.cryogenic.utils.network.safeBodyAsText
import com.russoviller.cryogenic.utils.string.decodeUnicode
import com.russoviller.cryogenic.utils.string.toUuidStr
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException
import java.util.Objects

private const val TAG = "AuthServerApi"

/** Respostas de validate/refresh que significam "este token não vale mais" */
internal val REJECTED_TOKEN_STATUS = setOf(400, 401, 403)

class AuthServerApi(private var baseUrl: String) {
    fun formatUrl(baseUrl: String): String {
        var url = baseUrl
        if (baseUrl.endsWith("/")) {
            url = baseUrl.dropLast(1)
        }
        return url
    }

    init {
        baseUrl = formatUrl(baseUrl)
    }

    @Throws(IOException::class)
    suspend fun authenticate(
        context: Context,
        userName: String,
        password: String,
        twoFactorCode: String? = null
    ): AuthResult {
        requireBaseUrl(context)

        val code = twoFactorCode?.filter { it.isDigit() }?.takeIf { it.isNotEmpty() }

        val authRequest = AuthRequest(
            username = userName,
            //Verificação em duas etapas do Ely.by: o código vai junto da senha, "senha:código"
            password = if (code != null) "$password:$code" else password,
            agent = AuthRequest.Agent(
                name = "Minecraft",
                version = 1
            ),
            requestUser = true,
            clientToken = BuildKeys.LAUNCHER_NAME.toUuidStr().replace("-", "")
        )

        return try {
            requestAuth(Gson().toJson(authRequest), "/authserver/authenticate")
        } catch (e: ResponseException) {
            //O código só é pedido depois que o servidor aceita a senha; se ele recusar agora, o errado é o código
            if (code != null && e.rejection == AuthRejection.WRONG_CREDENTIALS) {
                throw ResponseException(e.responseMessage, e.statusCode, AuthRejection.WRONG_CODE, baseUrl)
            }
            throw e
        }
    }

    @Throws(IOException::class)
    suspend fun login(
        context: Context,
        userName: String,
        password: String,
        twoFactorCode: String? = null,
        onSuccess: suspend (AuthResult) -> Unit = {},
        onFailed: suspend (th: Throwable) -> Unit = {}
    ) {
        try {
            onSuccess(authenticate(context, userName, password, twoFactorCode))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            //Login cancelado pela pessoa não é erro
            currentCoroutineContext().ensureActive()
            onFailed(e)
        }
    }

    @Throws(IOException::class)
    suspend fun refreshToken(context: Context, account: Account, select: Boolean): AuthResult {
        requireBaseUrl(context)

        val refresh = Refresh(
            clientToken = account.clientToken,
            accessToken = account.accessToken
        )

        if (select) {
            refresh.selectedProfile = Refresh.SelectedProfile(
                name = account.username,
                id = account.profileId
            )
        }

        return requestAuth(Gson().toJson(refresh), "/authserver/refresh")
    }

    @Throws(IOException::class)
    suspend fun refresh(
        context: Context,
        account: Account,
        select: Boolean,
        onSuccess: suspend (AuthResult) -> Unit = {},
        onFailed: suspend (th: Throwable) -> Unit = {}
    ) {
        try {
            onSuccess(refreshToken(context, account, select))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onFailed(e)
        }
    }

    /**
     * 校验缓存的 accessToken 是否仍被服务端接受
     * @returm false 表示服务端已拒绝该凭据
     */
    @Throws(IOException::class)
    suspend fun validate(context: Context, account: Account): Boolean {
        requireBaseUrl(context)

        return withContext(Dispatchers.IO) {
            try {
                val response = AUTH_CLIENT.post("$baseUrl/authserver/validate") {
                    contentType(ContentType.Application.Json)
                    setBody(
                        Gson().toJson(
                            Refresh(
                                clientToken = account.clientToken,
                                accessToken = account.accessToken
                            )
                        )
                    )
                }
                response.status.isSuccess()
            } catch (e: ClientRequestException) {
                //Token recusado: 403 na maioria dos servidores, 401 no Ely.by, 400 quando está malformado
                if (e.response.status.value in REJECTED_TOKEN_STATUS) false
                else throw e.response.toResponseException()
            }
        }
    }

    private fun requireBaseUrl(context: Context) {
        if (Objects.isNull(baseUrl)) {
            throw ResponseException(context.getString(R.string.account_other_login_baseurl_not_set))
        }
    }

    private suspend fun requestAuth(data: String, url: String): AuthResult = withContext(Dispatchers.IO) {
        try {
            val response = AUTH_CLIENT.post(baseUrl + url) {
                contentType(ContentType.Application.Json)
                setBody(data)
            }
            if (response.status.isSuccess()) response.safeBodyAsJson()
            else throw response.toResponseException()
        } catch (e: ClientRequestException) {
            throw e.response.toResponseException()
        }
    }

    private suspend fun HttpResponse.toResponseException(): ResponseException {
        val message = parseError(this)
        return ResponseException(
            responseMessage = "(${status.value}) $message",
            statusCode = status.value,
            rejection = AuthRejection.of(status.value, message),
            serverUrl = baseUrl
        )
    }

    private suspend fun parseError(response: HttpResponse): String {
        return try {
            val json = response.safeBodyAsJson<JsonObject>()
            var message = when {
                "errorMessage" in json -> json["errorMessage"]?.jsonPrimitive?.content ?: "Unknown error"
                "message" in json -> json["message"]?.jsonPrimitive?.content ?: "Unknown error"
                else -> "Unknown error"
            }
            if (message.contains("\\u")) {
                message = decodeUnicode(message.replace("\\\\u", "\\u"))
            }
            message
        } catch (e: Exception) {
            Logger.error(TAG, "Failed to parse error", e)
            "Unknown error"
        }
    }
}

suspend fun getAuthServeInfo(url: String): String? = withContext(Dispatchers.IO) {
    val response = AUTH_CLIENT.get(url)
    if (response.status == HttpStatusCode.OK) {
        response.safeBodyAsText()
    } else {
        null
    }
}
