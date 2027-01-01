package com.safescan.scanner.detection

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.safescan.core.database.dao.ClassifiedSignatureDao
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

@HiltWorker
class ClassifiedSignatureUpdateWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted parameters: WorkerParameters,
    private val verifier: SignedFeedVerifier,
    private val parser: ClassifiedSignatureFeedParser,
    private val dao: ClassifiedSignatureDao
) : CoroutineWorker(context, parameters) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        try {
            setProgress(workDataOf(KEY_PHASE to "Downloading classified definitions"))
            val malicious = download(ClassifiedSignatureFeedConfig.MALICIOUS_URL, ClassifiedSignatureFeedConfig.MAX_FEED_BYTES)
            val maliciousSig = download(ClassifiedSignatureFeedConfig.MALICIOUS_SIGNATURE_URL, ClassifiedSignatureFeedConfig.MAX_SIGNATURE_BYTES)
                .toString(Charsets.US_ASCII)
            val benign = download(ClassifiedSignatureFeedConfig.BENIGN_URL, ClassifiedSignatureFeedConfig.MAX_FEED_BYTES)
            val benignSig = download(ClassifiedSignatureFeedConfig.BENIGN_SIGNATURE_URL, ClassifiedSignatureFeedConfig.MAX_SIGNATURE_BYTES)
                .toString(Charsets.US_ASCII)
            currentCoroutineContext().ensureActive()

            setProgress(workDataOf(KEY_PHASE to "Verifying both release signatures"))
            val publicKey = SignatureUpdateConfig.RSA_PUBLIC_KEY_X509_BASE64
            require(verifier.verify(malicious, maliciousSig, publicKey)) {
                "Malicious research definitions failed signature verification."
            }
            require(verifier.verify(benign, benignSig, publicKey)) {
                "Benign research definitions failed signature verification."
            }

            val maliciousText = malicious.toString(Charsets.UTF_8)
            val benignText = benign.toString(Charsets.UTF_8)
            val maliciousMetadata = ClassifiedFeedMetadata.parse(maliciousText)
            val benignMetadata = ClassifiedFeedMetadata.parse(benignText)
            require(maliciousMetadata == benignMetadata) {
                "Malicious and benign feeds do not belong to the same release."
            }
            val now = System.currentTimeMillis()
            require(maliciousMetadata.expiresAtEpochMillis > now) { "Classified research definitions have expired." }
            require(maliciousMetadata.generatedAtEpochMillis <= now + 24L * 60 * 60 * 1000) {
                "Classified research definitions are dated too far in the future."
            }
            require(now - maliciousMetadata.generatedAtEpochMillis <= ClassifiedSignatureFeedConfig.MAX_AGE_MILLIS) {
                "Classified research definitions are too old."
            }
            val installedGeneratedAt = dao.latestGeneratedAt() ?: 0L
            require(maliciousMetadata.generatedAtEpochMillis >= installedGeneratedAt) {
                "Classified research release generation time moved backwards."
            }

            setProgress(workDataOf(KEY_PHASE to "Validating malicious and benign records"))
            val maliciousRecords = parser.parse(
                maliciousText, ClassifiedSignatureFeedConfig.MALICIOUS_SOURCE, "MALICIOUS",
                maliciousMetadata.generatedAtEpochMillis
            )
            val benignRecords = parser.parse(
                benignText, ClassifiedSignatureFeedConfig.BENIGN_SOURCE, "BENIGN",
                benignMetadata.generatedAtEpochMillis
            )
            val maliciousHashes = maliciousRecords.asSequence().map { it.sha256 }.toHashSet()
            require(benignRecords.none { it.sha256 in maliciousHashes }) {
                "Conflicting malicious and benign hashes were found; snapshot rejected."
            }

            setProgress(workDataOf(KEY_PHASE to "Installing both verified classifications"))
            currentCoroutineContext().ensureActive()
            val installed = dao.replaceSnapshot(maliciousRecords + benignRecords)
            check(installed == maliciousRecords.size + benignRecords.size)
            Result.success(
                workDataOf(
                    KEY_STATUS to "UPDATED",
                    KEY_MALICIOUS_COUNT to maliciousRecords.size,
                    KEY_BENIGN_COUNT to benignRecords.size,
                    KEY_VERSION to maliciousMetadata.version
                )
            )
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: IllegalArgumentException) {
            Result.failure(workDataOf(KEY_STATUS to "FAILED", KEY_MESSAGE to (error.message ?: "Invalid classified feed.")))
        } catch (error: Exception) {
            if (runAttemptCount < 4) Result.retry()
            else Result.failure(workDataOf(KEY_STATUS to "FAILED", KEY_MESSAGE to (error.message ?: "Classified feed update failed.")))
        }
    }

    private suspend fun download(rawUrl: String, maxBytes: Int): ByteArray {
        require(rawUrl.startsWith("https://")) { "Classified feeds must use HTTPS." }
        val connection = (URL(rawUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 45_000
            instanceFollowRedirects = true
            requestMethod = "GET"
        }
        try {
            connection.connect()
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                throw java.io.IOException("Classified feed returned HTTP ${connection.responseCode}.")
            }
            require(connection.contentLengthLong <= maxBytes.toLong() || connection.contentLengthLong < 0) {
                "Classified feed exceeds the download limit."
            }
            val output = ByteArrayOutputStream()
            connection.inputStream.use { input ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    require(output.size().toLong() + count <= maxBytes) { "Classified feed exceeds the download limit." }
                    output.write(buffer, 0, count)
                }
            }
            require(output.size() > 0) { "Classified feed is empty." }
            return output.toByteArray()
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val KEY_PHASE = "classified_update_phase"
        const val KEY_STATUS = "classified_update_status"
        const val KEY_MESSAGE = "classified_update_message"
        const val KEY_VERSION = "classified_update_version"
        const val KEY_MALICIOUS_COUNT = "classified_malicious_count"
        const val KEY_BENIGN_COUNT = "classified_benign_count"
    }
}
