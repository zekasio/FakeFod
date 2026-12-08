package dev.fakefod;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

public class MainActivity extends Activity {
    private static final int REQ_PICK_IMAGE = 7001;

    private FodConfig config;
    private FakeFodView previewView;
    private TextView holdLabel;
    private TextView sizeLabel;
    private TextView animSizeLabel;
    private TextView animSpeedLabel;
    private TextView bottomLabel;
    private float d;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        d = getResources().getDisplayMetrics().density;
        config = FodConfig.loadFromPrefs(this);

        Bitmap iconBmp = FodConfig.loadCustomIconLocal(this);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.parseColor("#0D0F14"));
        scroll.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(18);
        root.setPadding(pad, dp(42), pad, dp(36));
        scroll.addView(root);

        // Header
        TextView title = new TextView(this);
        title.setText("Fake FOD");
        title.setTextSize(28f);
        title.setTextColor(Color.WHITE);
        root.addView(title);

        TextView subtitle = new TextView(this);
        subtitle.setText("One UI Lottie unlock animations & custom FOD icon");
        subtitle.setTextSize(13f);
        subtitle.setTextColor(Color.parseColor("#9BA3B4"));
        subtitle.setPadding(0, dp(4), 0, dp(16));
        root.addView(subtitle);

        // Live preview card
        LinearLayout previewCard = makeCard();
        previewCard.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView prevHint = new TextView(this);
        prevHint.setText("Live Preview — Hold to test the unlock effect");
        prevHint.setTextSize(13f);
        prevHint.setTextColor(Color.parseColor("#B8C4DA"));
        previewCard.addView(prevHint);

        FrameLayout previewBox = new FrameLayout(this);
        LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(260));
        previewBox.setLayoutParams(pbLp);

        previewView = new FakeFodView(this, getAssets(), iconBmp, config, () ->
                Toast.makeText(MainActivity.this, "Unlocked!", Toast.LENGTH_SHORT).show()
        );
        FrameLayout.LayoutParams fvLp = new FrameLayout.LayoutParams(dp(260), dp(260));
        fvLp.gravity = Gravity.CENTER;
        previewBox.addView(previewView, fvLp);
        previewCard.addView(previewBox);
        root.addView(previewCard);

        // Custom icon picker card
        LinearLayout pickerCard = makeCard();
        pickerCard.addView(makeSectionTitle("Custom Icon (PNG / JPG)"));

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setWeightSum(2f);

        Button pickBtn = makeButton("Pick Image from Gallery", Color.parseColor("#2B6CB0"));
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, dp(46), 1.3f);
        lp1.rightMargin = dp(8);
        pickBtn.setLayoutParams(lp1);
        pickBtn.setOnClickListener(v -> openImagePicker());

        Button resetBtn = makeButton("Reset", Color.parseColor("#2D3442"));
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, dp(46), 0.7f);
        resetBtn.setLayoutParams(lp2);
        resetBtn.setOnClickListener(v -> resetCustomIcon());

        btnRow.addView(pickBtn);
        btnRow.addView(resetBtn);
        pickerCard.addView(btnRow);

        RadioGroup iconGroup = new RadioGroup(this);
        iconGroup.setPadding(0, dp(10), 0, 0);
        for (int i = 0; i < FodConfig.ICON_NAMES.length; i++) {
            final int idx = i;
            RadioButton rb = makeRadio(FodConfig.ICON_NAMES[i], i == config.iconStyle);
            rb.setId(2000 + i);
            rb.setOnClickListener(v -> {
                config.iconStyle = idx;
                applyAndBroadcast();
            });
            iconGroup.addView(rb);
        }
        pickerCard.addView(iconGroup);
        root.addView(pickerCard);

        // Animation selector card
        LinearLayout animCard = makeCard();
        animCard.addView(makeSectionTitle("Unlock Animation"));
        RadioGroup animGroup = new RadioGroup(this);
        for (int i = 0; i < FodConfig.ANIM_NAMES.length; i++) {
            final int idx = i;
            RadioButton rb = makeRadio(FodConfig.ANIM_NAMES[i], i == config.animStyle);
            rb.setId(1000 + i);
            rb.setOnClickListener(v -> {
                config.animStyle = idx;
                applyAndBroadcast();
                previewView.triggerPreviewBurst();
            });
            animGroup.addView(rb);
        }
        animCard.addView(animGroup);
        root.addView(animCard);

        // Sliders card
        LinearLayout sliderCard = makeCard();
        sliderCard.addView(makeSectionTitle("Timing, Size & Position"));

        holdLabel = makeSliderLabel();
        sliderCard.addView(holdLabel);
        SeekBar holdBar = new SeekBar(this);
        holdBar.setMax(20);
        holdBar.setProgress(config.holdMs / 50);
        updateHoldLabel();
        holdBar.setOnSeekBarChangeListener(new SimpleSeek() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                config.holdMs = p * 50;
                updateHoldLabel();
                if (fromUser) applyAndBroadcast();
            }
        });
        sliderCard.addView(holdBar);

        // Size: 44..96dp
        sizeLabel = makeSliderLabel();
        sliderCard.addView(sizeLabel);
        SeekBar sizeBar = new SeekBar(this);
        sizeBar.setMax(52);
        sizeBar.setProgress(Math.max(0, Math.min(52, config.sizeDp - 44)));
        updateSizeLabel();
        sizeBar.setOnSeekBarChangeListener(new SimpleSeek() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                config.sizeDp = 44 + p;
                updateSizeLabel();
                if (fromUser) applyAndBroadcast();
            }
        });
        sliderCard.addView(sizeBar);

        // Animation Size: 200..520dp (step 10dp)
        animSizeLabel = makeSliderLabel();
        sliderCard.addView(animSizeLabel);
        SeekBar animSizeBar = new SeekBar(this);
        animSizeBar.setMax(32);
        animSizeBar.setProgress(Math.max(0, Math.min(32, (config.animSizeDp - 200) / 10)));
        updateAnimSizeLabel();
        animSizeBar.setOnSeekBarChangeListener(new SimpleSeek() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                config.animSizeDp = 200 + (p * 10);
                updateAnimSizeLabel();
                if (fromUser) applyAndBroadcast();
            }
            @Override public void onStopTrackingTouch(SeekBar seekBar) {
                previewView.triggerPreviewBurst();
            }
        });
        sliderCard.addView(animSizeBar);

        // Animation Speed: 0.25x..3.00x (25%..300%, step 5%)
        animSpeedLabel = makeSliderLabel();
        sliderCard.addView(animSpeedLabel);
        SeekBar animSpeedBar = new SeekBar(this);
        animSpeedBar.setMax(55);
        animSpeedBar.setProgress(Math.max(0, Math.min(55, (config.animSpeedPct - 25) / 5)));
        updateAnimSpeedLabel();
        animSpeedBar.setOnSeekBarChangeListener(new SimpleSeek() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                config.animSpeedPct = 25 + (p * 5);
                updateAnimSpeedLabel();
                if (fromUser) applyAndBroadcast();
            }
            @Override public void onStopTrackingTouch(SeekBar seekBar) {
                previewView.triggerPreviewBurst();
            }
        });
        sliderCard.addView(animSpeedBar);

        bottomLabel = makeSliderLabel();
        sliderCard.addView(bottomLabel);
        SeekBar bottomBar = new SeekBar(this);
        bottomBar.setMax(200);
        bottomBar.setProgress(Math.max(0, Math.min(200, config.bottomDp - 40)));
        updateBottomLabel();
        bottomBar.setOnSeekBarChangeListener(new SimpleSeek() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                config.bottomDp = 40 + p;
                updateBottomLabel();
                if (fromUser) applyAndBroadcast();
            }
        });
        sliderCard.addView(bottomBar);

        root.addView(sliderCard);
        setContentView(scroll);

        applyAndBroadcast();
    }

    private void openImagePicker() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/*");
        startActivityForResult(intent, REQ_PICK_IMAGE);
    }

    private void resetCustomIcon() {
        File f = FodConfig.getCustomIconFile(this);
        if (f.exists()) f.delete();
        config.iconVersion = System.currentTimeMillis();
        Bitmap bmp = FodConfig.loadCustomIconLocal(this);
        previewView.setCustomIcon(bmp);
        applyAndBroadcast();
        Toast.makeText(this, "Reset to default icon", Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PICK_IMAGE && resultCode == RESULT_OK && data != null && data.getData() != null) {
            importCustomIcon(data.getData());
        }
    }

    private void importCustomIcon(Uri uri) {
        try (InputStream is = getContentResolver().openInputStream(uri)) {
            Bitmap raw = BitmapFactory.decodeStream(is);
            if (raw == null) {
                Toast.makeText(this, "Failed to decode image", Toast.LENGTH_SHORT).show();
                return;
            }
            Bitmap trimmed = trimTransparentAndResize(raw, 256);
            File outFile = FodConfig.getCustomIconFile(this);
            try (FileOutputStream fos = new FileOutputStream(outFile)) {
                trimmed.compress(Bitmap.CompressFormat.PNG, 100, fos);
            }
            config.iconVersion = System.currentTimeMillis();
            if (config.iconStyle == FodConfig.ICON_ONEUI_FP) {
                config.iconStyle = FodConfig.ICON_CUSTOM_PURE;
                RadioButton rb = findViewById(2000);
                if (rb != null) rb.setChecked(true);
            }
            previewView.setCustomIcon(trimmed);
            applyAndBroadcast();
            Toast.makeText(this, "Custom icon applied!", Toast.LENGTH_SHORT).show();
        } catch (Throwable t) {
            Toast.makeText(this, "Error: " + t.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private Bitmap trimTransparentAndResize(Bitmap src, int targetSize) {
        int w = src.getWidth();
        int h = src.getHeight();
        int[] pixels = new int[w * h];
        src.getPixels(pixels, 0, w, 0, 0, w, h);

        int minX = w, minY = h, maxX = -1, maxY = -1;
        for (int y = 0; y < h; y++) {
            int row = y * w;
            for (int x = 0; x < w; x++) {
                int alpha = (pixels[row + x] >>> 24) & 0xFF;
                if (alpha > 10) {
                    if (x < minX) minX = x;
                    if (x > maxX) maxX = x;
                    if (y < minY) minY = y;
                    if (y > maxY) maxY = y;
                }
            }
        }

        Bitmap cropped = (maxX >= minX && maxY >= minY)
                ? Bitmap.createBitmap(src, minX, minY, maxX - minX + 1, maxY - minY + 1)
                : src;

        int cw = cropped.getWidth();
        int ch = cropped.getHeight();
        int side = Math.max(cw, ch);
        Bitmap square = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(square);
        c.drawBitmap(cropped, (side - cw) / 2f, (side - ch) / 2f, null);

        return Bitmap.createScaledBitmap(square, targetSize, targetSize, true);
    }

    private void applyAndBroadcast() {
        config.saveToPrefs(this);
        previewView.setConfig(config);
        sendBroadcast(config.toBroadcastIntent());
    }

    private void updateHoldLabel() {
        holdLabel.setText(String.format("Hold Duration: %.2f s (%d ms)", config.holdMs / 1000f, config.holdMs));
    }

    private void updateSizeLabel() {
        sizeLabel.setText("Icon Size: " + config.sizeDp + " dp");
    }

    private void updateAnimSizeLabel() {
        animSizeLabel.setText("Animation Size: " + config.animSizeDp + " dp");
    }

    private void updateAnimSpeedLabel() {
        animSpeedLabel.setText(String.format("Animation Speed: %.2fx", config.animSpeedPct / 100f));
    }

    private void updateBottomLabel() {
        bottomLabel.setText("Bottom Offset: " + config.bottomDp + " dp");
    }

    private Button makeButton(String text, int bgColor) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(Color.WHITE);
        b.setTextSize(13.5f);
        b.setAllCaps(false);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(bgColor);
        bg.setCornerRadius(dp(12));
        b.setBackground(bg);
        return b;
    }

    private LinearLayout makeCard() {
        LinearLayout ll = new LinearLayout(this);
        ll.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#181C24"));
        bg.setCornerRadius(dp(20));
        ll.setBackground(bg);
        int p = dp(16);
        ll.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(14);
        ll.setLayoutParams(lp);
        return ll;
    }

    private TextView makeSectionTitle(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(15f);
        tv.setTextColor(Color.parseColor("#8CC8FF"));
        tv.setPadding(0, 0, 0, dp(8));
        return tv;
    }

    private TextView makeSliderLabel() {
        TextView tv = new TextView(this);
        tv.setTextSize(14f);
        tv.setTextColor(Color.WHITE);
        tv.setPadding(0, dp(10), 0, dp(4));
        return tv;
    }

    private RadioButton makeRadio(String text, boolean checked) {
        RadioButton rb = new RadioButton(this);
        rb.setText(text);
        rb.setTextColor(Color.WHITE);
        rb.setTextSize(14.5f);
        rb.setChecked(checked);
        rb.setPadding(dp(6), dp(8), dp(6), dp(8));
        return rb;
    }

    private int dp(int v) {
        return (int) (v * d + 0.5f);
    }

    private abstract static class SimpleSeek implements SeekBar.OnSeekBarChangeListener {
        @Override public void onStartTrackingTouch(SeekBar seekBar) {}
        @Override public void onStopTrackingTouch(SeekBar seekBar) {}
    }
}
