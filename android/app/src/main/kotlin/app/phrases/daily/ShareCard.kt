package app.phrases.daily

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import java.io.File

/** Tamanhos do cartão: stories e feed. */
enum class CardFormat(val label: String, val width: Int, val height: Int) {
    STORIES("Stories (1080×1920)", 1080, 1920),
    FEED("Feed (1080×1080)", 1080, 1080),
}

/** Fundos do cartão. Os grátis são os gradientes dos temas; os do Premium são texturas desenhadas no próprio app. */
enum class CardBackground(val label: String, val premium: Boolean, val top: Int, val bottom: Int, val texture: Texture) {
    DAWN("Amanhecer", false, 0xFFFFB75E.toInt(), 0xFFED8F03.toInt(), Texture.NONE),
    OCEAN("Oceano", false, 0xFF2193B0.toInt(), 0xFF6DD5ED.toInt(), Texture.NONE),
    NIGHT("Noite", false, 0xFF232526.toInt(), 0xFF414345.toInt(), Texture.NONE),
    BUBBLES("Bolhas", true, 0xFF834D9B.toInt(), 0xFFD04ED6.toInt(), Texture.CIRCLES),
    LINES("Linhas", true, 0xFF0F2027.toInt(), 0xFF2C5364.toInt(), Texture.DIAGONAL),
    GRID("Grade", true, 0xFF134E5E.toInt(), 0xFF71B280.toInt(), Texture.GRID),
}

enum class Texture { NONE, CIRCLES, DIAGONAL, GRID }

object ShareCard {
    private const val MIN_TEXT = 40f
    private const val MAX_TEXT = 110f

    /** Desenha o cartão. A fonte começa grande e diminui até a frase caber, sem nunca cortar. */
    fun render(quote: String, category: String, format: CardFormat, background: CardBackground): Bitmap {
        val w = format.width
        val h = format.height
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), background.top, background.bottom, Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
        paint.shader = null
        drawTexture(canvas, paint, background.texture, w, h)

        val margin = (w * 0.1f).toInt()
        val textWidth = w - 2 * margin
        val areaHeight = (h * 0.6f).toInt()
        val text = "“${quote.trim()}”"
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            setShadowLayer(6f, 0f, 3f, 0x66000000)
        }
        var size = MAX_TEXT
        var layout = layoutOf(text, textPaint, size, textWidth)
        while (layout.height > areaHeight && size > MIN_TEXT) {
            size -= 4f
            layout = layoutOf(text, textPaint, size, textWidth)
        }
        canvas.save()
        canvas.translate(margin.toFloat(), (h - layout.height) / 2f)
        layout.draw(canvas)
        canvas.restore()

        val small = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt(); alpha = 220; textAlign = Paint.Align.CENTER }
        small.textSize = 38f
        canvas.drawText(category.uppercase(), w / 2f, h * 0.12f, small)
        small.textSize = 34f
        small.alpha = 170
        canvas.drawText("Frase do Dia", w / 2f, h - h * 0.06f, small)
        return bitmap
    }

    private fun layoutOf(text: String, paint: TextPaint, size: Float, width: Int): StaticLayout {
        paint.textSize = size
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(0f, 1.1f)
            .build()
    }

    private fun drawTexture(canvas: Canvas, paint: Paint, texture: Texture, w: Int, h: Int) {
        paint.color = 0x22FFFFFF
        paint.strokeWidth = 6f
        when (texture) {
            Texture.NONE -> Unit
            Texture.CIRCLES -> for (i in 0 until 14) {
                val x = (i * 197 % w).toFloat()
                val y = (i * 331 % h).toFloat()
                canvas.drawCircle(x, y, 80f + (i % 5) * 60f, paint)
            }
            Texture.DIAGONAL -> {
                var x = -h
                while (x < w) {
                    canvas.drawLine(x.toFloat(), h.toFloat(), (x + h).toFloat(), 0f, paint)
                    x += 90
                }
            }
            Texture.GRID -> {
                var x = 0
                while (x < w) { canvas.drawLine(x.toFloat(), 0f, x.toFloat(), h.toFloat(), paint); x += 120 }
                var y = 0
                while (y < h) { canvas.drawLine(0f, y.toFloat(), w.toFloat(), y.toFloat(), paint); y += 120 }
            }
        }
    }

    /** Salva o PNG no cache do app e abre o menu de compartilhar. Nada sai do aparelho antes de a pessoa escolher o destino. */
    fun share(context: Context, bitmap: Bitmap) {
        val dir = File(context.cacheDir, "cards").apply { mkdirs() }
        val file = File(dir, "frase-do-dia.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val intent = Intent(Intent.ACTION_SEND)
            .setType("image/png")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(intent, null))
    }
}
