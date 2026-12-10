package io.github.flexowneral.arzuku;

import android.app.Activity;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.color.DynamicColors;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textview.MaterialTextView;
import io.github.flexowneral.arzuku.core.Client;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;

public final class MainActivity extends AppCompatActivity {
    private static final int EXPORT=371, MAIN=-1, WRAP=-2;
    private static final String SETUP = "bash -c 'p=/sdcard/Download/arz-setup.sh; if [[ ! -r $p ]]; then termux-setup-storage; for ((i=0;i<30 && ! -r $p;i++)); do sleep 1; done; fi; bash \"$p\"'";
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private LinearLayout root;
    private MaterialTextView badge, state, detail;
    private MaterialButton refresh, pair, revoke, stop;
    private LinearProgressIndicator progress;
    private String current="off";
    private boolean busy;
    private int primary, onPrimary, onSurface, muted, surface, container, accent, onAccent;

    @Override public void onCreate(Bundle saved) {
        DynamicColors.applyToActivityIfAvailable(this);
        super.onCreate(saved);
        primary=color(com.google.android.material.R.attr.colorPrimary);
        onPrimary=color(com.google.android.material.R.attr.colorOnPrimary);
        onSurface=color(com.google.android.material.R.attr.colorOnSurface);
        muted=color(com.google.android.material.R.attr.colorOnSurfaceVariant);
        surface=color(com.google.android.material.R.attr.colorSurface);
        container=color(com.google.android.material.R.attr.colorSurfaceContainer);
        accent=color(com.google.android.material.R.attr.colorPrimaryContainer);
        onAccent=color(com.google.android.material.R.attr.colorOnPrimaryContainer);
        getWindow().setStatusBarColor(surface);
        getWindow().setNavigationBarColor(surface);
        if (androidx.core.graphics.ColorUtils.calculateLuminance(surface)>0.5) {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        }
        build();
    }
    @Override public void onResume() { super.onResume(); if (root!=null && !busy) request(Client.STATUS); }
    @Override public void onDestroy() { io.shutdownNow(); super.onDestroy(); }

    private void build() {
        ScrollView scroll=new ScrollView(this); scroll.setFillViewport(true); scroll.setBackgroundColor(surface);
        scroll.setClipToPadding(false); scroll.setPadding(dp(20),dp(16),dp(20),dp(20));
        root=column(); root.setGravity(Gravity.CENTER_HORIZONTAL); scroll.addView(root,new ScrollView.LayoutParams(MAIN,WRAP));
        setContentView(scroll);

        LinearLayout brand=row(); brand.setGravity(Gravity.CENTER_VERTICAL); append(root,brand,6);
        ImageView emblem=new ImageView(this); emblem.setImageResource(R.drawable.ic_arzuku);
        brand.addView(emblem,new LinearLayout.LayoutParams(dp(46),dp(46)));
        LinearLayout words=column(); LinearLayout.LayoutParams brandParams=new LinearLayout.LayoutParams(MAIN,WRAP); brandParams.setMarginStart(dp(13)); brand.addView(words,brandParams);
        words.addView(text("ARZuku",25,onSurface,true)); words.addView(text("BY @flexOwnerAL",11,muted,true));

        LinearLayout hero=card(20,accent,28);
        badge=text("●  USB SHELL",11,onPrimary,true); badge.setLetterSpacing(0.1f);
        GradientDrawable capsule=new GradientDrawable(); capsule.setColor(primary); capsule.setCornerRadius(dp(30));
        badge.setBackground(capsule); badge.setPadding(dp(12),dp(7),dp(12),dp(7));
        hero.addView(badge,new LinearLayout.LayoutParams(WRAP,WRAP));
        state=text("Проверяем…",30,onAccent,true); append(hero,state,17);
        detail=text("Локальная сессия Android",15,onAccent,false); append(hero,detail,6);
        progress=new LinearProgressIndicator(this); progress.setIndeterminate(true); progress.setVisibility(View.GONE); append(hero,progress,14);
        refresh=button("Обновить статус",false); refresh.setOnClickListener(v->request(Client.STATUS)); append(hero,refresh,12);

        LinearLayout usb=card(13,container,24);
        usb.addView(text("01  /  АКТИВАЦИЯ",12,primary,true));
        append(usb,text("Подключи по USB",22,onSurface,true),7);
        append(usb,text("Включи отладку по USB, подключи телефон к компьютеру и запусти скрипт из релиза. После запуска кабель можно отключить.",15,muted,false),6);
        append(usb,code("bash start-usb.sh"),11);

        LinearLayout termux=card(13,container,24);
        termux.addView(text("02  /  TERMUX",12,primary,true));
        append(termux,text("Установи команду arz",22,onSurface,true),7);
        append(termux,text("Сохрани скрипт в «Загрузки», скопируй команду и вставь её в Termux. Если Android спросит доступ к файлам — разреши. Когда скрипт попросит код, возьми его здесь.",15,muted,false),6);
        MaterialButton save=button("Сохранить arz-setup.sh",false); append(termux,save,11);
        save.setOnClickListener(v->exportScript());
        MaterialButton copy=button("Копировать команду установки",false); append(termux,copy,3);
        copy.setOnClickListener(v->clip("Установка ARZuku",SETUP,false));
        pair=button("Создать код подключения",true); append(termux,pair,5);
        pair.setOnClickListener(v->{
            if ("paired".equals(current)) confirm("Создать новый код?","Старый ключ Termux перестанет работать, текущие подключения ARZuku будут закрыты.",()->request(Client.PAIR));
            else request(Client.PAIR);
        });
        append(termux,code("arz -- id  ·  arz doctor"),11);

        LinearLayout access=card(13,container,24);
        access.addView(text("03  /  УПРАВЛЕНИЕ",12,primary,true));
        append(access,text("Доступ и сессия",22,onSurface,true),7);
        append(access,text("Доступ Termux даёт права ADB shell, не root. После перезагрузки снова запусти скрипт по USB.",15,muted,false),6);
        revoke=button("Отозвать доступ Termux",false); append(access,revoke,10);
        revoke.setOnClickListener(v->confirm("Отозвать доступ Termux?","Старый ключ перестанет работать. Чтобы подключиться снова, понадобится новый код.",()->request(Client.REVOKE)));
        stop=button("Остановить ARZuku",false); append(access,stop,3);
        stop.setOnClickListener(v->confirm("Остановить ARZuku?","Для следующего запуска подключи телефон по USB.",()->request(Client.STOP)));
        MaterialTextView footer=text("ARZUKU  /  0.1.0  /  USB PREVIEW",11,muted,true); footer.setGravity(Gravity.CENTER); append(root,footer,18);
        update("off");
    }

