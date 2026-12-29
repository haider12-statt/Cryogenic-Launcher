import org.tukaani.xz.ARM64Options
import org.tukaani.xz.ARMOptions
import org.tukaani.xz.FilterOptions
import org.tukaani.xz.LZMA2Options
import org.tukaani.xz.X86Options
import org.tukaani.xz.XZ
import org.tukaani.xz.XZInputStream
import org.tukaani.xz.XZOutputStream
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.zip.CRC32
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

/*
 * CryoPack: o Java (Internal 8/17/21/25) e o LWJGL do APK num formato que junta o que eles têm em comum.
 *
 * Os quatro Java são quase iguais por dentro, mas em arquivos separados o compactador não enxerga isso. Aqui os arquivos são cortados
 * em pedaços (cada classe do lib/modules, cada entrada de um .jar) e os pedaços iguais ou parecidos das várias versões ficam um do
 * lado do outro, em poucas partes grandes que o celular descompacta ao mesmo tempo. Nada é retirado: depois de instalado, cada
 * arquivo do Java é byte a byte o mesmo de antes (quem lê é o CryoPack.kt, com CRC de cada arquivo).
 *
 *  - packLwjgl: roda sozinho em toda compilação, a partir de src/main/assets/app_runtime/lwjgl e das bibliotecas .aar de libs/
 *  - packRuntimes: só à mão, quando um Java é atualizado:
 *      ./gradlew :CryogenicLauncher:packRuntimes -Pruntimes=<pasta com jre-8, jre-17...>
 *    cada pasta com universal.tar.xz e bin-<arm64|arm|x86|x86_64>.tar.xz (os originais estão no git, até o commit ec4c67d)
 */
buildscript {
    repositories { mavenCentral() }
    dependencies { classpath("org.tukaani:xz:1.12") }
}

val dictSize = 16 shl 20
val kindFile = 0; val kindJar = 1; val kindLink = 2; val kindDir = 3

class Item(val group: String, val path: String, val kind: Int, val size: Long, val link: String = "")
/** um pedaço de [item]; [entry] = nome dentro do .jar */
class Piece(val item: Item, val from: Long, val data: ByteBuffer, val entry: String = "") { val len = data.remaining() }

fun bytes(b: ByteArray, off: Int = 0, len: Int = b.size): ByteBuffer = ByteBuffer.wrap(b, off, len).slice()

/** Uma parte: a tabela do que tem nela e, em seguida, os pedaços na ordem. */
fun writePart(out: File, pieces: List<Piece>, filter: FilterOptions?, align: Int) {
    val items = LinkedHashMap<Item, Int>(); pieces.forEach { items.getOrPut(it.item) { items.size } }
    val groups = items.keys.map { it.group }.distinct()
    val first = HashMap<Item, Long>(); val crc = HashMap<Item, CRC32>()
    pieces.forEach { p -> first.putIfAbsent(p.item, p.from); crc.getOrPut(p.item) { CRC32() }.update(p.data.duplicate()) }
    val table = ByteArrayOutputStream()
    DataOutputStream(table).run {
        writeByte(groups.size); groups.forEach { writeUTF(it) }
        writeInt(items.size)
        items.keys.forEach { i ->
            writeByte(groups.indexOf(i.group)); writeUTF(i.path); writeByte(i.kind); writeLong(i.size); writeLong(first.getValue(i)); writeInt(crc.getValue(i).value.toInt())
            if (i.kind == kindLink) writeUTF(i.link)
        }
        writeInt(pieces.size)
        for (s in 3 downTo 0) pieces.forEach { writeByte(items.getValue(it.item) ushr (8 * s)) }
        for (s in 3 downTo 0) pieces.forEach { writeByte(it.len ushr (8 * s)) }
        pieces.forEach { if (it.item.kind == kindJar) writeUTF(it.entry) }
    }
    out.parentFile.mkdirs()
    //classes são só bytes soltos (pb=0) e texto (lc=4); código nativo vem em palavras de 4 bytes
    val lz = LZMA2Options(9).apply { niceLen = 273; depthLimit = 1000; this.dictSize = 16 shl 20; if (align > 1) { lc = 2; lp = 2; pb = 2 } else { lc = 4; lp = 0; pb = 0 } }
    XZOutputStream(out.outputStream().buffered(), if (filter != null) arrayOf(filter, lz) else arrayOf(lz), XZ.CHECK_CRC32).use { xz ->
        var pos = 0L
        fun put(b: ByteArray, o: Int, n: Int) { xz.write(b, o, n); pos += n }
        fun pad() { while (pos % align != 0L) put(ByteArray(1), 0, 1) }
        val t = table.toByteArray()
        put(ByteBuffer.allocate(12).putInt(0x43525950).putInt(align).putInt(t.size).array(), 0, 12); put(t, 0, t.size); pad()
        pieces.forEach { p -> val d = p.data; put(d.array(), d.arrayOffset() + d.position(), p.len); pad() }
    }
}

