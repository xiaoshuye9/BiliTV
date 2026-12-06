package com.bilitv.tv;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.widget.Toast;

public class InstallResultReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        String message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
        if (status == PackageInstaller.STATUS_SUCCESS) {
            Toast.makeText(context, "安装完成", Toast.LENGTH_SHORT).show();
        } else if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Toast.makeText(context, "请在系统安装器中确认安装", Toast.LENGTH_LONG).show();
        } else {
            Toast.makeText(context, "安装失败：" + (message == null ? status : message), Toast.LENGTH_LONG).show();
        }
    }
}
