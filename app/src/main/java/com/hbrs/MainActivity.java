package com.hbrs;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.Camera;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.LifecycleOwner;

import com.google.common.util.concurrent.ListenableFuture;
import com.hbrs.Bluetooth.BT_DeviceListActivity;
import com.hbrs.ORB.ORB;

import java.util.concurrent.ExecutionException;

public class MainActivity extends AppCompatActivity {

    ORB orb;
    //test für git commit

    private int test;
    private ActivityResultLauncher<Intent> enableBluetoothLauncher;
    private final Handler holdHandler = new Handler(Looper.getMainLooper());

    // --- GENAU EINE EINZIGE RUNNABLE-INSTANZ ---
    private int targetSpeedM1 = 0;
    private int targetSpeedM4 = 0;

    private final Runnable motorRunnable = new Runnable() {
        @Override
        public void run() {
            orb.setMotor(ORB.M1, ORB.SPEED_MODE, targetSpeedM1, 0);
            orb.setMotor(ORB.M4, ORB.SPEED_MODE, targetSpeedM4, 0);
            // Wiederholt sich alle 500 ms, solange aktiv
            holdHandler.postDelayed(this, 500);
        }
    };

    @Override
    protected  void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ListenableFuture<ProcessCameraProvider> cameraProviderFuture = ProcessCameraProvider.getInstance(this);