/** Em ordem: o maior caminho comum entre as duas listas mantém cada arquivo na sequência em que ele é gravado. */
fun <T> weave(a: List<Pair<String, List<T>>>, b: List<Pair<String, List<T>>>): List<Pair<String, List<T>>> {
    val at = HashMap<String, Int>(); b.forEachIndexed { i, x -> require(at.put(x.first, i) == null) { "repetido: ${x.first}" } }
    val ia = a.indices.filter { a[it].first in at }; val seq = ia.map { at.getValue(a[it].first) }
    val tails = ArrayList<Int>(); val prev = IntArray(seq.size) { -1 }
    for (i in seq.indices) {
        var lo = 0; var hi = tails.size
        while (lo < hi) { val m = (lo + hi) ushr 1; if (seq[tails[m]] < seq[i]) lo = m + 1 else hi = m }
        if (lo > 0) prev[i] = tails[lo - 1]
        if (lo == tails.size) tails += i else tails[lo] = i
    }
    val pairs = ArrayList<Pair<Int, Int>>(); var k = tails.lastOrNull() ?: -1
    while (k >= 0) { pairs += ia[k] to seq[k]; k = prev[k] }
    pairs.reverse()
    val out = ArrayList<Pair<String, List<T>>>(a.size + b.size); var i = 0; var j = 0
    for ((x, y) in pairs) { while (i < x) out += a[i++]; while (j < y) out += b[j++]; out += a[i].first to (a[i].second + b[j].second); i++; j++ }
    while (i < a.size) out += a[i++]; while (j < b.size) out += b[j++]
    return out
}

/** O lib/modules (jimage) cortado: o índice do começo, cada classe ou recurso, e o fim. */
fun imagePieces(item: Item, b: ByteArray): List<Pair<String, List<Piece>>> {
    val h = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN)
    require(h.getInt(0) == 0xCAFEDADA.toInt()) { "${item.path}: não é um jimage" }
    val table = h.getInt(16); val locs = 28 + table * 8; val strs = locs + h.getInt(20); val base = strs + h.getInt(24)
    fun str(o: Long): String { val s = strs + o.toInt(); var e = s; while (b[e] != 0.toByte()) e++; return String(b, s, e - s, Charsets.UTF_8) }
    class Res(val off: Long, val len: Long, val name: String)
    val list = ArrayList<Res>()
    for (n in 0 until table) {
        var p = locs + h.getInt(28 + table * 4 + n * 4); val v = LongArray(8)
        while (true) { val d = b[p].toInt() and 0xFF; val kind = d ushr 3; if (kind == 0) break; val m = (d and 7) + 1; var x = 0L; for (q in 1..m) x = (x shl 8) or (b[p + q].toLong() and 0xFF); v[kind] = x; p += 1 + m }
        if (v.any { it != 0L }) list += Res(v[5], if (v[6] != 0L) v[6] else v[7], listOf(v[1], v[2], v[3], v[4]).joinToString("|") { str(it) })
    }
    list.sortBy { it.off }
    val out = ArrayList<Pair<String, List<Piece>>>(); var end = base.toLong(); val used = HashMap<String, Int>()
    fun add(name: String, from: Long, len: Long) { val n = used.merge(name, 1, Int::plus)!!; out += (if (n == 1) name else "$name#$n") to listOf(Piece(item, from, bytes(b, from.toInt(), len.toInt()))) }
    add("<início>", 0, end)
    for (r in list) { require(base + r.off == end) { "${item.path}: buraco em $end" }; if (r.len > 0) add(r.name, end, r.len); end += r.len }
    if (end < b.size) add("<fim>", end, b.size - end)
    return out
}

