package app.brickcraft.companion.ui

import android.util.Base64
import app.brickcraft.companion.data.CollectionRepository
import app.brickcraft.companion.data.CustomPartEntity
import app.brickcraft.companion.export.Exchange
import app.brickcraft.companion.net.PartLine
import java.io.File

/** Reads a file from the PC: stores its custom parts and (re)creates its palettes. Returns a message for the user. */
suspend fun importPack(repo: CollectionRepository, iconDir: File, text: String): String {
    val pack = try { Exchange.decode(text) } catch (e: IllegalArgumentException) { return e.message ?: "Not a Brickcraft file" }
    iconDir.mkdirs()
    val custom = pack.customParts.filter { it.file.matches(Regex("[A-Za-z0-9_.-]+\\.dat")) } // no paths
    val iconUri = HashMap<String, String?>()
    custom.forEach { c ->
        val icon = c.icon?.let { b64 -> File(iconDir, c.file.removeSuffix(".dat") + ".png").also { it.writeBytes(Base64.decode(b64, Base64.DEFAULT)) }.toURI().toString() }
        iconUri[Exchange.fromFile(c.file)] = icon
        repo.saveCustom(CustomPartEntity(c.file, c.name.ifBlank { c.file }, c.dat, icon))
    }
    val names = custom.associate { Exchange.fromFile(it.file) to it.name }
    pack.palettes.forEach { p ->
        repo.replacePalette(p.name, p.parts.map { x ->
            val num = Exchange.fromFile(x.part)
            PartLine(num, x.name ?: names[num] ?: num, x.color.orEmpty(), 1, iconUri[num])
        })
    }
    return "Imported ${pack.palettes.size} palettes and ${custom.size} custom parts"
}
