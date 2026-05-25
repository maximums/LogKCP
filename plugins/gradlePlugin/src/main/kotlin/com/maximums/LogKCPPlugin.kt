package com.maximums

import com.maximums.BuildConfig.logkcpVersion
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.create
import org.gradle.kotlin.dsl.dependencies

class LogKCPPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
//        val setup = {
            if (extensions.findByName(LOGKCP_EXT_NAME) == null) {
                extensions.create(LOGKCP_EXT_NAME, LogKCPExtension::class)
            }
            pluginManager.apply(LogKCPKotlinPlugin::class.java)
//        }
//        pluginManager.withPlugin("org.jetbrains.kotlin.jvm") { setup() }
//        pluginManager.withPlugin("org.jetbrains.kotlin.android") { setup() }
    }

    companion object {
        const val LOGKCP_EXT_NAME = "logkcp"
    }
}
