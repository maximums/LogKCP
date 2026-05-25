package com.maximums.ir

import org.jetbrains.kotlin.backend.common.extensions.IrGenerationExtension
import org.jetbrains.kotlin.backend.common.extensions.IrPluginContext
import org.jetbrains.kotlin.cli.common.messages.CompilerMessageSeverity
import org.jetbrains.kotlin.cli.common.messages.MessageCollector
import org.jetbrains.kotlin.ir.declarations.IrModuleFragment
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
            buildComposableCallGraph(moduleFragment)
        }
    }

    private fun buildComposableCallGraph(moduleFragment: IrModuleFragment) {
        val graph = ComposableCallGraphBuilder().build(moduleFragment)
        if (graph.isEmpty()) return

        // Console output
        val textOutput = ComposableCallGraphPrinter.toText(graph)
        messageCollector.report(CompilerMessageSeverity.WARNING, textOutput)

        // Text output to irDump file (overwrite, not append)
        irDumpFilePath?.let { path ->
            val file = File(path)
            file.parentFile?.mkdirs()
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
