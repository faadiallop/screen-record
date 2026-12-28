package com.kitsumed.shizucallrecorder.services.recording.auto

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TreeSearchTest {
    private class Node(val name: String, vararg val children: Node)

    private fun search(root: Node, limit: Int = 100) = anyInTree(
        root, limit, children = { it.children.asSequence() }, skip = { it.name == "page" }, matches = { it.name == "address" }
    )

    @Test
    fun aNestedNodeIsFound() {
        assertTrue(search(Node("window", Node("page"), Node("bar", Node("button"), Node("address")))))
    }

    @Test
    fun aWebPageIsNotSearched() {
        assertFalse(search(Node("window", Node("page", Node("address")), Node("bar"))))
    }

    @Test
    fun theSearchStopsAtTheLimit() {
        assertFalse(search(Node("window", Node("a"), Node("b"), Node("address")), limit = 3))
    }
}
