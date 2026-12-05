package com.bilitv.tv;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import okhttp3.Dns;
import okhttp3.OkHttpClient;

public final class Net {
    private static volatile OkHttpClient client;

    private Net() {
    }

    public static OkHttpClient client() {
        if (client == null) {
            synchronized (Net.class) {
                if (client == null) {
                    client = new OkHttpClient.Builder()
                            .connectTimeout(8, TimeUnit.SECONDS)
                            .readTimeout(15, TimeUnit.SECONDS)
                            .writeTimeout(15, TimeUnit.SECONDS)
                            .callTimeout(20, TimeUnit.SECONDS)
                            .retryOnConnectionFailure(true)
                            .dns(hostname -> {
                                List<InetAddress> all = Dns.SYSTEM.lookup(hostname);
                                List<InetAddress> ipv4 = new ArrayList<>();
                                for (InetAddress address : all) {
                                    if (address instanceof Inet4Address) {
                                        ipv4.add(address);
                                    }
                                }
                                return ipv4.isEmpty() ? all : ipv4;
                            })
                            .build();
                }
            }
        }
        return client;
    }
}
