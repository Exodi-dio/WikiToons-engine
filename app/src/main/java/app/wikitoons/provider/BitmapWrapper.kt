package app.wikitoons.provider

import android.graphics.Canvas
import org.koitharu.kotatsu.parsers.bitmap.Bitmap
import org.koitharu.kotatsu.parsers.bitmap.Rect
import java.io.OutputStream
import android.graphics.Bitmap as AndroidBitmap
import android.graphics.Rect as AndroidRect

class BitmapWrapper private constructor(
    private val bitmap: AndroidBitmap,
) : Bitmap, AutoCloseable {
    private val canvas by lazy { Canvas(bitmap) }

    override val height: Int get() = bitmap.height
    override val width: Int get() = bitmap.width

    override fun drawBitmap(sourceBitmap: Bitmap, src: Rect, dst: Rect) {
        val source = (sourceBitmap as BitmapWrapper).bitmap
        canvas.drawBitmap(source, src.toAndroid(), dst.toAndroid(), null)
    }

    override fun close() = bitmap.recycle()

    fun compressTo(output: OutputStream) {
        bitmap.compress(AndroidBitmap.CompressFormat.PNG, 100, output)
    }

    companion object {
        fun create(width: Int, height: Int) = BitmapWrapper(
            AndroidBitmap.createBitmap(width, height, AndroidBitmap.Config.ARGB_8888),
        )

        fun create(bitmap: AndroidBitmap) = BitmapWrapper(
            if (bitmap.isMutable) bitmap else bitmap.copy(AndroidBitmap.Config.ARGB_8888, true),
        )

        private fun Rect.toAndroid() = AndroidRect(left, top, right, bottom)
    }
}
