package com.aiverse.feature.plugins.data

import com.aiverse.feature.plugins.domain.newmodel.PluginRuntime
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.FileVisitResult
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest
import java.util.UUID

/**
 * 插件运行时依赖管理。
 *
 * npm / pip 仍使用按插件与依赖指纹隔离的宿主缓存；pnpm 直接依赖容器全局 store 的硬链接共享，
 * 不再把 node_modules 复制到宿主缓存，而是安装完成后放进插件自己的安装目录，并在目录内记录指纹。
 */
class PluginDependencyStore(private val rootDir: File) {
    private val dependenciesDir = File(rootDir, "dependencies")
    private val stagingDir = File(dependenciesDir, ".staging")

    fun fingerprint(runtime: PluginRuntime, packageManager: String = PluginPackageManager.NPM.id): String {
        val tool = runtime.dependencies?.tool.orEmpty()
        // 只有 Node.js 依赖受包管理器影响。npm 不追加标记，保持 npm 缓存指纹不变；
        // pnpm 追加独立标记，避免切到 pnpm 后直接命中旧的 npm 缓存。
        val manager = if (tool == "npm") PluginPackageManager.fromId(packageManager).id else ""
        val input = buildString {
            append(runtime.type).append('\n')
            append(tool).append('\n')
            append(runtime.dependencies?.file?.name.orEmpty()).append('\n')
            if (manager.isNotEmpty() && manager != PluginPackageManager.NPM.id) {
                append("package-manager:").append(manager).append('\n')
            }
            val files = runtime.dependencies?.file?.let { dependencyFiles(it, manager) }.orEmpty()
            files.sortedBy { it.name }.forEach { file ->
                append(file.name).append('\n')
                append(PluginPackageReader.sha256Hex(file.readBytes())).append('\n')
            }
        }
        return PluginPackageReader.sha256Hex(input.toByteArray(Charsets.UTF_8))
    }

    fun directory(pluginId: String, fingerprint: String): File =
        File(File(dependenciesDir, pluginId), fingerprint)

    fun isReady(pluginId: String, fingerprint: String): Boolean {
        val dir = directory(pluginId, fingerprint)
        val marker = File(dir, COMPLETE_MARKER)
        return marker.isFile && dependencyOutput(dir).exists()
    }

    /** pnpm 安装结果直接落在插件安装目录；只检查目录和本地指纹标记，不再写入宿主缓存。 */
    fun isPnpmReady(pluginDir: File, fingerprint: String): Boolean {
        val nodeModules = File(pluginDir, "node_modules")
        val marker = File(nodeModules, PNPM_FINGERPRINT_FILE)
        return nodeModules.isDirectory && marker.isFile &&
            runCatching { marker.readText().trim() == fingerprint }.getOrDefault(false)
    }

    /**
     * 把 pnpm 暂存目录里的 node_modules 移到插件安装目录。
     *
     * 包文件由 pnpm 硬链接到全局 store；这里只搬目录、保留 pnpm 内部的相对符号链接，
     * 不再提交到宿主缓存，也不再在插件目录里放缓存软链。
     */
    fun installPnpmResult(pluginDir: File, staging: File, fingerprint: String) {
        val source = File(staging, "node_modules")
        if (!source.isDirectory) throw IOException("依赖安装结果不存在")
        File(source, PNPM_FINGERPRINT_FILE).writeText("$fingerprint\n")
        val target = File(pluginDir, "node_modules")
        deleteTree(target)
        if (!source.renameTo(target)) throw IOException("无法写入插件依赖目录")
        deleteTree(staging)
    }

    /** 创建独立准备目录，并复制依赖输入；调用方必须在成功后调用 [commit]。 */
    fun createStaging(runtime: PluginRuntime, packageManager: String = PluginPackageManager.NPM.id): File {
        val dir = File(stagingDir, "${runtime.pluginId}-${UUID.randomUUID()}")
        if (!dir.mkdirs()) throw IOException("无法创建依赖暂存目录")
        dependencyFiles(runtime.dependencies?.file, packageManager).forEach { file ->
            file.copyTo(File(dir, file.name), overwrite = true)
        }
        return dir
    }

