// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.wp7;

import android.app.Activity;
import androidx.core.app.CoreComponentFactory;
import android.content.Intent;

public class EngineFactory extends CoreComponentFactory {
    private android.app.Application application;
    private boolean controlsRegistered;

    @Override public android.app.Application instantiateApplication(ClassLoader loader, String name)
            throws InstantiationException, IllegalAccessException, ClassNotFoundException {
        application = super.instantiateApplication(loader, name);
        return application;
    }

    @Override public Activity instantiateActivity(ClassLoader app, String name, Intent intent)
            throws InstantiationException, IllegalAccessException, ClassNotFoundException {
        if (name.equals(EngineLoader.ENTRY) || name.equals("io.github.eriark.abyssme.wp7.runtime.Player")) {
            String id = intent.getStringExtra("installed");
            ClassLoader engine = EngineLoader.load(application, id, () -> new Wp7Library().game(application, id));
            if (!controlsRegistered) {
                application.registerActivityLifecycleCallbacks(new Wp7Controls());
                controlsRegistered = true;
            }
            return super.instantiateActivity(engine, name, intent);
        }
        return super.instantiateActivity(app, name, intent);
    }
}
