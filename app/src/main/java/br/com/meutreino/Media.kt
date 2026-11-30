package br.com.meutreino

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import java.io.File

/** Fotos escolhidas pelo usuário (perfil e exercícios criados por ele), guardadas na área privada do app. */
object Media {
    private fun folder(context: Context) = File(context.filesDir, "media").apply { mkdirs() }

    fun profilePhoto(context: Context) = File(folder(context), "perfil.jpg")

    /**
     * Copia a imagem para a área do app, reduzida para [size] pixels no lado maior. Devolve o caminho do
     * arquivo, ou nulo quando a imagem não pôde ser lida.
     */
    fun save(context: Context, uri: Uri, name: String, size: Int): String? = runCatching {
        val bitmap = if (Build.VERSION.SDK_INT >= 28) {
            // o ImageDecoder já aplica a rotação gravada pela câmera
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                val largest = maxOf(info.size.width, info.size.height)
                val scale = if (largest > size) size.toFloat() / largest else 1f
                decoder.setTargetSize((info.size.width * scale).toInt().coerceAtLeast(1),
                    (info.size.height * scale).toInt().coerceAtLeast(1))
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= size) sample *= 2
            context.contentResolver.openInputStream(uri)!!.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            }!!
        }
        val file = File(folder(context), "$name.jpg")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        file.absolutePath
    }.getOrNull()

    /** Apaga um arquivo guardado por [save]. Caminhos fora da pasta de mídia do app são ignorados. */
    fun delete(context: Context, path: String) {
        if (path.isBlank()) return
        val file = File(path)
        if (file.parentFile == folder(context)) file.delete()
    }
}
