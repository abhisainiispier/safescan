package com.safescan.scanner.detection

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.safescan.core.database.dao.MalwareSignatureDao
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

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
        ) return@withContext failedResult("Signed definition feed is not configured.")

        try {
            setProgress(workDataOf(PROGRESS_PHASE to "Downloading definition database"))
            val feed = downloadHttps(SignatureUpdateConfig.FEED_URL, SignatureUpdateConfig.MAX_FEED_BYTES)
            currentCoroutineContext().ensureActive()
            setProgress(workDataOf(PROGRESS_PHASE to "Downloading release signature"))
            val detachedSignature = downloadHttps(
                SignatureUpdateConfig.SIGNATURE_URL,
                SignatureUpdateConfig.MAX_SIGNATURE_BYTES
            ).toString(Charsets.US_ASCII).trim()

            setProgress(workDataOf(PROGRESS_PHASE to "Verifying digital signature"))
            currentCoroutineContext().ensureActive()
            if (!verifier.verify(feed, detachedSignature, SignatureUpdateConfig.RSA_PUBLIC_KEY_X509_BASE64)) {
                return@withContext failedResult("Downloaded definitions failed signature verification.")
            }

            setProgress(workDataOf(PROGRESS_PHASE to "Validating release metadata"))
            val now = System.currentTimeMillis()
            val feedText = feed.toString(Charsets.UTF_8)
            val metadata = SignedFeedMetadata.parse(feedText)
            val state = SignatureUpdateState(applicationContext)

            if (metadata.expiresAtEpochMillis <= now) {
                return@withContext failedResult("The signed definition release has expired.")
            }
            // Reject releases dated more than 24 hours ahead of the device clock.
            if (metadata.generatedAtEpochMillis > now + FUTURE_CLOCK_TOLERANCE_MS) {
                return@withContext failedResult("The signed definition release date is too far in the future.")
            }
            val installedCount = signatureDao.countForSource(SignatureUpdateConfig.SOURCE_ID)
            val invalidInstalledCount = signatureDao.countInvalidForSource(SignatureUpdateConfig.SOURCE_ID)
            val installedSourceValid = installedCount > 0 && invalidInstalledCount == 0
            val repairingSameVersion = metadata.version == state.lastVersion && !installedSourceValid
            when (
                SignatureReleasePolicy.evaluate(
                    candidateVersion = metadata.version,
                    candidateGeneratedAt = metadata.generatedAtEpochMillis,
                    installedVersion = state.lastVersion,
                    installedGeneratedAt = state.lastGeneratedAt,
                    installedSourceValid = installedSourceValid
                )
            ) {
                SignatureReleaseDecision.UP_TO_DATE ->
                    return@withContext Result.success(workDataOf(OUTPUT_STATUS to STATUS_UP_TO_DATE))
                SignatureReleaseDecision.REJECT_GENERATION_ROLLBACK ->
                    return@withContext failedResult("The newer feed version has an older generation timestamp. Update rejected.")
                SignatureReleaseDecision.ACCEPT -> Unit
            }

            setProgress(workDataOf(PROGRESS_PHASE to "Validating signature records"))
            val parsed = parser.parse(feedText, SignatureUpdateConfig.SOURCE_ID, metadata.generatedAtEpochMillis)
            if (parsed.isEmpty()) {
                return@withContext failedResult("The signed definition feed contains no valid signatures.")
            }

            setProgress(workDataOf(PROGRESS_PHASE to "Installing verified definitions"))
            currentCoroutineContext().ensureActive()
            val installedAfterReplacementCount = signatureDao.replaceSource(SignatureUpdateConfig.SOURCE_ID, parsed)
            check(installedAfterReplacementCount == parsed.size) {
                "Installed definition count did not match the verified feed; version was not advanced."
            }
            state.recordSuccess(
                metadata.version,
                metadata.generatedAtEpochMillis,
                now,
                allowSameVersionRepair = repairingSameVersion
            )
            setProgress(workDataOf(PROGRESS_PHASE to "Definitions installed"))
            Result.success(workDataOf(OUTPUT_STATUS to STATUS_UPDATED, OUTPUT_VERSION to metadata.version))
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: IllegalArgumentException) {
            // Invalid metadata, signatures, or feed records are permanent failures.
            failedResult(error.message ?: "The signed definition feed is invalid.")
        } catch (error: Exception) {
            // Bound transient retries so a broken endpoint or persistent storage issue
            // cannot leave the update permanently cycling in the background.
            if (SignatureUpdateRetryPolicy.shouldRetry(runAttemptCount)) {
                setProgress(
                    workDataOf(
                        PROGRESS_PHASE to "Temporary update error — retry scheduled",
                        OUTPUT_MESSAGE to (error.message ?: "Temporary network or storage error.")
                    )
                )
                Result.retry()
            } else {
                failedResult(
                    "Update stopped after $MAX_RUN_ATTEMPTS attempts: " +
                        (error.message ?: "temporary network or storage error.")
                )
            }
        }
    }

    private suspend fun downloadHttps(rawUrl: String, maxBytes: Int): ByteArray {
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
            val responseCode = connection.responseCode
            if (responseCode != HttpURLConnection.HTTP_OK) {
                if (SignatureUpdateHttpPolicy.shouldRetry(responseCode)) {
                    throw java.io.IOException("Temporary feed server response: $responseCode")
                }
                throw IllegalArgumentException("Feed request rejected with HTTP $responseCode.")
            }
            val declaredLength = connection.contentLengthLong
            SignatureDownloadPolicy.validateDeclaredLength(declaredLength, maxBytes.toLong())
            val output = ByteArrayOutputStream()
            connection.inputStream.use { input ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val read = input.read(buffer)
                    if (read < 0) break
                    SignatureDownloadPolicy.validateChunk(output.size().toLong(), read.toLong(), maxBytes.toLong())
                    output.write(buffer, 0, read)
                }
            }
            require(output.size() > 0) { "Feed is empty." }
            return output.toByteArray()
        } finally {
            connection.disconnect()
        }
    }

    private fun failedResult(message: String): Result = Result.failure(
        workDataOf(OUTPUT_STATUS to STATUS_FAILED, OUTPUT_MESSAGE to message)
    )

    private companion object {
        const val PROGRESS_PHASE = "signature_update_phase"
        const val OUTPUT_STATUS = "signature_update_status"
        const val OUTPUT_VERSION = "signature_update_version"
        const val OUTPUT_MESSAGE = "signature_update_message"
        const val STATUS_UPDATED = "UPDATED"
        const val STATUS_UP_TO_DATE = "UP_TO_DATE"
        const val STATUS_FAILED = "FAILED"
        const val MAX_RUN_ATTEMPTS = 5
        const val FUTURE_CLOCK_TOLERANCE_MS = 24 * 60 * 60 * 1000L
    }
}
