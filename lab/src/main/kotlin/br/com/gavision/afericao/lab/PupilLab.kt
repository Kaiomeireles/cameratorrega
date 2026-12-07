@file:Suppress("MagicNumber") // ferramenta de bancada: constantes de luminancia (BT.601) e de desenho

package br.com.gavision.afericao.lab

import br.com.gavision.afericao.core.Vec2
import br.com.gavision.afericao.tracking.GrayPatch
import br.com.gavision.afericao.tracking.PupilRefiner
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/**
 * Laboratorio desktop: compara o centro de pupila do detector (Apple Vision, so no Mac) com o refinador proprio
 * sobre pixels REAIS e grava uma imagem anotada. Uso: PupilLab <imagem.png> <landmarks.json> <saida.png>
 */
private const val PATCH_HALF = 40
private const val SEARCH_RADIUS = 14
private const val ZOOM = 6

fun main(args: Array<String>) {
    val image = ImageIO.read(File(args[0]))
    val json = File(args[1]).readText()
    val out = File(args[2])
    val seeds =
        listOf("leftPupil", "rightPupil").map { name ->
            val m = Regex("\"$name\":\\[\\[([-0-9.eE]+),([-0-9.eE]+)]").find(json) ?: error("sem $name")
            name to Vec2(m.groupValues[1].toDouble(), m.groupValues[2].toDouble())
        }
    val canvas = BufferedImage(PATCH_HALF * 2 * ZOOM * 2, PATCH_HALF * 2 * ZOOM, BufferedImage.TYPE_INT_RGB)
    val g = canvas.createGraphics()
    for ((i, pair) in seeds.withIndex()) {
        val (name, seed) = pair
        val x0 = seed.x.toInt() - PATCH_HALF
        val y0 = seed.y.toInt() - PATCH_HALF
        val size = PATCH_HALF * 2
        val gray =
            IntArray(size * size) { idx ->
                val rgb = image.getRGB(x0 + idx % size, y0 + idx / size)
                ((rgb shr 16 and 0xFF) * 299 + (rgb shr 8 and 0xFF) * 587 + (rgb and 0xFF) * 114) / 1000
            }
        val local = Vec2(seed.x - x0, seed.y - y0)
        val est = PupilRefiner.refine(GrayPatch(size, size, gray), local, SEARCH_RADIUS)
        val global = est?.let { Vec2(it.center.x + x0, it.center.y + y0) }
        val delta = global?.distanceTo(seed)
        println(
            "$name vision=(%.1f, %.1f) refinado=%s delta=%s conf=%s".format(
                seed.x,
                seed.y,
                global?.let {
                    "(%.2f, %.2f)".format(it.x, it.y)
                },
                delta?.let { "%.2f px".format(it) },
                est?.confidence?.let { "%.2f".format(it) },
            ),
        )
        g.drawImage(
            image.getSubimage(
                x0,
                y0,
                size,
                size,
            ).getScaledInstance(size * ZOOM, size * ZOOM, java.awt.Image.SCALE_FAST),
            i * size * ZOOM,
            0,
            null,
        )

        fun cross(
            p: Vec2,
            c: Color,
        ) {
            g.color = c
            val cx = (i * size + p.x - x0) * ZOOM + ZOOM / 2
            val cy = (p.y - y0) * ZOOM + ZOOM / 2
            g.drawLine((cx - 14).toInt(), cy.toInt(), (cx + 14).toInt(), cy.toInt())
            g.drawLine(cx.toInt(), (cy - 14).toInt(), cx.toInt(), (cy + 14).toInt())
        }
        cross(seed, Color.GREEN)
        global?.let { cross(it, Color.RED) }
    }
    g.dispose()
    ImageIO.write(canvas, "png", out)
}
