package com.bilitv.helper;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class PackageEventReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        String data = intent.getDataString();
        if (data != null && data.contains("com.bilitv.tv")) {
            Intent launch = new Intent(context, MainActivity.class);
            launch.putExtra("auto_remove", intent.getAction() != null
                    && intent.getAction().equals(Intent.ACTION_PACKAGE_ADDED));
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            try {
                context.startActivity(launch);
            } catch (Exception ignored) {
            }
        }
    }
}
