package io.github.kouseki224.petitdiary.ocr

import java.io.File
import javax.imageio.ImageIO
import kotlin.system.exitProcess

// 在内置样张上验证 PP-OCR det+rec 链路：:ocr-core:ocrSampleTest
fun main() {
    val dir = File("../app/src/main/assets")
    val img = ImageIO.read(File(dir, "samples/ref-full.png"))
    val w = img.width
    val h = img.height
    val px = img.getRGB(0, 0, w, h, null, 0, w)
    val core = PpOcrCore(
        File(dir, "model/ppocr/det.onnx").readBytes(),
        File(dir, "model/ppocr/rec.onnx").readBytes(),
        File(dir, "model/ppocr/keys.txt").readLines().filter { it.isNotEmpty() },
    )

    // 弹窗区域按比例取（参考图仅示意）：左侧中下
    val l = (w * 0.01).toInt()
    val t = (h * 0.50).toInt()
    val r = (w * 0.20).toInt()
    val b = (h * 0.72).toInt()
    val cw = r - l
    val ch = b - t
    val crop = IntArray(cw * ch)
    for (y in 0 until ch) System.arraycopy(px, (t + y) * w + l, crop, y * cw, cw)

    val lexicon = Regex("\"name\"\\s*:\\s*\"([^\"]+)\"")
        .findAll(File(dir, "catalog/catalog.json").readText())
        .map { it.groupValues[1] }
        .toList()

    val t0 = System.currentTimeMillis()
    val lines = core.recognize(crop, cw, ch, lexicon)
    val toastMs = System.currentTimeMillis() - t0
    println("== 弹窗区域 ${cw}x$ch，det+rec ${toastMs}ms")
    lines.forEach { l ->
        println("LINE: ${l.text}  conf=${"%.3f".format(l.confidence)}  box=${l.left},${l.top},${l.right},${l.bottom}")
        l.lexicon.take(3).forEach { c -> println("  LEX: ${c.text} avgLogP=${"%.3f".format(c.score)}") }
    }

    val t1 = System.currentTimeMillis()
    val all = core.recognize(px, w, h)
    val fullMs = System.currentTimeMillis() - t1
    println("== 整屏 ${w}x$h，det+rec ${fullMs}ms")
    all.forEach { println("FULL: ${it.text}  conf=${"%.3f".format(it.confidence)}") }
    core.close()

    if (lines.none { it.text.contains("鳀鱼") || it.text.contains("鯷鱼") }) {
        println("FAILED: 弹窗区域未识别出鳀鱼")
        exitProcess(1)
    }
    val topLex = lines.firstOrNull { it.lexicon.isNotEmpty() }?.lexicon?.firstOrNull()
    if (topLex == null || topLex.text != "鳀鱼" || topLex.score < -1.2f) {
        println("FAILED: 闭集评分未命中鳀鱼 (top=${topLex?.text}, score=${topLex?.score})")
        exitProcess(1)
    }
    println("OK")
}
