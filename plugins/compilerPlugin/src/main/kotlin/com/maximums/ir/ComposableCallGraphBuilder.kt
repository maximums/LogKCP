package com.maximums.ir

import org.jetbrains.kotlin.ir.IrElement
import org.jetbrains.kotlin.ir.declarations.IrFunction
import org.jetbrains.kotlin.ir.declarations.IrModuleFragment
import org.jetbrains.kotlin.ir.expressions.IrCall
import org.jetbrains.kotlin.ir.util.hasAnnotation
import org.jetbrains.kotlin.ir.visitors.IrVisitorVoid
import org.jetbrains.kotlin.ir.visitors.acceptChildrenVoid
import org.jetbrains.kotlin.ir.visitors.acceptVoid
import org.jetbrains.kotlin.name.FqName

/**
 * Builds a call graph of @Composable functions defined in the current module.
 * Only tracks calls between user-defined composables (not library composables).
 */
class ComposableCallGraphBuilder {

    companion object {
        val COMPOSABLE_FQ_NAME = FqName("androidx.compose.runtime.Composable")
    }

    /**
     * Adjacency list: caller -> set of callees (both must be user-defined composables).
     */
    private val graph = mutableMapOf<IrFunction, MutableSet<IrFunction>>()

    /**
     * Set of all @Composable functions defined in the module.
     */
    private val moduleFunctions = mutableSetOf<IrFunction>()

    fun build(moduleFragment: IrModuleFragment): Map<IrFunction, Set<IrFunction>> {
        // Pass 1: collect all @Composable functions defined in this module
        moduleFragment.acceptVoid(ComposableFunctionCollector())

        // Pass 2: for each composable, find calls to other module-defined composables
        for (function in moduleFunctions) {
            function.acceptVoid(CallCollector(function))
        }

        return graph
    }

    /**
     * Collects all @Composable functions defined in the module.
     */
    private inner class ComposableFunctionCollector : IrVisitorVoid() {
        override fun visitElement(element: IrElement) {
            element.acceptChildrenVoid(this)
        }

        override fun visitFunction(declaration: IrFunction) {
            if (declaration.hasAnnotation(COMPOSABLE_FQ_NAME)) {
                moduleFunctions.add(declaration)
                graph.getOrPut(declaration) { mutableSetOf() }
            }
            super.visitFunction(declaration)
        }
    }

    /**
     * For a given composable function, collects all calls to other module-defined composables.
     */
    private inner class CallCollector(private val caller: IrFunction) : IrVisitorVoid() {
        override fun visitElement(element: IrElement) {
            element.acceptChildrenVoid(this)
        }

        override fun visitCall(expression: IrCall) {
            val callee = expression.symbol.owner
            if (callee in moduleFunctions && callee != caller) {
                graph.getOrPut(caller) { mutableSetOf() }.add(callee)
            }
            super.visitCall(expression)
        }
    }
}
