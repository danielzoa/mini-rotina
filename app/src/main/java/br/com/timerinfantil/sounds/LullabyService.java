package br.com.timerinfantil.sounds;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.Log;
import br.com.timerinfantil.R;
import br.com.timerinfantil.link.AlarmReceiver;

/** Toca a canção de ninar mesmo com a tela apagada. O Android só garante isso em um serviço em primeiro plano. */
public final class LullabyService extends Service {
    private static final String CHANNEL = "lullaby", STOP_AT = "stop_at";
    // Sessão do timer que pediu a música: um timer antigo não pode parar a música de um novo.
    private static String owner;
    private static MediaPlayer player;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable stop = this::stopSelf;

    /** Começa a música, ou só muda a hora de parar se ela já estiver tocando. stopAt usa elapsedRealtime. */
    public static void play(Context context, String session, long stopAt) {
        try {
            // Chamado sempre com a tela do timer aberta, quando startService é permitido.
            context.startService(new Intent(context, LullabyService.class).putExtra(STOP_AT, stopAt));
            owner = session;
        } catch (IllegalStateException background) {
            // O timer visual continua funcionando sem a música.
            Log.w("PetHour", "Lullaby unavailable", background);
        }
    }

    public static void stop(Context context, String session) {
        if (session == null || !session.equals(owner)) return;
        owner = null;
        context.stopService(new Intent(context, LullabyService.class));
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        handler.removeCallbacks(stop);
        try {
            startForeground(2, notice());
            if (player == null) startPlayer();
        } catch (RuntimeException error) {
            Log.w("PetHour", "Lullaby unavailable", error);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (player == null) stopSelf();
        else handler.postDelayed(stop, Math.max(0L, intent.getLongExtra(STOP_AT, 0L) - SystemClock.elapsedRealtime()));
        return START_NOT_STICKY;
    }

    private void startPlayer() {
        player = MediaPlayer.create(this, R.raw.lullaby);
        if (player == null) return;
        player.setOnErrorListener((failed, what, extra) -> { stopSelf(); return true; });
        // Mantém o processador ligado, para a música e a hora de parar não congelarem.
        player.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK);
        player.setLooping(true);
        player.setVolume(0.25f, 0.25f);
        player.start();
    }

    private Notification notice() {
        Context words = AlarmReceiver.localized(this);
        Notification.Builder notice;
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel(
                    CHANNEL, words.getString(R.string.lullaby_playing), NotificationManager.IMPORTANCE_LOW));
            notice = new Notification.Builder(this, CHANNEL);
        } else notice = new Notification.Builder(this).setPriority(Notification.PRIORITY_LOW);
        return notice.setSmallIcon(R.drawable.ic_notification).setColor(getColor(R.color.royal))
                .setContentTitle(words.getString(R.string.lullaby_playing)).setOngoing(true)
                .setContentIntent(PendingIntent.getActivity(this, 0,
                        getPackageManager().getLaunchIntentForPackage(getPackageName()), PendingIntent.FLAG_IMMUTABLE))
                .build();
    }

    @Override public void onTaskRemoved(Intent rootIntent) { stopSelf(); }

    @Override public void onDestroy() {
        handler.removeCallbacks(stop);
        if (player != null) player.release();
        player = null;
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
