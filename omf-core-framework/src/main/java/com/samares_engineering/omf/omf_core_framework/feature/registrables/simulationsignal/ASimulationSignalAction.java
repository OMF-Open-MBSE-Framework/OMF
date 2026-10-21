/*******************************************************************************
 * @copyright Copyright (c) 2026 Quentin Cespédès
 * @Licence: EPL 2.0
 * @since 0.0.0
 ******************************************************************************/
package com.samares_engineering.omf.omf_core_framework.feature.registrables.simulationsignal;

import com.samares_engineering.omf.omf_core_framework.feature.OMFFeature;
import com.samares_engineering.omf.omf_core_framework.feature.registrables.simulationsignal.engine.ASimulationSignalEngine;
import com.samares_engineering.omf.omf_core_framework.feature.registrables.simulationsignal.engine.SimulationSignalEngine;

/**
 * Base class for simulation signal actions (same JVM field pattern as {@code ALiveAction}).
 */
public abstract class ASimulationSignalAction implements SimulationSignalAction {

    protected SimulationSignalEngine simulationSignalEngine;
    public String id = "";
    public boolean isActivated = true;

    protected ASimulationSignalAction() {
        this.id = getClass().getSimpleName();
    }

    protected ASimulationSignalAction(String id) {
        this.id = id;
    }

    @Override
    public final boolean matches(SimulationSignalEvent event) {
        return isActivated && eventMatches(event);
    }

    protected abstract boolean eventMatches(SimulationSignalEvent event);

    @Override
    public boolean isActivated() {
        return isActivated;
    }

    @Override
    public void setActivated(boolean activated) {
        isActivated = activated;
    }

    @Override
    public String getId() {
        return id;
    }

    @Override
    public boolean isBlocking() {
        return false;
    }

    @Override
    public void setSimulationSignalEngine(SimulationSignalEngine engine) {
        this.simulationSignalEngine = engine;
    }

    @Override
    public SimulationSignalEngine getSimulationSignalEngine() {
        return simulationSignalEngine;
    }

    protected OMFFeature getFeature() {
        return ((ASimulationSignalEngine) simulationSignalEngine).getFeature();
    }
}
