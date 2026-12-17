package com.example.security

import android.content.Context
import android.os.Build
import android.provider.Settings
import com.example.domain.model.QrPairingPayload
import org.json.JSONObject
import java.io.InputStream
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

interface SecurityManager {
    fun getLocalDeviceId(): String
    fun generateSessionToken(): String
    fun rotateActiveSessionToken(): String
    fun getActiveSessionToken(): String
    fun verifySessionToken(candidateToken: String): Boolean
    fun computeSha256(inputStream: InputStream): String
    fun sanitizeFileName(rawName: String): String
    fun encodeQrPayload(payload: QrPairingPayload): String
    fun decodeQrPayload(rawText: String): QrPairingPayload?
    fun isQrPayloadExpired(payload: QrPairingPayload, nowMs: Long = System.currentTimeMillis()): Boolean
}

class DefaultSecurityManager(
    private val context: Context
) : SecurityManager {

    private val secureRandom = SecureRandom()
    @Volatile
    private var activeToken: String = generateSessionToken()

    override fun getLocalDeviceId(): String {
        val androidId = runCatching {
            Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
        }.getOrNull().orEmpty()
        val raw = "${Build.MANUFACTURER}-${Build.MODEL}-$androidId"
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }

    override fun generateSessionToken(): String {
        val bytes = ByteArray(24)
        secureRandom.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    override fun rotateActiveSessionToken(): String {
        val next = generateSessionToken()
        activeToken = next
        return next
    }

    override fun getActiveSessionToken(): String = activeToken

    override fun verifySessionToken(candidateToken: String): Boolean {
        if (candidateToken.isBlank()) return false
        val expectedBytes = activeToken.toByteArray(Charsets.UTF_8)
        val candidateBytes = candidateToken.toByteArray(Charsets.UTF_8)
        return MessageDigest.isEqual(expectedBytes, candidateBytes)
    }

    override fun computeSha256(inputStream: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val read = inputStream.read(buffer)
            if (read <= 0) break
            digest.update(buffer, 0, read)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    override fun sanitizeFileName(rawName: String): String {
        val base = rawName
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(Regex("[\\x00-\\x1F:*?\"<>|]"), "_")
            .trim()
        return when {
            base.isEmpty() || base == "." || base == ".." -> "received_${System.currentTimeMillis()}.bin"
            else -> base.take(180)
        }
    }

    override fun encodeQrPayload(payload: QrPairingPayload): String {
        return JSONObject().apply {
            put("protocol", payload.protocol)
            put("deviceName", payload.deviceName)
            put("deviceId", payload.deviceId)
            put("hostIp", payload.hostIp)
            put("port", payload.port)
            put("sessionToken", payload.sessionToken)
            put("wifiDirectMac", payload.wifiDirectMac ?: "")
            put("expiresAtEpochMs", payload.expiresAtEpochMs)
        }.toString()
    }

    override fun decodeQrPayload(rawText: String): QrPairingPayload? {
        return runCatching {
            val json = JSONObject(rawText.trim())
            val protocol = json.optString("protocol", "")
            if (protocol != "AUREVIA_QR_V1") return null
            val hostIp = json.optString("hostIp", "").trim()
            val port = json.optInt("port", -1)
            val token = json.optString("sessionToken", "").trim()
            val deviceName = json.optString("deviceName", "").trim()
            val deviceId = json.optString("deviceId", "").trim()
            val expiresAt = json.optLong("expiresAtEpochMs", 0L)
            if (hostIp.isEmpty() || port !in 1024..65535 || token.length < 16 || deviceName.isEmpty()) {
                return null
            }
            QrPairingPayload(
                protocol = protocol,
                deviceName = deviceName,
                deviceId = deviceId,
                hostIp = hostIp,
                port = port,
                sessionToken = token,
                wifiDirectMac = json.optString("wifiDirectMac", "").takeIf { it.isNotBlank() },
                expiresAtEpochMs = expiresAt
            )
        }.getOrNull()
    }

    override fun isQrPayloadExpired(payload: QrPairingPayload, nowMs: Long): Boolean {
        return payload.expiresAtEpochMs > 0L && nowMs > payload.expiresAtEpochMs
    }

    companion object {
        fun constantTimeEquals(a: String, b: String): Boolean {
            return MessageDigest.isEqual(
                a.toByteArray(Charsets.UTF_8),
                b.toByteArray(Charsets.UTF_8)
            )
        }
    }
}