fun jarPieces(item: Item, zip: ByteArray): List<Pair<String, List<Piece>>> {
    val out = ArrayList<Pair<String, List<Piece>>>()
    ZipInputStream(zip.inputStream()).use { z -> generateSequence { z.nextEntry }.forEach { e -> out += e.name to listOf(Piece(item, 0, bytes(z.readBytes()), e.name)) } }
    return out
}
fun jarSize(zip: ByteArray) = ZipInputStream(zip.inputStream()).use { z -> generateSequence { z.nextEntry }.sumOf { z.readBytes().size.toLong() } }

/** Lê um .tar.xz inteiro (só o que os pacotes do Java usam: arquivos, pastas e atalhos). */
class Tar(val name: String, val type: Char, val link: String, val data: ByteArray)
fun readTar(f: File): List<Tar> {
    val b = XZInputStream(f.inputStream().buffered()).use { it.readBytes() }; val out = ArrayList<Tar>(); var p = 0; var longName: String? = null; var longLink: String? = null
    fun text(o: Int, n: Int): String { var e = o; while (e < o + n && b[e] != 0.toByte()) e++; return String(b, o, e - o, Charsets.UTF_8) }
    while (p + 512 <= b.size && b[p] != 0.toByte()) {
        val size = text(p + 124, 12).trim().toLong(8).toInt(); val type = b[p + 156].toInt().toChar(); val data = b.copyOfRange(p + 512, p + 512 + size)
        val prefix = if (text(p + 257, 5) == "ustar" && b[p + 262] == 0.toByte()) text(p + 345, 155) else ""
        val name = longName ?: (if (prefix.isEmpty()) "" else "$prefix/") + text(p, 100); val link = longLink ?: text(p + 157, 100)
        when (type) {
            'L' -> longName = String(data, Charsets.UTF_8).trimEnd('\u0000')
            'K' -> longLink = String(data, Charsets.UTF_8).trimEnd('\u0000')
            '0', '\u0000', '2', '5' -> { out += Tar(name.removePrefix("./").trimEnd('/'), if (type == '\u0000') '0' else type, link, data); longName = null; longLink = null }
            else -> error("${f.name}: entrada de tipo '$type' em $name")
        }
        p += 512 + (size + 511) / 512 * 512
    }
    return out.filter { it.name.isNotEmpty() && it.name != "." }
}
fun itemOf(group: String, t: Tar) = when (t.type) { '2' -> Item(group, t.name, kindLink, 0, t.link); '5' -> Item(group, t.name, kindDir, 0); else -> Item(group, t.name, kindFile, t.data.size.toLong()) }

/** Compacta as partes ao mesmo tempo e escreve o índice (o que tem em cada uma e quanto ocupa depois de instalado). */
fun writeAll(dir: File, parts: List<Triple<String, List<Piece>, FilterOptions?>>) {
    val pool = Executors.newFixedThreadPool(Runtime.getRuntime().availableProcessors().coerceAtMost(4))
    try { parts.map { (name, pieces, filter) -> pool.submit(Callable { writePart(File(dir, "$name.xz"), pieces, filter, if (filter == null) 1 else 16) }) }.forEach { it.get() } } finally { pool.shutdown() }
    File(dir, "index").writeText(parts.joinToString("") { (name, pieces, _) ->
        name + pieces.groupBy { it.item.group }.map { (g, l) -> " $g=${l.sumOf { it.len.toLong() }}" }.joinToString("") + "\n"
    })
    parts.forEach { (name, pieces, _) -> logger.lifecycle("CryoPack $name: ${pieces.sumOf { it.len.toLong() } / 1000} kB -> ${File(dir, "$name.xz").length() / 1000} kB") }
}
fun nativeFilter(arch: String): FilterOptions = when (arch) { "arm64", "arm64-v8a" -> ARM64Options(); "arm", "armeabi-v7a" -> ARMOptions(); else -> X86Options() }

