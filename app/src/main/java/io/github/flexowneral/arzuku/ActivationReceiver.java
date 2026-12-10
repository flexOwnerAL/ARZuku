package io.github.flexowneral.arzuku;

import android.app.Activity;
import android.content.*;

/** Only the explicitly permission-gated ADB receiver can write this key. */
public final class ActivationReceiver extends BroadcastReceiver {
    static final String ACTION="io.github.flexowneral.arzuku.USB_ACTIVATE", PREF="activation", TOKEN="token";
    @Override public void onReceive(Context context, Intent intent) {
        if (!ACTION.equals(intent.getAction())) return;
        String key=intent.getStringExtra(TOKEN);
        if (key==null || !key.matches("[0-9a-f]{64}")) return;
        if (context.getSharedPreferences(PREF,Context.MODE_PRIVATE).edit().putString(TOKEN,key).commit()) {
            setResultCode(Activity.RESULT_OK);
        }
    }
}
