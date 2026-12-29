package com.delivery.driver;

import android.Manifest;
import android.content.pm.PackageManager;
import android.location.Location;
import android.os.Bundle;
import android.os.Looper;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

public class MainActivity extends AppCompatActivity {

    private static final String FIREBASE_URL = "https://deliverytracker-6c9e0-default-rtdb.firebaseio.com";


    private FusedLocationProviderClient fusedLocationClient;
    private LocationCallback locationCallback;
    private boolean isTracking = false;
    private String currentStatus = "available"; // available or busy

    private TextView tvStatus, tvCoords;
    private Button btnAvailable, btnBusy, btnToggleTracking;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        tvStatus = findViewById(R.id.tvStatus);
        tvCoords = findViewById(R.id.tvCoords);
        btnAvailable = findViewById(R.id.btnAvailable);
        btnBusy = findViewById(R.id.btnBusy);
        btnToggleTracking = findViewById(R.id.btnToggleTracking);

        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);

        btnAvailable.setOnClickListener(v -> updateDriverStatus("available", "الحالة الحالية: فاضي 🟢"));
        btnBusy.setOnClickListener(v -> updateDriverStatus("busy", "الحالة الحالية: مشغول 🔴"));

        btnToggleTracking.setOnClickListener(v -> {
            if (!isTracking) {
                startLocationUpdates();
            } else {
                stopLocationUpdates();
            }
        });

        locationCallback = new LocationCallback() {
            @Override
            public void onLocationResult(@NonNull LocationResult locationResult) {
                for (Location location : locationResult.getLocations()) {
                    double lat = location.getLatitude();
                    double lng = location.getLongitude();
                    tvCoords.setText("الموقع: " + String.format("%.5f", lat) + ", " + String.format("%.5f", lng));
                    sendToFirebase(lat, lng, currentStatus);
                }
            }
        };
    }

    private void updateDriverStatus(String status, String displayText) {
        currentStatus = status;
        tvStatus.setText(displayText);
        sendStatusOnlyToFirebase(status);
        Toast.makeText(this, "تم تحديث الحالة", Toast.LENGTH_SHORT).show();
    }

    private void startLocationUpdates() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, 100);
            return;
        }
        LocationRequest locationRequest = new LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 5000)
                .setMinUpdateIntervalMillis(3000)
                .build();
        fusedLocationClient.requestLocationUpdates(locationRequest, locationCallback, Looper.getMainLooper());
        isTracking = true;
        btnToggleTracking.setText("إيقاف البث المباشر");
    }

    private void stopLocationUpdates() {
        fusedLocationClient.removeLocationUpdates(locationCallback);
        isTracking = false;
        btnToggleTracking.setText("تشغيل البث المباشر للموقع");
        tvCoords.setText("الموقع: متوقف");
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

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 100 && grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startLocationUpdates();
        } else {
            Toast.makeText(this, "يجب السماح بالوصول للموقع لتشغيل التتبع", Toast.LENGTH_LONG).show();
        }
    }
}
