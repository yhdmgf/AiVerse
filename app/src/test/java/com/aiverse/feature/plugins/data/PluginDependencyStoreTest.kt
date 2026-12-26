package com.aiverse.feature.plugins.data

import com.aiverse.feature.plugins.domain.newmodel.PluginDependency
import com.aiverse.feature.plugins.domain.newmodel.PluginRuntime
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PluginDependencyStoreTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun runtime(manifest: File): PluginRuntime = PluginRuntime(
        pluginId = "aiverse.demo",
        type = "node",
        installDir = File(tmp.root, "installed/aiverse.demo"),
        entryFile = File(tmp.root, "installed/aiverse.demo/index.mjs"),
        command = listOf("node", "index.mjs"),
        dependencies = PluginDependency("npm", manifest)
    )

    @Test
    fun packageManager_defaultsToPnpm_forMissingOrInvalidValue() {
        assertEquals(PluginPackageManager.PNPM, PluginPackageManager.fromId(null))
        assertEquals(PluginPackageManager.PNPM, PluginPackageManager.fromId(""))
        assertEquals(PluginPackageManager.PNPM, PluginPackageManager.fromId("yarn"))
        assertEquals(PluginPackageManager.PNPM, PluginPackageManager.fromId("pnpm"))
        assertEquals(PluginPackageManager.NPM, PluginPackageManager.fromId(" NPM "))
    }

    @Test
    fun npmFingerprint_keepsLegacyValue_andPnpmIsSeparated() {
        val manifest = File(tmp.root, "package.json").apply { writeText("""{"dependencies":{"x":"1"}}""") }
        File(tmp.root, "pnpm-lock.yaml").writeText("lockfileVersion: '9.0'\n")
        val store = PluginDependencyStore(tmp.root)
        val runtime = runtime(manifest)

        assertEquals("npm 指纹应保持旧值", store.fingerprint(runtime), store.fingerprint(runtime, "npm"))
        assertNotEquals("pnpm 必须使用独立缓存指纹", store.fingerprint(runtime, "npm"), store.fingerprint(runtime, "pnpm"))
    }

    @Test
    fun pnpmLock_changesPnpmFingerprintOnly() {
        val manifest = File(tmp.root, "package.json").apply { writeText("""{"dependencies":{"x":"1"}}""") }
        val lock = File(tmp.root, "pnpm-lock.yaml").apply { writeText("lockfileVersion: '9.0'\n") }
        val store = PluginDependencyStore(tmp.root)
        val runtime = runtime(manifest)
        val npmBefore = store.fingerprint(runtime, "npm")
        val pnpmBefore = store.fingerprint(runtime, "pnpm")

        lock.writeText("lockfileVersion: '9.0'\n# changed\n")

        assertEquals("npm 不应受 pnpm-lock 变化影响", npmBefore, store.fingerprint(runtime, "npm"))
        assertNotEquals("pnpm 应随 pnpm-lock 变化", pnpmBefore, store.fingerprint(runtime, "pnpm"))
    }


    @Test
    fun installPnpmResult_movesNodeModulesIntoPluginDir_andMarksFingerprint() {
        val store = PluginDependencyStore(tmp.root)
        val pluginDir = File(tmp.root, "installed/aiverse.demo").apply { mkdirs() }
        val staging = File(tmp.root, "staging").apply { mkdirs() }
        val packageDir = File(staging, "node_modules/is-number").apply { mkdirs() }
        File(packageDir, "index.js").writeText("module.exports = 7")

        store.installPnpmResult(pluginDir, staging, "fp-1")

        val nodeModules = File(pluginDir, "node_modules")
        assertTrue(nodeModules.isDirectory)
        assertTrue(File(nodeModules, "is-number/index.js").isFile)
        assertEquals("fp-1", File(nodeModules, PluginDependencyStore.PNPM_FINGERPRINT_FILE).readText().trim())
        assertFalse(staging.exists())
        assertTrue(store.isPnpmReady(pluginDir, "fp-1"))
        assertFalse(store.isPnpmReady(pluginDir, "fp-2"))
        assertFalse("pnpm 不写入宿主依赖缓存", store.directory("aiverse.demo", "fp-1").exists())
    }

    @Test
    fun installPnpmResult_replacesLegacyNodeModulesSymlink() {
        val store = PluginDependencyStore(tmp.root)
        val pluginDir = File(tmp.root, "installed/aiverse.demo").apply { mkdirs() }
        val legacyCache = File(tmp.root, "legacy-node_modules").apply { mkdirs() }
        java.nio.file.Files.createSymbolicLink(
            File(pluginDir, "node_modules").toPath(),
            legacyCache.toPath()
        )
        val staging = File(tmp.root, "staging").apply { mkdirs() }
        File(staging, "node_modules/pkg").mkdirs()

        store.installPnpmResult(pluginDir, staging, "fp-2")

        assertTrue("旧软链应被真实目录替换", File(pluginDir, "node_modules").isDirectory)
        assertFalse(File(pluginDir, "node_modules").toPath().let { java.nio.file.Files.isSymbolicLink(it) })
        assertTrue("旧缓存目录不应被误删", legacyCache.isDirectory)
    }

    @Test
    fun staging_copiesPnpmLockOnlyWhenPnpmSelected() {
        val manifest = File(tmp.root, "package.json").apply { writeText("""{"dependencies":{"x":"1"}}""") }
        File(tmp.root, "pnpm-lock.yaml").writeText("lockfileVersion: '9.0'\n")
        val store = PluginDependencyStore(tmp.root)
        val runtime = runtime(manifest)

        val npmStaging = store.createStaging(runtime, "npm")
        assertTrue(File(npmStaging, "package.json").isFile)
        assertFalse("npm 准备目录不应复制 pnpm-lock", File(npmStaging, "pnpm-lock.yaml").exists())

        val pnpmStaging = store.createStaging(runtime, "pnpm")
        assertTrue(File(pnpmStaging, "package.json").isFile)
        assertTrue("pnpm 准备目录应复制 pnpm-lock", File(pnpmStaging, "pnpm-lock.yaml").isFile)
    }
}