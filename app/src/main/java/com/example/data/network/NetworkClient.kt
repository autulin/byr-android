package com.example.data.network

import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.concurrent.TimeUnit

object NetworkClient {

    const val BYR_BASE_URL = "https://bbs.byr.cn/"
    const val BYR_MOBILE_BASE_URL = "https://m.byr.cn/"
    const val BYR_HOST = "bbs.byr.cn"
    const val DESKTOP_USER_AGENT =
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    private val GB18030_CHARSET: Charset = runCatching {
        Charset.forName("GB18030")
    }.getOrElse { Charset.forName("GBK") }

    private val META_CHARSET_REGEX = Regex(
        """charset\s*=\s*["']?([A-Za-z0-9_\-]+)""",
        RegexOption.IGNORE_CASE
    )

    fun createOkHttpClient(cookieJar: PersistentCookieJar): OkHttpClient {
        val headerInterceptor = Interceptor { chain ->
            val original = chain.request()
            val host = original.url.host.lowercase()
            val isByrDomain = host == "byr.cn" || host.endsWith(".byr.cn")
            val isJsonRequest = original.url.encodedPath.endsWith(".json")
            val req = original.newBuilder()
                .header("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
                .apply {
                    if (original.header("User-Agent") == null) {
                        header("User-Agent", DESKTOP_USER_AGENT)
                    }
                    if (original.header("Accept") == null) {
                        if (isJsonRequest) {
                            header("Accept", "application/json, text/javascript, */*; q=0.01")
                        } else {
                            header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                        }
                    }
                    if (original.header("Referer") == null && isByrDomain) {
                        header("Referer", BYR_BASE_URL)
                    }
                }
                .build()
            chain.proceed(req)
        }

        return OkHttpClient.Builder()
            .cookieJar(cookieJar)
            .addInterceptor(headerInterceptor)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    /**
     * Decodes BYR BBS (nForum) responses accurately whether the server returns UTF-8 or GBK/GB2312/GB18030.
     */
    fun readDecodedBody(response: Response): String {
        val bytes = response.body?.bytes() ?: return ""
        val contentType = response.header("Content-Type")
        return decodeBytes(bytes, contentType)
    }

    fun decodeBytes(bytes: ByteArray, contentType: String? = null): String {
        if (bytes.isEmpty()) return ""

        val headerCharset = contentType
            ?.let { META_CHARSET_REGEX.find(it)?.groupValues?.getOrNull(1) }
            ?.lowercase()

        when {
            headerCharset == null -> Unit
            headerCharset.contains("gb") -> return String(bytes, GB18030_CHARSET)
            headerCharset.contains("utf-8") || headerCharset.contains("utf8") -> {
                if (isValidUtf8(bytes)) return String(bytes, Charsets.UTF_8)
                return String(bytes, GB18030_CHARSET)
            }
        }

        val asciiHead = String(bytes, 0, minOf(bytes.size, 1024), Charsets.ISO_8859_1)
        val metaCharset = META_CHARSET_REGEX.find(asciiHead)?.groupValues?.getOrNull(1)?.lowercase()
        when {
            metaCharset == null -> Unit
            metaCharset.contains("gb") -> return String(bytes, GB18030_CHARSET)
            metaCharset.contains("utf-8") || metaCharset.contains("utf8") -> {
                if (isValidUtf8(bytes)) return String(bytes, Charsets.UTF_8)
            }
        }

        return if (isValidUtf8(bytes)) {
            String(bytes, Charsets.UTF_8)
        } else {
            String(bytes, GB18030_CHARSET)
        }
    }

    private fun isValidUtf8(bytes: ByteArray): Boolean {
        val decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        return runCatching {
            decoder.decode(ByteBuffer.wrap(bytes))
            true
        }.getOrDefault(false)
    }
}
