package br.com.timerinfantil.timers;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.RingtoneManager;
import android.media.ToneGenerator;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import br.com.timerinfantil.R;
import br.com.timerinfantil.link.AlarmReceiver;

/** Avisa o fim do timer quando a tela dele não está visível: o CountDownTimer congela com o aparelho em repouso. */
public final class TimerEndReceiver extends BroadcastReceiver {
    private static final String CHANNEL = "timer_end", NAME = "name", FREE = "free";

    /** deadline usa elapsedRealtime, como o timer. */
    public static void schedule(Context context, String session, long deadline, String name, boolean freePlay) {
        AlarmManager manager = context.getSystemService(AlarmManager.class);
        PendingIntent end = PendingIntent.getBroadcast(context, 0,
                intent(context, session).putExtra(NAME, name).putExtra(FREE, freePlay),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (Build.VERSION.SDK_INT >= 31 && !manager.canScheduleExactAlarms()) {
            manager.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, deadline, end); // pode atrasar
        } else manager.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, deadline, end);
    }

    /** Desfaz o agendamento e tira o aviso, se ele já apareceu. */
    public static void cancel(Context context, String session) {
        if (session == null) return;
        PendingIntent end = PendingIntent.getBroadcast(context, 0, intent(context, session),
                PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
        if (end != null) {
            context.getSystemService(AlarmManager.class).cancel(end);
            end.cancel();
        }
        context.getSystemService(NotificationManager.class).cancel(session, 3);
    }

    private static Intent intent(Context context, String session) {
        return new Intent(context, TimerEndReceiver.class).setData(Uri.fromParts("timer", session, null));
    }

    @Override public void onReceive(Context context, Intent intent) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        Context words = AlarmReceiver.localized(context);
        // Som curto no volume de alarme, igual ao lembrete dos pais: chama sem assustar.
        Uri sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
        AudioAttributes audio = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
        Notification.Builder notice;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(CHANNEL, words.getString(R.string.timer_end_channel),
                    NotificationManager.IMPORTANCE_HIGH);
            channel.setSound(sound, audio);
            channel.enableVibration(true);
            manager.createNotificationChannel(channel);
            notice = new Notification.Builder(context, CHANNEL);
        } else notice = new Notification.Builder(context).setPriority(Notification.PRIORITY_HIGH)
                .setSound(sound, audio).setVibrate(new long[]{0, 300, 200, 300});
        if (!canNotify(manager)) {
            // Sem permissão de avisos ainda dá para chamar a criança com o bipe.
            PendingResult pending = goAsync();
            beep();
            new Handler(Looper.getMainLooper()).postDelayed(pending::finish, 800);
            return;
        }
        // O ícone do app traz de volta a tela do timer que ficou aberta.
        PendingIntent open = PendingIntent.getActivity(context, 0,
                context.getPackageManager().getLaunchIntentForPackage(context.getPackageName()), PendingIntent.FLAG_IMMUTABLE);
        manager.notify(intent.getData().getSchemeSpecificPart(), 3, notice.setSmallIcon(R.drawable.ic_notification)
                .setColor(context.getColor(R.color.royal)).setCategory(Notification.CATEGORY_ALARM).setAutoCancel(true)
                .setContentTitle(intent.getStringExtra(NAME)).setContentIntent(open)
                .setContentText(words.getString(intent.getBooleanExtra(FREE, false) ? R.string.feedback_free_play : R.string.await_done))
                .build());
    }

    private static boolean canNotify(NotificationManager manager) {
        if (Build.VERSION.SDK_INT >= 24 && !manager.areNotificationsEnabled()) return false;
        return Build.VERSION.SDK_INT < 26
                || manager.getNotificationChannel(CHANNEL).getImportance() != NotificationManager.IMPORTANCE_NONE;
    }

    /** Volume baixo sinaliza o fim do timer sem assustar a criança. */
    public static void beep() {
        try {
            ToneGenerator tone = new ToneGenerator(AudioManager.STREAM_ALARM, 45);
            try {
                tone.startTone(ToneGenerator.TONE_PROP_BEEP2, 500);
            } finally {
                new Handler(Looper.getMainLooper()).postDelayed(tone::release, 700);
            }
        } catch (RuntimeException error) {
            Log.w("PetHour", "Timer tone unavailable", error);
        }
    }
}
