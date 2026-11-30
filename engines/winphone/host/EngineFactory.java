// SPDX-License-Identifier: GPL-3.0-only
package io.github.eriark.abyssme.wp7;

import android.app.Activity;
import androidx.core.app.CoreComponentFactory;
import android.content.Intent;

public class EngineFactory extends CoreComponentFactory {
    private android.app.Application application;

    @Override public android.app.Application instantiateApplication(ClassLoader loader, String name)
            throws InstantiationException, IllegalAccessException, ClassNotFoundException {
        application = super.instantiateApplication(loader, name);
        return application;
    }

    @Override public Activity instantiateActivity(ClassLoader app, String name, Intent intent)
            throws InstantiationException, IllegalAccessException, ClassNotFoundException {
        if (name.equals("io.github.eriark.abyssme.wp7.runtime.Open") || name.equals("io.github.eriark.abyssme.wp7.runtime.Player")) {
            ClassLoader engine = EngineLoader.load(application, intent.getStringExtra("installed"));
            return super.instantiateActivity(engine, name, intent);
        }
        return super.instantiateActivity(app, name, intent);
    }
}
