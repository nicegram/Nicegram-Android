package org.telegram.messenger;

import org.telegram.messenger.regular.BuildConfig;
import org.telegram.utils.twidget.WidgetEngineService;

import dagger.hilt.android.HiltAndroidApp;

@HiltAndroidApp
public class ApplicationLoaderImpl extends ApplicationLoader {
    // region ng NCG-13661: trace provider installation before Firebase is safe to use
    private final app.nicegram.ProviderStartupBoundary providerStartup = new app.nicegram.ProviderStartupBoundary();

    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(base);
        providerStartup.begin();
    }
    // endregion ng NCG-13661

    @Override
    public void onCreate() {
        final String providerTiming = providerStartup.end(); // ng NCG-13661
        if (WidgetEngineService.isEngineProcess()) { // ng NCG-13481
            return;
        }
        super.onCreate();
        if (providerTiming != null) app.nicegram.StartupBreadcrumbKt.recordStartupBreadcrumb(providerTiming); // ng NCG-13661
    }

    @Override
    protected String onGetApplicationId() {
        return BuildConfig.APPLICATION_ID;
    }
}
