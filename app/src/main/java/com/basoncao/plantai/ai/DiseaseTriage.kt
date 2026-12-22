package com.basoncao.plantai.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.tensorflow.lite.Interpreter
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

/** Pure image-quality checks, unit-tested without Android. */
object ImageQuality {
    /** Mean luminance in [0,1] of a grayscale sample array (0..255 values). */
    fun meanBrightness(gray: IntArray): Double =
        if (gray.isEmpty()) 0.0 else gray.average() / 255.0

    /**
     * Variance of a simple Laplacian over a row-major grayscale image.
     * Higher means sharper; very low values indicate a blurry photo.
     */
    fun laplacianVariance(gray: IntArray, width: Int, height: Int): Double {
        if (width < 3 || height < 3 || gray.size < width * height) return 0.0
        var sum = 0.0
        var sumSq = 0.0
        var count = 0
        for (y in 1 until height - 1) {
            for (x in 1 until width - 1) {
                val i = y * width + x
                val lap = 4 * gray[i] - gray[i - 1] - gray[i + 1] -
                    gray[i - width] - gray[i + width]
                sum += lap
                sumSq += lap.toDouble() * lap
                count++
            }
        }
        if (count == 0) return 0.0
        val mean = sum / count
        return sumSq / count - mean * mean
    }

    fun qualityProblem(gray: IntArray, width: Int, height: Int): String? {
        val brightness = meanBrightness(gray)
        if (brightness < 0.08) return "Ảnh quá tối. Hãy chụp lại nơi sáng hơn."
        if (brightness > 0.96) return "Ảnh quá sáng/cháy sáng. Hãy chụp lại tránh nắng gắt trực tiếp."
        if (laplacianVariance(gray, width, height) < 12.0) {
            return "Ảnh có vẻ mờ. Hãy giữ máy ổn định và chụp rõ mặt lá."
        }
        return null
    }
}

sealed interface TriageOutcome {
    /** Honest abstention: no compatible model, weak evidence, or bad photo. */
    data class Uncertain(val reason: String) : TriageOutcome

    data class Preliminary(
        val label: String,
        val confidence: Double,
        val modelId: String,
        val modelVersion: String
    ) : TriageOutcome
}

/**
 * On-device disease triage. Only runs when a compatible model
 * (task = "disease-triage", with labels in its manifest) was downloaded
 * through the Model Manager. Otherwise it abstains — it never invents
 * a diagnosis.
 */
class DiseaseTriage(private val modelManager: ModelManager) {

    suspend fun analyze(imageFile: File): TriageOutcome = withContext(Dispatchers.Default) {
        val bitmap = BitmapFactory.decodeFile(imageFile.absolutePath)
            ?: return@withContext TriageOutcome.Uncertain(
                "Không đọc được ảnh. Hãy chọn ảnh JPEG/PNG rõ nét."
            )
        val gray = grayscaleSample(bitmap, 128)
        ImageQuality.qualityProblem(gray.first, gray.second, gray.third)?.let { problem ->
            return@withContext TriageOutcome.Uncertain(problem)
        }

        val model = modelManager.installedForTask("disease-triage")
            ?: return@withContext TriageOutcome.Uncertain(
                "Chưa có mô hình chẩn đoán bệnh tương thích trên thiết bị. " +
                    "Hãy tải mô hình mặc định trong Cài đặt → AI & Models, " +
                    "hoặc hỏi chuyên gia nếu cây suy yếu nhanh. PlantAI không tự tạo kết quả chẩn đoán."
            )
        if (model.entry.labels.isEmpty()) {
            return@withContext TriageOutcome.Uncertain(
                "Model ${model.entry.id} không khai nhãn bệnh trong manifest nên không thể diễn giải kết quả."
            )
        }

        runCatching { runInference(model, bitmap) }
            .getOrElse { error ->
                TriageOutcome.Uncertain(
                    "Mô hình trên thiết bị không chạy được với ảnh này " +
                        "(${error.message ?: error.javaClass.simpleName}). " +
                        "Hãy kiểm tra lại mô hình trong Cài đặt → AI & Models."
                )
            }
    }

