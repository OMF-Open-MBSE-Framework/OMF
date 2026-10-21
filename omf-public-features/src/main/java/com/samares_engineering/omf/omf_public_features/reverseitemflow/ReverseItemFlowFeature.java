/*******************************************************************************
 * @copyright Copyright (c) 2022-2026 Quentin Cespédès
 * @Licence: EPL 2.0
 * @Author: Quentin Cespédès
 * @since 0.0.0
 ******************************************************************************/
package com.samares_engineering.omf.omf_public_features.reverseitemflow;

import com.samares_engineering.omf.omf_core_framework.feature.SimpleFeature;
import com.samares_engineering.omf.omf_core_framework.feature.registrables.actions.UIAction;
import com.samares_engineering.omf.omf_public_features.reverseitemflow.actions.ReverseItemFlowsAction;

import java.util.List;

public class ReverseItemFlowFeature extends SimpleFeature {

    public ReverseItemFlowFeature() {
        super("Reverse Item Flows");
    }

    @Override
    public List<UIAction> initFeatureActions() {
        return List.of(new ReverseItemFlowsAction());
    }
}
