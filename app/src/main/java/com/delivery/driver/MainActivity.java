package com.delivery.driver;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

public class MainActivity extends AppCompatActivity {

    private static final int REQ_LOCATION = 100;
    private static final int REQ_BG_LOCATION = 101;
    private static final int REQ_NOTIFICATIONS = 102;

    private boolean isTracking = false;
    private String currentStatus = "available"; // available or busy
    private boolean receiverRegistered = false;

    private TextView tvStatus, tvCoords;
    private Button btnAvailable, btnBusy, btnToggleTracking;

    private final BroadcastReceiver locationReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            double lat = intent.getDoubleExtra(DriverLocationService.EXTRA_LAT, 0);
            double lng = intent.getDoubleExtra(DriverLocationService.EXTRA_LNG, 0);
            tvCoords.setText("الموقع: " + String.format("%.5f", lat) + ", " + String.format("%.5f", lng));
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        tvStatus = findViewById(R.id.tvStatus);
        tvCoords = findViewById(R.id.tvCoords);
        btnAvailable = findViewById(R.id.btnAvailable);
        btnBusy = findViewById(R.id.btnBusy);
        btnToggleTracking = findViewById(R.id.btnToggleTracking);

        btnAvailable.setOnClickListener(v -> updateDriverStatus("available", "الحالة الحالية: فاضي 🟢"));
        btnBusy.setOnClickListener(v -> updateDriverStatus("busy", "الحالة الحالية: مشغول 🔴"));

        btnToggleTracking.setOnClickListener(v -> {
            if (!isTracking) {
                startLocationUpdates();
            } else {
                stopLocationUpdates();
            }
        });
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (!receiverRegistered) {
            IntentFilter filter = new IntentFilter(DriverLocationService.ACTION_LOCATION_UPDATE);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(locationReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
            } else {
                registerReceiver(locationReceiver, filter);
            }
            receiverRegistered = true;
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (receiverRegistered) {
            unregisterReceiver(locationReceiver);
            receiverRegistered = false;
        }
    }

    private void updateDriverStatus(String status, String displayText) {
        currentStatus = status;
        tvStatus.setText(displayText);

        Intent intent = new Intent(this, DriverLocationService.class);
        intent.setAction(DriverLocationService.ACTION_UPDATE_STATUS);
        intent.putExtra(DriverLocationService.EXTRA_STATUS, status);
        if (isTracking) {
            ContextCompat.startForegroundService(this, intent);
        } else {
            startService(intent);
        }
        Toast.makeText(this, "تم تحديث الحالة", Toast.LENGTH_SHORT).show();
    }

    private void startLocationUpdates() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION},
                    REQ_LOCATION);
            return;
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.POST_NOTIFICATIONS},
                    REQ_NOTIFICATIONS);
            return;
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                && ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.ACCESS_BACKGROUND_LOCATION},
                    REQ_BG_LOCATION);
        }

        Intent intent = new Intent(this, DriverLocationService.class);
        intent.setAction(DriverLocationService.ACTION_START);
        intent.putExtra(DriverLocationService.EXTRA_STATUS, currentStatus);
        ContextCompat.startForegroundService(this, intent);

        isTracking = true;
        btnToggleTracking.setText("إيقاف البث المباشر");
    }

    private void stopLocationUpdates() {
        Intent intent = new Intent(this, DriverLocationService.class);
        intent.setAction(DriverLocationService.ACTION_STOP);
        startService(intent);
        stopService(new Intent(this, DriverLocationService.class));

        isTracking = false;
        btnToggleTracking.setText("تشغيل البث المباشر للموقع");
        tvCoords.setText("الموقع: متوقف");
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_LOCATION) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startLocationUpdates();
            } else {
                Toast.makeText(this, "يجب السماح بالوصول للموقع لتشغيل التتبع", Toast.LENGTH_LONG).show();
            }
        } else if (requestCode == REQ_NOTIFICATIONS || requestCode == REQ_BG_LOCATION) {
            startLocationUpdates();
        }
    }
}
