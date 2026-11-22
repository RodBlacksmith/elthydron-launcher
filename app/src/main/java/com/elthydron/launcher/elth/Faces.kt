package com.elthydron.launcher.elth

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.PointF
import android.graphics.RectF
import android.media.FaceDetector
import android.os.Build
import java.io.File

/** Where the faces are in a picture, as fractions of its width and height. */
data class FaceSpot(val x: Float, val y: Float, val radius: Float)

data class FaceScan(val aspect: Float, val spots: List<FaceSpot>)

/**
 * Finds faces in the first frame of the Hearth picture, so the clock can sit where it covers
 * none of them. People lying down are often sideways, so it also looks with the picture turned.
 */
object Faces {

    fun scan(path: String): FaceScan? {
        if (Build.VERSION.SDK_INT < 28) return null
        val file = File(path)
        if (!file.exists()) return null
        return try {
            val src = ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val longest = maxOf(info.size.width, info.size.height)
                if (longest > 900) decoder.setTargetSampleSize(longest / 900 + 1)
            }
            val w = src.width.toFloat()
            val h = src.height.toFloat()
            val spots = ArrayList<FaceSpot>()
            for (degrees in listOf(0, 90, 270)) {
                spots += findTurned(src, degrees).map { FaceSpot(it.x / w, it.y / h, it.radius / w) }
            }
            FaceScan(w / h, merge(spots))
        } catch (e: Exception) {
            null
        }
    }

    /** Detects faces in [src] turned by [degrees]; returns them in [src]'s own pixels. */
    private fun findTurned(src: Bitmap, degrees: Int): List<FaceSpot> {
        val turn = Matrix()
        turn.postRotate(degrees.toFloat())
        val turned = if (degrees == 0) src else Bitmap.createBitmap(src, 0, 0, src.width, src.height, turn, true)
        val evenWidth = turned.width - (turned.width % 2)
        if (evenWidth < 2 || turned.height < 2) return emptyList()
        val sized = if (evenWidth == turned.width) turned else Bitmap.createScaledBitmap(turned, evenWidth, turned.height, true)
        val ready = sized.copy(Bitmap.Config.RGB_565, false) ?: return emptyList()

        val faces = arrayOfNulls<FaceDetector.Face>(MAX_FACES)
        val found = try {
            FaceDetector(ready.width, ready.height, MAX_FACES).findFaces(ready, faces)
        } catch (e: Exception) {
            0
        }

        // The same turn, plus the shift createBitmap applies, maps original → turned.
        val forward = Matrix(turn)
        val bounds = RectF(0f, 0f, src.width.toFloat(), src.height.toFloat())
        turn.mapRect(bounds)
        forward.postTranslate(-bounds.left, -bounds.top)
        val back = Matrix()
        forward.invert(back)

        val out = ArrayList<FaceSpot>()
        val mid = PointF()
        for (i in 0 until found) {
            val f = faces[i] ?: continue
            if (f.confidence() < 0.3f) continue
            f.getMidPoint(mid)
            val pt = floatArrayOf(mid.x, mid.y)
            if (degrees != 0) back.mapPoints(pt)
            // A face spans roughly 2.2 eye-distances from its centre.
            out += FaceSpot(pt[0], pt[1], f.eyesDistance() * 2.2f)
        }
        return out
    }

    /** The same face can be found at two angles; keep it once. */
    private fun merge(spots: List<FaceSpot>): List<FaceSpot> {
        val out = ArrayList<FaceSpot>()
        for (s in spots) {
            val dup = out.any { o ->
                val dx = o.x - s.x
                val dy = o.y - s.y
                dx * dx + dy * dy < (o.radius * o.radius)
            }
            if (!dup) out += s
        }
        return out
    }

    private const val MAX_FACES = 6
}
