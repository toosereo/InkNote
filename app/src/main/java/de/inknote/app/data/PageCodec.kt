package de.inknote.app.data

import de.inknote.app.model.Brush
import de.inknote.app.model.ImageItem
import de.inknote.app.model.InkItem
import de.inknote.app.model.PageItem
import de.inknote.app.model.TextItem
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream

/**
 * Binärformat einer Seite ("INK2"): alle Objekte (Handschrift, Text, Bilder) als eigenständige Einträge.
 */
object PageCodec {
    private const val MAGIC = 0x494E4B33 // "INK3"
    private const val MAGIC_V2 = 0x494E4B32 // "INK2" (ohne Text-Hintergrund)
    private const val T_INK: Byte = 1
    private const val T_TEXT: Byte = 2
    private const val T_IMAGE: Byte = 3

    fun write(items: List<PageItem>, os: OutputStream) {
        val out = DataOutputStream(os)
        out.writeInt(MAGIC)
        out.writeInt(items.size)
        for (it in items) {
            when (it) {
                is InkItem -> {
                    out.writeByte(T_INK.toInt()); meta(out, it)
                    out.writeByte(it.brush.ordinal)
                    out.writeInt(it.color)
                    out.writeFloat(it.width)
                    out.writeFloat(it.opacity)
                    out.writeInt(it.n)
                    for (i in 0 until it.n * InkItem.STRIDE) out.writeFloat(it.pts[i])
                }
                is TextItem -> {
                    out.writeByte(T_TEXT.toInt()); meta(out, it)
                    box(out, it.x, it.y, it.w, it.h, it.rotation)
                    str(out, it.text)
                    out.writeInt(it.font)
                    out.writeFloat(it.size)
                    out.writeInt(it.color)
                    out.writeBoolean(it.bold); out.writeBoolean(it.italic); out.writeBoolean(it.underline)
                    out.writeInt(it.align)
                    out.writeInt(it.list)
                    out.writeInt(it.bg)
                }
                is ImageItem -> {
                    out.writeByte(T_IMAGE.toInt()); meta(out, it)
                    box(out, it.x, it.y, it.w, it.h, it.rotation)
                    str(out, it.file)
                    out.writeFloat(it.cropL); out.writeFloat(it.cropT); out.writeFloat(it.cropR); out.writeFloat(it.cropB)
                    str(out, it.caption)
                }
            }
        }
        out.flush()
    }

    fun read(ins: InputStream): List<PageItem> {
        val input = DataInputStream(ins)
        val magic = input.readInt()
        if (magic != MAGIC && magic != MAGIC_V2) return emptyList()
        val v3 = magic == MAGIC
        val count = input.readInt()
        val brushes = Brush.entries
        val list = ArrayList<PageItem>(count)
        repeat(count) {
            val type = input.readByte()
            val id = input.readLong(); val group = input.readLong(); val locked = input.readBoolean()
            when (type) {
                T_INK -> {
                    val brush = brushes.getOrElse(input.readByte().toInt()) { Brush.BALLPOINT }
                    val color = input.readInt()
                    val width = input.readFloat()
                    val opacity = input.readFloat()
                    val n = input.readInt()
                    val pts = FloatArray(n * InkItem.STRIDE) { input.readFloat() }
                    list += InkItem(id, group, locked, brush, color, width, opacity, pts, n)
                }
                T_TEXT -> {
                    val x = input.readFloat(); val y = input.readFloat(); val w = input.readFloat(); val h = input.readFloat(); val r = input.readFloat()
                    val text = rstr(input)
                    val font = input.readInt(); val size = input.readFloat(); val color = input.readInt()
                    val b = input.readBoolean(); val i = input.readBoolean(); val u = input.readBoolean()
                    val align = input.readInt(); val lst = input.readInt()
                    val bg = if (v3) input.readInt() else 0
                    list += TextItem(id, group, locked, x, y, w, h, r, text, font, size, color, b, i, u, align, lst, bg)
                }
                T_IMAGE -> {
                    val x = input.readFloat(); val y = input.readFloat(); val w = input.readFloat(); val h = input.readFloat(); val r = input.readFloat()
                    val file = rstr(input)
                    val cl = input.readFloat(); val ct = input.readFloat(); val cr = input.readFloat(); val cb = input.readFloat()
                    val cap = rstr(input)
                    list += ImageItem(id, group, locked, x, y, w, h, r, file, cl, ct, cr, cb, cap)
                }
                else -> return list
            }
        }
        return list
    }

    private fun meta(out: DataOutputStream, it: PageItem) {
        out.writeLong(it.id); out.writeLong(it.groupId); out.writeBoolean(it.locked)
    }

    private fun box(out: DataOutputStream, x: Float, y: Float, w: Float, h: Float, r: Float) {
        out.writeFloat(x); out.writeFloat(y); out.writeFloat(w); out.writeFloat(h); out.writeFloat(r)
    }

    private fun str(out: DataOutputStream, s: String) {
        val b = s.toByteArray(Charsets.UTF_8)
        out.writeInt(b.size); out.write(b)
    }

    private fun rstr(input: DataInputStream): String {
        val n = input.readInt()
        val b = ByteArray(n); input.readFully(b)
        return String(b, Charsets.UTF_8)
    }
}
