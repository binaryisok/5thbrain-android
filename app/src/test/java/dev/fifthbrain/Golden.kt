package dev.fifthbrain

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import kotlin.math.abs

/** ARGB pixels in row order, as read from a render or a golden PNG. */
internal class Pixels(val width: Int, val height: Int, val argb: IntArray) {
    init {
        require(argb.size == width * height)
    }

    constructor(
        width: Int,
        height: Int,
        fill: Int,
    ) : this(width, height, IntArray(width * height) { fill })

    operator fun get(x: Int, y: Int) = argb[y * width + x]

    operator fun set(x: Int, y: Int, value: Int) {
        argb[y * width + x] = value
    }

    fun toBitmap(): Bitmap = Bitmap.createBitmap(argb, width, height, Bitmap.Config.ARGB_8888)

    companion object {
        fun of(bitmap: Bitmap): Pixels {
            val argb = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(argb, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            return Pixels(bitmap.width, bitmap.height, argb)
        }
    }
}

/**
 * Golden PNG comparison for the screenshot suite.
 *
 * Goldens live in `docs/screenshots/android`, indexed by the README that `tools/goldens.py` writes.
 * A run without a golden fails, so a new screen cannot land unchecked. Record or refresh goldens
 * with `./gradlew :app:testDebugUnitTest -PrecordScreenshots --tests
 * 'dev.fifthbrain.ScreenshotTest'`. A failing comparison writes the actual image, the expected
 * image and a diff (changed pixels in red) to `app/build/outputs/screenshots/<test task>/`.
 */
internal object Golden {
    /** Channel difference (0 to 255) below which two pixels count as equal. */
    const val CHANNEL_TOLERANCE = 2

    /**
     * Changed pixels allowed before a comparison fails, as a fraction of the image. At 400 × 800 px
     * this is 64 px: below one glyph, but a 1 dp border recoloured around one card fails.
     */
    const val MAX_CHANGED_FRACTION = 0.0002

    val goldens = File(System.getProperty("screenshots.golden") ?: "../docs/screenshots/android")
    val outputs = File(System.getProperty("screenshots.out") ?: "build/outputs/screenshots")
    val recording = System.getProperty("screenshots.record") == "true"

    class Diff(val expected: Pixels, val actual: Pixels) {
        val sameSize = expected.width == actual.width && expected.height == actual.height
        val total = actual.width * actual.height
        val changed: Int
        val image: Pixels?

        init {
            if (!sameSize) {
                changed = total
                image = null
            } else {
                val a = expected.argb
                val b = actual.argb
                val out = IntArray(a.size)
                var count = 0
                for (i in a.indices) {
                    if (differs(a[i], b[i])) {
                        count++
                        out[i] = 0xFFFF0000.toInt()
                    } else out[i] = faded(b[i])
                }
                changed = count
                image = Pixels(actual.width, actual.height, out)
            }
        }

        val passes
            get() = sameSize && changed <= (total * MAX_CHANGED_FRACTION).toInt()

        override fun toString() =
            if (!sameSize)
                "size ${actual.width}×${actual.height} differs from golden " +
                    "${expected.width}×${expected.height}"
            else
                "$changed of $total pixels changed (limit " +
                    "${(total * MAX_CHANGED_FRACTION).toInt()})"
    }

    private fun differs(x: Int, y: Int): Boolean {
        for (shift in intArrayOf(0, 8, 16, 24)) {
            if (abs((x ushr shift and 0xFF) - (y ushr shift and 0xFF)) > CHANNEL_TOLERANCE)
                return true
        }
        return false
    }

    /** Unchanged pixels at a third of their brightness, so the red changes stand out. */
    private fun faded(argb: Int): Int {
        val r = (argb ushr 16 and 0xFF) / 3
        val g = (argb ushr 8 and 0xFF) / 3
        val b = (argb and 0xFF) / 3
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    fun read(name: String): Pixels? =
        File(goldens, "$name.png")
            .takeIf { it.isFile }
            ?.let { file ->
                val options = BitmapFactory.Options().apply { inPremultiplied = false }
                Pixels.of(checkNotNull(BitmapFactory.decodeFile(file.path, options)) { "$file" })
            }

    private fun write(image: Pixels, file: File) {
        file.parentFile.mkdirs()
        file.outputStream().use {
            check(image.toBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)) { "$file" }
        }
    }

    /** Fails unless [actual] matches the golden [name]; in record mode replaces the golden. */
    fun verify(name: String, actual: Pixels) {
        if (recording) {
            write(actual, File(goldens, "$name.png"))
            return
        }
        val expected = read(name)
        if (expected == null) {
            write(actual, File(outputs, "$name.actual.png"))
            throw AssertionError(
                "No golden screenshot $name.png in $goldens. Record it with " +
                    "./gradlew :app:testDebugUnitTest -PrecordScreenshots"
            )
        }
        val diff = Diff(expected, actual)
        if (diff.passes) return
        write(actual, File(outputs, "$name.actual.png"))
        write(expected, File(outputs, "$name.expected.png"))
        diff.image?.let { write(it, File(outputs, "$name.diff.png")) }
        throw AssertionError(
            "Screenshot $name drifted: $diff. See $outputs. If the change is intended, " +
                "re-record with ./gradlew :app:testDebugUnitTest -PrecordScreenshots"
        )
    }
}
