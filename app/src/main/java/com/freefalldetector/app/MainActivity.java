package com.freefalldetector.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.widget.SeekBar;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.freefalldetector.app.databinding.ActivityMainBinding;

public class MainActivity extends AppCompatActivity implements SensorEventListener {

    private ActivityMainBinding binding;
    private SensorManager sensorManager;
    private Sensor accelerometer;
    private EventAdapter eventAdapter;
    private SharedPreferences sharedPreferences;

    private static final String PREFS_NAME = "FreefallPrefs";
    private static final String KEY_SENSITIVITY = "sensitivity_level";

    // Detection thresholds
    private float freefallThreshold = 3.0f;   // below = freefall (m/s²)
    private float impactThreshold   = 20.0f;  // above = impact  (m/s²)

    // Sensitivity presets: {freefallThreshold, impactThreshold}
    private final float[][] sensitivityLevels = {
            {2.0f, 25.0f},   // 0 = ALACSONY
            {3.0f, 20.0f},   // 1 = NORMÁL
            {4.5f, 15.0f}    // 2 = MAGAS
    };
    private final String[] sensitivityNames = {"ALACSONY", "NORMÁL", "MAGAS"};

    // State
    private boolean isInFreefall = false;
    private long freefallStartTime = 0L;
    private float freefallPeakAccel = 9.81f;
    private long lastImpactTime = 0L;
    private static final long IMPACT_COOLDOWN_MS = 1500L;

