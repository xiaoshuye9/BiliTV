package com.bilitv.tv;

import android.app.Application;

public class App extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        System.setProperty("java.net.preferIPv4Stack", "true");
        System.setProperty("java.net.preferIPv6Addresses", "false");
        Prefs.init(this);
        Util.applyTheme(this);
        new Thread(() -> {
            try {
                if (Prefs.get("buvid3", "").isEmpty()) {
                    Api.fetchBuvid();
                }
            } catch (Exception ignored) {
            }
        }, "buvid-init").start();
    }
}
