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
    fun packageManager_defaultsToNpm_forMissingOrInvalidValue() {
        assertEquals(PluginPackageManager.NPM, PluginPackageManager.fromId(null))
        assertEquals(PluginPackageManager.NPM, PluginPackageManager.fromId(""))
        assertEquals(PluginPackageManager.NPM, PluginPackageManager.fromId("yarn"))
        assertEquals(PluginPackageManager.PNPM, PluginPackageManager.fromId("pnpm"))
        assertEquals(PluginPackageManager.NPM, PluginPackageManager.fromId(" NPM "))
    }

    @Test
    fun npmFingerprint_keepsLegacyValue_andPnpmIsSeparated() {
        val manifest = File(tmp.root, "package.json").apply { writeText("""{"dependencies":{"x":"1"}}""") }
        File(tmp.root, "pnpm-lock.yaml").writeText("lockfileVersion: '9.0'\n")
        val store = PluginDependencyStore(tmp.root)
        val runtime = runtime(manifest)

        assertEquals("默认 npm 指纹应保持旧值", store.fingerprint(runtime), store.fingerprint(runtime, "npm"))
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