package org.telegram.messenger;

import org.telegram.messenger.regular.BuildConfig;
import org.telegram.utils.twidget.WidgetEngineService;

import dagger.hilt.android.HiltAndroidApp;

@HiltAndroidApp
public class ApplicationLoaderImpl extends ApplicationLoader {
    @Override
    public void onCreate() {
        if (WidgetEngineService.isEngineProcess()) { // ng NCG-13481
            return;
        }
        super.onCreate();
    }

    @Override
    protected String onGetApplicationId() {
        return BuildConfig.APPLICATION_ID;
    }
}
