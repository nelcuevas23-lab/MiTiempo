package com.nelson.timerpantalla;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Vuelve a encender la burbuja cuando el dispositivo se reinicia. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        if (!Intent.ACTION_BOOT_COMPLETED.equals(i.getAction())) return;
        Store.load(c);
        try { MainActivity.startBubbleIfReady(c); } catch (Exception ignored) {}
    }
}
