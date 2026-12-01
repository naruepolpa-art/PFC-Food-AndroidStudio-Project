package com.example.project_pfc

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import java.text.DecimalFormat

object PromptPayUtils {
    fun generateQRCode(content: String, width: Int = 512, height: Int = 512): Bitmap? {
        return try {
            val writer = QRCodeWriter()
            val bitMatrix = writer.encode(content, BarcodeFormat.QR_CODE, width, height)
            val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.RGB_565)
            for (x in 0 until width) {
                for (y in 0 until height) {
                    bmp.setPixel(x, y, if (bitMatrix[x, y]) Color.BLACK else Color.WHITE)
                }
            }
            bmp
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun generatePayload(target: String, amount: Double?): String {
        val cleanTarget = target.replace(Regex("[^0-9]"), "")
        val aid = "A000000677010111"

        // 🟢 แก้ไขตรงนี้: ถ้าเป็น 13 หลักแสดงว่าเป็นบัตรประชาชน (ใช้ Tag 02)
        // ถ้าไม่ใช่ (เช่น 10 หลัก) ให้มองเป็นเบอร์มือถือ (ใช้ Tag 01 และเติม 0066)
        val targetField = if (cleanTarget.length == 13) {
            "02${formatField(cleanTarget)}"
        } else {
            val formattedTarget = "0066" + cleanTarget.substring(1)
            "01${formatField(formattedTarget)}"
        }

        val aidField = "00${formatField(aid)}"
        val merchantAccount = aidField + targetField
        val merchantAccountField = "29${formatField(merchantAccount)}"
        val country = "5802TH"
        val currency = "5303764"
        var basePayload = "000201" + "010211" + merchantAccountField + country + currency

        if (amount != null && amount > 0) {
            val df = DecimalFormat("0.00")
            val amountField = "54${formatField(df.format(amount))}"
            basePayload += amountField
        }
        basePayload += "6304"
        return basePayload + calculateCRC(basePayload)
    }

    private fun formatField(data: String): String {
        val length = data.length
        return (if (length < 10) "0$length" else "$length") + data
    }

    private fun calculateCRC(data: String): String {
        var crc = 0xFFFF
        val bytes = data.toByteArray(Charsets.UTF_8)
        for (b in bytes) {
            crc = crc xor (b.toInt() shl 8)
            for (i in 0 until 8) {
                crc = if ((crc and 0x8000) != 0) (crc shl 1) xor 0x1021 else crc shl 1
            }
        }
        crc = crc and 0xFFFF
        return String.format("%04X", crc)
    }
}