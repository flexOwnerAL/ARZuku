package io.github.flexowneral.arzuku;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.ColorUtils;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.DynamicColors;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textview.MaterialTextView;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends AppCompatActivity {
    private static final int EXPORT = 371;
    private static final int MATCH = -1, WRAP = -2;
    private static final String SCRIPT = "termux-installer.sh";
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private LinearLayout root;
    private int primary, surface, onSurface, muted, container, accent, onAccent;

    @Override public void onCreate(Bundle saved) {
        DynamicColors.applyToActivityIfAvailable(this);
        super.onCreate(saved);
        primary = color(androidx.appcompat.R.attr.colorPrimary);
        surface = color(com.google.android.material.R.attr.colorSurface);
        onSurface = color(com.google.android.material.R.attr.colorOnSurface);
        muted = color(com.google.android.material.R.attr.colorOnSurfaceVariant);
        container = color(com.google.android.material.R.attr.colorSurfaceContainer);
        accent = color(com.google.android.material.R.attr.colorPrimaryContainer);
        onAccent = color(com.google.android.material.R.attr.colorOnPrimaryContainer);
        getWindow().setStatusBarColor(surface);
        getWindow().setNavigationBarColor(surface);
        if (ColorUtils.calculateLuminance(surface) > 0.5) {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        }
        build();
    }

    @Override public void onDestroy() {
        io.shutdownNow();
        super.onDestroy();
    }

    private void build() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(surface);
        root = column();
        root.setPadding(dp(20), dp(12), dp(20), dp(24));
        scroll.addView(root, new ScrollView.LayoutParams(MATCH, WRAP));
        setContentView(scroll);

        LinearLayout brand = new LinearLayout(this);
        brand.setGravity(Gravity.CENTER_VERTICAL);
        append(root, brand, 4);
        ImageView emblem = new ImageView(this);
        emblem.setImageResource(R.drawable.ic_arzuku);
        emblem.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        brand.addView(emblem, new LinearLayout.LayoutParams(dp(48), dp(48)));
        LinearLayout words = column();
        LinearLayout.LayoutParams brandParams = new LinearLayout.LayoutParams(MATCH, WRAP);
        brandParams.setMarginStart(dp(12));
        brand.addView(words, brandParams);
        words.addView(text("ARZuku", 25, onSurface, true));
        words.addView(text("ОФЛАЙН • @flexOwnerAL", 12, muted, true));

        LinearLayout hero = card(16, accent, 32);
        MaterialTextView badge = text("ЛОКАЛЬНЫЙ РЕЖИМ", 11, onAccent, true);
        badge.setLetterSpacing(0.10f);
        GradientDrawable capsule = new GradientDrawable();
        capsule.setColor(surface);
        capsule.setCornerRadius(dp(24));
        badge.setTextColor(onSurface);
        badge.setBackground(capsule);
        badge.setPadding(dp(12), dp(7), dp(12), dp(7));
        hero.addView(badge, new LinearLayout.LayoutParams(WRAP, WRAP));
        append(hero, text("Твой терминал.\nБез сети.", 33, onAccent, true), 13);
        append(hero, text("Установщик уже в приложении. Никаких скачиваний, ПК, USB или Wi‑Fi.", 15, onAccent, false), 8);

        LinearLayout termux = card(12, container, 26);
        termux.addView(text("01  /  УСТАНОВКА", 12, primary, true));
        append(termux, text("Добавь arz в Termux", 22, onSurface, true), 6);
        append(termux, text("Скопируй установку, открой Termux, вставь текст целиком и нажми Enter.", 15, muted, false), 7);
        MaterialButton copy = new MaterialButton(this);
        copy.setAllCaps(false);
        copy.setMinHeight(dp(48));
        copy.setCornerRadius(dp(28));
        copy.setText("Копировать установку");
        copy.setOnClickListener(v -> copyInstall());
        append(termux, copy, 13);
        MaterialButton save = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        save.setAllCaps(false);
        save.setMinHeight(dp(48));
        save.setCornerRadius(dp(28));
        save.setText("Сохранить arz-setup.sh");
        save.setOnClickListener(v -> exportScript());
        append(termux, save, 3);

        LinearLayout access = card(12, container, 26);
        access.addView(text("02  /  ПРАВА ДОСТУПА", 12, primary, true));
        append(access, text("Проверь, что доступно", 22, onSurface, true), 6);
        append(access, code("arz doctor"), 8);
        append(access, text("Без root команды выполняются с обычными правами Termux. Приложение не даёт прав ADB shell.", 15, muted, false), 8);
        append(access, code("arz -- id"), 8);
        append(access, text("Если root уже настроен, выдай доступ Termux в менеджере root. Там же его можно отозвать.", 15, muted, false), 13);
        append(access, code("arz root -- id"), 8);

        MaterialTextView footer = text("ARZUKU  /  OFFLINE 0.2.0", 11, muted, true);
        footer.setGravity(Gravity.CENTER);
        append(root, footer, 18);
    }

    private void copyInstall() {
        try (InputStream in = getAssets().open(SCRIPT)) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            transfer(in, bytes);
            String payload = Base64.encodeToString(bytes.toByteArray(), Base64.DEFAULT);
            // Fixed heredoc delimiter: underscores are outside the base64 alphabet.
            // If decoding fails, do not pass an incomplete script to bash.
            String command = "(arz_setup=$(base64 -d <<'ARZ_SETUP'\n" + payload
                    + "ARZ_SETUP\n) && bash -c \"$arz_setup\")";
            ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            clipboard.setPrimaryClip(ClipData.newPlainText("Установка ARZuku", command));
            notice("Скопировано. Вставь в Termux и нажми Enter.");
        } catch (IOException | RuntimeException e) {
            notice("Не удалось скопировать установку");
        }
    }

    private void exportScript() {
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE, "arz-setup.sh")
                .putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI,
                        Uri.parse("content://com.android.externalstorage.documents/document/primary%3ADownload"));
        try {
            startActivityForResult(intent, EXPORT);
        } catch (ActivityNotFoundException e) {
            notice("На устройстве нет приложения для сохранения файла");
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != EXPORT || resultCode != Activity.RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        io.execute(() -> {
            boolean ok = false;
            try (InputStream in = getAssets().open(SCRIPT);
                 OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
                if (out == null) throw new IOException("No output stream");
                transfer(in, out);
                out.flush();
                ok = true;
            } catch (IOException | RuntimeException ignored) {
                // The selected document provider may have gone away.
            }
            final boolean saved = ok;
            runOnUiThread(() -> {
                if (!isDestroyed()) notice(saved ? "Скрипт сохранён" : "Не удалось сохранить скрипт");
            });
        });
    }

    private LinearLayout card(int top, int background, int radius) {
        MaterialCardView card = new MaterialCardView(this);
        card.setCardBackgroundColor(background);
        card.setRadius(dp(radius));
        card.setStrokeWidth(0);
        card.setCardElevation(0f);
        LinearLayout body = column();
        body.setPadding(dp(18), dp(18), dp(18), dp(18));
        card.addView(body, new FrameLayout.LayoutParams(MATCH, WRAP));
        append(root, card, top);
        return body;
    }

    private MaterialTextView code(String value) {
        MaterialTextView text = text(value, 14, primary, false);
        text.setTypeface(Typeface.MONOSPACE);
        text.setTextIsSelectable(true);
        return text;
    }

    private MaterialTextView text(String value, int size, int foreground, boolean bold) {
        MaterialTextView text = new MaterialTextView(this);
        text.setText(value);
        text.setTextSize(size);
        text.setTextColor(foreground);
        if (bold) text.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return text;
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private void append(LinearLayout parent, View child, int top) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(MATCH, WRAP);
        params.topMargin = dp(top);
        parent.addView(child, params);
    }

    private void notice(String value) { Snackbar.make(root, value, Snackbar.LENGTH_LONG).show(); }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private int color(int attribute) { return MaterialColors.getColor(this, attribute, "ARZuku theme"); }

    private static void transfer(InputStream in, OutputStream out) throws IOException {
        byte[] buffer = new byte[8192];
        int count;
        while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
    }
}