val packRuntimes by tasks.registering {
    group = "build setup"
    val out = file("src/main/assets/runtimes/java")
    val archs = listOf("arm64", "arm", "x86", "x86_64"); val parts = 4
    doLast {
        val src = File(findProperty("runtimes") as? String ?: error("-Pruntimes=<pasta com jre-8, jre-17, jre-21 e jre-25>"))
        val jres = listOf("jre-8", "jre-17", "jre-21", "jre-25")
        val small = ArrayList<Piece>(); val packs = ArrayList<Piece>(); val jars = ArrayList<Piece>(); var images: List<Pair<String, List<Piece>>>? = null
        for (g in jres) for (t in readTar(File(src, "$g/universal.tar.xz"))) {
            if (t.name == "lib/modules") { val i = imagePieces(itemOf(g, t), t.data); images = images?.let { weave(it, i) } ?: i }
            else if (t.name == "lib/ct.sym") jarPieces(Item(g, t.name, kindJar, jarSize(t.data)), t.data).forEach { jars += it.second }
            else (if (t.name.endsWith(".pack")) packs else small) += Piece(itemOf(g, t), 0, bytes(t.data))
        }
        //as configurações vêm primeiro: consertar um Java só precisa do começo da primeira parte
        fun rank(p: Piece) = if (p.item.path.startsWith("conf/") || p.item.path.startsWith("lib/security/")) 0 else 1
        small.sortWith(compareBy({ rank(it) }, { it.item.path.substringAfterLast('.') }, { it.item.path }, { jres.indexOf(it.item.group) }))
        val all = small + packs + jars.sortedWith(compareBy({ it.entry.substringAfter('/') }, { it.entry })) + images!!.flatMap { it.second }
        val fixed = small.size + packs.size + jars.size; val total = all.sumOf { it.len.toLong() }
        val cut = List(parts) { ArrayList<Piece>() }; var done = 0L
        all.forEachIndexed { i, p -> cut[if (i < fixed) 0 else (done * parts / total).toInt().coerceAtMost(parts - 1)] += p; done += p.len }
        val natives = archs.map { a ->
            val list = jres.flatMap { g -> File(src, "$g/bin-$a.tar.xz").takeIf { it.isFile }?.let { f -> readTar(f).map { Piece(itemOf(g, it), 0, bytes(it.data)) } }.orEmpty() }
            Triple("bin-$a", list.sortedWith(compareBy({ it.item.path.substringAfterLast('/') }, { jres.indexOf(it.item.group) })), nativeFilter(a))
        }
        out.deleteRecursively()
        writeAll(out, cut.mapIndexed { i, l -> Triple("base-$i", l, null as FilterOptions?) } + natives)
    }
}

val lwjglAbi = when (System.getProperty("arch", "arm64")) { "arm" -> "armeabi-v7a"; else -> "arm64-v8a" }
val lwjglPack = layout.buildDirectory.dir("cryopack/lwjgl-$lwjglAbi")
val packLwjgl by tasks.registering {
    val jars = file("src/main/assets/app_runtime/lwjgl"); val natives = fileTree("libs") { include("lwjgl-*-natives-release.aar") }
    inputs.dir(jars); inputs.files(natives); inputs.file("cryopack.gradle.kts"); outputs.dir(lwjglPack)
    doLast {
        val classes = ArrayList<Piece>(); val libs = ArrayList<Piece>()
        for (v in jars.listFiles { f -> f.isDirectory }!!.sorted()) for (f in v.walkTopDown().filter { it.isFile && it.name != "version" }) {
            val path = f.relativeTo(v).invariantSeparatorsPath; val b = f.readBytes()
            if (f.extension == "jar") jarPieces(Item(v.name, path, kindJar, jarSize(b)), b).forEach { classes += it.second } else classes += Piece(Item(v.name, path, kindFile, b.size.toLong()), 0, bytes(b))
        }
        for (aar in natives.files.sorted()) ZipFile(aar).use { z ->
            val root = "assets/app_runtime/lwjgl/"
            for (e in z.entries()) if (!e.isDirectory && e.name.startsWith(root)) {
                val v = e.name.removePrefix(root).substringBefore('/'); val path = e.name.removePrefix("$root$v/")
                if (path.startsWith("natives/") && !path.startsWith("natives/$lwjglAbi/")) continue
                val b = z.getInputStream(e).use { it.readBytes() }; libs += Piece(Item(v, path, kindFile, b.size.toLong()), 0, bytes(b))
            }
        }
        val dir = lwjglPack.get().asFile; dir.deleteRecursively()
        //o MANIFEST vem antes de tudo dentro de cada .jar
        fun rank(p: Piece) = if (p.entry.startsWith("META-INF/")) 0 else 1
        writeAll(dir, listOf(Triple("jars", classes.sortedWith(compareBy({ rank(it) }, { it.entry }, { it.item.path }, { it.item.group })), null as FilterOptions?),
            Triple("natives", libs.sortedWith(compareBy({ it.item.path }, { it.item.group })), nativeFilter(lwjglAbi))))
    }
}