    fun capture(runtime: PluginRuntime, fingerprint: String): File {
        val source = dependencyOutput(runtime.installDir)
        if (!source.exists()) throw IOException("依赖安装结果不存在")
        val staging = File(stagingDir, "${runtime.pluginId}-${UUID.randomUUID()}")
        if (!staging.mkdirs()) throw IOException("无法创建依赖暂存目录")
        val targetOutput = File(staging, source.name)
        source.copyRecursively(targetOutput, overwrite = true)
        return commit(runtime.pluginId, fingerprint, staging)
    }

    fun link(pluginDir: File, fingerprint: String, pluginId: String) {
        val cached = directory(pluginId, fingerprint)
        if (!isReady(pluginId, fingerprint)) throw IOException("依赖缓存未准备完成")
        val output = dependencyOutput(cached)
        val link = File(pluginDir, output.name)
        deleteTree(link)
        val relative = pluginDir.toPath().relativize(output.toPath())
        Files.createSymbolicLink(link.toPath(), relative)
    }

    fun commit(pluginId: String, fingerprint: String, staging: File): File {
        val target = directory(pluginId, fingerprint)
        target.parentFile?.mkdirs()
        if (isReady(pluginId, fingerprint)) {
            deleteTree(staging)
            return target
        }
        deleteTree(target)
        if (!staging.renameTo(target)) throw IOException("无法提交插件依赖缓存")
        File(target, COMPLETE_MARKER).writeText("$fingerprint\n")
        return target
    }

    fun deletePluginsNotIn(knownPluginIds: Set<String>) {
        dependenciesDir.listFiles().orEmpty()
            .filter { it.name != ".staging" && it.name !in knownPluginIds }
            .forEach(::deleteTree)
    }

    fun cleanupStaging() {
        stagingDir.listFiles().orEmpty().forEach(::deleteTree)
    }

    fun dependencyOutput(root: File): File = File(root, "node_modules").takeIf { it.exists() }
        ?: File(root, ".venv").takeIf { it.exists() }
        ?: File(root, "site-packages")

    fun deleteForPlugin(pluginId: String) {
        deleteTree(File(dependenciesDir, pluginId))
    }

    fun deleteUnreferenced(referenced: Set<Pair<String, String>>) {
        dependenciesDir.listFiles().orEmpty()
            .filter { it.name != ".staging" }
            .forEach { pluginDir ->
                pluginDir.listFiles().orEmpty().forEach { cached ->
                    if (pluginDir.name to cached.name !in referenced) deleteTree(cached)
                }
                if (pluginDir.listFiles().isNullOrEmpty()) pluginDir.delete()
            }
    }

    private fun dependencyFiles(file: File?, packageManager: String = PluginPackageManager.NPM.id): List<File> {
        if (file == null) return emptyList()
        val parent = file.parentFile ?: return listOf(file)
        val names = mutableListOf(
            "package-lock.json",
            "npm-shrinkwrap.json",
            "requirements.lock"
        )
        if (packageManager == PluginPackageManager.PNPM.id) names += "pnpm-lock.yaml"
        return listOf(file) + names.map { File(parent, it) }.filter { it.isFile && it != file }
    }

    private fun deleteTree(file: File) {
        if (!Files.exists(file.toPath(), NOFOLLOW_LINKS)) return
        Files.walkFileTree(file.toPath(), object : SimpleFileVisitor<Path>() {
            override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                Files.deleteIfExists(file)
                return FileVisitResult.CONTINUE
            }

            override fun postVisitDirectory(dir: Path, exc: IOException?): FileVisitResult {
                if (exc != null) throw exc
                Files.deleteIfExists(dir)
                return FileVisitResult.CONTINUE
            }
        })
    }

    companion object {
        const val COMPLETE_MARKER = ".complete"
        const val PNPM_FINGERPRINT_FILE = ".aiverse-pnpm-fingerprint"
    }
}
