/*******************************************************************************
 * @copyright Copyright (c) 2022-2026 Samares-Engineering
 * @Licence: EPL 2.0
 ******************************************************************************/

package com.samares_engineering.omf.omf_public_features.mcp_reflective

import com.nomagic.magicdraw.core.Application
import com.nomagic.magicdraw.core.Project
import com.nomagic.magicdraw.sysml.SysMLProjectTemplateDescriptor
import com.samares_engineering.omf.omf_core_framework.utils.profile.Profile

/**
 * Creates a SysML project using MagicDraw's built-in SysML template (profiles + customization).
 *
 * [SysMLProjectTemplateDescriptor.createProject] forwards to
 * `ProjectSaveService.saveProjectOnTask(project, directory, fileName)`, which builds
 * `{directory}{fileName}.mdzip`. The first argument is the folder, the second the name without extension.
 */
internal object SysMLProjectBootstrap {

    fun create(directory: String, projectName: String): Project {
        val descriptor = SysMLProjectTemplateDescriptor()
        descriptor.createProject(directory, projectName)
        val project = Application.getInstance().projectsManager.activeProject
            ?: throw IllegalStateException("SysML project was not created")
        Profile.getInstance(project).getSysml()
        Profile.getInstance(project).getMDCustomSysml()
        return project
    }
}