    // Smoothing
    private float smoothedMagnitude = 9.81f;
    private static final float SMOOTHING = 0.2f;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        sharedPreferences = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);

        setupSensor();
        setupUI();
        loadSettings();
    }

    private void setupSensor() {
        sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        if (sensorManager != null) {
            accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        }
    }

    private void setupUI() {
        // RecyclerView
        eventAdapter = new EventAdapter();
        LinearLayoutManager layoutManager = new LinearLayoutManager(this);
        layoutManager.setReverseLayout(true);
        layoutManager.setStackFromEnd(false);
        binding.eventsList.setLayoutManager(layoutManager);
        binding.eventsList.setAdapter(eventAdapter);

        // Clear button
        binding.clearButton.setOnClickListener(v -> eventAdapter.clearEvents());

        // Sensitivity seekbar
        binding.sensitivityBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                updateSensitivity(progress);
                if (fromUser) {
                    saveSettings(progress);
                }
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
    }

    private void updateSensitivity(int level) {
        freefallThreshold = sensitivityLevels[level][0];
        impactThreshold   = sensitivityLevels[level][1];
        binding.sensitivityLabel.setText(sensitivityNames[level]);
        binding.sensitivityBar.setProgress(level);
    }

    private void saveSettings(int level) {
        sharedPreferences.edit().putInt(KEY_SENSITIVITY, level).apply();
    }

    private void loadSettings() {
        int savedLevel = sharedPreferences.getInt(KEY_SENSITIVITY, 1); // Alapértelmezett: NORMÁL (1)
        updateSensitivity(savedLevel);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (accelerometer != null) {
            sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_FASTEST);
        }
        binding.statusText.setText("AKTÍV");
        binding.statusText.setTextColor(getColor(R.color.accent_green));
        binding.statusDot.setBackgroundResource(R.drawable.dot_active);
    }

    @Override
    protected void onPause() {
        super.onPause();
        sensorManager.unregisterListener(this);
        binding.statusText.setText("SZÜNET");
        binding.statusText.setTextColor(getColor(R.color.status_paused));
        binding.statusDot.setBackgroundResource(R.drawable.dot_paused);
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event.sensor.getType() != Sensor.TYPE_ACCELEROMETER) return;

        float x = event.values[0];
        float y = event.values[1];
        float z = event.values[2];

        float magnitude = (float) Math.sqrt(x * x + y * y + z * z);

        // Exponential moving average smoothing
        smoothedMagnitude = SMOOTHING * magnitude + (1 - SMOOTHING) * smoothedMagnitude;

        updateSpeedDisplay(smoothedMagnitude, x, y, z);

        long now = System.currentTimeMillis();

        // --- FREEFALL DETECTION ---
        if (smoothedMagnitude < freefallThreshold) {
            if (!isInFreefall) {
                isInFreefall = true;
                freefallStartTime = now;
                freefallPeakAccel = smoothedMagnitude;
            } else {
                if (smoothedMagnitude < freefallPeakAccel) {
                    freefallPeakAccel = smoothedMagnitude;
                }
            }
        } else {
            if (isInFreefall) {
                isInFreefall = false;
                long duration = now - freefallStartTime;
                if (duration > 100) {
                    final DetectedEvent freefallEvent = new DetectedEvent(
                            DetectedEvent.EventType.FREEFALL,
                            freefallPeakAccel,
                            freefallStartTime,
                            duration
                    );
                    runOnUiThread(() -> {
                        eventAdapter.addEvent(freefallEvent);
                        binding.eventsList.scrollToPosition(0);
                    });
                    vibrateShort();
                }
            }
        }

        // --- IMPACT DETECTION ---
        if (smoothedMagnitude > impactThreshold && !isInFreefall) {
            if (now - lastImpactTime > IMPACT_COOLDOWN_MS) {
                lastImpactTime = now;
                final DetectedEvent impactEvent = new DetectedEvent(
                        DetectedEvent.EventType.IMPACT,
                        smoothedMagnitude,
                        now,
                        0
                );
                runOnUiThread(() -> {
                    eventAdapter.addEvent(impactEvent);
                    binding.eventsList.scrollToPosition(0);
                    flashImpact();
                });
                vibrateImpact();
            }
        }
    }

    private void updateSpeedDisplay(float mag, float x, float y, float z) {
        runOnUiThread(() -> {
            binding.speedValue.setText(String.format("%.2f", mag));
            binding.axisX.setText(String.format("%+.2f", x));
            binding.axisY.setText(String.format("%+.2f", y));
            binding.axisZ.setText(String.format("%+.2f", z));

            int progress = (int) Math.min(200, Math.max(0, mag * 10));
            binding.gforceBar.setProgress(progress);

            float g = mag / 9.81f;
            binding.gforceLabel.setText(String.format("%.2f G", g));

            if (mag < freefallThreshold) {
                binding.speedValue.setTextColor(getColor(R.color.freefall_color));
            } else if (mag > impactThreshold) {
                binding.speedValue.setTextColor(getColor(R.color.impact_color));
            } else {
                binding.speedValue.setTextColor(getColor(R.color.text_primary));
            }
        });
    }

    private void flashImpact() {
        binding.speedValue.animate()
                .scaleX(1.2f).scaleY(1.2f)
                .setDuration(80)
                .withEndAction(() ->
                        binding.speedValue.animate()
                                .scaleX(1f).scaleY(1f)
                                .setDuration(150)
                                .start())
                .start();
    }

    @SuppressWarnings("deprecation")
    private void vibrateShort() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                VibratorManager vm = (VibratorManager) getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
                if (vm != null) {
                    vm.getDefaultVibrator().vibrate(VibrationEffect.createOneShot(100, 80));
                }
            } else {
                Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
                if (v != null) v.vibrate(100);
            }
        } catch (Exception ignored) {}
    }

    @SuppressWarnings("deprecation")
    private void vibrateImpact() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                VibratorManager vm = (VibratorManager) getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
                if (vm != null) {
                    vm.getDefaultVibrator().vibrate(
                            VibrationEffect.createWaveform(new long[]{0, 80, 60, 120}, -1));
                }
            } else {
                Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
                if (v != null) v.vibrate(new long[]{0, 80, 60, 120}, -1);
            }
        } catch (Exception ignored) {}
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {}

    @Override
    protected void onDestroy() {
        super.onDestroy();
        sensorManager.unregisterListener(this);
    }
}
