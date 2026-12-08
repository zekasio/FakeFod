package dev.fakefod;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.InputStream;

public class MainActivity extends Activity {
    private FodConfig config;
    private FakeFodView previewView;
    private TextView holdLabel;
    private TextView sizeLabel;
    private TextView bottomLabel;
    private float d;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        d = getResources().getDisplayMetrics().density;
        config = FodConfig.loadFromPrefs(this);

        Bitmap iconBmp = null;
        try (InputStream is = getAssets().open("fod_icon.png")) {
            iconBmp = BitmapFactory.decodeStream(is);
        } catch (Throwable ignored) {}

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
        subtitle.setText("Orijinal One UI & LockStar Lottie animasyonları — anında uygulanır");
        subtitle.setTextSize(13f);
        subtitle.setTextColor(Color.parseColor("#9BA3B4"));
        subtitle.setPadding(0, dp(4), 0, dp(16));
        root.addView(subtitle);

        // Live preview card (big enough for full 1440x1440 One UI Lottie animations!)
        LinearLayout previewCard = makeCard();
        previewCard.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView prevHint = new TextView(this);
        prevHint.setText("Canlı Önizleme — Basılı tutup orijinal efekti izle");
        prevHint.setTextSize(13f);
        prevHint.setTextColor(Color.parseColor("#B8C4DA"));
        previewCard.addView(prevHint);

        FrameLayout previewBox = new FrameLayout(this);
        LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(260));
        previewBox.setLayoutParams(pbLp);

        previewView = new FakeFodView(this, getAssets(), iconBmp, config, () ->
                Toast.makeText(MainActivity.this, "Kilit açıldı!", Toast.LENGTH_SHORT).show()
        );
        FrameLayout.LayoutParams fvLp = new FrameLayout.LayoutParams(dp(260), dp(260));
        fvLp.gravity = Gravity.CENTER;
        previewBox.addView(previewView, fvLp);
        previewCard.addView(previewBox);
        root.addView(previewCard);

        // Animation selector card
        LinearLayout animCard = makeCard();
        animCard.addView(makeSectionTitle("Orijinal One UI / LockStar Animasyonu"));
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

        // Icon style card
        LinearLayout iconCard = makeCard();
        iconCard.addView(makeSectionTitle("FOD İkon Stili"));
        RadioGroup iconGroup = new RadioGroup(this);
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
        iconCard.addView(iconGroup);
        root.addView(iconCard);

        // Sliders card
        LinearLayout sliderCard = makeCard();
        sliderCard.addView(makeSectionTitle("Süre, Boyut ve Konum (LockStar Uyumu)"));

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

    private void applyAndBroadcast() {
        config.saveToPrefs(this);
        previewView.setConfig(config);
        sendBroadcast(config.toBroadcastIntent());
    }

    private void updateHoldLabel() {
        holdLabel.setText(String.format("Basılı Tutma Süresi: %.2f sn (%d ms)", config.holdMs / 1000f, config.holdMs));
    }

    private void updateSizeLabel() {
        sizeLabel.setText("İkon Boyutu: " + config.sizeDp + " dp");
    }

    private void updateBottomLabel() {
        bottomLabel.setText("Alttan Yükseklik: " + config.bottomDp + " dp");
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
