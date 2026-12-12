package com.maxai.jarvis.util

import android.view.accessibility.AccessibilityNodeInfo
import com.maxai.jarvis.data.model.CustomStep
import com.maxai.jarvis.data.remote.GeminiRestClient
import com.maxai.jarvis.data.repository.AccessibilityRepository
import com.maxai.jarvis.data.security.GeminiKeyManager
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.util.IdentityHashMap

class AccessibilitySelectorResilienceTest {

    private val ownPkg = "com.maxai.assistant"
    private val boundsMap = IdentityHashMap<AccessibilityNodeInfo, NodeTreeParser.NodeBounds>()

    private fun buildParserWithRoots(vararg roots: AccessibilityNodeInfo): NodeTreeParser {
        val repo = object : AccessibilityRepository() {
            override fun useAllWindowRoots(block: (List<AccessibilityNodeInfo>) -> Unit) {
                block(roots.toList())
            }
        }
        val keyManager = mock(GeminiKeyManager::class.java)
        `when`(keyManager.getApiKey()).thenReturn(null)
        return NodeTreeParser(repo, keyManager, GeminiRestClient.shared).apply {
            obtainNodeOverride = { it }
            recycleNodeOverride = {}
            boundsReaderOverride = { boundsMap[it] }
        }
    }

    private fun mockNode(
        pkg: String = "com.example.chat",
        id: String? = null,
        text: String? = null,
        desc: String? = null,
        className: String = "android.widget.TextView",
        clickable: Boolean = false,
        editable: Boolean = false,
        password: Boolean = false,
        bounds: NodeTreeParser.NodeBounds = NodeTreeParser.NodeBounds(0, 0, 100, 100),
        children: List<AccessibilityNodeInfo> = emptyList(),
        parent: AccessibilityNodeInfo? = null
    ): AccessibilityNodeInfo {
        val node = mock(AccessibilityNodeInfo::class.java)
        boundsMap[node] = bounds
        `when`(node.packageName).thenReturn(pkg)
        `when`(node.viewIdResourceName).thenReturn(id)
        `when`(node.text).thenReturn(text)
        `when`(node.contentDescription).thenReturn(desc)
        `when`(node.className).thenReturn(className)
        `when`(node.isClickable).thenReturn(clickable)
        `when`(node.isLongClickable).thenReturn(false)
        `when`(node.isEditable).thenReturn(editable)
        `when`(node.isPassword).thenReturn(password)
        `when`(node.childCount).thenReturn(children.size)
        `when`(node.parent).thenReturn(parent)
        children.forEachIndexed { idx, child ->
            `when`(node.getChild(idx)).thenReturn(child)
        }
        return node
    }

    @Test
    fun `normalization and resourceId suffix helpers handle OEM punctuation and package prefixes`() {
        assertEquals("send now", NodeTreeParser.normalizeSelectorText("  Send!!  Now... "))
        assertEquals("wi fi", NodeTreeParser.normalizeSelectorText("Wi-Fi"))
        assertEquals(":id/btn_send", NodeTreeParser.extractResourceIdSuffix("com.whatsapp.w4b:id/btn_send"))
        assertEquals(":id/btn_send", NodeTreeParser.extractResourceIdSuffix("btn_send"))
        assertEquals("button", NodeTreeParser.extractSimpleClassName("android.widget.Button"))
    }

    @Test
    fun `candidate scorer prioritizes tier, exactness, clickability, className, and proximity`() {
        val labelNode = mockNode(clickable = false)
        val distantBtn = mockNode(clickable = true)
        val closeBtn = mockNode(clickable = true)

        val winner = NodeTreeParser.selectBestCandidate(
            listOf(
                NodeTreeParser.SelectorCandidate(labelNode, tier = 2, exactMatch = true, actionable = false, classMatched = false, distanceSq = 10),
                NodeTreeParser.SelectorCandidate(distantBtn, tier = 2, exactMatch = true, actionable = true, classMatched = true, distanceSq = 9000),
                NodeTreeParser.SelectorCandidate(closeBtn, tier = 2, exactMatch = true, actionable = true, classMatched = true, distanceSq = 25)
            )
        )
        assertSame(closeBtn, winner)
    }

