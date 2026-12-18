package com.example.networking

import com.example.domain.model.IncomingFileManifest
import org.json.JSONArray
import org.json.JSONObject
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException

object TcpProtocol {
    const val DEFAULT_PORT = 48820
    const val PROTOCOL_VERSION = "AUREVIA_V1"
    const val MAX_FRAME_BYTES = 1024 * 1024
    const val STREAM_BUFFER_SIZE = 128 * 1024

    const val TYPE_HANDSHAKE = "HANDSHAKE"
    const val TYPE_DATA = "DATA"
    const val TYPE_CANCEL = "CANCEL"

    fun writeJsonFrame(out: DataOutputStream, json: JSONObject) {
        val bytes = json.toString().toByteArray(Charsets.UTF_8)
        if (bytes.size > MAX_FRAME_BYTES) {
            throw IOException("Control frame exceeds maximum size")
        }
        out.writeInt(bytes.size)
        out.write(bytes)
        out.flush()
    }

    fun readJsonFrame(input: DataInputStream): JSONObject {
        val length = input.readInt()
        if (length <= 0 || length > MAX_FRAME_BYTES) {
            throw IOException("Invalid frame length: $length")
        }
        val bytes = ByteArray(length)
        input.readFully(bytes)
        return JSONObject(String(bytes, Charsets.UTF_8))
    }

    fun buildHandshakeRequest(
        sessionId: String,
        sessionToken: String,
        senderName: String,
        senderDeviceId: String,
        files: List<IncomingFileManifest>
    ): JSONObject {
        val filesJson = JSONArray()
        var totalBytes = 0L
        for (file in files) {
            totalBytes += file.sizeBytes
            filesJson.put(
                JSONObject().apply {
                    put("transferId", file.transferId)
                    put("fileName", file.fileName)
                    put("mimeType", file.mimeType)
                    put("sizeBytes", file.sizeBytes)
                    put("sha256", file.sha256)
                }
            )
        }
        return JSONObject().apply {
            put("type", TYPE_HANDSHAKE)
            put("protocol", PROTOCOL_VERSION)
            put("sessionId", sessionId)
            put("sessionToken", sessionToken)
            put("senderName", senderName)
            put("senderDeviceId", senderDeviceId)
            put("totalBytes", totalBytes)
            put("files", filesJson)
        }
    }

    fun parseFilesArray(jsonArray: JSONArray?): List<IncomingFileManifest> {
        if (jsonArray == null) return emptyList()
        val list = mutableListOf<IncomingFileManifest>()
        for (i in 0 until jsonArray.length()) {
            val obj = jsonArray.optJSONObject(i) ?: continue
            val transferId = obj.optString("transferId").takeIf { it.isNotBlank() } ?: continue
            val fileName = obj.optString("fileName").takeIf { it.isNotBlank() } ?: continue
            val sizeBytes = obj.optLong("sizeBytes", -1L)
            if (sizeBytes < 0L) continue
            list.add(
                IncomingFileManifest(
                    transferId = transferId,
                    fileName = fileName,
                    mimeType = obj.optString("mimeType", "application/octet-stream"),
                    sizeBytes = sizeBytes,
                    sha256 = obj.optString("sha256", "")
                )
            )
        }
        return list
    }
}
