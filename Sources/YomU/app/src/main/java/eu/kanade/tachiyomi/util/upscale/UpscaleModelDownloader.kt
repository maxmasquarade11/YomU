package eu.kanade.tachiyomi.util.upscale

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

object UpscaleModelDownloader {

    private const val DOWNLOAD_ROOT_DIR = "upscale-models"
    private const val PARAM_FILE_NAME = "model.param"
    private const val BIN_FILE_NAME = "model.bin"
    private const val TMP_SUFFIX = ".tmp"
    private const val BUFFER_SIZE = 16 * 1024

    const val MAX_MODEL_FILE_BYTES = 16L * 1024L * 1024L

    private val ALLOWED_HOST = "raw.githubusercontent.com"

    private val VALID_MODEL_ID_REGEX = Regex("""^[a-z0-9][a-z0-9._-]{0,63}$""")
    private val SHA256_REGEX = Regex("""^[0-9a-f]{64}$""")
    private val installedCache = ConcurrentHashMap<String, Boolean>()

    private val defaultClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followSslRedirects(true)
            .followRedirects(true)
            .build()
    }

    internal fun isAllowedUrl(url: String): Boolean {
        if (url.contains("..") || url.contains("%2e", ignoreCase = true)) return false
        val parsed = url.toHttpUrlOrNull() ?: return false
        if (!parsed.isHttps) return false
        if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) return false
        if (parsed.query != null || parsed.fragment != null) return false
        if (parsed.host.lowercase(Locale.ROOT) != ALLOWED_HOST) return false
        val canonical = parsed.toString()
        return UpscaleModelCatalog.ALLOWED_DOWNLOAD_URL_PREFIXES.any { canonical.startsWith(it) }
    }

    internal fun isSafeModelId(id: String): Boolean {
        if (!VALID_MODEL_ID_REGEX.matches(id)) return false
        if (id.contains("..") || id.contains('/') || id.contains('\\')) return false
        return true
    }

    internal fun normalizeSha256(raw: String): String? {
        val normalized = raw.trim().lowercase(Locale.ROOT)
        return normalized.takeIf { SHA256_REGEX.matches(it) }
    }

    fun modelsRootDir(context: Context): File =
        File(context.filesDir, DOWNLOAD_ROOT_DIR)

    fun modelDir(rootDir: File, modelId: String): File? {
        if (!isSafeModelId(modelId)) return null
        val canonicalRoot = runCatching { rootDir.canonicalFile }.getOrNull() ?: return null
        val target = File(canonicalRoot, modelId)
        val canonicalTarget = runCatching { target.canonicalFile }.getOrNull() ?: return null
        if (canonicalTarget.parentFile != canonicalRoot) return null
        return canonicalTarget
    }

    fun isInstalled(context: Context, spec: UpscaleModelSpec): Boolean {
        if (spec.bundled) return true
        return installedCache.getOrPut(spec.id) { checkInstalledOnDisk(context, spec) }
    }

    internal fun checkInstalledOnDisk(context: Context, spec: UpscaleModelSpec): Boolean {
        val dir = modelDir(modelsRootDir(context), spec.id) ?: return false
        val param = File(dir, PARAM_FILE_NAME)
        val bin = File(dir, BIN_FILE_NAME)
        return param.isFile && param.length() > 0L && bin.isFile && bin.length() > 0L
    }

    internal fun markInstalledForTests(modelId: String, installed: Boolean) {
        installedCache[modelId] = installed
    }

    internal fun clearInstalledCacheForTests() {
        installedCache.clear()
    }

    fun installedSizeBytes(context: Context, spec: UpscaleModelSpec): Long {
        if (spec.bundled) return spec.approxSizeBytes
        val dir = modelDir(modelsRootDir(context), spec.id) ?: return 0L
        if (!dir.isDirectory) return 0L
        return (File(dir, PARAM_FILE_NAME).takeIf { it.isFile }?.length() ?: 0L) +
            (File(dir, BIN_FILE_NAME).takeIf { it.isFile }?.length() ?: 0L)
    }

    fun deleteModel(context: Context, spec: UpscaleModelSpec): Boolean {
        if (spec.bundled) return false
        val dir = modelDir(modelsRootDir(context), spec.id) ?: return false
        val deleted = if (dir.exists()) dir.deleteRecursively() else true
        installedCache[spec.id] = false
        return deleted
    }

    fun resolveDownloadedFiles(context: Context, spec: UpscaleModelSpec): Pair<File, File>? {
        if (spec.bundled) return null
        val dir = modelDir(modelsRootDir(context), spec.id) ?: return null
        val param = File(dir, PARAM_FILE_NAME)
        val bin = File(dir, BIN_FILE_NAME)
        if (!param.isFile || param.length() <= 0L || !bin.isFile || bin.length() <= 0L) {
            installedCache[spec.id] = false
            return null
        }
        installedCache[spec.id] = true
        return param to bin
    }

    suspend fun downloadModel(
        context: Context,
        spec: UpscaleModelSpec,
        onProgress: ((downloadedBytes: Long, totalBytes: Long) -> Unit)? = null,
        client: OkHttpClient = defaultClient,
    ): Result<Pair<File, File>> = withContext(Dispatchers.IO) {
        if (spec.bundled) {
            return@withContext Result.failure(IllegalArgumentException("Model is already bundled: ${spec.id}"))
        }
        val paramSpec = spec.paramFile
            ?: return@withContext Result.failure(IllegalStateException("Missing param spec for ${spec.id}"))
        val binSpec = spec.binFile
            ?: return@withContext Result.failure(IllegalStateException("Missing bin spec for ${spec.id}"))
        val targetDir = modelDir(modelsRootDir(context), spec.id)
            ?: return@withContext Result.failure(SecurityException("Invalid model id: ${spec.id}"))

        val result = downloadModelToDir(
            targetDir = targetDir,
            paramSpec = paramSpec,
            binSpec = binSpec,
            onProgress = onProgress,
            client = client,
        )
        if (result.isSuccess) {
            installedCache[spec.id] = true
        }
        result
    }

    internal suspend fun downloadModelToDir(
        targetDir: File,
        paramSpec: UpscaleModelFileSpec,
        binSpec: UpscaleModelFileSpec,
        onProgress: ((downloadedBytes: Long, totalBytes: Long) -> Unit)? = null,
        client: OkHttpClient = defaultClient,
    ): Result<Pair<File, File>> {
        if (!isAllowedUrl(paramSpec.url) || !isAllowedUrl(binSpec.url)) {
            return Result.failure(SecurityException("Disallowed model download URL"))
        }
        val paramHash = normalizeSha256(paramSpec.sha256)
            ?: return Result.failure(IllegalArgumentException("Invalid param SHA-256"))
        val binHash = normalizeSha256(binSpec.sha256)
            ?: return Result.failure(IllegalArgumentException("Invalid bin SHA-256"))

        if (!targetDir.exists() && !targetDir.mkdirs()) {
            return Result.failure(IOException("Failed to create model directory"))
        }

        val paramTmp = File(targetDir, "$PARAM_FILE_NAME$TMP_SUFFIX")
        val binTmp = File(targetDir, "$BIN_FILE_NAME$TMP_SUFFIX")
        val paramFinal = File(targetDir, PARAM_FILE_NAME)
        val binFinal = File(targetDir, BIN_FILE_NAME)

        val totalExpected = paramSpec.sizeBytes + binSpec.sizeBytes
        var succeeded = false
        try {
            downloadAndVerifyFile(
                url = paramSpec.url,
                expectedSha256 = paramHash,
                tmpFile = paramTmp,
                client = client,
                maxBytes = MAX_MODEL_FILE_BYTES,
                onChunk = { bytes -> onProgress?.invoke(bytes, totalExpected) },
            )
            downloadAndVerifyFile(
                url = binSpec.url,
                expectedSha256 = binHash,
                tmpFile = binTmp,
                client = client,
                maxBytes = MAX_MODEL_FILE_BYTES,
                onChunk = { bytes -> onProgress?.invoke(paramSpec.sizeBytes + bytes, totalExpected) },
            )
            coroutineContext.ensureActive()

            if (!replaceFileAtomically(paramTmp, paramFinal)) {
                throw IOException("Failed to finalize model.param")
            }
            if (!replaceFileAtomically(binTmp, binFinal)) {
                paramFinal.delete()
                throw IOException("Failed to finalize model.bin")
            }
            succeeded = true
            return Result.success(paramFinal to binFinal)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            return Result.failure(e)
        } finally {
            if (!succeeded) {
                paramTmp.delete()
                binTmp.delete()
            }
        }
    }

    private suspend fun downloadAndVerifyFile(
        url: String,
        expectedSha256: String,
        tmpFile: File,
        client: OkHttpClient,
        maxBytes: Long,
        onChunk: (Long) -> Unit,
    ) {
        val request = Request.Builder().url(url).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code} downloading $url")
            }
            if (!isAllowedUrl(response.request.url.toString())) {
                throw SecurityException("Redirected to disallowed host: ${response.request.url.host}")
            }
            val body = response.body
            val contentLength = body.contentLength()
            if (contentLength > maxBytes) {
                throw IOException("Model file exceeds size limit: $contentLength bytes")
            }
            body.byteStream().use { input ->
                writeAndVerifyStream(
                    input = input,
                    expectedSha256 = expectedSha256,
                    tmpFile = tmpFile,
                    maxBytes = maxBytes,
                    onChunk = onChunk,
                )
            }
        }
    }

    internal suspend fun writeAndVerifyStream(
        input: InputStream,
        expectedSha256: String,
        tmpFile: File,
        maxBytes: Long = MAX_MODEL_FILE_BYTES,
        onChunk: ((Long) -> Unit)? = null,
    ) {
        val normalizedExpected = normalizeSha256(expectedSha256)
            ?: throw IllegalArgumentException("Invalid expected SHA-256")
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(BUFFER_SIZE)
        var totalRead = 0L
        var completed = false
        try {
            FileOutputStream(tmpFile).use { output ->
                while (true) {
                    coroutineContext.ensureActive()
                    val read = input.read(buffer)
                    if (read == -1) break
                    totalRead += read
                    if (totalRead > maxBytes) {
                        throw IOException("Model stream exceeds size limit: $maxBytes bytes")
                    }
                    digest.update(buffer, 0, read)
                    output.write(buffer, 0, read)
                    onChunk?.invoke(totalRead)
                }
                output.fd.sync()
            }
            if (totalRead == 0L) {
                throw IOException("Downloaded model file is empty")
            }
            val actualHash = digest.digest().joinToString("") { "%02x".format(it) }
            if (actualHash != normalizedExpected) {
                throw SecurityException("SHA-256 mismatch: expected=$normalizedExpected actual=$actualHash")
            }
            completed = true
        } finally {
            if (!completed) {
                tmpFile.delete()
            }
        }
    }

    private fun replaceFileAtomically(src: File, dst: File): Boolean {
        if (src.renameTo(dst)) return true
        if (dst.exists() && !dst.delete()) return false
        return src.renameTo(dst)
    }
}