    @Test
    fun `findNodeByStep recovers across OEM package resourceId drift via id suffix`() {
        val driftedSend = mockNode(
            pkg = "com.whatsapp.w4b",
            id = "com.whatsapp.w4b:id/send_btn",
            className = "android.widget.ImageButton",
            clickable = true,
            bounds = NodeTreeParser.NodeBounds(900, 1800, 1020, 1920)
        )
        val root = mockNode(pkg = "com.whatsapp.w4b", children = listOf(driftedSend))
        `when`(root.findAccessibilityNodeInfosByViewId("com.whatsapp:id/send_btn")).thenReturn(emptyList())

        val parser = buildParserWithRoots(root)
        val step = CustomStep(
            packageName = "com.whatsapp",
            className = "android.widget.ImageButton",
            resourceId = "com.whatsapp:id/send_btn",
            text = null,
            contentDescription = null,
            x = 950,
            y = 1850
        )

        val matched = parser.findNodeByStep(step, ownPkg)
        assertSame(driftedSend, matched)
    }

    @Test
    fun `findNodeByStep falls back to normalized text, contentDescription, and bounds proximity`() {
        val headerLabel = mockNode(
            id = "com.vendor:id/title",
            text = "Send",
            className = "android.widget.TextView",
            clickable = false,
            bounds = NodeTreeParser.NodeBounds(20, 50, 200, 120)
        )
        val clickableSend = mockNode(
            id = "com.vendor:id/action_send_v2",
            text = "Send >",
            className = "android.widget.Button",
            clickable = true,
            bounds = NodeTreeParser.NodeBounds(800, 1900, 1020, 2020)
        )
        val attachDesc = mockNode(
            id = "com.vendor:id/clip_v3",
            desc = "Attach Media!",
            className = "android.widget.ImageButton",
            clickable = true,
            bounds = NodeTreeParser.NodeBounds(120, 1900, 240, 2020)
        )
        val unlabeledBoundsTarget = mockNode(
            id = null,
            text = null,
            desc = null,
            className = "android.widget.ImageView",
            clickable = true,
            bounds = NodeTreeParser.NodeBounds(420, 700, 620, 860)
        )
        val root = mockNode(
            pkg = "com.vendor.chat",
            children = listOf(headerLabel, clickableSend, attachDesc, unlabeledBoundsTarget)
        )
        val parser = buildParserWithRoots(root)

        val textMatched = parser.findNodeByStep(
            CustomStep("com.vendor.chat", "android.widget.Button", "com.vendor:id/old_send", "Send", null, 880, 1950),
            ownPkg
        )
        assertSame(clickableSend, textMatched)

        val descMatched = parser.findNodeByStep(
            CustomStep("com.vendor.chat", "android.widget.ImageButton", "com.vendor:id/old_clip", "MissingText", "Attach media", 180, 1960),
            ownPkg
        )
        assertSame(attachDesc, descMatched)

        val boundsMatched = parser.findNodeByStep(
            CustomStep("com.vendor.chat", "android.widget.ImageView", null, null, null, 500, 780),
            ownPkg
        )
        assertSame(unlabeledBoundsTarget, boundsMatched)
    }

    @Test
    fun `findNodeByStep halts strictly on sensitive banking and password nodes`() = runTest {
        val secretBtn = mockNode(
            pkg = "com.phonepe.app",
            id = "com.phonepe.app:id/pay",
            text = "Pay",
            clickable = true
        )
        val bankRoot = mockNode(pkg = "com.phonepe.app", children = listOf(secretBtn))
        val bankParser = buildParserWithRoots(bankRoot)
        assertNull(
            bankParser.findNodeByStep(
                CustomStep("com.phonepe.app", "android.widget.Button", "com.phonepe.app:id/pay", "Pay", "Pay", 500, 500),
                ownPkg
            )
        )

        val passwordInput = mockNode(
            pkg = "com.example.login",
            id = "com.example.login:id/pin",
            text = "1234",
            desc = "PIN",
            password = true,
            clickable = true,
            bounds = NodeTreeParser.NodeBounds(100, 300, 500, 400)
        )
        val loginRoot = mockNode(pkg = "com.example.login", children = listOf(passwordInput))
        val loginParser = buildParserWithRoots(loginRoot)
        assertNull(
            loginParser.findNodeByStep(
                CustomStep("com.example.login", null, null, "1234", "PIN", 300, 350),
                ownPkg
            )
        )
    }
}
