package com.aiverse.feature.agent.domain.tool.picker

import kotlinx.coroutines.async
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AskPickerManagerTest {

    private lateinit var manager: AskPickerManager

    @Before
    fun setUp() {
        manager = AskPickerManager()
    }

    private fun request(id: String, pluginId: String, sessionId: String = "s-1") = PendingPicker(
        id = id,
        title = "选择目标",
        options = listOf(PickerOption("a", "A"), PickerOption("b", "B")),
        sessionId = sessionId,
        pluginId = pluginId
    )

    @Test
    fun cancelForPlugin_settlesOnlyThatPluginsRequests() = runTest {
        val mine = async { manager.awaitPick(request("p1", "plugin.demo")) }
        val others = async { manager.awaitPick(request("p2", "plugin.other")) }

        manager.pendingPicker.filterNotNull().first()
        manager.cancelForPlugin("plugin.demo")

        val cancelled = mine.await()
        assertTrue(cancelled.canceled)
        assertNull(cancelled.selected)

        // 别的插件的请求必须还在，等用户真正选一次
        assertEquals("p2", manager.pendingPicker.value?.id)
        manager.resolve("p2", PickerAnswer(selected = "b"))
        assertEquals("b", others.await().selected)
    }

    @Test
    fun cancelForPlugin_withNoPending_keepsPanelState() = runTest {
        manager.cancelForPlugin("plugin.demo")
        assertNull(manager.pendingPicker.value)
    }
}
