package com.delivery.driver;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.location.Location;
import android.os.Build;
import android.os.IBinder;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.ActivityCompat;
import androidx.core.app.NotificationCompat;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

public class DriverLocationService extends Service {

    public static final String ACTION_START = "com.delivery.driver.action.START";
    public static final String ACTION_STOP = "com.delivery.driver.action.STOP";
    public static final String ACTION_UPDATE_STATUS = "com.delivery.driver.action.UPDATE_STATUS";
    public static final String ACTION_LOCATION_UPDATE = "com.delivery.driver.action.LOCATION_UPDATE";

    public static final String EXTRA_STATUS = "extra_status";
    public static final String EXTRA_LAT = "extra_lat";
    public static final String EXTRA_LNG = "extra_lng";

    private static final String FIREBASE_URL = "https://deliverytracker-6c9e0-default-rtdb.firebaseio.com";
    private static final String CHANNEL_ID = "driver_live_channel";
    private static final int NOTIFICATION_ID = 2001;

    private FusedLocationProviderClient fusedLocationClient;
    private LocationCallback locationCallback;
    private String currentStatus = "available";
    private boolean isRequesting = false;

    @Override
    public void onCreate() {
        super.onCreate();
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);
        createNotificationChannel();

        locationCallback = new LocationCallback() {
            @Override
            public void onLocationResult(@NonNull LocationResult locationResult) {
                for (Location location : locationResult.getLocations()) {
                    double lat = location.getLatitude();
                    double lng = location.getLongitude();

                    Intent broadcast = new Intent(ACTION_LOCATION_UPDATE);
                    broadcast.setPackage(getPackageName());
                    broadcast.putExtra(EXTRA_LAT, lat);
                    broadcast.putExtra(EXTRA_LNG, lng);
                    sendBroadcast(broadcast);

                    sendToFirebase(lat, lng, currentStatus);
                }
            }
        };
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null) {
            String action = intent.getAction();
            String status = intent.getStringExtra(EXTRA_STATUS);
            if (status != null && !status.isEmpty()) {
                currentStatus = status;
            }

            if (ACTION_STOP.equals(action)) {
                stopLocationUpdates();
                stopForeground(STOP_FOREGROUND_REMOVE);
                stopSelf();
                return START_NOT_STICKY;
            }

            if (ACTION_UPDATE_STATUS.equals(action)) {
                sendStatusOnlyToFirebase(currentStatus);
                if (!isRequesting) {
                    stopSelf();
                    return START_NOT_STICKY;
                }
            }
        }

        startAsForeground();
        startLocationUpdates();
        return START_STICKY;
    }

    private void startAsForeground() {
        Notification notification = new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("مشوار - بث موقع السائق")
                .setContentText("البث المباشر نشط في الخلفية")
                .setSmallIcon(android.R.drawable.ic_menu_mylocation)
                .setOngoing(true)
                .build();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
    }

    private void startLocationUpdates() {
        if (isRequesting) return;
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }

        LocationRequest locationRequest = new LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 5000)
                .setMinUpdateIntervalMillis(3000)
                .build();

        fusedLocationClient.requestLocationUpdates(locationRequest, locationCallback, Looper.getMainLooper());
        isRequesting = true;
    }

    private void stopLocationUpdates() {
        if (locationCallback != null) {
            fusedLocationClient.removeLocationUpdates(locationCallback);
        }
        isRequesting = false;
    }

    private void sendToFirebase(double lat, double lng, String status) {
        new Thread(() -> {
            try {
                URL url = new URL(FIREBASE_URL + "/driver.json");
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("PUT");
                conn.setRequestProperty("Content-Type", "application/json");
                conn.setDoOutput(true);
                String json = "{\"lat\":" + lat + ",\"lng\":" + lng + ",\"status\":\"" + status + "\",\"updated\":" + System.currentTimeMillis() + "}";
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(json.getBytes("UTF-8"));
                }
                conn.getResponseCode();
                conn.disconnect();
            } catch (Exception e) {
                e.printStackTrace();
            }
        }).start();
    }

    private void sendStatusOnlyToFirebase(String status) {
        new Thread(() -> {
            try {
                URL url = new URL(FIREBASE_URL + "/driver/status.json");
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("PUT");
                conn.setRequestProperty("Content-Type", "application/json");
                conn.setDoOutput(true);
                String json = "\"" + status + "\"";
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(json.getBytes("UTF-8"));
                }
                conn.getResponseCode();
                conn.disconnect();
            } catch (Exception e) {
                e.printStackTrace();
            }
        }).start();
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "تتبع السائق المباشر",
                    NotificationManager.IMPORTANCE_LOW
            );
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }

    @Override
    public void onDestroy() {
        stopLocationUpdates();
        super.onDestroy();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
