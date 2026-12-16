/*******************************************************************************
 * @copyright Copyright (c) 2022-2023 Samares-Engineering
 * @Licence: EPL 2.0
 * @Author:   Quentin Cespédès, Clément Mezerette, Hugo Stinson, Calliopé Danton Laloy
 * @since     0.0.0
 ******************************************************************************/

package com.samares_engineering.omf.omf_core_framework.feature.registrables.actions.annotations;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Retention(RetentionPolicy.RUNTIME)
@Target(value = {ElementType.TYPE})
public @interface MDAction {
    String actionName();
    /**
     * The action's shortcut, in {@link javax.swing.KeyStroke#getKeyStroke(String)} syntax: modifiers then a
     * {@code KeyEvent.VK_} name without its prefix. The elements are joined with spaces, so
     * {@code {"ctrl shift F11"}} and {@code {"ctrl", "shift", "F11"}} are the same shortcut. Empty: no shortcut.
     * A declaration Swing cannot read gives no shortcut and a warning on the system console.
     */
    String[] keyStroke() default {};
    String category();

}
