package com.zivett.app.core.network

import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.serializer
import java.util.UUID

/// A description of one call: method, path relative to the API base, an
/// already-encoded body, and how the response bytes decode.
/// Endpoints are declared as static factories on the feature that owns
/// them (see `AuthEndpoints`, `CustomerEndpoints`), so call sites read as
/// `client.send(AuthEndpoints.login(...))`.
class ApiRequest<T>(
    val method: Method,
    /// Relative to the base URL, e.g. `api/auth/login`.
    val path: String,
    val query: List<Pair<String, String>> = emptyList(),
    val body: ByteArray? = null,
    /// `application/json` unless a multipart form set its own boundary.
    val contentType: String = "application/json",
    /// Whether the bearer token (if any) is attached. Public endpoints
    /// still *accept* one, but a stale token on a public call should
    /// never be the reason it fails.
    val authenticated: Boolean = true,
    /// A multipart body that streams its file parts (videos); `body` is
    /// null then and the client writes the form itself.
    val form: MultipartForm? = null,
    val decode: (ByteArray) -> T,
) {
    enum class Method { GET, POST, PUT, PATCH, DELETE }

    companion object {
        /// JSON-decoded response of type T.
        inline fun <reified T> json(
            method: Method,
            path: String,
            query: List<Pair<String, String>> = emptyList(),
            body: ByteArray? = null,
            contentType: String = "application/json",
            authenticated: Boolean = true,
        ): ApiRequest<T> = ApiRequest(method, path, query, body, contentType, authenticated) { bytes ->
            try {
                JsonCoding.json.decodeFromString<T>(bytes.decodeToString())
            } catch (error: Exception) {
                throw ApiError.Decoding(error.toString())
            }
        }

        /// JSON in, JSON out — the common case.
        inline fun <reified T, reified B> json(
            method: Method,
            path: String,
            body: B,
            authenticated: Boolean = true,
            query: List<Pair<String, String>> = emptyList(),
            coder: kotlinx.serialization.json.Json = JsonCoding.json,
        ): ApiRequest<T> = json(method, path, query, coder.encodeToString(serializer<B>(), body).encodeToByteArray(), "application/json", authenticated)

        inline fun <reified T> get(path: String, query: List<Pair<String, String>> = emptyList(), authenticated: Boolean = true): ApiRequest<T> =
            json(Method.GET, path, query, null, "application/json", authenticated)

        inline fun <reified T> post(path: String): ApiRequest<T> = json(Method.POST, path)
        inline fun <reified T, reified B> post(path: String, body: B, authenticated: Boolean = true): ApiRequest<T> = json(Method.POST, path, body, authenticated)
        inline fun <reified T, reified B> patch(path: String, body: B): ApiRequest<T> = json(Method.PATCH, path, body)
        inline fun <reified T> delete(path: String): ApiRequest<T> = json(Method.DELETE, path)
        inline fun <reified T, reified B> delete(path: String, body: B): ApiRequest<T> = json(Method.DELETE, path, body)

        /// Ad-hoc JSON bodies (mixed value types) built with `buildJsonObject`.
        inline fun <reified T> jsonElement(method: Method, path: String, body: JsonElement, authenticated: Boolean = true): ApiRequest<T> =
            json(method, path, emptyList(), JsonCoding.json.encodeToString(JsonElement.serializer(), body).encodeToByteArray(), "application/json", authenticated)

        /// For endpoints that return 204 / a body we don't care about.
        fun empty(method: Method, path: String, body: ByteArray? = null, contentType: String = "application/json", authenticated: Boolean = true): ApiRequest<Unit> =
            ApiRequest(method, path, emptyList(), body, contentType, authenticated) { }

        inline fun <reified B> empty(method: Method, path: String, body: B, authenticated: Boolean = true): ApiRequest<Unit> =
            empty(method, path, JsonCoding.json.encodeToString(serializer<B>(), body).encodeToByteArray(), "application/json", authenticated)

        /// File endpoints (credential downloads) want the raw bytes.
        fun bytes(path: String): ApiRequest<ByteArray> = ApiRequest(Method.GET, path) { it }

        /// Multipart upload decoding to T.
        inline fun <reified T> multipart(path: String, form: MultipartForm, authenticated: Boolean = true): ApiRequest<T> {
            val plain = json<T>(Method.POST, path, emptyList(), if (form.streams) null else form.body(), form.contentType, authenticated)
            return if (form.streams) ApiRequest(plain.method, plain.path, plain.query, null, plain.contentType, plain.authenticated, form, plain.decode) else plain
        }
    }
}

/// Minimal multipart/form-data builder for photo, video and document
/// uploads. File parts can be bytes or a FILE on disk: a file part is
/// streamed when the request goes out (`writeTo`), so a 50 MB video
/// never sits in memory.
class MultipartForm {
    val boundary = "zivett-${UUID.randomUUID()}"
    private val parts = mutableListOf<Part>()

    private sealed interface Part {
        val head: ByteArray
        class Bytes(override val head: ByteArray, val data: ByteArray) : Part
        class Disk(override val head: ByteArray, val file: java.io.File) : Part
    }

    val contentType: String get() = "multipart/form-data; boundary=$boundary"

    /// The field names in order: what tests assert against.
    val fieldNames: List<String> get() = names.toList()
    private val names = mutableListOf<String>()

    /// Whether any part streams from disk (the client then streams).
    val streams: Boolean get() = parts.any { it is Part.Disk }

    /// Parts plus the closing boundary, in memory: always a complete body.
    fun body(): ByteArray = java.io.ByteArrayOutputStream().also { writeTo(it) }.toByteArray()

    /// Every byte `writeTo` will write.
    fun contentLength(): Long = parts.sumOf { part ->
        part.head.size.toLong() + 2 + when (part) {
            is Part.Bytes -> part.data.size.toLong()
            is Part.Disk -> part.file.length()
        }
    } + closing.size

    fun writeTo(out: java.io.OutputStream) {
        for (part in parts) {
            out.write(part.head)
            when (part) {
                is Part.Bytes -> out.write(part.data)
                is Part.Disk -> part.file.inputStream().use { it.copyTo(out, 64 * 1024) }
            }
            out.write(CRLF)
        }
        out.write(closing)
    }

    private val closing: ByteArray get() = "--$boundary--\r\n".encodeToByteArray()

    fun addField(name: String, value: String) {
        names += name
        parts += Part.Bytes("--$boundary\r\nContent-Disposition: form-data; name=\"$name\"\r\n\r\n".encodeToByteArray(), value.encodeToByteArray())
    }

    fun addFile(name: String, filename: String, mimeType: String, data: ByteArray) {
        names += name
        parts += Part.Bytes(fileHead(name, filename, mimeType), data)
    }

    fun addFile(name: String, filename: String, mimeType: String, file: java.io.File) {
        names += name
        parts += Part.Disk(fileHead(name, filename, mimeType), file)
    }

    private fun fileHead(name: String, filename: String, mimeType: String) =
        "--$boundary\r\nContent-Disposition: form-data; name=\"$name\"; filename=\"$filename\"\r\nContent-Type: $mimeType\r\n\r\n".encodeToByteArray()

    private companion object { val CRLF = "\r\n".encodeToByteArray() }
}

@Suppress("unused")
private val unusedSerializerImport: KSerializer<String>? = null
