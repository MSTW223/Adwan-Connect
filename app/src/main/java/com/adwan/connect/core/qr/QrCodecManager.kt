package com.adwan.connect.core.qr

import android.graphics.Bitmap
import android.graphics.Color
import com.adwan.connect.core.network.SignalCryptoHelper
import com.adwan.connect.domain.model.QrConnectPayload
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.serialization.json.Json
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

sealed interface QrDecodeResult {
    data class Success(val payload: QrConnectPayload) : QrDecodeResult
    data object SelfCodeRejected : QrDecodeResult
    data class Invalid(val reason: String) : QrDecodeResult
}

@Singleton
class QrCodecManager @Inject constructor() {

    private val json = Json { ignoreUnknownKeys = true }

    fun encodeToDeepLink(payload: QrConnectPayload): String {
        val encodedName = URLEncoder.encode(payload.name, "UTF-8")
        val encodedFp = URLEncoder.encode(payload.fp, "UTF-8")
        val encodedPk = URLEncoder.encode(payload.pubKey, "UTF-8")
        return "adwan://connect?uuid=${payload.uuid}&name=$encodedName&ip=${payload.ip}&port=${payload.port}&fp=$encodedFp&pk=$encodedPk&v=${payload.codeVersion}"
    }

    fun decodeWithValidation(raw: String, selfUuid: String = ""): QrDecodeResult {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return QrDecodeResult.Invalid("Empty connection code")
        }

        val payload = decodeFromRawQr(trimmed)
            ?: return QrDecodeResult.Invalid("Unrecognized Adwan Connect QR or link format")

        val cleanUuid = payload.uuid.trim()
        val isValidUuid = runCatching { UUID.fromString(cleanUuid) }.isSuccess
        if (!isValidUuid) {
            return QrDecodeResult.Invalid("Invalid peer device UUID")
        }
        if (selfUuid.isNotBlank() && cleanUuid.equals(selfUuid.trim(), ignoreCase = true)) {
            return QrDecodeResult.SelfCodeRejected
        }
        if (payload.name.isBlank()) {
            return QrDecodeResult.Invalid("Missing peer display name")
        }
        if (payload.port !in 1..65535) {
            return QrDecodeResult.Invalid("Invalid signaling port")
        }
        if (payload.pubKey.isNotBlank() && SignalCryptoHelper.decodePublicKey(payload.pubKey) == null) {
            return QrDecodeResult.Invalid("Corrupted signaling public key")
        }

        return QrDecodeResult.Success(
            payload.copy(
                uuid = cleanUuid,
                name = payload.name.trim(),
                ip = payload.ip.trim(),
                fp = payload.fp.trim(),
                pubKey = payload.pubKey.trim()
            )
        )
    }

    fun decodeFromRawQr(raw: String): QrConnectPayload? {
        val trimmed = raw.trim()
        if (trimmed.startsWith("adwan://connect")) {
            val query = trimmed.substringAfter("?", "")
            if (query.isBlank()) return null
            val params = query.split("&").mapNotNull { part ->
                val idx = part.indexOf('=')
                if (idx <= 0) null
                else part.substring(0, idx) to runCatching {
                    URLDecoder.decode(part.substring(idx + 1), "UTF-8")
                }.getOrDefault("")
            }.toMap()
            val uuid = params["uuid"] ?: return null
            val name = params["name"] ?: return null
            val ip = params["ip"] ?: return null
            val port = params["port"]?.toIntOrNull() ?: 8443
            val fp = params["fp"] ?: ""
            val pk = params["pk"] ?: ""
            val ver = params["v"]?.toIntOrNull() ?: 1
            return QrConnectPayload(
                uuid = uuid,
                name = name,
                ip = ip,
                port = port,
                fp = fp,
                pubKey = pk,
                codeVersion = ver
            )
        }
        return runCatching { json.decodeFromString<QrConnectPayload>(trimmed) }.getOrNull()
    }

    fun decodeQrFromBitmap(bitmap: Bitmap): String? = runCatching {
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        val source = RGBLuminanceSource(width, height, pixels)
        val binaryBitmap = BinaryBitmap(HybridBinarizer(source))
        MultiFormatReader().decode(binaryBitmap).text
    }.getOrNull()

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