    private fun runInference(model: InstalledModel, bitmap: Bitmap): TriageOutcome {
        Interpreter(model.file).use { interpreter ->
            val inputTensor = interpreter.getInputTensor(0)
            val inputShape = inputTensor.shape()
            // Expected NHWC: [1, height, width, 3]
            val height = inputShape.getOrElse(1) { 224 }
            val width = inputShape.getOrElse(2) { 224 }
            val resized = Bitmap.createScaledBitmap(bitmap, width, height, true)
            val pixels = IntArray(width * height)
            resized.getPixels(pixels, 0, width, 0, 0, width, height)
            val labels = model.entry.labels
            val scores: FloatArray
            if (inputTensor.dataType() == org.tensorflow.lite.DataType.UINT8) {
                // Full-integer quantized model (e.g. AgriVision INT8):
                // raw 0..255 pixels in, quantized scores out.
                val input = ByteBuffer.allocateDirect(width * height * 3)
                    .order(ByteOrder.nativeOrder())
                for (pixel in pixels) {
                    input.put(((pixel shr 16) and 0xFF).toByte())
                    input.put(((pixel shr 8) and 0xFF).toByte())
                    input.put((pixel and 0xFF).toByte())
                }
                input.rewind()
                val output = Array(1) { ByteArray(labels.size) }
                interpreter.run(input, output)
                val outTensor = interpreter.getOutputTensor(0)
                val scale = outTensor.quantizationParams().scale
                val zeroPoint = outTensor.quantizationParams().zeroPoint
                scores = FloatArray(labels.size) { i ->
                    ((output[0][i].toInt() and 0xFF) - zeroPoint) * scale
                }
            } else {
                val input = ByteBuffer.allocateDirect(4 * width * height * 3)
                    .order(ByteOrder.nativeOrder())
                for (pixel in pixels) {
                    input.putFloat(((pixel shr 16) and 0xFF) / 255f)
                    input.putFloat(((pixel shr 8) and 0xFF) / 255f)
                    input.putFloat((pixel and 0xFF) / 255f)
                }
                input.rewind()
                val output = Array(1) { FloatArray(labels.size) }
                interpreter.run(input, output)
                scores = output[0]
            }
            val bestIndex = scores.indices.maxByOrNull { scores[it] } ?: -1
            if (bestIndex < 0) {
                return TriageOutcome.Uncertain("Mô hình không trả về kết quả.")
            }
            val confidence = scores[bestIndex].toDouble()
            val label = labels[bestIndex]
            if (confidence < 0.65 || label.contains("unknown", ignoreCase = true) ||
                label.contains("không chắc", ignoreCase = true)
            ) {
                return TriageOutcome.Uncertain(
                    "Bằng chứng trên ảnh chưa đủ rõ để sàng lọc (độ tin cậy cao nhất " +
                        "${(confidence * 100).toInt()}%). Hãy chụp rõ hơn vùng lá có dấu hiệu bất thường."
                )
            }
            return TriageOutcome.Preliminary(
                label = vietnameseLabel(label),
                confidence = confidence,
                modelId = model.entry.id,
                modelVersion = model.entry.version
            )
        }
    }

    private fun grayscaleSample(bitmap: Bitmap, maxSide: Int): Triple<IntArray, Int, Int> {
        val scale = maxSide.toDouble() / maxOf(bitmap.width, bitmap.height).coerceAtLeast(1)
        val width = (bitmap.width * scale).toInt().coerceIn(1, maxSide)
        val height = (bitmap.height * scale).toInt().coerceIn(1, maxSide)
        val small = Bitmap.createScaledBitmap(bitmap, width, height, true)
        val pixels = IntArray(width * height)
        small.getPixels(pixels, 0, width, 0, 0, width, height)
        val gray = IntArray(pixels.size) { i ->
            val p = pixels[i]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            (0.299 * r + 0.587 * g + 0.114 * b).toInt()
        }
        return Triple(gray, width, height)
    }

    companion object {
    /** Vietnamese display names for known screening labels. */
    fun vietnameseLabel(label: String): String = when (label.lowercase()) {
        "healthy" -> "Lá có vẻ khỏe"
        "problem" -> "Lá có dấu hiệu bất thường (chưa xác định bệnh cụ thể)"
        else -> label.replace('_', ' ')
    }

        /** Standard deviation helper kept for calibration experiments. */
        fun stdDev(values: DoubleArray): Double {
            if (values.isEmpty()) return 0.0
            val mean = values.average()
            return sqrt(values.sumOf { (it - mean) * (it - mean) } / values.size)
        }
    }
}
