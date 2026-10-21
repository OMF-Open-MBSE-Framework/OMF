/*******************************************************************************
 * @copyright Copyright (c) 2022-2026 Quentin Cespédès
 * @Licence: EPL 2.0
 * @Author: Quentin Cespédès
 * @since 0.0.0
 ******************************************************************************/
package com.samares_engineering.omf.omf_public_features.mergefeature;

import com.samares_engineering.omf.omf_core_framework.feature.SimpleFeature;
import com.samares_engineering.omf.omf_core_framework.feature.registrables.actions.UIAction;
import com.samares_engineering.omf.omf_public_features.mergefeature.actions.MergeBlocksAction;
import com.samares_engineering.omf.omf_public_features.mergefeature.actions.MergeInterfaceBlocksAction;
import com.samares_engineering.omf.omf_public_features.mergefeature.actions.MergePartsAction;
import com.samares_engineering.omf.omf_public_features.mergefeature.actions.MergePortsAction;

import java.util.List;

public class MergeElementFeature extends SimpleFeature {

    public MergeElementFeature() {
        super("Merge Element Feature");
    }

    @Override
    public List<UIAction> initFeatureActions() {
        return List.of(
                new MergePortsAction(),
                new MergePartsAction(),
                new MergeBlocksAction(),
                new MergeInterfaceBlocksAction()
        );
    }
}
