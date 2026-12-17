package com.rustide.android.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Abstraksi backend kompilasi. Implementasi bawaan memakai Rust Playground; backend lain
 * (server build sendiri, Termux via RUN_COMMAND, dsb.) cukup mengimplementasikan interface ini.
 */
interface RustToolchain {
    suspend fun execute(request: BuildRequest): ToolOutput
    suspend fun clippy(request: BuildRequest): ToolOutput
    suspend fun format(code: String, edition: String): FormatOutput
}

class PlaygroundToolchain(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(70, TimeUnit.SECONDS)
        .callTimeout(80, TimeUnit.SECONDS)
        .build(),
    private val baseUrl: String = "https://play.rust-lang.org",
) : RustToolchain {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    override suspend fun execute(request: BuildRequest): ToolOutput = build("execute", request)

    override suspend fun clippy(request: BuildRequest): ToolOutput = build("clippy", request)

    override suspend fun format(code: String, edition: String): FormatOutput {
        val (status, body) = post("format", json.encodeToString(FormatRequest(code = code, edition = edition)))
        if (status !in 200..299) return FormatOutput(false, null, httpError(status, body))
        val res = json.decodeFromString<FormatResponse>(body)
        return if (res.success) {
            FormatOutput(true, res.code, "")
        } else {
            FormatOutput(false, null, res.stderr.ifBlank { res.exitDetail.ifBlank { "rustfmt gagal" } })
        }
    }

    private suspend fun build(endpoint: String, r: BuildRequest): ToolOutput {
        val payload = json.encodeToString(
            ExecuteRequest(
                channel = r.channel,
                mode = if (r.release) "release" else "debug",
                edition = r.edition,
                crateType = r.crateType,
                tests = r.tests,
                code = r.code,
                backtrace = false,
            ),
        )
        val (status, body) = post(endpoint, payload)
        if (status !in 200..299) return ToolOutput(false, "", httpError(status, body))
        val res = json.decodeFromString<ExecuteResponse>(body)
        return ToolOutput(res.success, res.stdout, res.stderr, res.exitDetail)
    }

    private suspend fun post(path: String, body: String): Pair<Int, String> = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("$baseUrl/$path")
            .header("User-Agent", "RustIDE-Android/1.0")
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(request).await().use { response ->
            response.code to response.body?.string().orEmpty()
        }
    }

    private fun httpError(status: Int, body: String): String {
        val message = runCatching { json.parseToJsonElement(body).jsonObject["error"]?.jsonPrimitive?.contentOrNull }.getOrNull()
        return "HTTP $status: ${message ?: body.take(500)}"
    }

    @Serializable
    private data class ExecuteRequest(
        val channel: String,
        val mode: String,
        val edition: String,
        val crateType: String,
        val tests: Boolean,
        val code: String,
        val backtrace: Boolean,
    )

    @Serializable
    private data class ExecuteResponse(
        val success: Boolean = false,
        val exitDetail: String = "",
        val stdout: String = "",
        val stderr: String = "",
    )

    @Serializable
    private data class FormatRequest(val code: String, val edition: String)

    @Serializable
    private data class FormatResponse(
        val success: Boolean = false,
        val exitDetail: String = "",
        val stdout: String = "",
        val stderr: String = "",
        val code: String = "",
    )
}

private suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
    cont.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            if (!cont.isCancelled) cont.resumeWithException(e)
        }

        override fun onResponse(call: Call, response: Response) {
            cont.resume(response)
        }
    })
}
