/*******************************************************************************
 * @copyright Copyright (c) 2022-2026 Samares-Engineering
 * @Licence: EPL 2.0
 ******************************************************************************/

package com.samares_engineering.omf.omf_public_features.mcp_reflective

import java.util.Locale

/**
 * Name + type lookup and path scoring for [MCPToolInvoker] browser/selectByName.
 * Pure logic here is covered by [com.samares_engineering.omf.omf_core_framework.feature.bridge.BridgeChecks].
 */
internal object SelectByName {

    data class Request(
        val name: String,
        val typeKey: String,
        val path: List<String>,
    )

    private val TYPE_TO_HUMAN: Map<String, String> = mapOf(
        "package" to "package",
        "block" to "block",
        "iface" to "interfaceblock",
        "usecase" to "usecase",
        "activity" to "activity",
        "state" to "state",
        "signal" to "signal",
        "stm" to "statemachine",
        "actor" to "actor",
    )

    /** A longer human type that contains the expected one but is another kind of element. */
    private val NOT_THE_SAME: Map<String, List<String>> = mapOf(
        "block" to listOf("interface", "constraint", "valuetype"),
        "state" to listOf("machine"),
        "activity" to listOf("diagram", "partition", "parameter"),
        "package" to listOf("diagram"),
    )

    fun parseTypeKey(raw: String?): String? {
        val key = raw?.trim()?.lowercase(Locale.ROOT) ?: return null
        return if (key in TYPE_TO_HUMAN) key else null
    }

    fun parseRequest(arg: Map<*, *>): Request {
        val name = arg["name"] as? String
            ?: throw IllegalArgumentException("selectByName requires name")
        val typeKey = parseTypeKey(arg["type"] as? String)
            ?: throw IllegalArgumentException("selectByName requires a known type")
        val path = parsePath(arg)
        return Request(name.trim(), typeKey, path)
    }

    fun parsePath(arg: Map<*, *>): List<String> {
        val explicit = arg["path"]
        if (explicit is List<*>) {
            return explicit.mapNotNull { it as? String }.map { it.trim() }.filter { it.isNotEmpty() }
        }
        val qname = arg["qualifiedName"] as? String ?: return emptyList()
        return qname.split("::").map { it.trim() }.filter { it.isNotEmpty() }
    }

    fun humanTypeMatches(typeKey: String, humanType: String?): Boolean {
        val expected = TYPE_TO_HUMAN[typeKey] ?: return false
        val actual = normalizeHumanType(humanType)
        if (actual == expected) return true
        // Tolerant: "Block (Stereotyped)", "SysML Activity"... still count, other kinds do not.
        if (!actual.contains(expected)) return false
        return NOT_THE_SAME[typeKey].orEmpty().none { actual.contains(it) }
    }

    fun normalizeHumanType(humanType: String?): String =
        humanType?.lowercase(Locale.ROOT)?.filter { it.isLetter() } ?: ""

    /**
     * [nameChain] is root-first (packages … target), model root excluded.
     * Each path segment matched in order scores +10; extra owners or skipped path segments score −1.
     */
    fun pathScore(nameChain: List<String>, path: List<String>): Int {
        if (path.isEmpty()) return 0
        var pathIndex = 0
        var score = 0
        for (name in nameChain) {
            if (pathIndex < path.size && name == path[pathIndex]) {
                score += 10
                pathIndex++
            } else {
                score -= 1
            }
        }
        while (pathIndex < path.size) {
            score -= 1
            pathIndex++
        }
        return score
    }

    fun winnersByPathScore(
        candidates: List<List<String>>,
        path: List<String>,
    ): List<Int> {
        if (candidates.isEmpty()) return emptyList()
        val scores = candidates.map { pathScore(it, path) }
        val best = scores.maxOrNull() ?: return emptyList()
        return scores.indices.filter { scores[it] == best }
    }
}
