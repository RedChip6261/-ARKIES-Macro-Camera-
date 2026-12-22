package com.arkies.macro;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.ContentValues;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ImageFormat;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.SurfaceTexture;
import android.graphics.Typeface;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.CaptureResult;
import android.hardware.camera2.TotalCaptureResult;
import android.hardware.camera2.params.MeteringRectangle;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.ExifInterface;
import android.media.Image;
import android.media.ImageReader;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import android.util.Range;
import android.util.Rational;
import android.util.Size;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.OrientationEventListener;
import android.view.ScaleGestureDetector;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import com.arkies.macro.imaging.FocusStacker;
import com.arkies.macro.imaging.ImagingEngine;
import com.arkies.macro.ui.HistogramView;
import com.arkies.macro.ui.IconToggle;
import com.arkies.macro.ui.PeakingAnalyzer;
import com.arkies.macro.ui.ReticleView;
import com.arkies.macro.ui.Sheet;
import com.arkies.macro.ui.ShutterButton;
import com.arkies.macro.ui.Ui;

import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * ARKIES Macro Studio: Camera2 macro camera with manual focus, focus peaking, a live histogram,
 * flash and timer control, focus bracketing, focus stacking and the full-resolution pipeline.
 */
public class MainActivity extends Activity {
    private static final int MODE_PHOTO = 0;
    private static final int MODE_MACRO = 1;
    private static final int MODE_STACK = 2;
    private static final int MODE_PRO = 3;
    private static final int STACK_MAX = 6;
    private static final float[] ZOOM_STEPS = {1f, 1.5f, 2f, 3f, 5f};
    private static final String[] MODE_LABELS = {"PHOTO", "MACRO", "STACK", "PRO"};
    private static final int[] MODE_ICONS = {
            R.drawable.ic_photo, R.drawable.ic_macro, R.drawable.ic_stack, R.drawable.ic_pro};
    private static final String[] QUALITY_LABELS = {"Natural", "Vivid", "Macro detail", "Studio", "Off"};
    private static final String[] FLASH_LABELS = {"OFF", "AUTO", "TORCH"};
    private static final String[] GRID_LABELS = {"OFF", "3x3", "GOLD", "CROSS"};
    private static final int[] GRID_STYLES = {
            ReticleView.GRID_OFF, ReticleView.GRID_THIRDS,
            ReticleView.GRID_GOLDEN, ReticleView.GRID_CROSS};
    private static final int[] TIMER_STEPS = {0, 3, 10};
    private static final String[] AUTO_FRAME_LABELS = {"OFF", "GUIDE", "FRAME + CROP"};
    private static final String[] AUTO_FRAME_BADGES = {"", "GUIDE", "CROP"};

    private Ui kit;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService imaging = Executors.newSingleThreadExecutor();
    private final ExecutorService peakingWorker = Executors.newSingleThreadExecutor();
    private final AtomicBoolean peakingBusy = new AtomicBoolean(false);

    private TextureView previewView;
    private ReticleView reticleView;
    private ShutterButton shutterButton;
    private HistogramView histogramView;
    private ImageView thumbView;
    private TextView statusView;
    private TextView countdownView;
    private TextView evValue;
    private TextView focusLabel;
    private TextView meterLabel;
    private LinearLayout proPanel;
    private LinearLayout zoomRow;
    private SeekBar exposureBar;
    private SeekBar focusBar;
    private IconToggle gridToggle;
    private IconToggle peakToggle;
    private IconToggle flashToggle;
    private IconToggle timerToggle;
    private IconToggle histToggle;
    private IconToggle lensToggle;
    private IconToggle frameToggle;
    private final IconToggle[] modeToggles = new IconToggle[MODE_LABELS.length];
    private final List<TextView> zoomChips = new ArrayList<>();

    private CameraDevice camera;
    private CameraCaptureSession session;
    private CaptureRequest.Builder previewRequest;
    private ImageReader photoReader;
    private ImageReader peakReader;
    private PeakingAnalyzer peakingAnalyzer;
    private CameraCharacteristics caps;
    private Surface previewSurface;
    private Size previewSize;
    private Size stillSize;
    private String cameraId;

    private boolean active;
    private boolean opening;
    private int generation;
    private int deviceDegrees;
    private int mode = MODE_PHOTO;
    private boolean macroMode;
    private boolean manualFocus;
    private boolean peakingOn;
    private int gridStyle = ReticleView.GRID_THIRDS;
    private boolean histogramOn;
    private int flashMode;
    private int timerIndex;
    private float focusScore;
    private boolean stackRunning;
    private int autoFrameMode;
    private float[] autoFrameSensor;
    private Size analysisSize;
    private int stackTarget = 4;
    private int bracketFrames = 4;
    private int quality = 2;
    private int lastAfState = -1;
    private int meterTick;
    private int lastIso;
    private long lastExposureNs;

    private float zoom = 1f;
    private float focusFraction;
    private float ev;
    private float minFocus;
    private float maxZoom = 1f;
    private float focalMm;
    private float shownX = 1f;
    private float shownY = 1f;
    private float evStep = 1f / 3f;
    private int evMin;
    private int evMax;

    private MeteringRectangle tapRegion;
    private OrientationEventListener turns;
    private final List<byte[]> stackFrames = new ArrayList<>();
    private String stackStamp = "";

    private ScaleGestureDetector scaleDetector;
    private float scaleStartZoom = 1f;

    private final Runnable restoreStatus = () -> {
        if (statusView != null) statusView.setText(baseStatus());
    };
    private Runnable countdownTick;

    private final CameraCaptureSession.CaptureCallback monitor = new CameraCaptureSession.CaptureCallback() {
        @Override
        public void onCaptureCompleted(CameraCaptureSession captureSession, CaptureRequest request,
                                       TotalCaptureResult result) {
            Integer iso = result.get(CaptureResult.SENSOR_SENSITIVITY);
            Long exposure = result.get(CaptureResult.SENSOR_EXPOSURE_TIME);
            if (iso != null) lastIso = iso;
            if (exposure != null) lastExposureNs = exposure;
            meterTick++;
            if (meterTick % 12 == 0) updateMeter();

            if (manualFocus || macroMode) return;
            Integer state = result.get(CaptureResult.CONTROL_AF_STATE);
            if (state == null || state == lastAfState) return;
            lastAfState = state;
            if (state == CaptureResult.CONTROL_AF_STATE_FOCUSED_LOCKED
                    || state == CaptureResult.CONTROL_AF_STATE_PASSIVE_FOCUSED) {
                setReticleState(ReticleView.STATE_LOCKED, "Focus locked");
            } else if (state == CaptureResult.CONTROL_AF_STATE_NOT_FOCUSED_LOCKED
                    || state == CaptureResult.CONTROL_AF_STATE_PASSIVE_UNFOCUSED) {
                setReticleState(ReticleView.STATE_FAILED, "Focus not found");
            } else if (state == CaptureResult.CONTROL_AF_STATE_ACTIVE_SCAN
                    || state == CaptureResult.CONTROL_AF_STATE_PASSIVE_SCAN) {
                setReticleState(ReticleView.STATE_FOCUSING, null);
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        kit = new Ui(this);
        SharedPreferences prefs = getPreferences(MODE_PRIVATE);
        quality = clamp(prefs.getInt("quality", 2), 0, QUALITY_LABELS.length - 1);
        bracketFrames = clamp(prefs.getInt("bracket", 4), 3, STACK_MAX);
        gridStyle = clamp(prefs.getInt("gridStyle", ReticleView.GRID_THIRDS), 0, 3);
        peakingOn = prefs.getBoolean("peaking", false);
        histogramOn = prefs.getBoolean("histogram", false);
        flashMode = clamp(prefs.getInt("flash", 0), 0, 2);
        timerIndex = clamp(prefs.getInt("timer", 0), 0, TIMER_STEPS.length - 1);
        autoFrameMode = clamp(prefs.getInt("autoFrame", 0), 0, AUTO_FRAME_LABELS.length - 1);

        Window window = getWindow();
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);
        window.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);

        buildUi();
        ensurePermission();
    }

