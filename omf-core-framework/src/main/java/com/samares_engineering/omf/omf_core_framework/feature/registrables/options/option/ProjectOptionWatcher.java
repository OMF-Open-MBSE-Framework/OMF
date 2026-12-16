/*******************************************************************************
 * @copyright Copyright (c) 2022-2026 Samares-Engineering
 * @Licence: EPL 2.0
 * @Author:   Quentin Cespédès, Clément Mezerette, Hugo Stinson, Calliopé Danton Laloy
 * @since     2.3.1
 ******************************************************************************/

package com.samares_engineering.omf.omf_core_framework.feature.registrables.options.option;

import com.nomagic.magicdraw.core.options.ProjectOptions;
import com.nomagic.magicdraw.properties.Property;

import java.beans.PropertyChangeEvent;
import java.beans.PropertyChangeListener;
import java.util.List;
import java.util.Objects;

/**
 * Listens to one project's options on behalf of one project option, and tells the option's listeners when
 * that option's value changes in that project.
 * <p>
 * MagicDraw has no listener per project option: {@code ProjectOptions.addPropertyChangeListener} hears every
 * change to any project option of that project, with events whose shape OMF does not rely on. The watcher
 * reads the option's value again on each event and forwards only a real change, as a
 * {@link PropertyChangeEvent} whose source is the project's {@link ProjectOptions} (a
 * {@code ProjectProvider}: {@code getProject()} names the project), whose property name is the option's id,
 * and whose old and new values are the option's values before and after.
 */
final class ProjectOptionWatcher implements PropertyChangeListener {

    private final ProjectOptions projectOptions;
    private final String propertyId;
    private final List<AOptionListener> listeners;
    private Object lastValue;

    /**
     * @param listeners the option's listeners, read on each change, so that listeners added later are told too
     */
    ProjectOptionWatcher(ProjectOptions projectOptions, String propertyId, List<AOptionListener> listeners) {
        this.projectOptions = projectOptions;
        this.propertyId = propertyId;
        this.listeners = listeners;
        this.lastValue = currentValue();
    }

    /**
     * Takes the option's current value as the reference without telling anyone: after the project's stored
     * options are loaded, the value read when the watcher was created was only the default.
     */
    void resync() {
        lastValue = currentValue();
    }

    @Override
    public void propertyChange(PropertyChangeEvent event) {
        Object newValue = currentValue();
        if (Objects.deepEquals(newValue, lastValue)) return;
        Object oldValue = lastValue;
        lastValue = newValue;
        PropertyChangeEvent change = new PropertyChangeEvent(projectOptions, propertyId, oldValue, newValue);
        // A copy: a listener may remove itself while being told.
        for (AOptionListener listener : List.copyOf(listeners)) {
            listener.propertyChange(change);
        }
    }

    ProjectOptions getProjectOptions() {
        return projectOptions;
    }

    private Object currentValue() {
        Property property = projectOptions.getProperty(ProjectOptions.PROJECT_GENERAL_PROPERTIES, propertyId);
        return property == null ? null : property.getValue();
    }
}
