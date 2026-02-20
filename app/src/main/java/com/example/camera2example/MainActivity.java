package com.example.camera2example;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.ImageFormat;
import android.graphics.SurfaceTexture;
import android.hardware.camera2.*;
import android.media.Image;
import android.media.ImageReader;
import android.os.Bundle;
import android.util.Size;
import android.view.Surface;
import android.view.TextureView;
import android.widget.Button;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.util.Arrays;

public class MainActivity extends AppCompatActivity {

    // UI
    private TextureView textureView;
    private Button btnCapture;

    // Camera2
    private CameraDevice cameraDevice;
    private CameraCaptureSession previewSession;
    private CaptureRequest.Builder previewRequestBuilder;
    private Size imageDimension;
    private ImageReader imageReader;

    private static final int CAMERA_PERMISSION_CODE = 101;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);

        textureView = findViewById(R.id.textureView);
        btnCapture = findViewById(R.id.btnCapture);

        textureView.setSurfaceTextureListener(textureListener);

        btnCapture.setOnClickListener(v -> takePicture());

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main),
                (v, insets) -> {
                    Insets systemBars =
                            insets.getInsets(WindowInsetsCompat.Type.systemBars());
                    v.setPadding(systemBars.left,
                            systemBars.top,
                            systemBars.right,
                            systemBars.bottom);
                    return insets;
                });
    }

    // ---------------- Texture Listener ----------------

    private final TextureView.SurfaceTextureListener textureListener =
            new TextureView.SurfaceTextureListener() {

                @Override
                public void onSurfaceTextureAvailable(
                        @NonNull SurfaceTexture surface,
                        int width,
                        int height) {
                    openCamera();
                }

                @Override public void onSurfaceTextureSizeChanged(
                        @NonNull SurfaceTexture surface, int width, int height) {}
                @Override public boolean onSurfaceTextureDestroyed(
                        @NonNull SurfaceTexture surface) { return false; }
                @Override public void onSurfaceTextureUpdated(
                        @NonNull SurfaceTexture surface) {}
            };

    // ---------------- Open Camera ----------------

    private void openCamera() {
        CameraManager manager =
                (CameraManager) getSystemService(Context.CAMERA_SERVICE);

        try {
            String cameraId = manager.getCameraIdList()[0];

            CameraCharacteristics characteristics =
                    manager.getCameraCharacteristics(cameraId);

            imageDimension =
                    characteristics.get(
                                    CameraCharacteristics
                                            .SCALER_STREAM_CONFIGURATION_MAP)
                            .getOutputSizes(SurfaceTexture.class)[0];

            if (ActivityCompat.checkSelfPermission(
                    this, Manifest.permission.CAMERA)
                    != PackageManager.PERMISSION_GRANTED) {

                ActivityCompat.requestPermissions(
                        this,
                        new String[]{Manifest.permission.CAMERA},
                        CAMERA_PERMISSION_CODE);
                return;
            }

            manager.openCamera(cameraId, stateCallback, null);

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    // ---------------- Camera Callback ----------------

    private final CameraDevice.StateCallback stateCallback =
            new CameraDevice.StateCallback() {

                @Override
                public void onOpened(@NonNull CameraDevice camera) {
                    cameraDevice = camera;
                    startPreview();
                }

                @Override
                public void onDisconnected(@NonNull CameraDevice camera) {
                    camera.close();
                }

                @Override
                public void onError(@NonNull CameraDevice camera, int error) {
                    camera.close();
                }
            };

    // ---------------- Start Preview ----------------

    private void startPreview() {
        try {
            SurfaceTexture texture = textureView.getSurfaceTexture();
            texture.setDefaultBufferSize(
                    imageDimension.getWidth(),
                    imageDimension.getHeight());

            Surface surface = new Surface(texture);

            previewRequestBuilder =
                    cameraDevice.createCaptureRequest(
                            CameraDevice.TEMPLATE_PREVIEW);

            previewRequestBuilder.addTarget(surface);

            cameraDevice.createCaptureSession(
                    Arrays.asList(surface),
                    new CameraCaptureSession.StateCallback() {

                        @Override
                        public void onConfigured(
                                @NonNull CameraCaptureSession session) {
                            previewSession = session;
                            updatePreview();
                        }

                        @Override
                        public void onConfigureFailed(
                                @NonNull CameraCaptureSession session) {
                        }
                    }, null);

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void updatePreview() {
        try {
            previewRequestBuilder.set(
                    CaptureRequest.CONTROL_MODE,
                    CameraMetadata.CONTROL_MODE_AUTO);

            previewSession.setRepeatingRequest(
                    previewRequestBuilder.build(),
                    null,
                    null);

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    // ---------------- Take Picture ----------------

    private void takePicture() {
        if (cameraDevice == null) return;

        try {
            imageReader =
                    ImageReader.newInstance(
                            imageDimension.getWidth(),
                            imageDimension.getHeight(),
                            ImageFormat.JPEG,
                            1);

            imageReader.setOnImageAvailableListener(reader -> {
                Image image = reader.acquireLatestImage();
                ByteBuffer buffer = image.getPlanes()[0].getBuffer();
                byte[] bytes = new byte[buffer.remaining()];
                buffer.get(bytes);
                saveImage(bytes);
                image.close();
            }, null);

            CaptureRequest.Builder captureBuilder =
                    cameraDevice.createCaptureRequest(
                            CameraDevice.TEMPLATE_STILL_CAPTURE);

            captureBuilder.addTarget(imageReader.getSurface());
            captureBuilder.set(
                    CaptureRequest.CONTROL_MODE,
                    CameraMetadata.CONTROL_MODE_AUTO);

            cameraDevice.createCaptureSession(
                    Arrays.asList(imageReader.getSurface()),
                    new CameraCaptureSession.StateCallback() {

                        @Override
                        public void onConfigured(
                                @NonNull CameraCaptureSession session) {
                            try {
                                session.capture(
                                        captureBuilder.build(),
                                        new CameraCaptureSession.CaptureCallback() {

                                            @Override
                                            public void onCaptureCompleted(
                                                    @NonNull CameraCaptureSession session,
                                                    @NonNull CaptureRequest request,
                                                    @NonNull TotalCaptureResult result) {

                                                // ✅ Restart preview after capture
                                                startPreview();
                                            }
                                        },
                                        null);
                            } catch (CameraAccessException e) {
                                e.printStackTrace();
                            }
                        }

                        @Override
                        public void onConfigureFailed(
                                @NonNull CameraCaptureSession session) {
                        }
                    },
                    null);

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    // ---------------- Save Image ----------------

    private void saveImage(byte[] bytes) {
        try {
            File file = new File(
                    getExternalFilesDir(null),
                    "IMG_" + System.currentTimeMillis() + ".jpg");

            FileOutputStream fos = new FileOutputStream(file);
            fos.write(bytes);
            fos.close();

            Toast.makeText(
                    this,
                    "Saved: " + file.getAbsolutePath(),
                    Toast.LENGTH_LONG).show();

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    // ---------------- Lifecycle ----------------

    @Override
    protected void onPause() {
        if (cameraDevice != null) {
            cameraDevice.close();
        }
        super.onPause();
    }
}
