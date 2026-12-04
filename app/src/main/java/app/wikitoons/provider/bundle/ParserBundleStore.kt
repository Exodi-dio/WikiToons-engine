package app.wikitoons.provider.bundle

import dalvik.system.PathClassLoader
import org.koitharu.kotatsu.parsers.ParsersApi
import org.koitharu.kotatsu.parsers.ParsersBundle
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.security.PublicKey
import java.util.zip.ZipFile

class ParserBundleStore(
    private val root: File,
    private val trustedKeys: List<PublicKey>,
    private val parent: ClassLoader,
) {
    fun readManifest(envelope: ByteArray): ParsersManifest = ParsersManifest.read(envelope, trustedKeys)

    fun install(envelope: ByteArray, archive: File): ParsersManifest {
        val manifest = readManifest(envelope)
        if (archive.length() != manifest.size || archive.inputStream().use { it.sha256() } != manifest.sha256) {
            throw IOException("Parser archive does not match its manifest")
        }
        val directory = directoryOf(manifest.version)
        val staging = File(root, directory.name + ".new")
        staging.deleteRecursively()
        if (!staging.mkdirs()) throw IOException("Cannot create $staging")
        try {
            ZipFile(archive).use { zip ->
                manifest.dex.forEach { dex ->
                    val entry = zip.getEntry(dex.name) ?: throw IOException("Missing ${dex.name}")
                    val target = File(staging, dex.name)
                    val hash = zip.getInputStream(entry).use { input ->
                        target.outputStream().use { output ->
                            input.copyAndHash(output, dex.size).also { output.fd.sync() }
                        }
                    }
                    if (target.length() != dex.size || hash != dex.sha256) {
                        throw IOException("${dex.name} does not match its manifest")
                    }
                    target.setReadOnly()
                }
            }
            File(staging, MANIFEST_FILE).writeBytes(envelope)
            directory.deleteRecursively()
            if (!staging.renameTo(directory)) throw IOException("Cannot keep parser bundle")
        } catch (error: Throwable) {
            staging.deleteRecursively()
            throw error
        }
        return manifest
    }

    fun load(version: Long): ParsersBundle {
        val directory = directoryOf(version)
        val manifest = readManifest(File(directory, MANIFEST_FILE).readBytes())
        if (manifest.version != version) throw IOException("Wrong parser bundle version")
        val files = manifest.dex.map { dex ->
            val file = File(directory, dex.name)
            if (!file.isFile || file.length() != dex.size) throw IOException("Damaged parser bundle")
            if (file.canWrite()) file.setReadOnly()
            file
        }
        val loader = BundleClassLoader(files.joinToString(File.pathSeparator) { it.absolutePath }, parent)
        val entry = loader.loadClass(ENTRY_POINT)
        if (entry.classLoader !== loader) throw IOException("Parser bundle resolved to built-in code")
        return (entry.getField("INSTANCE").get(null) as ParsersBundle).also { bundle ->
            check(bundle.apiVersion == ParsersApi.VERSION)
            check(bundle.version == manifest.version)
            check(bundle.sources.isNotEmpty())
        }
    }

    fun has(version: Long): Boolean = File(directoryOf(version), MANIFEST_FILE).isFile

    fun newDownloadFile(): File {
        root.mkdirs()
        return File(root, "download.zip")
    }

    fun deleteAllExcept(keep: Long?) {
        val kept = keep?.let { directoryOf(it).name }
        root.listFiles()?.forEach { if (it.name != kept) it.deleteRecursively() }
    }

    private fun directoryOf(version: Long) = File(root, "v$version")

    private class BundleClassLoader(dexPath: String, parent: ClassLoader) : PathClassLoader(dexPath, parent) {
        override fun loadClass(name: String, resolve: Boolean): Class<*> {
            if (name.startsWith("org.koitharu.kotatsu.parsers.")) {
                findLoadedClass(name)?.let { return it }
                try {
                    return findClass(name)
                } catch (_: ClassNotFoundException) {
                }
            }
            return super.loadClass(name, resolve)
        }
    }

    companion object {
        private const val ENTRY_POINT = "org.koitharu.kotatsu.parsers.core.ParsersBundleImpl"
        private const val MANIFEST_FILE = "manifest.json"

        private fun InputStream.sha256(): String = copyAndHash(null, Long.MAX_VALUE)

        private fun InputStream.copyAndHash(output: java.io.OutputStream?, limit: Long): String {
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(64 * 1024)
            var total = 0L
            while (true) {
                val read = read(buffer)
                if (read < 0) break
                total += read
                if (total > limit) throw IOException("Download exceeds its signed size")
                digest.update(buffer, 0, read)
                output?.write(buffer, 0, read)
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
