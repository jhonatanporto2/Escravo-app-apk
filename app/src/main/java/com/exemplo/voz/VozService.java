package com.exemplo.voz;

import android.app.*;
import android.content.Intent;
import android.net.Uri;
import android.os.*;
import java.util.regex.Pattern;
import org.json.JSONObject;
import org.vosk.Model;
import org.vosk.Recognizer;
import org.vosk.android.*;

public class VozService extends Service implements RecognitionListener {
    public static String status = "Parado";

    // {formas de falar, pacote do app, site reserva}
    private static final String[][] COMANDOS = {
        {"youtube|you tube|iutube|iu tube|u tube", "com.google.android.youtube", "https://youtube.com"},
        {"facebook|face book|face|feice", "com.facebook.katana", "https://facebook.com"},
        {"instagram|insta", "com.instagram.android", "https://instagram.com"},
        {"firefox|fire fox|faiar fox|fox", "org.mozilla.firefox", "https://mozilla.org/firefox"}
    };

    private Model modelo;
    private Recognizer reconhecedor;
    private SpeechService microfone;
    private boolean ativo;
    private long pausaAte;

    @Override
    public int onStartCommand(Intent i, int flags, int id) {
        if (i != null && "PARAR".equals(i.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel("voz", "Voz", NotificationManager.IMPORTANCE_LOW));
        PendingIntent parar = PendingIntent.getService(this, 1,
                new Intent(this, VozService.class).setAction("PARAR"), PendingIntent.FLAG_IMMUTABLE);
        startForeground(1, new Notification.Builder(this, "voz")
                .setContentTitle("Escravo ouvindo")
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .addAction(android.R.drawable.ic_media_pause, "Parar", parar)
                .build());
        if (!ativo) {
            ativo = true;
            status = "Carregando...";
            StorageService.unpack(this, "model-pt", "model", m -> {
                if (!ativo) { m.close(); return; }
                try {
                    modelo = m;
                    reconhecedor = new Recognizer(m, 16000f);
                    microfone = new SpeechService(reconhecedor, 16000f);
                    microfone.startListening(this);
                    status = "Pode falar";
                } catch (Exception e) {
                    status = "Erro no microfone: " + e.getMessage();
                }
            }, e -> status = "Erro no modelo: " + e.getMessage());
        }
        return START_NOT_STICKY;
    }

    private void analisar(String json, String campo) {
        if (SystemClock.elapsedRealtime() < pausaAte) return;
        String frase;
        try {
            frase = new JSONObject(json).optString(campo).toLowerCase();
        } catch (Exception e) {
            return;
        }
        if (frase.isEmpty()) return;
        status = "Ouvi: " + frase;
        for (String[] c : COMANDOS) {
            if (Pattern.compile("\\b(" + c[0] + ")\\b").matcher(frase).find()) {
                pausaAte = SystemClock.elapsedRealtime() + 3000;
                microfone.reset();
                Intent app = getPackageManager().getLaunchIntentForPackage(c[1]);
                if (app == null) app = new Intent(Intent.ACTION_VIEW, Uri.parse(c[2]));
                try {
                    startActivity(app.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                } catch (Exception e) {
                    status = "Não consegui abrir: " + e.getMessage();
                }
                return;
            }
        }
    }

    @Override public void onPartialResult(String r) { analisar(r, "partial"); }
    @Override public void onResult(String r) { analisar(r, "text"); }
    @Override public void onFinalResult(String r) {}
    @Override public void onTimeout() {}
    @Override public void onError(Exception e) { status = "Erro: " + e.getMessage(); }

    @Override
    public void onDestroy() {
        ativo = false;
        if (microfone != null) {
            microfone.stop();
            microfone.shutdown();
        }
        if (reconhecedor != null) reconhecedor.close();
        if (modelo != null) modelo.close();
        status = "Parado";
    }

    @Override
    public IBinder onBind(Intent i) { return null; }
}