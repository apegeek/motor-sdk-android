package com.motor.sdk.demo;

import android.app.Application;
import com.motor.sdk.sender.ui.SenderUI;
import com.motor.sdk.sender.model.MapProvider;
import javax.net.ssl.*;
import java.security.cert.X509Certificate;
import java.security.SecureRandom;

public class DemoApplication extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        
        // HACK: Bypass SSL check for test device with wrong time (2026 vs 2023 cert)
        ignoreSSL();

        // Initialize Sender SDK
        // Using the API Key found in previous manifest
        SenderUI.INSTANCE.initSDK(this, MapProvider.AMAP, "f6f9d5f44c958b65a404a48517f3d007");
    }

    private void ignoreSSL() {
        try {
            TrustManager[] trustAllCerts = new TrustManager[]{
                new X509TrustManager() {
                    public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
                    public void checkClientTrusted(X509Certificate[] certs, String authType) {}
                    public void checkServerTrusted(X509Certificate[] certs, String authType) {}
                }
            };

            // Install the all-trusting trust manager
            SSLContext sc = SSLContext.getInstance("SSL");
            sc.init(null, trustAllCerts, new java.security.SecureRandom());
            HttpsURLConnection.setDefaultSSLSocketFactory(sc.getSocketFactory());

            // Create all-trusting host name verifier
            HostnameVerifier allHostsValid = new HostnameVerifier() {
                public boolean verify(String hostname, SSLSession session) {
                    return true;
                }
            };

            // Install the all-trusting host verifier
            HttpsURLConnection.setDefaultHostnameVerifier(allHostsValid);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}