        orb = new ORB(this);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);

        JoystickView joystick = findViewById(R.id.joystickView);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        enableBluetoothLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == RESULT_OK) {
                        Toast.makeText(this, "Bluetooth wurde aktiviert", Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(this, "Bluetooth-Aktivierung wurde abgelehnt", Toast.LENGTH_SHORT).show();
                    }
                }
        );

        cameraProviderFuture.addListener(new Runnable()
        {
            @Override
            public void run()
            {
                try {
                    ProcessCameraProvider cameraProvider = cameraProviderFuture.get();
                    MainActivity.this.bindPreview(cameraProvider);
                }
                catch (ExecutionException | InterruptedException e) {
                    // No errors need to be handled for this Future.
                    // This should never be reached.
                }
            }
        }, ContextCompat.getMainExecutor(this));

        joystick.setOnMoveListener((angle, strength) -> {
            if (strength == 0) {
                stopMotors();
                return;
            }

            double rad = Math.toRadians(angle);
            double x = (strength / 100.0) * Math.cos(rad); // +1 = rechts, -1 = links
            double y = (strength / 100.0) * Math.sin(rad); // +1 = vorwärts, -1 = rückwärts

            if (y < -0.50) {
                x = -x;
            }

            final int MAX = 1000;

            // M1 = linkes Rad  (vorwärts = positiv)
            // M4 = rechtes Rad (vorwärts = negativ)
            double m1d = ( y - x) * MAX;
            double m4d = (-y - x) * MAX;

            // Proportional skalieren statt hart clampen – so bleibt die Richtung exakt
            double maxAbs = Math.max(Math.abs(m1d), Math.abs(m4d));
            if (maxAbs > MAX) {
                m1d *= MAX / maxAbs;
                m4d *= MAX / maxAbs;
            }

            targetSpeedM1 = (int) Math.round(m1d);
            targetSpeedM4 = (int) Math.round(m4d);

            holdHandler.removeCallbacks(motorRunnable);
            holdHandler.post(motorRunnable);
        });


    }

    private void bindPreview(ProcessCameraProvider cameraProvider) {

        // use case: select a camera
        CameraSelector cameraSelector
                = new CameraSelector.Builder()
                .requireLensFacing(CameraSelector.LENS_FACING_BACK)
                .build();

        // use case: preview
        Preview preview     = new Preview.Builder().build();
        PreviewView previewView = findViewById(R.id.previewView);
        preview.setSurfaceProvider(previewView.getSurfaceProvider());


        MyAnalyzer    analyzer = new MyAnalyzer();

        ImageAnalysis imageAnalysis = new ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build();

        imageAnalysis.setAnalyzer(ContextCompat.getMainExecutor(this),
                analyzer);

        // bind all use cases (maximum 3) to the camera provider
        Camera camera = cameraProvider.bindToLifecycle((LifecycleOwner)this,
                cameraSelector,
                imageAnalysis,
                preview);

    }

    // Hilfsmethode zum sauberen Stoppen
    private void stopMotors() {
        holdHandler.removeCallbacks(motorRunnable);
        targetSpeedM1 = 0;
        targetSpeedM4 = 0;
        orb.setMotor(ORB.M1, ORB.SPEED_MODE, 0, 0);
        orb.setMotor(ORB.M4, ORB.SPEED_MODE, 0, 0);
    }

    public void onClickConnect(View view) {
        BluetoothManager bluetoothManager = getSystemService(BluetoothManager.class);
        BluetoothAdapter bluetoothAdapter = bluetoothManager.getAdapter();
        if (bluetoothAdapter == null) {
            Toast.makeText(this, "Dieses Gerät unterstützt kein Bluetooth", Toast.LENGTH_SHORT).show();
            return;
        }

        if (!bluetoothAdapter.isEnabled()) {
            Toast.makeText(this, "Bitte Bluetooth aktivieren", Toast.LENGTH_SHORT).show();
        } else {
            BT_DeviceListActivity.start(this, 50);
        }
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != 50) return;

        switch (resultCode) {
            case BT_DeviceListActivity.RESULT_OK:
                if (data == null) {
                    Log.i("Test", "RESULT_OK aber keine Daten");
                    break;
                }
                orb.openBT(BT_DeviceListActivity.getDeviceFromIntent(data));
                orb.configMotor(ORB.M1, 144, 50, 50, 30);
                orb.configMotor(ORB.M4, 144, 50, 50, 30);
                Log.i("Test", BT_DeviceListActivity.getDeviceFromIntent(data).toString());
                break;
            case BT_DeviceListActivity.RESULT_CANCELED:
                Log.i("Test", "canceled");
                break;
            default:
                Log.i("Test", "Enable permissions first");
                break;
        }
    }

    class MyAnalyzer implements ImageAnalysis.Analyzer {

        // Wiederverwendbares Array spart Speicher und Rechenzeit
        private final float[] hsv = new float[3];

        @Override
        public void analyze(ImageProxy imageProxy) {
            Bitmap bm = imageProxy.toBitmap();
            int width = bm.getWidth();
            int height = bm.getHeight();

            // Alle Pixel auf einmal in ein int-Array laden (viel schneller als getColor/getPixel)
            int[] pixels = new int[width * height];
            bm.getPixels(pixels, 0, width, 0, 0, width, height);

            long sumX = 0;
            long sumY = 0;
            int redPixelCount = 0;

            // Jeden 4. Pixel prüfen (step = 4) -> 16x schneller bei gleicher Genauigkeit
            int step = 4;
            for (int y = 0; y < height; y += step) {
                for (int x = 0; x < width; x += step) {
                    int pixelColor = pixels[y * width + x];

                    // RGB-Integer in HSV umwandeln
                    Color.colorToHSV(pixelColor, hsv);
                    float hue = hsv[0];        // 0 bis 360
                    float saturation = hsv[1]; // 0.0 bis 1.0
                    float value = hsv[2];      // 0.0 bis 1.0 (Helligkeit / Schatten)

                    // Prüfen, ob der Pixel Rot ist (auch im Schatten)
                    boolean isRedHue = (hue <= 15f || hue >= 345f);
                    boolean isSaturated = saturation >= 0.5f;
                    boolean isNotPitchBlack = value >= 0.2f; // Erkennt Rot bis tief in den Schatten

                    if (isRedHue && isSaturated && isNotPitchBlack) {
                        sumX += x;
                        sumY += y;
                        redPixelCount++;
                    }
                }
            }

            // Kopie der Bitmap zum Zeichnen erstellen
            Bitmap mutableBm = bm.copy(Bitmap.Config.ARGB_8888, true);
            Canvas canvas = new Canvas(mutableBm);
            Paint p = new Paint();
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(6f);

            // Mindestanzahl an Pixeln (z. B. 20), um vereinzeltes Bildrauschen zu ignorieren
            if (redPixelCount > 20) {
                float ballCenterX = (float) sumX / redPixelCount;
                float ballCenterY = (float) sumY / redPixelCount;

                // Grünen Kreis um den erkannten Ballmittelpunkt zeichnen
                p.setColor(Color.GREEN);

                if (redPixelCount > 16) {
                    float ballCenterXRed = (float) sumX / redPixelCount;
                    float ballCenterYRed = (float) sumY / redPixelCount;

                    // 1. Echte Pixelfläche hochrechnen (da nur jeder 4. Pixel in X und Y geprüft wurde)
                    double estimatedArea = redPixelCount * (step * step);

                    // 2. Radius aus der Kreisfläche berechnen (r = sqrt(Fläche / PI))
                    float radius = (float) Math.sqrt(estimatedArea / Math.PI);

                    // Optional: 10 % Puffer (1.1f), damit der Ring knapp außerhalb des Balls liegt
                    canvas.drawCircle(ballCenterXRed, ballCenterYRed, radius * 1.1f, p);
                }

                // HIER später die Motorsteuerung aufrufen (ballCenterX mit width / 2 vergleichen)
            }

            runOnUiThread(() -> {
                ImageView imageView = findViewById(R.id.imageView);
                imageView.setImageBitmap(mutableBm);
            });

            imageProxy.close();
        }
    }

    @Override
    public void onDestroy() {
        holdHandler.removeCallbacks(motorRunnable);
        orb.close();
        super.onDestroy();
    }
}