    // ------------------------------------------------------------------ UI

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Ui.BG);

        FrameLayout stage = new FrameLayout(this);
        root.addView(stage, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        previewView = new TextureView(this);
        stage.addView(previewView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        reticleView = new ReticleView(this);
        reticleView.setGridStyle(GRID_STYLES[gridStyle]);
        reticleView.setAutoFrame(autoFrameMode > 0, autoFrameMode == 2);
        stage.addView(reticleView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        histogramView = new HistogramView(this);
        histogramView.setVisibility(histogramOn ? View.VISIBLE : View.GONE);
        FrameLayout.LayoutParams histogramLp = new FrameLayout.LayoutParams(
                kit.dp(104), kit.dp(66), Gravity.TOP | Gravity.START);
        histogramLp.leftMargin = kit.dp(16);
        stage.addView(histogramView, histogramLp);

        countdownView = kit.text("3", 64, Ui.TEXT, Typeface.BOLD);
        countdownView.setGravity(Gravity.CENTER);
        countdownView.setVisibility(View.GONE);
        countdownView.setBackground(kit.circle(0x66000000, 0, 0));
        FrameLayout.LayoutParams countLp = new FrameLayout.LayoutParams(
                kit.dp(120), kit.dp(120), Gravity.CENTER);
        stage.addView(countdownView, countLp);

        // ---------------------------------------------------------- top bar
        LinearLayout topBar = kit.column(Gravity.START);
        topBar.setBackground(kit.topShade());
        topBar.setPadding(kit.dp(16), kit.dp(8), kit.dp(16), kit.dp(6));

        LinearLayout brandRow = kit.row(Gravity.CENTER_VERTICAL);
        ImageView mark = kit.iconView(R.drawable.ic_lens, Ui.ACCENT);
        brandRow.addView(mark, new LinearLayout.LayoutParams(kit.dp(22), kit.dp(22)));

        LinearLayout brandBox = kit.column(Gravity.CENTER_VERTICAL);
        brandBox.setPadding(kit.dp(9), 0, 0, 0);
        TextView brand = kit.text("ARKIES", 15, Ui.TEXT, Typeface.BOLD);
        brand.setLetterSpacing(0.24f);
        TextView subtitle = kit.text("MACRO STUDIO", 8.5f, Ui.DIM, Typeface.NORMAL);
        subtitle.setLetterSpacing(0.32f);
        brandBox.addView(brand);
        brandBox.addView(subtitle);
        brandRow.addView(brandBox, Ui.lp(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        ImageView settings = kit.iconButton(R.drawable.ic_tune, 34, Ui.TEXT);
        settings.setContentDescription("Settings");
        settings.setOnClickListener(v -> showTuning());
        brandRow.addView(settings, new LinearLayout.LayoutParams(kit.dp(34), kit.dp(34)));
        topBar.addView(brandRow, Ui.lp(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, 0f));

        LinearLayout toggleRow = kit.row(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams toggleLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        toggleLp.topMargin = kit.dp(6);

        gridToggle = toggle(R.drawable.ic_grid, "GRID", () -> {
            gridStyle = (gridStyle + 1) % GRID_STYLES.length;
            reticleView.setGridStyle(GRID_STYLES[gridStyle]);
            getPreferences(MODE_PRIVATE).edit().putInt("gridStyle", gridStyle).apply();
            refreshToggles();
        });
        toggleRow.addView(gridToggle, toggleParams());

        peakToggle = toggle(R.drawable.ic_peak, "PEAK", () -> setPeaking(!peakingOn));
        toggleRow.addView(peakToggle, toggleParams());

        flashToggle = toggle(R.drawable.ic_flash, "FLASH", () -> {
            flashMode = (flashMode + 1) % FLASH_LABELS.length;
            getPreferences(MODE_PRIVATE).edit().putInt("flash", flashMode).apply();
            resolveFlashSupport();
            applyControls();
            refreshToggles();
            status("Flash " + FLASH_LABELS[flashMode]);
        });
        toggleRow.addView(flashToggle, toggleParams());

        timerToggle = toggle(R.drawable.ic_timer, "TIMER", () -> {
            timerIndex = (timerIndex + 1) % TIMER_STEPS.length;
            getPreferences(MODE_PRIVATE).edit().putInt("timer", timerIndex).apply();
            refreshToggles();
            status(TIMER_STEPS[timerIndex] == 0 ? "Timer off" : "Timer " + TIMER_STEPS[timerIndex] + " s");
        });
        toggleRow.addView(timerToggle, toggleParams());

        toggleRow.addView(kit.spacer(kit.dp(1), kit.dp(1)), Ui.lp(0, kit.dp(1), 1f));

        histToggle = toggle(R.drawable.ic_histogram, "HIST", () -> {
            histogramOn = !histogramOn;
            getPreferences(MODE_PRIVATE).edit().putBoolean("histogram", histogramOn).apply();
            histogramView.setVisibility(histogramOn ? View.VISIBLE : View.GONE);
            if (!histogramOn) histogramView.clear();
            refreshToggles();
        });
        toggleRow.addView(histToggle, toggleParams());

        topBar.addView(toggleRow, toggleLp);

        FrameLayout.LayoutParams topLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP);
        root.addView(topBar, topLp);

        // ------------------------------------------------------- bottom deck
        LinearLayout bottom = kit.column(Gravity.CENTER_HORIZONTAL);
        bottom.setBackground(kit.bottomShade());
        bottom.setPadding(kit.dp(14), kit.dp(10), kit.dp(14), kit.dp(12));

        statusView = kit.pill("Starting camera", 10.5f, 0xffe9edef, 0x99000000);
        bottom.addView(statusView, Ui.lp(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, 0f));

        LinearLayout evRow = kit.row(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams evLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, kit.dp(36));
        evLp.topMargin = kit.dp(8);
        ImageView evIcon = kit.iconView(R.drawable.ic_sun, Ui.DIM);
        evRow.addView(evIcon, new LinearLayout.LayoutParams(kit.dp(16), kit.dp(16)));
        exposureBar = new SeekBar(this);
        exposureBar.setMax(100);
        exposureBar.setProgress(50);
        exposureBar.setPadding(0, 0, 0, 0);
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(0, kit.dp(34), 1f);
        barLp.leftMargin = kit.dp(6);
        evRow.addView(exposureBar, barLp);
        evValue = kit.text("EV 0.0", 10.5f, Ui.TEXT, Typeface.NORMAL);
        evValue.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        evRow.addView(evValue, Ui.lp(kit.dp(50), LinearLayout.LayoutParams.WRAP_CONTENT, 0f));
        bottom.addView(evRow, evLp);

        zoomRow = kit.row(Gravity.CENTER);
        for (float step : ZOOM_STEPS) {
            TextView chip = kit.pill(zoomLabel(step), 10.5f, Ui.TEXT, 0x14ffffff);
            chip.setPadding(kit.dp(12), kit.dp(6), kit.dp(12), kit.dp(6));
            final float value = step;
            chip.setOnClickListener(v -> setZoom(value));
            LinearLayout.LayoutParams lp = Ui.lp(LinearLayout.LayoutParams.WRAP_CONTENT,
                    kit.dp(30), 0f);
            lp.setMargins(kit.dp(4), 0, kit.dp(4), 0);
            zoomRow.addView(chip, lp);
            zoomChips.add(chip);
        }
        LinearLayout.LayoutParams zoomLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        zoomLp.topMargin = kit.dp(2);
        bottom.addView(zoomRow, zoomLp);

        proPanel = kit.column(Gravity.CENTER_HORIZONTAL);
        proPanel.setVisibility(View.GONE);
        LinearLayout focusRowLayout = kit.row(Gravity.CENTER_VERTICAL);
        ImageView focusIcon = kit.iconView(R.drawable.ic_focus, Ui.MACRO);
        focusRowLayout.addView(focusIcon, new LinearLayout.LayoutParams(kit.dp(16), kit.dp(16)));
        focusBar = new SeekBar(this);
        focusBar.setMax(100);
        focusBar.setProgress(0);
        LinearLayout.LayoutParams focusBarLp = new LinearLayout.LayoutParams(0, kit.dp(34), 1f);
        focusBarLp.leftMargin = kit.dp(6);
        focusRowLayout.addView(focusBar, focusBarLp);
        focusLabel = kit.text("FAR", 10.5f, Ui.MACRO, Typeface.NORMAL);
        focusLabel.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        focusRowLayout.addView(focusLabel, Ui.lp(kit.dp(62),
                LinearLayout.LayoutParams.WRAP_CONTENT, 0f));
        LinearLayout.LayoutParams focusRowLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, kit.dp(36));
        focusRowLp.topMargin = kit.dp(4);
        proPanel.addView(focusRowLayout, focusRowLp);

        meterLabel = kit.text("ISO - · -", 9.5f, Ui.DIM, Typeface.NORMAL);
        meterLabel.setLetterSpacing(0.08f);
        meterLabel.setGravity(Gravity.CENTER);
        proPanel.addView(meterLabel, Ui.lp(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT, 0f));
        bottom.addView(proPanel);

        LinearLayout modeRow = kit.row(Gravity.CENTER);
        for (int i = 0; i < MODE_LABELS.length; i++) {
            final int index = i;
            IconToggle toggle = toggle(MODE_ICONS[i], MODE_LABELS[i], () -> setMode(index));
            toggle.setAccent(index == MODE_MACRO || index == MODE_STACK ? Ui.MACRO : Ui.ACCENT);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(kit.dp(58), kit.dp(54));
            lp.setMargins(kit.dp(3), 0, kit.dp(3), 0);
            modeRow.addView(toggle, lp);
            modeToggles[i] = toggle;
        }
        LinearLayout.LayoutParams modeLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        modeLp.topMargin = kit.dp(8);
        bottom.addView(modeRow, modeLp);

        LinearLayout shutterRow = kit.row(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams shutterLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        shutterLp.topMargin = kit.dp(8);

        FrameLayout leftSlot = new FrameLayout(this);
        thumbView = new ImageView(this);
        thumbView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        thumbView.setBackground(kit.shapeStroke(0x1affffff, 14f, kit.dp(1), 0x33ffffff));
        thumbView.setClipToOutline(true);
        thumbView.setContentDescription("Open gallery");
        thumbView.setImageDrawable(kit.icon(R.drawable.ic_gallery, Ui.DIM));
        thumbView.setPadding(kit.dp(12), kit.dp(12), kit.dp(12), kit.dp(12));
        thumbView.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        thumbView.setOnClickListener(v -> openGallery());
        leftSlot.addView(thumbView, new FrameLayout.LayoutParams(kit.dp(48), kit.dp(48),
                Gravity.CENTER_VERTICAL | Gravity.START));
        shutterRow.addView(leftSlot, Ui.lp(0, kit.dp(88), 1f));

        shutterButton = new ShutterButton(this);
        shutterButton.setAccent(Ui.MACRO);
        shutterButton.setContentDescription("Capture");
        shutterButton.setOnClickListener(v -> onShutter());
        shutterRow.addView(shutterButton, Ui.lp(kit.dp(90), kit.dp(90), 0f));

        LinearLayout rightSlot = kit.row(Gravity.CENTER_VERTICAL | Gravity.END);
        frameToggle = toggle(R.drawable.ic_frame, "FRAME", this::cycleAutoFrame);
        frameToggle.setAccent(Ui.ACCENT);
        LinearLayout.LayoutParams frameLp = new LinearLayout.LayoutParams(kit.dp(50), kit.dp(50));
        frameLp.rightMargin = kit.dp(2);
        rightSlot.addView(frameToggle, frameLp);

        lensToggle = toggle(R.drawable.ic_flip, "LENS", this::chooseLens);
        lensToggle.setAccent(Ui.ACCENT);
        rightSlot.addView(lensToggle, new LinearLayout.LayoutParams(kit.dp(50), kit.dp(50)));
        shutterRow.addView(rightSlot, Ui.lp(0, kit.dp(88), 1f));
        bottom.addView(shutterRow, shutterLp);

        FrameLayout.LayoutParams bottomLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM);
        root.addView(bottom, bottomLp);

        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int top = insets.getSystemWindowInsetTop();
            int bottomInset = insets.getSystemWindowInsetBottom();
            topBar.setPadding(kit.dp(16), top + kit.dp(8), kit.dp(16), kit.dp(6));
            bottom.setPadding(kit.dp(14), kit.dp(10), kit.dp(14), bottomInset + kit.dp(12));
            histogramLp.topMargin = top + kit.dp(108);
            histogramView.setLayoutParams(histogramLp);
            return insets;
        });

        setContentView(root);
        refreshToggles();

        exposureBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                ev = (progress - 50) / 25f;
                evValue.setText(String.format(Locale.US, "%+.1f", ev));
                applyControls();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });

        focusBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                manualFocus = true;
                focusFraction = progress / 100f;
                updateFocusLabel();
                applyControls();
                updateMeter();
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });

        previewView.setOnTouchListener((v, event) -> {
            scaleDetector.onTouchEvent(event);
            if (event.getAction() == MotionEvent.ACTION_UP && !scaleDetector.isInProgress()) {
                tapFocus(event.getX(), event.getY());
                v.performClick();
            }
            return true;
        });

        previewView.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override
            public void onSurfaceTextureAvailable(SurfaceTexture texture, int width, int height) {
                openCamera();
            }

            @Override
            public void onSurfaceTextureSizeChanged(SurfaceTexture texture, int width, int height) {
                fitPreview();
            }

            @Override
            public boolean onSurfaceTextureDestroyed(SurfaceTexture texture) {
                closeCamera();
                return true;
            }

            @Override
            public void onSurfaceTextureUpdated(SurfaceTexture texture) {
            }
        });

        scaleDetector = new ScaleGestureDetector(this,
                new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                    @Override
                    public boolean onScaleBegin(ScaleGestureDetector detector) {
                        scaleStartZoom = zoom;
                        return true;
                    }

                    @Override
                    public boolean onScale(ScaleGestureDetector detector) {
                        setZoom(scaleStartZoom * detector.getScaleFactor());
                        return true;
                    }
                });
    }

    private IconToggle toggle(int icon, String label, Runnable action) {
        IconToggle view = new IconToggle(this);
        view.setIcon(icon);
        view.setLabel(label);
        view.setOnClickListener(v -> action.run());
        return view;
    }

    private LinearLayout.LayoutParams toggleParams() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(kit.dp(56), kit.dp(56));
        lp.rightMargin = kit.dp(2);
        return lp;
    }

    private String zoomLabel(float value) {
        if (Math.abs(value - Math.round(value)) < 0.01f) return Math.round(value) + "×";
        return String.format(Locale.US, "%.1f×", value);
    }

    private void refreshToggles() {
        if (gridToggle != null) {
            gridToggle.setOn(gridStyle != ReticleView.GRID_OFF);
            gridToggle.setBadge(gridStyle == ReticleView.GRID_OFF ? "" : GRID_LABELS[gridStyle]);
        }
        if (peakToggle != null) peakToggle.setOn(peakingOn);
        if (flashToggle != null) {
            flashToggle.setOn(flashMode != 0);
            flashToggle.setBadge(FLASH_LABELS[flashMode]);
        }
        if (timerToggle != null) {
            timerToggle.setOn(TIMER_STEPS[timerIndex] != 0);
            timerToggle.setBadge(TIMER_STEPS[timerIndex] == 0 ? "" : TIMER_STEPS[timerIndex] + "s");
        }
        if (histToggle != null) histToggle.setOn(histogramOn);
        if (frameToggle != null) {
            frameToggle.setOn(autoFrameMode != 0);
            frameToggle.setBadge(AUTO_FRAME_BADGES[autoFrameMode]);
        }
        for (int i = 0; i < modeToggles.length; i++) {
            if (modeToggles[i] != null) modeToggles[i].setOn(i == mode);
        }
        for (int i = 0; i < zoomChips.size(); i++) {
            boolean selected = Math.abs(ZOOM_STEPS[i] - zoom) < 0.05f;
            kit.styleChip(zoomChips.get(i), selected, Ui.ACCENT);
            boolean available = ZOOM_STEPS[i] <= maxZoom + 0.01f;
            zoomChips.get(i).setVisibility(available ? View.VISIBLE : View.GONE);
        }
        if (shutterButton != null) shutterButton.setAccent(macroMode ? Ui.MACRO : Ui.ACCENT);
    }

    // --------------------------------------------------------------- camera

    private void ensurePermission() {
        if (checkSelfPermission(android.Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.CAMERA}, 1);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            openCamera();
        } else {
            status("Camera permission required");
        }
    }

    private void openCamera() {
        if (!active || camera != null || opening || previewView == null || !previewView.isAvailable()) {
            return;
        }
        if (checkSelfPermission(android.Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            ensurePermission();
            return;
        }
        try {
            CameraManager manager = (CameraManager) getSystemService(CAMERA_SERVICE);
            if (cameraId == null) {
                for (String id : manager.getCameraIdList()) {
                    CameraCharacteristics characteristics = manager.getCameraCharacteristics(id);
                    if (Objects.equals(characteristics.get(CameraCharacteristics.LENS_FACING),
                            CameraCharacteristics.LENS_FACING_BACK)) {
                        cameraId = id;
                        break;
                    }
                }
            }
            if (cameraId == null) throw new IllegalStateException("No rear camera found");
            caps = manager.getCameraCharacteristics(cameraId);

            Float closest = caps.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE);
            minFocus = closest == null ? 0f : closest;
            Float zoomLimit = caps.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM);
            maxZoom = zoomLimit == null ? 1f : Math.max(1f, zoomLimit);
            float[] focals = caps.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS);
            focalMm = focals == null || focals.length == 0 ? 0f : focals[0];

            Range<Integer> evRange = caps.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE);
            if (evRange != null) {
                evMin = evRange.getLower();
                evMax = evRange.getUpper();
            }
            Rational step = caps.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_STEP);
            if (step != null && step.floatValue() > 0f) evStep = step.floatValue();
            resolveFlashSupport();

            final int gen = ++generation;
            opening = true;
            status("Opening camera");
            manager.openCamera(cameraId, new CameraDevice.StateCallback() {
                @Override
                public void onOpened(CameraDevice device) {
                    if (gen != generation || !active) {
                        device.close();
                        return;
                    }
                    opening = false;
                    camera = device;
                    startSession();
                }

                @Override
                public void onDisconnected(CameraDevice device) {
                    if (gen == generation) opening = false;
                    device.close();
                    if (camera == device) camera = null;
                }

                @Override
                public void onError(CameraDevice device, int error) {
                    if (gen == generation) opening = false;
                    device.close();
                    if (camera == device) camera = null;
                    status("Camera error " + error);
                }
            }, main);
        } catch (Exception e) {
            opening = false;
            status("Camera unavailable: " + e.getMessage());
        }
    }

    private void resolveFlashSupport() {
        Boolean available = caps == null ? null : caps.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
        if (available != null && !available) {
            flashMode = 0;
            if (flashToggle != null) flashToggle.setEnabled(false);
        }
    }

    private void startSession() {
        if (camera == null || caps == null) return;
        try {
            StreamConfigurationMap map = caps.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            if (map == null) throw new IllegalStateException("No stream configuration");

            Size[] jpegSizes = map.getOutputSizes(ImageFormat.JPEG);
            if (jpegSizes == null || jpegSizes.length == 0) throw new IllegalStateException("No JPEG output");
            stillSize = Collections.max(Arrays.asList(jpegSizes),
                    Comparator.comparingLong(s -> (long) s.getWidth() * s.getHeight()));

            if (photoReader != null) photoReader.close();
            photoReader = ImageReader.newInstance(stillSize.getWidth(), stillSize.getHeight(),
                    ImageFormat.JPEG, STACK_MAX + 1);
            photoReader.setOnImageAvailableListener(this::onPhotoAvailable, main);

            SurfaceTexture texture = previewView.getSurfaceTexture();
            if (texture == null) return;
            Size[] previewSizes = map.getOutputSizes(SurfaceTexture.class);
            if (previewSizes == null || previewSizes.length == 0) throw new IllegalStateException("No preview output");
            previewSize = pickPreviewSize(previewSizes, stillSize);
            texture.setDefaultBufferSize(previewSize.getWidth(), previewSize.getHeight());

            Size[] yuvSizes = map.getOutputSizes(ImageFormat.YUV_420_888);
            if (yuvSizes != null && yuvSizes.length > 0) {
                analysisSize = pickPeakSize(yuvSizes);
                if (peakReader != null) peakReader.close();
                peakReader = ImageReader.newInstance(analysisSize.getWidth(), analysisSize.getHeight(),
                        ImageFormat.YUV_420_888, 2);
                peakingAnalyzer = new PeakingAnalyzer(analysisSize.getWidth(), analysisSize.getHeight());
                peakReader.setOnImageAvailableListener(this::onPeakFrame, main);
            } else {
                analysisSize = null;
            }

            if (previewSurface != null) previewSurface.release();
            previewSurface = new Surface(texture);
            fitPreview();
            configureSession();
        } catch (Exception e) {
            status("Preview failed: " + e.getMessage());
        }
    }

    private void configureSession() {
        if (camera == null || previewSurface == null || photoReader == null) return;
        final int gen = generation;
        List<Surface> surfaces = new ArrayList<>();
        surfaces.add(previewSurface);
        surfaces.add(photoReader.getSurface());
        if (peakReader != null) surfaces.add(peakReader.getSurface());

        try {
            camera.createCaptureSession(surfaces, new CameraCaptureSession.StateCallback() {
                @Override
                public void onConfigured(CameraCaptureSession captureSession) {
                    if (gen != generation || !active) {
                        captureSession.close();
                        return;
                    }
                    session = captureSession;
                    applyControls();
                    refreshToggles();
                }

                @Override
                public void onConfigureFailed(CameraCaptureSession captureSession) {
                    if (peakReader != null) {
                        // Some devices limit the number of outputs. Retry without the analysis stream.
                        peakReader.close();
                        peakReader = null;
                        peakingAnalyzer = null;
                        peakingOn = false;
                        histogramOn = false;
                        histogramView.setVisibility(View.GONE);
                        refreshToggles();
                        configureSession();
                        return;
                    }
                    status("Preview configuration failed");
                }
            }, main);
        } catch (Exception e) {
            status("Preview configuration failed: " + e.getMessage());
        }
    }

    private Size pickPreviewSize(Size[] sizes, Size still) {
        float targetAspect = still.getWidth() / (float) still.getHeight();
        Size best = null;
        long bestArea = 0;
        for (Size size : sizes) {
            if (size.getWidth() > 1920 || size.getHeight() > 1440) continue;
            float aspect = size.getWidth() / (float) size.getHeight();
            if (Math.abs(aspect - targetAspect) > 0.02f) continue;
            long area = (long) size.getWidth() * size.getHeight();
            if (area > bestArea) {
                best = size;
                bestArea = area;
            }
        }
        if (best == null) {
            best = Collections.min(Arrays.asList(sizes),
                    Comparator.comparingLong(s -> (long) s.getWidth() * s.getHeight()));
        }
        return best;
    }

    private Size pickPeakSize(Size[] sizes) {
        Size best = null;
        long bestArea = Long.MAX_VALUE;
        for (Size size : sizes) {
            long area = (long) size.getWidth() * size.getHeight();
            if (size.getWidth() >= 640 && size.getHeight() >= 480 && area <= 1024L * 768L && area < bestArea) {
                best = size;
                bestArea = area;
            }
        }
        if (best == null) {
            best = Collections.min(Arrays.asList(sizes),
                    Comparator.comparingLong(s -> (long) s.getWidth() * s.getHeight()));
        }
        return best;
    }

    private void applyControls() {
        if (session == null || camera == null || previewSurface == null) return;
        try {
            previewRequest = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
            previewRequest.addTarget(previewSurface);
            fillRequest(previewRequest, true);
            session.setRepeatingRequest(previewRequest.build(), monitor, main);
        } catch (Exception e) {
            status("Preview update failed: " + e.getMessage());
        }
    }

    private int bestAfMode() {
        int[] modes = caps == null ? null : caps.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES);
        if (modes == null) return CaptureRequest.CONTROL_AF_MODE_OFF;
        int result = CaptureRequest.CONTROL_AF_MODE_OFF;
        for (int value : modes) {
            if (value == CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE) return value;
            if (value == CaptureRequest.CONTROL_AF_MODE_AUTO) result = value;
        }
        return result;
    }

    private void fillRequest(CaptureRequest.Builder builder, boolean preview) {
        int afMode = (manualFocus || macroMode) ? CaptureRequest.CONTROL_AF_MODE_OFF : bestAfMode();
        builder.set(CaptureRequest.CONTROL_AF_MODE, afMode);
        if ((manualFocus || macroMode) && minFocus > 0f) {
            builder.set(CaptureRequest.LENS_FOCUS_DISTANCE, minFocus * clamp01(focusFraction));
        }
        builder.set(CaptureRequest.CONTROL_AWB_MODE, CaptureRequest.CONTROL_AWB_MODE_AUTO);
        try {
            applyFlash(builder, !preview);
        } catch (Exception ignored) {
        }

        if (evMin != evMax) {
            int compensation = Math.round(ev / Math.max(0.05f, evStep));
            builder.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION,
                    Math.max(evMin, Math.min(evMax, compensation)));
        }

        if (tapRegion != null) {
            Integer afRegions = caps.get(CameraCharacteristics.CONTROL_MAX_REGIONS_AF);
            Integer aeRegions = caps.get(CameraCharacteristics.CONTROL_MAX_REGIONS_AE);
            if (afRegions != null && afRegions > 0) {
                builder.set(CaptureRequest.CONTROL_AF_REGIONS, new MeteringRectangle[]{tapRegion});
            }
            if (aeRegions != null && aeRegions > 0) {
                builder.set(CaptureRequest.CONTROL_AE_REGIONS, new MeteringRectangle[]{tapRegion});
            }
        } else {
            builder.set(CaptureRequest.CONTROL_AF_REGIONS, null);
            builder.set(CaptureRequest.CONTROL_AE_REGIONS, null);
        }

        if (!preview) applyStillQuality(builder);
        applyZoom(builder);
    }

    /** Flash is applied through AE mode, which is the only supported route on most phones. */
    private void applyFlash(CaptureRequest.Builder builder, boolean still) {
        if (caps == null) return;
        Boolean available = caps.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
        if (available == null || !available || flashMode == 0) {
            builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON);
            builder.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_OFF);
            return;
        }
        if (flashMode == 2) {
            builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON);
            builder.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_TORCH);
        } else {
            builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON_AUTO_FLASH);
            builder.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_OFF);
        }
    }

    private void applyStillQuality(CaptureRequest.Builder builder) {
        try {
            int[] noiseModes = caps.get(CameraCharacteristics.NOISE_REDUCTION_AVAILABLE_NOISE_REDUCTION_MODES);
            if (noiseModes != null && contains(noiseModes, CaptureRequest.NOISE_REDUCTION_MODE_HIGH_QUALITY)) {
                builder.set(CaptureRequest.NOISE_REDUCTION_MODE, CaptureRequest.NOISE_REDUCTION_MODE_HIGH_QUALITY);
            }
            int[] edgeModes = caps.get(CameraCharacteristics.EDGE_AVAILABLE_EDGE_MODES);
            if (edgeModes != null && contains(edgeModes, CaptureRequest.EDGE_MODE_HIGH_QUALITY)) {
                builder.set(CaptureRequest.EDGE_MODE, CaptureRequest.EDGE_MODE_HIGH_QUALITY);
            }
        } catch (Exception ignored) {
        }
    }

    private static boolean contains(int[] values, int needle) {
        for (int value : values) if (value == needle) return true;
        return false;
    }

    private void applyZoom(CaptureRequest.Builder builder) {
        Rect active = caps == null ? null : caps.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE);
        if (active == null) return;
        float value = Math.max(1f, Math.min(zoom, maxZoom));
        int width = Math.max(1, Math.round(active.width() / value));
        int height = Math.max(1, Math.round(active.height() / value));
        int cx = active.centerX();
        int cy = active.centerY();
        builder.set(CaptureRequest.SCALER_CROP_REGION,
                new Rect(cx - width / 2, cy - height / 2, cx + width / 2, cy + height / 2));
    }

    // ------------------------------------------------------------- controls

    private void setZoom(float value) {
        zoom = Math.max(1f, Math.min(maxZoom, value));
        applyControls();
        status(baseStatus());
        refreshToggles();
    }

    private void setMode(int newMode) {
        mode = clamp(newMode, 0, MODE_LABELS.length - 1);
        boolean wasMacro = macroMode;
        macroMode = mode == MODE_MACRO || mode == MODE_STACK;
        manualFocus = macroMode || mode == MODE_PRO;
        reticleView.setMacroMode(macroMode);

        if (macroMode) {
            if (!wasMacro) focusFraction = 1f;
            if (zoom < Math.min(1.5f, maxZoom)) zoom = Math.min(1.5f, maxZoom);
        } else if (!wasMacro && mode == MODE_PHOTO) {
            focusFraction = 0f;
        } else if (mode == MODE_PRO && focusFraction <= 0f) {
            focusFraction = 0.5f;
        }

        proPanel.setVisibility(macroMode || mode == MODE_PRO ? View.VISIBLE : View.GONE);
        if (focusBar != null) focusBar.setProgress(Math.round(focusFraction * 100f));
        updateFocusLabel();
        refreshToggles();
        applyControls();
        status(baseStatus());
    }

    private void updateFocusLabel() {
        if (focusLabel == null) return;
        float cm = subjectCm();
        if (cm > 0f) {
            focusLabel.setText(String.format(Locale.US, "%.1fcm", cm));
        } else {
            focusLabel.setText("FAR");
        }
        if (statusView != null) statusView.setText(baseStatus());
    }

    private float subjectCm() {
        if (minFocus <= 0f) return -1f;
        float diopters = minFocus * clamp01(focusFraction);
        if (diopters < 0.02f) return -1f;
        return 100f / diopters;
    }

    private float magnification() {
        float cm = subjectCm();
        if (cm < 0f || focalMm <= 0f) return -1f;
        float subjectMm = cm * 10f;
        float gap = subjectMm - focalMm;
        if (gap < 1f) return -1f;
        return focalMm / gap;
    }

    private String baseStatus() {
        if (macroMode) {
            float cm = subjectCm();
            float mag = magnification();
            String name = mode == MODE_STACK ? "STACK" : "MACRO";
            if (cm > 0f) {
                return String.format(Locale.US, "%s · %.1f cm · %.2f× · %d frames",
                        name, cm, Math.max(0.01f, mag), bracketFrames);
            }
            return name + " · fixed focus";
        }
        if (mode == MODE_PRO) return "PRO · manual focus";
        return "PHOTO · ready";
    }

    private String shutterText() {
        if (lastExposureNs <= 0L) return "-";
        if (lastExposureNs >= 1_000_000_000L) {
            return String.format(Locale.US, "%.1fs", lastExposureNs / 1e9);
        }
        long denominator = Math.max(1L, Math.round(1e9 / Math.max(1L, lastExposureNs)));
        return "1/" + denominator + "s";
    }

    private void updateMeter() {
        if (meterLabel == null) return;
        StringBuilder text = new StringBuilder("ISO ");
        text.append(lastIso > 0 ? lastIso : "-").append(" · ").append(shutterText());
        if ((macroMode || mode == MODE_PRO)) {
            text.append(" · FOCUS ").append(Math.round(focusScore * 100)).append("%");
        }
        meterLabel.setText(text.toString());
    }

    private void status(String message) {
        if (statusView == null) return;
        statusView.setText(message);
        main.removeCallbacks(restoreStatus);
        main.postDelayed(restoreStatus, 3400);
    }

    // ------------------------------------------------------------ touch/AF

    private void tapFocus(float x, float y) {
        if (session == null || previewRequest == null || caps == null) return;
        reticleView.setFocusPoint(x / Math.max(1, previewView.getWidth()),
                y / Math.max(1, previewView.getHeight()));
        if (manualFocus || macroMode) {
            reticleView.setFocusState(ReticleView.STATE_LOCKED);
            status("Manual focus · use the focus slider");
            return;
        }
        try {
            Rect active = previewRequest.get(CaptureRequest.SCALER_CROP_REGION);
            if (active == null) active = caps.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE);
            if (active == null) return;

            float u = (x / Math.max(1, previewView.getWidth()) - (1f - shownX) / 2f) / Math.max(0.001f, shownX);
            float v = (y / Math.max(1, previewView.getHeight()) - (1f - shownY) / 2f) / Math.max(0.001f, shownY);
            if (u < 0f || u > 1f || v < 0f || v > 1f) return;

            Integer sensor = caps.get(CameraCharacteristics.SENSOR_ORIENTATION);
            int rotation = getWindowManager().getDefaultDisplay().getRotation() * 90;
            int angle = ((sensor == null ? 0 : sensor) - rotation + 360) % 360;
            float sx = u;
            float sy = v;
            if (angle == 90) {
                sx = v;
                sy = 1f - u;
            } else if (angle == 180) {
                sx = 1f - u;
                sy = 1f - v;
            } else if (angle == 270) {
                sx = 1f - v;
                sy = u;
            }

            int regionW = Math.max(1, active.width() / 10);
            int regionH = Math.max(1, active.height() / 10);
            int left = Math.max(active.left, Math.min(active.right - regionW,
                    active.left + Math.round(sx * active.width()) - regionW / 2));
            int top = Math.max(active.top, Math.min(active.bottom - regionH,
                    active.top + Math.round(sy * active.height()) - regionH / 2));
            tapRegion = new MeteringRectangle(left, top, regionW, regionH, 1000);

            lastAfState = -1;
            fillRequest(previewRequest, true);
            if (bestAfMode() == CaptureRequest.CONTROL_AF_MODE_AUTO) {
                previewRequest.set(CaptureRequest.CONTROL_AF_TRIGGER, CaptureRequest.CONTROL_AF_TRIGGER_CANCEL);
                session.capture(previewRequest.build(), monitor, main);
                previewRequest.set(CaptureRequest.CONTROL_AF_TRIGGER, CaptureRequest.CONTROL_AF_TRIGGER_START);
                session.capture(previewRequest.build(), monitor, main);
                previewRequest.set(CaptureRequest.CONTROL_AF_TRIGGER, CaptureRequest.CONTROL_AF_TRIGGER_IDLE);
            }
            session.setRepeatingRequest(previewRequest.build(), monitor, main);
            status("Focusing here");
        } catch (Exception e) {
            status("Focus unavailable: " + e.getMessage());
        }
    }

    private void setReticleState(int state, String message) {
        if (reticleView != null) reticleView.setFocusState(state);
        if (message != null) status(message);
    }

    private void fitPreview() {
        if (previewSize == null || caps == null || previewView.getWidth() == 0) return;
        Integer sensor = caps.get(CameraCharacteristics.SENSOR_ORIENTATION);
        boolean swap = sensor != null && sensor % 180 != 0;
        float contentW = swap ? previewSize.getHeight() : previewSize.getWidth();
        float contentH = swap ? previewSize.getWidth() : previewSize.getHeight();
        float viewW = previewView.getWidth();
        float viewH = previewView.getHeight();
        float scale = Math.min(viewW / contentW, viewH / contentH);
        shownX = contentW * scale / viewW;
        shownY = contentH * scale / viewH;
        Matrix matrix = new Matrix();
        matrix.setScale(shownX, shownY, viewW / 2f, viewH / 2f);
        previewView.setTransform(matrix);
    }

    private int jpegDegrees() {
        if (caps == null) return 0;
        Integer sensor = caps.get(CameraCharacteristics.SENSOR_ORIENTATION);
        boolean front = Objects.equals(caps.get(CameraCharacteristics.LENS_FACING),
                CameraCharacteristics.LENS_FACING_FRONT);
        return ((sensor == null ? 0 : sensor) + (front ? -deviceDegrees : deviceDegrees) + 360) % 360;
    }

    private float peakRotation() {
        Integer sensor = caps == null ? null : caps.get(CameraCharacteristics.SENSOR_ORIENTATION);
        int rotation = getWindowManager().getDefaultDisplay().getRotation() * 90;
        return ((sensor == null ? 0 : sensor) - rotation + 360) % 360;
    }

    // ------------------------------------------------------------- auto frame

    private void cycleAutoFrame() {
        setAutoFrameMode((autoFrameMode + 1) % AUTO_FRAME_LABELS.length);
    }

    private void setAutoFrameMode(int value) {
        autoFrameMode = clamp(value, 0, AUTO_FRAME_LABELS.length - 1);
        getPreferences(MODE_PRIVATE).edit().putInt("autoFrame", autoFrameMode).apply();
        if (autoFrameMode == 0) {
            autoFrameSensor = null;
        }
        reticleView.setAutoFrame(autoFrameMode > 0, autoFrameMode == 2);
        refreshToggles();
        if (autoFrameMode > 0 && peakReader == null) {
            status("Auto frame needs the analysis stream");
            return;
        }
        if (autoFrameMode == 0) {
            status("Auto frame off");
        } else if (autoFrameMode == 1) {
            status("Auto frame guide on · box follows the subject");
        } else {
            status("Auto frame on · photo is cropped to the box");
        }
    }

    private void showAutoFrameSheet() {
        Sheet.show(this, "Auto frame", "Box follows the sharpest part of the scene",
                new String[]{"Off", "Guide only", "Guide and crop"},
                new int[]{R.drawable.ic_close, R.drawable.ic_frame, R.drawable.ic_aspect},
                new String[]{"", "live box", "crop on save"}, autoFrameMode,
                this::setAutoFrameMode);
    }

    /** Turns a box from the sensor-side analysis stream into upright preview coordinates. */
    private static float[] rotateBox(float[] box, float rotationDegrees) {
        float left = box[0];
        float top = box[1];
        float right = box[2];
        float bottom = box[3];
        int angle = ((Math.round(rotationDegrees / 90f) * 90) % 360 + 360) % 360;
        switch (angle) {
            case 90:
                return new float[]{1f - bottom, left, 1f - top, right};
            case 180:
                return new float[]{1f - right, 1f - bottom, 1f - left, 1f - top};
            case 270:
                return new float[]{top, 1f - right, bottom, 1f - left};
            default:
                return new float[]{left, top, right, bottom};
        }
    }

    /** Crops the saved photo to the auto frame box. Returns null when no crop is made. */
    private Bitmap autoFrameCrop(Bitmap source) {
        if (source == null || autoFrameMode != 2 || autoFrameSensor == null) return null;
        int width = source.getWidth();
        int height = source.getHeight();
        if (width < 16 || height < 16) return null;

        float left = Math.max(0f, autoFrameSensor[0]);
        float top = Math.max(0f, autoFrameSensor[1]);
        float right = Math.min(1f, autoFrameSensor[2]);
        float bottom = Math.min(1f, autoFrameSensor[3]);
        if (right - left < 0.02f || bottom - top < 0.02f) return null;

        float margin = 0.12f;
        float cx = (left + right) / 2f;
        float cy = (top + bottom) / 2f;
        float halfW = Math.max(0.12f, (right - left) / 2f * (1f + margin));
        float halfH = Math.max(0.12f, (bottom - top) / 2f * (1f + margin));

        int x = clamp(Math.round((cx - halfW) * width), 0, width - 8);
        int y = clamp(Math.round((cy - halfH) * height), 0, height - 8);
        int w = clamp(Math.round(2f * halfW * width), 8, width - x);
        int h = clamp(Math.round(2f * halfH * height), 8, height - y);
        if (w >= width * 0.985f && h >= height * 0.985f) return null;
        try {
            // createBitmap with a subset returns an immutable bitmap, so draw into a fresh copy.
            Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(out);
            canvas.drawBitmap(source, new Rect(x, y, x + w, y + h), new Rect(0, 0, w, h),
                    new Paint(Paint.FILTER_BITMAP_FLAG));
            return out;
        } catch (Exception | OutOfMemoryError e) {
            return null;
        }
    }

    // --------------------------------------------------------------- peaking

    private void setPeaking(boolean enabled) {
        peakingOn = enabled;
        getPreferences(MODE_PRIVATE).edit().putBoolean("peaking", peakingOn).apply();
        if (!enabled) reticleView.clearPeaks();
        if (enabled && peakReader == null) {
            status("Peaking needs an analysis stream");
            peakingOn = false;
        }
        refreshToggles();
    }

    private void onPeakFrame(ImageReader reader) {
        final boolean wantPeaks = peakingOn;
        final boolean wantFrame = autoFrameMode > 0;
        final boolean wantStats = wantPeaks || histogramOn || macroMode || mode == MODE_PRO || wantFrame;
        final Image image = reader.acquireLatestImage();
        if (image == null) return;
        if (!wantPeaks && !wantStats) {
            image.close();
            return;
        }
        if (!peakingBusy.compareAndSet(false, true)) {
            image.close();
            return;
        }
        final PeakingAnalyzer analyzer = peakingAnalyzer;
        final float rotation = peakRotation();
        peakingWorker.execute(() -> {
            PeakingAnalyzer.Result result = null;
            try {
                if (analyzer != null) result = analyzer.analyse(image, wantPeaks);
            } catch (Exception ignored) {
            } finally {
                image.close();
                peakingBusy.set(false);
            }
            if (result == null) return;
            final PeakingAnalyzer.Result output = result;
            main.post(() -> {
                if (output.peaks != null) {
                    if (peakingOn && reticleView != null) {
                        reticleView.setPeaks(output.peaks, rotation);
                    } else {
                        output.peaks.recycle();
                    }
                }
                focusScore = output.focus;
                if (histogramOn && histogramView != null && output.histogram != null) {
                    histogramView.setData(output.histogram, output.focus);
                }
                if (wantFrame && output.subject != null) {
                    autoFrameSensor = output.subject;
                    float[] display = rotateBox(output.subject, rotation);
                    float aspect = 4f / 3f;
                    if (analysisSize != null && analysisSize.getHeight() > 0) {
                        boolean quarter = Math.round(rotation / 90f) % 2 != 0;
                        float uw = analysisSize.getWidth();
                        float uh = analysisSize.getHeight();
                        aspect = quarter ? uh / uw : uw / uh;
                    }
                    if (reticleView != null) reticleView.setAutoFrameBox(display, aspect);
                }
                updateMeter();
            });
        });
    }

    // --------------------------------------------------------------- capture

    private void onShutter() {
        if (countdownTick != null) {
            main.removeCallbacks(countdownTick);
            countdownTick = null;
            countdownView.setVisibility(View.GONE);
            status("Timer cancelled");
            return;
        }
        if (stackRunning) return;
        if (TIMER_STEPS[timerIndex] > 0) {
            startCountdown(this::shootNow);
        } else {
            shootNow();
        }
    }

    private void shootNow() {
        if (mode == MODE_STACK) {
            startBracket();
        } else {
            capturePhoto();
        }
    }

    private void startCountdown(Runnable action) {
        final int total = TIMER_STEPS[timerIndex];
        countdownView.setVisibility(View.VISIBLE);
        final int[] remaining = {total};
        countdownTick = new Runnable() {
            @Override
            public void run() {
                if (remaining[0] <= 0) {
                    countdownTick = null;
                    countdownView.setVisibility(View.GONE);
                    action.run();
                    return;
                }
                countdownView.setText(String.valueOf(remaining[0]));
                countdownView.setScaleX(1.3f);
                countdownView.setScaleY(1.3f);
                countdownView.animate().scaleX(1f).scaleY(1f).setDuration(360).start();
                remaining[0]--;
                main.postDelayed(this, 1000);
            }
        };
        main.post(countdownTick);
    }

    private void capturePhoto() {
        if (session == null || camera == null || photoReader == null) {
            status("Camera not ready");
            return;
        }
        try {
            CaptureRequest.Builder builder = camera.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE);
            builder.addTarget(photoReader.getSurface());
            fillRequest(builder, false);
            builder.set(CaptureRequest.JPEG_ORIENTATION, jpegDegrees());
            shutterButton.setProgress(0f);
            shutterButton.setBusy(true);
            session.capture(builder.build(), null, main);
            status(macroMode ? "Capturing macro" : "Capturing");
        } catch (Exception e) {
            shutterButton.setBusy(false);
            status("Capture failed: " + e.getMessage());
        }
    }

    private void startBracket() {
        if (session == null || camera == null || photoReader == null) {
            status("Camera not ready");
            return;
        }
        if (minFocus <= 0f) {
            status("This camera has no manual focus for stacking");
            return;
        }
        stackRunning = true;
        stackFrames.clear();
        stackStamp = Long.toString(System.currentTimeMillis());
        stackTarget = clamp(bracketFrames, 3, STACK_MAX);
        macroMode = true;
        manualFocus = true;
        shutterButton.setBusy(true);
        shutterButton.setProgress(0f);
        status("Focus stack 0/" + stackTarget);
        captureBracketFrame();
    }

    private void captureBracketFrame() {
        if (!stackRunning || session == null || camera == null) return;
        int index = stackFrames.size();
        if (index >= stackTarget) return;
        try {
            CaptureRequest.Builder builder = camera.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE);
            builder.addTarget(photoReader.getSurface());
            fillRequest(builder, false);
            builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_OFF);
            float from = 0.42f;
            float fraction = stackTarget <= 1 ? 1f : from + (1f - from) * index / (stackTarget - 1f);
            builder.set(CaptureRequest.LENS_FOCUS_DISTANCE, minFocus * fraction);
            builder.set(CaptureRequest.JPEG_ORIENTATION, jpegDegrees());
            session.capture(builder.build(), null, main);
            status("Focus stack " + (index + 1) + "/" + stackTarget);
        } catch (Exception e) {
            stackRunning = false;
            stackFrames.clear();
            shutterButton.setBusy(false);
            status("Stack failed: " + e.getMessage());
        }
    }

    private void onPhotoAvailable(ImageReader reader) {
        Image image = null;
        byte[] bytes;
        try {
            image = reader.acquireNextImage();
            if (image == null) return;
            ByteBuffer buffer = image.getPlanes()[0].getBuffer();
            bytes = new byte[buffer.remaining()];
            buffer.get(bytes);
        } catch (Exception e) {
            status("Image read failed");
            return;
        } finally {
            if (image != null) image.close();
        }

        if (stackRunning) {
            stackFrames.add(bytes);
            shutterButton.setProgress(stackFrames.size() / (float) Math.max(1, stackTarget));
            if (stackFrames.size() < stackTarget) {
                main.postDelayed(this::captureBracketFrame, 160);
            } else {
                finishStack();
            }
            return;
        }
        shutterButton.setBusy(false);
        processPhoto(bytes);
    }

    private void finishStack() {
        final List<byte[]> frames = new ArrayList<>(stackFrames);
        final String stamp = stackStamp;
        stackFrames.clear();
        stackRunning = false;
        status("Stacking " + frames.size() + " frames");
        imaging.execute(() -> {
            List<Bitmap> decoded = new ArrayList<>();
            try {
                if (frames.isEmpty()) {
                    main.post(() -> finishStackUi("Stack failed: no frames"));
                    return;
                }
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(frames.get(0), 0, frames.get(0).length, bounds);
                long need = (long) bounds.outWidth * bounds.outHeight * 4L * frames.size() + 160L * 1024 * 1024;
                ActivityManager.MemoryInfo memory = new ActivityManager.MemoryInfo();
                ((ActivityManager) getSystemService(ACTIVITY_SERVICE)).getMemoryInfo(memory);

                if (need > memory.availMem) {
                    for (int i = 0; i < frames.size(); i++) {
                        final int index = i + 1;
                        savePhoto("ARKIES_" + stamp + "_S" + index + ".jpg", out -> out.write(frames.get(index - 1)));
                    }
                    main.post(() -> finishStackUi("Originals saved; stack needs more memory"));
                    return;
                }

                for (int i = 0; i < frames.size(); i++) {
                    final int index = i + 1;
                    savePhoto("ARKIES_" + stamp + "_S" + index + ".jpg", out -> out.write(frames.get(index - 1)));
                    Bitmap bitmap = decodeJpeg(frames.get(i));
                    if (bitmap != null) decoded.add(bitmap);
                }
                if (decoded.size() < 2) {
                    main.post(() -> finishStackUi("Stack needs at least two readable frames"));
                    return;
                }

                FocusStacker.Result stacked = FocusStacker.stack(decoded);
                Bitmap composite = stacked.image;
                int orientation = readOrientation(frames.get(0));
                ImagingEngine.Report report = ImagingEngine.process(composite, currentSettings());
                boolean accepted = report.accepted;

                Uri uri = savePhoto("ARKIES_" + stamp + "_STACK.jpg", out -> {
                    if (!composite.compress(Bitmap.CompressFormat.JPEG, 96, out)) {
                        throw new IOException("JPEG encode failed");
                    }
                });
                writeOrientation(uri, orientation);
                composite.recycle();
                for (Bitmap bitmap : decoded) bitmap.recycle();

                final String note = accepted
                        ? "Stack of " + stacked.frames + " frames saved (shift " + stacked.maxShift + " px)"
                        : "Stack saved; " + report.note;
                main.post(() -> {
                    finishStackUi(note);
                    setThumbnail(uri);
                });
            } catch (Exception | OutOfMemoryError e) {
                for (Bitmap bitmap : decoded) {
                    if (!bitmap.isRecycled()) bitmap.recycle();
                }
                main.post(() -> finishStackUi("Stack failed: " + e.getMessage()));
            }
        });
    }

    private void finishStackUi(String message) {
        shutterButton.setBusy(false);
        shutterButton.setProgress(0f);
        status(message);
    }

    private void processPhoto(byte[] bytes) {
        status("Processing");
        imaging.execute(() -> {
            Bitmap image = null;
            try {
                String stamp = Long.toString(System.currentTimeMillis());
                savePhoto("ARKIES_" + stamp + "_original.jpg", out -> out.write(bytes));
                if (quality == QUALITY_LABELS.length - 1) {
                    main.post(() -> status("Original saved; enhancement is off"));
                    return;
                }

                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
                ActivityManager.MemoryInfo memory = new ActivityManager.MemoryInfo();
                ((ActivityManager) getSystemService(ACTIVITY_SERVICE)).getMemoryInfo(memory);
                long need = (long) bounds.outWidth * bounds.outHeight * 4L + 160L * 1024 * 1024;
                if (bounds.outWidth <= 0 || need > memory.availMem) {
                    main.post(() -> status("Original saved; enhancement skipped, low memory"));
                    return;
                }

                Bitmap decoded = decodeJpeg(bytes);
                if (decoded == null) throw new IOException("JPEG decode failed");
                Bitmap framed = autoFrameCrop(decoded);
                if (framed != null && framed != decoded) {
                    decoded.recycle();
                }
                final Bitmap working = framed != null ? framed : decoded;
                final boolean cropped = framed != null && framed != decoded;
                image = working;

                ImagingEngine.Report report = ImagingEngine.process(working, currentSettings());
                int orientation = readOrientation(bytes);
                Uri uri = savePhoto("ARKIES_" + stamp + "_ARKIES.jpg", out -> {
                    if (!working.compress(Bitmap.CompressFormat.JPEG, 97, out)) {
                        throw new IOException("JPEG encode failed");
                    }
                });
                writeOrientation(uri, orientation);

                final String note;
                if (!report.accepted) {
                    note = "Original saved; " + report.note;
                } else if (cropped) {
                    note = "Auto frame photo and original saved";
                } else {
                    note = "Photo and original saved";
                }
                main.post(() -> {
                    status(note);
                    setThumbnail(uri);
                });
            } catch (Exception | OutOfMemoryError e) {
                main.post(() -> status("Processing failed: " + e.getMessage()));
            } finally {
                if (image != null) image.recycle();
            }
        });
    }

    private ImagingEngine.Settings currentSettings() {
        switch (quality) {
            case 0:
                return ImagingEngine.Settings.natural();
            case 1:
                return ImagingEngine.Settings.vivid();
            case 3:
                return ImagingEngine.Settings.studio();
            case 4:
                return ImagingEngine.Settings.off();
            default:
                return ImagingEngine.Settings.macroDetail();
        }
    }

    private Bitmap decodeJpeg(byte[] bytes) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inMutable = true;
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
    }

    private int readOrientation(byte[] bytes) {
        try {
            return new ExifInterface(new ByteArrayInputStream(bytes))
                    .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
        } catch (Exception e) {
            return ExifInterface.ORIENTATION_NORMAL;
        }
    }

    private void writeOrientation(Uri uri, int orientation) {
        if (uri == null) return;
        try (ParcelFileDescriptor descriptor = getContentResolver().openFileDescriptor(uri, "rw")) {
            if (descriptor == null) return;
            ExifInterface exif = new ExifInterface(descriptor.getFileDescriptor());
            exif.setAttribute(ExifInterface.TAG_ORIENTATION, Integer.toString(orientation));
            exif.saveAttributes();
        } catch (Exception ignored) {
        }
    }

    private void setThumbnail(Uri uri) {
        if (uri == null) return;
        try (InputStream stream = getContentResolver().openInputStream(uri)) {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = 8;
            final Bitmap bitmap = BitmapFactory.decodeStream(stream, null, options);
            if (bitmap != null) {
                main.post(() -> {
                    thumbView.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    thumbView.setPadding(0, 0, 0, 0);
                    thumbView.setImageBitmap(bitmap);
                    thumbView.setAlpha(1f);
                });
            }
        } catch (Exception ignored) {
        }
    }

    private void openGallery() {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, MediaStore.Images.Media.EXTERNAL_CONTENT_URI));
        } catch (Exception e) {
            status("Gallery unavailable");
        }
    }

    // --------------------------------------------------------------- saving

    private interface PhotoWriter {
        void write(OutputStream out) throws IOException;
    }

    private Uri savePhoto(String name, PhotoWriter writer) throws IOException {
        ContentValues values = new ContentValues();
        values.put(MediaStore.Images.Media.DISPLAY_NAME, name);
        values.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
        values.put(MediaStore.Images.Media.RELATIVE_PATH, "DCIM/ARKIES");
        values.put(MediaStore.Images.Media.IS_PENDING, 1);
        Uri uri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
        if (uri == null) throw new IOException("MediaStore insert failed");
        try {
            try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                if (out == null) throw new IOException("Cannot open output");
                writer.write(out);
            }
            ContentValues done = new ContentValues();
            done.put(MediaStore.Images.Media.IS_PENDING, 0);
            getContentResolver().update(uri, done, null, null);
            return uri;
        } catch (IOException | RuntimeException e) {
            getContentResolver().delete(uri, null, null);
            throw e;
        }
    }

    // -------------------------------------------------------------- presets

    private JSONObject currentPreset() throws Exception {
        return new JSONObject()
                .put("schema", 2)
                .put("name", "Custom Macro")
                .put("manual", manualFocus)
                .put("focus", focusFraction)
                .put("zoom", zoom)
                .put("mode", mode)
                .put("bracket", bracketFrames)
                .put("quality", quality);
    }

    private void applyPreset(JSONObject preset) throws Exception {
        int schema = preset.optInt("schema", 1);
        if (schema < 1 || schema > 2) throw new Exception("Unsupported preset version");
        double focus = preset.getDouble("focus");
        double zoomValue = preset.getDouble("zoom");
        if (!Double.isFinite(focus) || !Double.isFinite(zoomValue)
                || focus < 0 || focus > 1 || zoomValue < 1 || zoomValue > 5) {
            throw new Exception("Invalid preset range");
        }
        int loadedMode = clamp(preset.optInt("mode", preset.optBoolean("manual", false) ? MODE_PRO : MODE_PHOTO), 0, 3);
        setMode(loadedMode);
        focusFraction = (float) focus;
        zoom = (float) Math.min(zoomValue, maxZoom);
        bracketFrames = clamp(preset.optInt("bracket", bracketFrames), 3, STACK_MAX);
        quality = clamp(preset.optInt("quality", quality), 0, QUALITY_LABELS.length - 1);
        focusBar.setProgress(Math.round(focusFraction * 100f));
        refreshToggles();
        applyControls();
        status("Preset loaded");
    }

    private void showPresets() {
        String[] labels = {"Flower", "Insect", "Extreme macro", "Save current setup", "Load saved setup"};
        int[] icons = {R.drawable.ic_macro, R.drawable.ic_macro, R.drawable.ic_peak,
                R.drawable.ic_bookmark, R.drawable.ic_download};
        Sheet.show(this, "Macro presets", "Focus, zoom and stack frames in one tap",
                labels, icons, null, -1, which -> {
                    try {
                        if (which == 3) {
                            getPreferences(MODE_PRIVATE).edit()
                                    .putString("custom", currentPreset().toString()).apply();
                            status("Custom preset saved");
                        } else if (which == 4) {
                            String saved = getPreferences(MODE_PRIVATE).getString("custom", "{}");
                            applyPreset(new JSONObject(saved));
                        } else {
                            setMode(which == 2 ? MODE_MACRO : MODE_PHOTO);
                            manualFocus = true;
                            focusFraction = which == 2 ? 0.95f : which == 1 ? 0.75f : 0.35f;
                            zoom = which == 2 ? Math.min(3f, maxZoom) : which == 1 ? Math.min(2f, maxZoom) : 1f;
                            focusBar.setProgress(Math.round(focusFraction * 100f));
                            applyControls();
                            refreshToggles();
                            status(labels[which] + " preset");
                        }
                    } catch (Exception e) {
                        status(e.getMessage());
                    }
                });
    }

    private void showQualitySheet() {
        Sheet.showSingle(this, "Image quality", "Applies to the enhanced copy", QUALITY_LABELS,
                quality, choice -> {
                    quality = choice;
                    getPreferences(MODE_PRIVATE).edit().putInt("quality", quality).apply();
                    status("Quality: " + QUALITY_LABELS[choice]);
                });
    }

    private void showFramesSheet() {
        String[] counts = {"3 frames", "4 frames", "5 frames", "6 frames"};
        Sheet.showSingle(this, "Focus stack frames", "More frames cover more depth", counts,
                bracketFrames - 3, choice -> {
                    bracketFrames = choice + 3;
                    getPreferences(MODE_PRIVATE).edit().putInt("bracket", bracketFrames).apply();
                    status(baseStatus());
                });
    }

    private void showTuning() {
        String[] labels = {"Auto frame", "Image quality", "Focus stack frames", "Camera lens",
                "Macro presets", "Import preset", "Export preset", "Check for updates", "About ARKIES"};
        int[] icons = {R.drawable.ic_frame, R.drawable.ic_tune, R.drawable.ic_stack,
                R.drawable.ic_flip, R.drawable.ic_bookmark, R.drawable.ic_download,
                R.drawable.ic_aspect, R.drawable.ic_download, R.drawable.ic_info};
        String[] values = {AUTO_FRAME_LABELS[autoFrameMode], QUALITY_LABELS[quality],
                bracketFrames + " frames", cameraId, "", "", "", "", ""};
        Sheet.show(this, "ARKIES tuning", "Everything stays on this device", labels, icons, values,
                -1, which -> {
                    if (which == 0) {
                        showAutoFrameSheet();
                    } else if (which == 1) {
                        showQualitySheet();
                    } else if (which == 2) {
                        showFramesSheet();
                    } else if (which == 3) {
                        chooseLens();
                    } else if (which == 4) {
                        showPresets();
                    } else if (which == 5) {
                        pickPreset(false);
                    } else if (which == 6) {
                        pickPreset(true);
                    } else if (which == 7) {
                        checkUpdate();
                    } else {
                        showAbout();
                    }
                });
    }

    private void showAbout() {
        String[] labels = {"Manual focus", "Focus peaking", "Focus stacking", "Local processing"};
        int[] icons = {R.drawable.ic_focus, R.drawable.ic_peak, R.drawable.ic_stack,
                R.drawable.ic_pro};
        Sheet.show(this, "ARKIES Macro Studio", versionName(), labels, icons, null, -1, null);
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "ARKIES";
        }
    }

    private void chooseLens() {
        try {
            CameraManager manager = (CameraManager) getSystemService(CAMERA_SERVICE);
            final String[] ids = manager.getCameraIdList();
            String[] labels = new String[ids.length];
            int[] icons = new int[ids.length];
            int selected = -1;
            for (int i = 0; i < ids.length; i++) {
                CameraCharacteristics characteristics = manager.getCameraCharacteristics(ids[i]);
                Integer facing = characteristics.get(CameraCharacteristics.LENS_FACING);
                String name = ids[i] + " · " + (facing == null ? "camera"
                        : facing == CameraCharacteristics.LENS_FACING_BACK ? "rear" : "front");
                labels[i] = name;
                icons[i] = R.drawable.ic_lens;
                if (ids[i].equals(cameraId)) selected = i;
            }
            Sheet.show(this, "Camera lens", "Pick a physical camera", labels, icons, null, selected,
                    which -> {
                        closeCamera();
                        cameraId = ids[which];
                        openCamera();
                    });
        } catch (Exception e) {
            status(e.getMessage());
        }
    }

    private void pickPreset(boolean export) {
        Intent intent = new Intent(export ? Intent.ACTION_CREATE_DOCUMENT : Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType(export ? "application/json" : "*/*");
        if (export) intent.putExtra(Intent.EXTRA_TITLE, "macro.arkpreset");
        startActivityForResult(intent, export ? 2 : 3);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null) return;
        try {
            if (requestCode == 2) {
                try (OutputStream out = getContentResolver().openOutputStream(data.getData())) {
                    if (out == null) throw new IOException("Cannot open destination");
                    out.write(currentPreset().toString(2).getBytes(StandardCharsets.UTF_8));
                }
                status("Preset exported");
            } else if (requestCode == 3) {
                try (InputStream in = getContentResolver().openInputStream(data.getData())) {
                    if (in == null) throw new IOException("Cannot open source");
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] buffer = new byte[4096];
                    int read;
                    while ((read = in.read(buffer)) != -1) {
                        if (out.size() + read > 65536) throw new IOException("Preset too large");
                        out.write(buffer, 0, read);
                    }
                    applyPreset(new JSONObject(out.toString("UTF-8")));
                }
            }
        } catch (Exception e) {
            status(e.getMessage());
        }
    }

    // --------------------------------------------------------------- update

    private void checkUpdate() {
        status("Checking for updates");
        new Thread(() -> {
            try {
                java.net.URL url = new java.net.URL(
                        "https://api.github.com/repos/RedChip6261/-ARKIES-Macro-Camera-/releases/latest");
                java.net.HttpURLConnection connection = (java.net.HttpURLConnection) url.openConnection();
                connection.setConnectTimeout(10000);
                connection.setReadTimeout(10000);
                connection.setRequestProperty("Accept", "application/vnd.github+json");
                JSONObject release;
                try {
                    if (connection.getResponseCode() == 404) {
                        main.post(() -> status("No published release yet"));
                        return;
                    }
                    try (InputStream in = connection.getInputStream()) {
                        ByteArrayOutputStream out = new ByteArrayOutputStream();
                        byte[] buffer = new byte[4096];
                        int read;
                        while ((read = in.read(buffer)) != -1) {
                            if (out.size() + read > 1048576) throw new IOException("Response too large");
                            out.write(buffer, 0, read);
                        }
                        release = new JSONObject(out.toString("UTF-8"));
                    }
                } finally {
                    connection.disconnect();
                }
                String tag = release.getString("tag_name");
                long installed = getPackageManager().getPackageInfo(getPackageName(), 0).getLongVersionCode();
                long latest = Long.parseLong(tag.replaceFirst("^v", ""));
                String page = release.getString("html_url");
                if (!page.startsWith("https://github.com/RedChip6261/-ARKIES-Macro-Camera-/releases/")) {
                    throw new IOException("Unexpected release URL");
                }
                main.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (latest <= installed) {
                        status("You have the latest build");
                        return;
                    }
                    Sheet.show(this, "Update available", "Build " + latest + " is ready",
                            new String[]{"Open download page"}, new int[]{R.drawable.ic_download},
                            null, -1, which -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(page))));
                });
            } catch (Exception e) {
                main.post(() -> status("Update check unavailable: " + e.getMessage()));
            }
        }).start();
    }

    // -------------------------------------------------------------- lifecycle

    private void closeCamera() {
        generation++;
        opening = false;
        stackRunning = false;
        stackFrames.clear();
        if (session != null) {
            session.close();
            session = null;
        }
        previewRequest = null;
        if (camera != null) {
            camera.close();
            camera = null;
        }
        if (photoReader != null) {
            photoReader.close();
            photoReader = null;
        }
        if (peakReader != null) {
            peakReader.close();
            peakReader = null;
        }
        peakingAnalyzer = null;
        if (previewSurface != null) {
            previewSurface.release();
            previewSurface = null;
        }
        tapRegion = null;
        lastAfState = -1;
        focusScore = 0f;
        autoFrameSensor = null;
        if (reticleView != null) {
            reticleView.clearPeaks();
            reticleView.clearAutoFrameBox();
        }
        if (histogramView != null) histogramView.clear();
        if (shutterButton != null) {
            shutterButton.setBusy(false);
            shutterButton.setProgress(0f);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (turns == null) {
            turns = new OrientationEventListener(this) {
                @Override
                public void onOrientationChanged(int orientation) {
                    if (orientation != ORIENTATION_UNKNOWN) {
                        deviceDegrees = ((orientation + 45) / 90 * 90) % 360;
                    }
                }
            };
        }
        turns.enable();
        active = true;
        openCamera();
        refreshToggles();
    }

    @Override
    protected void onPause() {
        if (turns != null) turns.disable();
        if (countdownTick != null) {
            main.removeCallbacks(countdownTick);
            countdownTick = null;
            countdownView.setVisibility(View.GONE);
        }
        active = false;
        closeCamera();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        imaging.shutdownNow();
        peakingWorker.shutdownNow();
        super.onDestroy();
    }

    private static float clamp01(float value) {
        return value < 0f ? 0f : value > 1f ? 1f : value;
    }

    private static int clamp(int value, int min, int max) {
        return value < min ? min : value > max ? max : value;
    }
}
