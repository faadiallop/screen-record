package com.kitsumed.shizucallrecorder.services.recording.auto

/**
 * FORK: whether [matches] holds for [root] or anything below it. Looks at no more than [limit] nodes, and at nothing in
 * a branch for which [skip] holds.
 */
internal fun <T> anyInTree(
    root: T,
    limit: Int,
    children: (T) -> Sequence<T>,
    skip: (T) -> Boolean,
    matches: (T) -> Boolean,
): Boolean {
    val waiting = ArrayDeque(listOf(root))
    var looked = 0
    while (waiting.isNotEmpty() && looked < limit) {
        val node = waiting.removeFirst()
        looked++
        if (skip(node)) continue
        if (matches(node)) return true
        waiting.addAll(children(node))
    }
    return false
}
