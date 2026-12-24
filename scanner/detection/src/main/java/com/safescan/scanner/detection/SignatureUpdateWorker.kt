package com.safescan.scanner.detection

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.safescan.core.database.dao.MalwareSignatureDao
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@HiltWorker
class SignatureUpdateWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted parameters: WorkerParameters,
    private val verifier: SignedFeedVerifier,
    private val parser: SignatureFeedParser,
    private val signatureDao: MalwareSignatureDao
) : CoroutineWorker(context, parameters) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        if (SignatureUpdateConfig.FEED_URL.isBlank() ||
            SignatureUpdateConfig.SIGNATURE_URL.isBlank() ||
            SignatureUpdateConfig.RSA_PUBLIC_KEY_X509_BASE64.isBlank()
        ) return@withContext Result.failure()

        try {
            val feed = downloadHttps(SignatureUpdateConfig.FEED_URL, SignatureUpdateConfig.MAX_FEED_BYTES)
            val detachedSignature = downloadHttps(
                SignatureUpdateConfig.SIGNATURE_URL,
                SignatureUpdateConfig.MAX_SIGNATURE_BYTES
            ).toString(Charsets.US_ASCII)

            if (!verifier.verify(feed, detachedSignature, SignatureUpdateConfig.RSA_PUBLIC_KEY_X509_BASE64)) {
                return@withContext Result.failure()
            }

            val now = System.currentTimeMillis()
            val lastUpdate = signatureDao.latestUpdateTime() ?: 0L
            if (now <= lastUpdate) return@withContext Result.success()

            val feedText = feed.toString(Charsets.UTF_8)
            val parsed = parser.parse(feedText, SignatureUpdateConfig.SOURCE_ID, now)
            if (parsed.isEmpty()) return@withContext Result.failure()

            // Parsing and signature verification complete before the transactional replacement.
            signatureDao.replaceSource(SignatureUpdateConfig.SOURCE_ID, parsed)
            Result.success()
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            Result.retry()
        }
    }

    private fun downloadHttps(rawUrl: String, maxBytes: Int): ByteArray {
        val url = URL(rawUrl)
        require(url.protocol.equals("https", ignoreCase = true)) { "Signature feeds must use HTTPS." }
        val connection = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = false
            requestMethod = "GET"
        }
        try {
            connection.connect()
            require(connection.responseCode == HttpURLConnection.HTTP_OK) { "Feed request failed." }
            val declaredLength = connection.contentLengthLong
            require(declaredLength <= maxBytes) { "Feed exceeds size limit." }
            val output = ByteArrayOutputStream()
            connection.inputStream.use { input ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    require(output.size() + read <= maxBytes) { "Feed exceeds size limit." }
                    output.write(buffer, 0, read)
                }
            }
            return output.toByteArray()
        } finally {
            connection.disconnect()
        }
    }
}
