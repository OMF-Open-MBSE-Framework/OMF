/*******************************************************************************
 * @copyright Copyright (c) 2022-2023 Samares-Engineering
 * @Licence: EPL 2.0
 * @Author: Quentin Cespédès, Clément Mezerette, Hugo Stinson, Calliopé Danton Laloy
 * @since 0.0.0
 ******************************************************************************/
package com.samares_engineering.omf.omf_example_plugin;

import com.samares_engineering.omf.omf_core_framework.errormanagement2.logging.OMFLogger;
import com.samares_engineering.omf.omf_core_framework.feature.OMFFeature;
import com.samares_engineering.omf.omf_core_framework.feature.registrables.actions.configurators.implementations.OMFBrowserConfigurator;
import com.samares_engineering.omf.omf_core_framework.feature.registrables.actions.configurators.implementations.OMFDiagramConfigurator;
import com.samares_engineering.omf.omf_core_framework.feature.registrables.actions.configurators.implementations.OMFMainMenuConfigurator;
import com.samares_engineering.omf.omf_core_framework.listeners.IListenerManager;
import com.samares_engineering.omf.omf_core_framework.listeners.ListenerManager;
import com.samares_engineering.omf.omf_core_framework.listeners.listeners.ProjectListener;
import com.samares_engineering.omf.omf_core_framework.plugin.AOMFPlugin;
import com.samares_engineering.omf.omf_core_framework.ui.environmentoptions.OMFPropertyOptionsGroup;
import com.samares_engineering.omf.omf_core_framework.ui.projectoptions.FeatureProjectOptionsConfigurator;
import com.samares_engineering.omf.omf_example_plugin.features.connection.ConnectionFeatureExample;
import com.samares_engineering.omf.omf_example_plugin.features.derivedproperty.DerivedPropertyExample;
import com.samares_engineering.omf.omf_example_plugin.features.display.EnhancedDisplayFeature;
import com.samares_engineering.omf.omf_example_plugin.features.miscergo.MiscErgonomicFeature;
import com.samares_engineering.omf.omf_example_plugin.features.optionsexample.OptionsExampleFeature;
import com.samares_engineering.omf.omf_example_plugin.features.actionshowcase.ActionShowcaseFeature;
import com.samares_engineering.omf.omf_example_plugin.features.stateactionfeature.StateActionExample;
import com.samares_engineering.omf.omf_example_plugin.features.sysmlv2_explo.SysMLV2Feature;
import com.samares_engineering.omf.omf_public_features.activablefeatureoption.FeatureActivationFromOptionFeature;
import com.samares_engineering.omf.omf_public_features.clonefeature.CloneElementFeature;
import com.samares_engineering.omf.omf_public_features.featuredeactivation.FeaturesDeactivationFeature;
import com.samares_engineering.omf.omf_public_features.mcp_hugo.McpServerFeature;
import com.samares_engineering.omf.omf_public_features.mcp_quentin.DefaultMCPFeature;
import com.samares_engineering.omf.omf_public_features.partblock_hyperttext.HyperLinkFeature;
import com.samares_engineering.omf.smart_private.privatefeaturelibrary.patterncreation.PatternCreationFeature;

import java.util.ArrayList;
import java.util.List;

public class OMFExamplePlugin extends AOMFPlugin {
    @Override
    public List<OMFFeature> initFeatures() {
        List<OMFFeature> features = new ArrayList<>();
        List<OMFFeature> featuresToDeactivateByDefaultOnStartUp = List.of(
                new ConnectionFeatureExample(),
                new PatternCreationFeature(),
                new StateActionExample(),
                // Quentin's MCP server (unauthenticated): off at start-up, switch it on in the feature activation options
                new DefaultMCPFeature()
        );
        features.addAll(featuresToDeactivateByDefaultOnStartUp);
        features.addAll(List.of(
                new FeaturesDeactivationFeature(),
                new SysMLV2Feature(),
                //USEFUL
                new EnhancedDisplayFeature(),
                new HyperLinkFeature(),
//                new LockSafeFeature(),
                new DerivedPropertyExample(),
  //              new APIServerFeature("http://localhost", 9850),
//
//                //USEFUL for Modeling
//                new StereotypesFeature(),
                new MiscErgonomicFeature(),
                new CloneElementFeature(),
//                new ConnectionFeatureExample(),
//                new PatternCreationFeature(),
//                new StateActionExample(),

//
//                //Examples
//                new GroupElementFeature(),
 //               new SysMLBasicFeature(),

//                new SandboxFeature(),
 //               new GeneratePluginModelArchi(),
//                new ErrorManagementFeatureExample(),
//                new GeneratePluginModelArchi(),
//                new SysmlGptExploFeature(),
//                new TemplateFeature(),
//                new DiagramListenerFeature(),
//                new ElementSpecificationExample(),
//                new ExportDiagramImagesFeature(),
//                new FeatureExample(),

                new OptionsExampleFeature(),
                new ActionShowcaseFeature(),
                new McpServerFeature(),

                // Default deactivation of features
                new FeatureActivationFromOptionFeature()
                        .onStartupDeactivate(featuresToDeactivateByDefaultOnStartUp)
        ));
        return features;
    }

    @Override
    public void onPluginInit() {
        // QA only (-Domf.example.warnAtStartup=true): a warning notification raised while MagicDraw starts, before
        // its main window exists. OMF writes it to the system console and shows it once the window is up.
        if (Boolean.getBoolean("omf.example.warnAtStartup")) {
            OMFLogger.warnToNotification("Example plugin: warning raised during start-up, before the MagicDraw window existed.");
        }
    }

    @Override
    public OMFBrowserConfigurator initFeatureRegisteringBrowserConfigurator() {
        return new OMFBrowserConfigurator();
    }

    @Override
    public OMFDiagramConfigurator initFeatureRegisteringDiagramConfigurator() {
        return new OMFDiagramConfigurator();
    }

    @Override
    public OMFMainMenuConfigurator initFeatureRegisteringMainMenuConfigurator() {
        return new OMFMainMenuConfigurator();
    }

    @Override
    public OMFPropertyOptionsGroup initFeatureRegisteringEnvironmentOptionGroup() {
        return new OMFPropertyOptionsGroup("omf.example.plugin", "OMF Example Plugin");
    }

    @Override
    public FeatureProjectOptionsConfigurator initFeatureRegisteringProjectOptionGroup() {
        return FeatureProjectOptionsConfigurator.getInstance();
    }

    @Override
    public ProjectListener initProjectListener() {
        return new ProjectListener(this);
    }

    @Override
    public IListenerManager initListenerManager() {
        return ListenerManager.getInstance();
    }
}