    private void request(int action) {
        if (busy) return;
        String key=getSharedPreferences(ActivationReceiver.PREF,MODE_PRIVATE).getString(ActivationReceiver.TOKEN,"");
        if (key.isEmpty()) { update("off"); return; }
        busy=true; update(current);
        io.execute(()->{
            String result=null;
            try { result=Client.admin(key,action); } catch (IOException|RuntimeException ignored) { }
            final String answer=result;
            runOnUiThread(()->{
                if (isFinishing() || isDestroyed()) return;
                busy=false;
                if (answer==null) {
                    update("off");
                    if (action!=Client.STATUS) notice("Сервис недоступен. Проверь запуск по USB.");
                } else if (action==Client.PAIR) { update("paired"); showKey(answer); }
                else if (action==Client.REVOKE) { update("ready"); notice("Доступ Termux отозван"); }
                else if (action==Client.STOP) { update("off"); notice("ARZuku остановлен"); }
                else update("paired".equals(answer) ? "paired" : "ready");
            });
        });
    }
    private void update(String next) {
        current=next; boolean online=!"off".equals(next), connected="paired".equals(next);
        badge.setText(online ? "●  СЕРВИС ЗАПУЩЕН" : "○  НЕТ СЕССИИ");
        state.setText(connected ? "Доступ Termux выдан" : online ? "ARZuku запущен" : "Нужна активация");
        detail.setText(connected ? "ADB shell · проверь через arz doctor" : online ? "ADB shell · Wi-Fi и кабель не нужны" : "Запусти один раз по USB. Wi-Fi не нужен.");
        progress.setVisibility(busy ? View.VISIBLE : View.GONE);
        refresh.setEnabled(!busy); pair.setEnabled(online&&!busy); revoke.setEnabled(connected&&!busy); stop.setEnabled(online&&!busy);
    }
    private void exportScript() {
        Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE,"arz-setup.sh")
                .putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI,Uri.parse("content://com.android.externalstorage.documents/document/primary%3ADownload"));
        try { startActivityForResult(i,EXPORT); } catch (ActivityNotFoundException e) { notice("На устройстве нет приложения для сохранения файла"); }
    }
    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data) {
        super.onActivityResult(requestCode,resultCode,data);
        if (requestCode!=EXPORT || resultCode!=Activity.RESULT_OK || data==null || data.getData()==null) return;
        Uri uri=data.getData();
        io.execute(()->{
            boolean ok=false;
            try (OutputStream out=getContentResolver().openOutputStream(uri,"wt");
                 InputStream template=getAssets().open("termux-installer.sh");
                 InputStream jar=getAssets().open("arz-core.jar")) {
                if (out==null) throw new IOException("No output stream");
                transfer(template,out);
                out.write("\nbase64 -d >\"$work/arz.jar\" <<'ARZ_DEX'\n".getBytes(StandardCharsets.US_ASCII));
                ByteArrayOutputStream dataJar=new ByteArrayOutputStream(); transfer(jar,dataJar);
                out.write(android.util.Base64.encode(dataJar.toByteArray(),android.util.Base64.DEFAULT));
                out.write("\nARZ_DEX\nfinish_install\n".getBytes(StandardCharsets.US_ASCII));
                out.flush(); ok=true;
            } catch (IOException|RuntimeException ignored) {}
            final boolean saved=ok;
            runOnUiThread(()->{ if (!isDestroyed()) notice(saved ? "Скрипт сохранён. Теперь скопируй команду установки." : "Не удалось сохранить скрипт"); });
        });
    }
    private void showKey(String key) {
        androidx.appcompat.app.AlertDialog dialog=new MaterialAlertDialogBuilder(this).setTitle("Код подключения")
                .setMessage("Скопируй код и вставь его в Termux, когда установщик попросит. Это ключ к правам ADB shell: никому его не отправляй. При переустановке кода используй arz setup.")
                .setNegativeButton("Закрыть",null).setPositiveButton("Копировать код",(d,w)->clip("Код ARZuku",key,true)).create();
        if (dialog.getWindow()!=null) dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        dialog.show();
    }
    private void clip(String label,String s,boolean secret) {
        ClipboardManager cb=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
        ClipData data=ClipData.newPlainText(label,s);
        if (secret) { PersistableBundle meta=new PersistableBundle(); meta.putBoolean("android.content.extra.IS_SENSITIVE",true); data.getDescription().setExtras(meta); }
        cb.setPrimaryClip(data); notice(secret ? "Код скопирован. Вставь его в Termux." : "Команда скопирована");
    }
    private void confirm(String title,String message,Runnable action) {
        new MaterialAlertDialogBuilder(this).setTitle(title).setMessage(message).setNegativeButton("Отмена",null)
                .setPositiveButton("Продолжить",(d,w)->action.run()).show();
    }
    private LinearLayout card(int top,int bg,int radius) {
        MaterialCardView card=new MaterialCardView(this); card.setCardBackgroundColor(bg); card.setRadius(dp(radius)); card.setStrokeWidth(0); card.setCardElevation(0f);
        LinearLayout body=column(); body.setPadding(dp(18),dp(18),dp(18),dp(18)); card.addView(body,new FrameLayout.LayoutParams(MAIN,WRAP)); append(root,card,top); return body;
    }
    private MaterialButton button(String s,boolean filled) {
        MaterialButton b=new MaterialButton(this); b.setText(s); b.setAllCaps(false); b.setMinHeight(dp(48)); b.setCornerRadius(dp(24));
        if (!filled) { b.setBackgroundTintList(ColorStateList.valueOf(Color.TRANSPARENT)); b.setTextColor(new ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},new int[]{muted,primary})); b.setStrokeColor(ColorStateList.valueOf(muted)); b.setStrokeWidth(dp(1)); }
        return b;
    }
    private MaterialTextView code(String s) { MaterialTextView t=text(s,13,primary,false); t.setTypeface(Typeface.MONOSPACE); t.setTextIsSelectable(true); return t; }
    private MaterialTextView text(String s,int size,int fg,boolean bold) {
        MaterialTextView t=new MaterialTextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(fg);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL)); return t;
    }
    private LinearLayout column() { LinearLayout l=new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); return l; }
    private LinearLayout row() { return new LinearLayout(this); }
    private void append(LinearLayout to, View v, int top) { LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(MAIN,WRAP); p.topMargin=dp(top); to.addView(v,p); }
    private void notice(String text) { Snackbar.make(root,text,Snackbar.LENGTH_LONG).show(); }
    private int dp(int x) { return Math.round(x*getResources().getDisplayMetrics().density); }
    private int color(int id) { return MaterialColors.getColor(this,id,"ARZuku theme"); }
    private static void transfer(InputStream in,OutputStream out) throws IOException { byte[] b=new byte[8192]; int n; while ((n=in.read(b))!=-1) out.write(b,0,n); }
}
