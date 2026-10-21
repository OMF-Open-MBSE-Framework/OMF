/*******************************************************************************
 * @copyright Copyright (c) 2026 Quentin Cespédès
 * @Licence: EPL 2.0
 * @since 0.0.0
 ******************************************************************************/
package com.samares_engineering.omf.omf_core_framework.feature.registrables.itemregisterer.nonprojectonly

import com.samares_engineering.omf.omf_core_framework.errors.exceptions.core.FeatureRegisteringException
import com.samares_engineering.omf.omf_core_framework.feature.FeatureRegisterer
import com.samares_engineering.omf.omf_core_framework.feature.OMFFeature
import com.samares_engineering.omf.omf_core_framework.feature.registrables.itemregisterer.FeatureItemRegisterer
import com.samares_engineering.omf.omf_core_framework.feature.registrables.simulationsignal.SimulationSignalDispatcher
import com.samares_engineering.omf.omf_core_framework.feature.registrables.simulationsignal.engine.SimulationSignalEngine

class SimulationSignalEngineFeatureItemRegisterer : FeatureItemRegisterer<SimulationSignalEngine> {

    private var featureRegisterer: FeatureRegisterer? = null
    private val registeredFeatureItems = mutableListOf<SimulationSignalEngine>()

    override fun init(featureRegisterer: FeatureRegisterer) {
        this.featureRegisterer = featureRegisterer
    }

    override fun registerFeatureItems(items: List<SimulationSignalEngine>) {
        try {
            items.forEach { registerFeatureItem(it) }
        } catch (e: Exception) {
            throw FeatureRegisteringException("Unable to register simulation signal engines", e)
        }
    }

    override fun unregisterFeatureItems(items: List<SimulationSignalEngine>) {
        try {
            items.forEach { unregisterFeatureItem(it) }
        } catch (e: Exception) {
            throw FeatureRegisteringException("Unable to unregister simulation signal engines", e)
        }
    }

    override fun registerFeatureItem(item: SimulationSignalEngine) {
        SimulationSignalDispatcher.getInstance().registerEngine(item)
        registeredFeatureItems.add(item)
    }

    override fun unregisterFeatureItem(item: SimulationSignalEngine) {
        SimulationSignalDispatcher.getInstance().unregisterEngine(item)
        registeredFeatureItems.remove(item)
    }

    override fun registerFeatureItems(feature: OMFFeature) {
        registerFeatureItems(feature.getSimulationSignalEngines())
    }

    override fun unregisterFeatureItems(feature: OMFFeature) {
        unregisterFeatureItems(feature.getSimulationSignalEngines())
    }

    override fun getFeatureRegisterer(): FeatureRegisterer =
        featureRegisterer ?: throw IllegalStateException("FeatureRegisterer not initialized")

    override fun setFeatureRegisterer(featureRegisterer: FeatureRegisterer) {
        this.featureRegisterer = featureRegisterer
    }

    override fun getRegisteredFeatureItems(): List<SimulationSignalEngine> = registeredFeatureItems
}
