package com.maximums.ir

import org.jetbrains.kotlin.ir.declarations.IrFunction
import org.jetbrains.kotlin.ir.util.fqNameWhenAvailable

/**
 * Formats a composable call graph for text (console) and DOT (graphviz file) output.
 */
object ComposableCallGraphPrinter {

    private fun displayName(function: IrFunction): String {
        return function.fqNameWhenAvailable?.asString() ?: function.name.asString()
    }

    /**
     * Produces a human-readable text representation of the call graph.
     *
     * Example:
     * ```
     * === Composable Call Graph ===
     * HomeScreen -> Header, UserList, Footer
     * UserList -> UserCard
     * Header (no composable calls)
     * =============================
     * ```
     */
    fun toText(graph: Map<IrFunction, Set<IrFunction>>): String {
        if (graph.isEmpty()) return "=== Composable Call Graph ===\n(no composable functions found)\n============================="

        val sb = StringBuilder()
        sb.appendLine("=== Composable Call Graph ===")

        val sorted = graph.entries.sortedBy { displayName(it.key) }
        for ((caller, callees) in sorted) {
            val callerName = displayName(caller)
            if (callees.isEmpty()) {
                sb.appendLine("$callerName (no composable calls)")
            } else {
                val calleeNames = callees
                    .sortedBy { displayName(it) }
                    .joinToString(", ") { displayName(it) }
                sb.appendLine("$callerName -> $calleeNames")
            }
        }

        sb.appendLine("=============================")
        return sb.toString()
    }

    /**
     * Produces a DOT/graphviz representation of the call graph.
     *
     * Example:
     * ```
     * digraph ComposableCallGraph {
     *     rankdir=LR;
     *     node [shape=box, style=rounded];
     *     "HomeScreen" -> "Header";
     *     "HomeScreen" -> "UserList";
     * }
     * ```
     */
    fun toDot(graph: Map<IrFunction, Set<IrFunction>>): String {
        val sb = StringBuilder()
        sb.appendLine("digraph ComposableCallGraph {")
        sb.appendLine("    rankdir=LR;")
        sb.appendLine("    node [shape=box, style=rounded];")

        val sorted = graph.entries.sortedBy { displayName(it.key) }
        for ((caller, callees) in sorted) {
            val callerName = displayName(caller)
            if (callees.isEmpty()) {
                // Ensure isolated nodes still appear in the graph
                sb.appendLine("    \"$callerName\";")
            } else {
                for (callee in callees.sortedBy { displayName(it) }) {
                    sb.appendLine("    \"$callerName\" -> \"${displayName(callee)}\";")
                }
            }
        }

        sb.appendLine("}")
        return sb.toString()
    }
}
