package com.maximums.ir

import org.jetbrains.kotlin.backend.common.extensions.IrGenerationExtension
import org.jetbrains.kotlin.backend.common.extensions.IrPluginContext
import org.jetbrains.kotlin.cli.common.messages.CompilerMessageSeverity
import org.jetbrains.kotlin.cli.common.messages.MessageCollector
import org.jetbrains.kotlin.ir.IrElement
import org.jetbrains.kotlin.ir.declarations.IrDeclaration
import org.jetbrains.kotlin.ir.declarations.IrDeclarationWithName
import org.jetbrains.kotlin.ir.declarations.IrFunction
import org.jetbrains.kotlin.ir.declarations.IrModuleFragment
import org.jetbrains.kotlin.ir.declarations.IrSimpleFunction
import org.jetbrains.kotlin.ir.declarations.IrValueParameter
import org.jetbrains.kotlin.ir.expressions.IrCall
import org.jetbrains.kotlin.ir.expressions.IrFunctionExpression
import org.jetbrains.kotlin.ir.expressions.IrGetValue
import org.jetbrains.kotlin.ir.expressions.IrRawFunctionReference
import org.jetbrains.kotlin.ir.expressions.IrRichFunctionReference
import org.jetbrains.kotlin.ir.util.fqNameWhenAvailable
import org.jetbrains.kotlin.ir.util.hasAnnotation
import org.jetbrains.kotlin.ir.visitors.IrVisitorVoid
import org.jetbrains.kotlin.ir.visitors.acceptChildrenVoid
import org.jetbrains.kotlin.name.FqName
import java.io.File

class LogKCPIrGenerationExtension(
    private val messageCollector: MessageCollector,
    private val callGraphFilePath: String? = null,
    private val irDumpFilePath: String? = null
) : IrGenerationExtension {
    override fun generate(moduleFragment: IrModuleFragment, pluginContext: IrPluginContext) {
        val irTransformer = LogKCPTransformer(pluginContext)
        moduleFragment.transform(irTransformer, null)

        if (callGraphFilePath != null) {
            val callGraph: MutableMap<IrSimpleFunction, MutableSet<IrDeclaration>> = mutableMapOf()
            val collector = CallGraphVisitor(context = pluginContext, callGraph)
            moduleFragment.acceptChildrenVoid(collector)
            buildComposableCallGraph(moduleFragment, callGraph)
        }
    }

    private fun buildComposableCallGraph(moduleFragment: IrModuleFragment, callGraph: MutableMap<IrSimpleFunction, MutableSet<IrDeclaration>>) {
        val graph = ComposableCallGraphBuilder().build(moduleFragment)
        if (graph.isEmpty()) return

        // Console output
        val textOutput = ComposableCallGraphPrinter.toText(graph)
        messageCollector.report(CompilerMessageSeverity.WARNING, textOutput)

        // Text output to irDump file (overwrite, not append)
        irDumpFilePath?.let { path ->
            val result = buildString {
                callGraph.forEach { entry ->
                    appendLine("${entry.key.name} -----> ${entry.value.map { it.extractGraphName()}}")
                }
            }
            val file = File(path)
            val myFile = File("${path.dropLast(4)}-my.txt")
            file.parentFile?.mkdirs()
            myFile.parentFile?.mkdirs()
            myFile.writeText(result)
            file.writeText(textOutput)
        }

        // DOT file output
        callGraphFilePath?.let { path ->
            val file = File(path)
            file.parentFile?.mkdirs()
            file.writeText(ComposableCallGraphPrinter.toDot(graph))
        }
    }
}

class CallGraphVisitor(
    private val context: IrPluginContext,
    // Widened to IrDeclaration to cleanly allow IrValueParameter slots in the dependency set
    val callGraph: MutableMap<IrSimpleFunction, MutableSet<IrDeclaration>>,
) : IrVisitorVoid() {

    private var currentCaller: IrSimpleFunction? = null

    override fun visitElement(element: IrElement) {
        element.acceptChildrenVoid(this)
    }

    override fun visitSimpleFunction(declaration: IrSimpleFunction) {
        if (declaration.isNamedComposable) {
            val previousCaller = currentCaller
            currentCaller = declaration

            callGraph.getOrPut(declaration, ::mutableSetOf)

            try {
                declaration.acceptChildrenVoid(this)
            } finally {
                currentCaller = previousCaller
            }
        } else {
            declaration.acceptChildrenVoid(this)
        }
    }

    override fun visitCall(expression: IrCall) {
        val callee = expression.symbol.owner
        val caller = currentCaller

        if (caller!= null) {
            when {
                // SCENARIO 1: Invocation of a slot parameter (e.g., slot4.invoke())
                callee.name.asString() == "invoke" -> {
                    val receiver = expression.dispatchReceiver
                    if (receiver is IrGetValue) {
                        val valueParameter = receiver.symbol.owner as? IrValueParameter
                        if (valueParameter!= null && valueParameter.isComposableSlot) {
                            // Add the actual parameter declaration as a dependency
                            callGraph[caller]?.add(valueParameter)
                        }
                    }
                }

                // SCENARIO 2: Direct call to another named Composable function
                callee is IrSimpleFunction && callee.isNamedComposable &&!callee.isCoreCompose -> {
                    callGraph[caller]?.add(callee)
                }
            }
        }

        expression.acceptChildrenVoid(this)
    }

    // Capture explicit Composable function references (e.g., ::MyComposable)
    override fun visitRawFunctionReference(expression: IrRawFunctionReference) {
        super.visitRawFunctionReference(expression)
    }

    override fun visitRichFunctionReference(expression: IrRichFunctionReference) {
        super.visitRichFunctionReference(expression)
    }

    private val IrSimpleFunction.isNamedComposable: Boolean
        get() = hasAnnotation(FqName(COMPOSE)) &&
                !name.isSpecial &&
                !name.asString().contains('$') // CORRECTED: Exclude synthetic wrappers

    private val IrSimpleFunction.isCoreCompose: Boolean
        get() = fqNameWhenAvailable?.startsWith(FqName(COMPOSE_RUNTIME)) == true

    private val IrValueParameter.isComposableSlot: Boolean
        get() = hasAnnotation(FqName(COMPOSE)) ||
                type.hasAnnotation(FqName(COMPOSE)) // CORRECTED: Only track annotated slot lambdas

    companion object {
        private const val COMPOSE = "androidx.compose.runtime.Composable"
        private const val COMPOSE_RUNTIME = "androidx.compose.runtime"
    }
}

fun IrDeclaration.extractGraphName(): String {
    return when (this) {
        // 1. Handle named Composable functions
        is IrSimpleFunction -> {
            // Retrieve the fully qualified name (e.g., "com.example.MyScreen")
            this.fqNameWhenAvailable?.asString()?: this.name.asString()
        }

        // 2. Handle Composable slot parameters (e.g., "slot4: @Composable () -> Unit")
        is IrValueParameter -> {
            // Retrieve the parent declaration context
            val parent = this.parent
            val parentName = if (parent is IrSimpleFunction) {
                parent.fqNameWhenAvailable?.asString()?: parent.name.asString()
            } else {
                "UnknownParent"
            }

            // Format as "com.example.MyContainer.slot4"
            "$parentName.${this.name.asString()}"
        }

        // 3. Fallback for any other declarations with names (classes, properties, etc.)
        is IrDeclarationWithName -> {
            this.name.asString()
        }

        // 4. Ultimate fallback for unnamed declarations
        else -> {
            this.toString()
        }
    }
}
