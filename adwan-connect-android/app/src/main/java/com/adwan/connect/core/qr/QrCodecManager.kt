package com.adwan.connect.core.qr

import android.graphics.Bitmap
import android.graphics.Color
import com.adwan.connect.domain.model.QrConnectPayload
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.serialization.json.Json
import java.net.URLDecoder
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class QrCodecManager @Inject constructor() {

    private val json = Json { ignoreUnknownKeys = true }

    fun encodeToDeepLink(payload: QrConnectPayload): String {
        val encodedName = URLEncoder.encode(payload.name, "UTF-8")
        val encodedFp = URLEncoder.encode(payload.fp, "UTF-8")
        val base = "adwan://connect?uuid=${payload.uuid}&name=$encodedName&ip=${payload.ip}&port=${payload.port}&fp=$encodedFp"
        val rtdb = payload.rtdbUrl?.trim()
        return if (!rtdb.isNullOrBlank()) {
            "$base&rtdb=${URLEncoder.encode(rtdb, "UTF-8")}"
        } else {
            base
        }
    }

    fun decodeFromRawQr(raw: String): QrConnectPayload? {
        if (raw.startsWith("adwan://connect")) {
            val query = raw.substringAfter("?", "")
            if (query.isBlank()) return null
            val params = query.split("&").mapNotNull { part ->
                val idx = part.indexOf('=')
                if (idx <= 0) null
                else part.substring(0, idx) to URLDecoder.decode(part.substring(idx + 1), "UTF-8")
            }.toMap()
            val uuid = params["uuid"] ?: return null
            val name = params["name"] ?: return null
            val ip = params["ip"] ?: return null
            val port = params["port"]?.toIntOrNull() ?: 8443
            val fp = params["fp"] ?: ""
            val rtdb = params["rtdb"]?.takeIf { it.isNotBlank() }
            return QrConnectPayload(uuid, name, ip, port, fp, rtdb)
        }
        return runCatching { json.decodeFromString<QrConnectPayload>(raw) }.getOrNull()
    }

    fun generateQrBitmap(content: String, sizePx: Int = 512): Bitmap {
        val hints = mapOf(EncodeHintType.MARGIN to 1)
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.RGB_565)
        for (x in 0 until sizePx) {
            for (y in 0 until sizePx) {
                bitmap.setPixel(x, y, if (matrix[x, y]) Color.BLACK else Color.WHITE)
            }
        }
        return bitmap
    }
}
