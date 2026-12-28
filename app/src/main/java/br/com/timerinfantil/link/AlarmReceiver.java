package br.com.timerinfantil.link;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import br.com.timerinfantil.R;
import br.com.timerinfantil.activities.MainActivity;
import br.com.timerinfantil.activities.TimerActivity;
import br.com.timerinfantil.rewards.RoutineStore;
import java.util.Calendar;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

/** Agenda os alarmes dos pais no próprio aparelho, para tocarem na hora mesmo sem internet. */
public final class AlarmReceiver extends BroadcastReceiver {
    static final String RING = "br.com.timerinfantil.RING", DONE = "br.com.timerinfantil.DONE";
    private static final String CHANNEL = "parents_alarm";
    public static final String EXTRA_ALARM = "alarm_id", VERSION = "alarm_version", DAY = "alarm_day", LINK = "link_generation";

    @Override public void onReceive(Context context, Intent intent) {
        String action = intent.getAction(), id = intent.getData() == null ? null : intent.getData().getSchemeSpecificPart();
        LinkStore store = new LinkStore(context);
        if (RING.equals(action)) {
            synchronized (LinkStore.class) {
                JSONObject alarm = store.alarm(id);
                if (alarm == null || intent.getLongExtra(VERSION, alarm.optLong("updated")) != alarm.optLong("updated")) return;
                if (show(context, alarm)) store.addEvent("shown", alarm.optString("task"), alarm.optString("label"), id);
                // Reagendar só este lembrete preserva outros toques no mesmo minuto.
                try { schedule(context, alarm); }
                catch (SecurityException | IllegalStateException error) { store.saveReceipts(new JSONArray()); }
                SyncJob.now(context);
            }
        } else if (DONE.equals(action)) {
            synchronized (LinkStore.class) {
                JSONObject alarm = store.alarm(id);
                if (alarm == null || !store.current(id, intent.getLongExtra(VERSION, -1), intent.getStringExtra(DAY))
                        || !store.generation().equals(intent.getStringExtra(LINK))) return;
                int index = LinkStore.index(alarm.optString("task"));
                if (index >= 0 && !new br.com.timerinfantil.rewards.ProgressStore(context).markDone(LinkStore.name(index))) return;
                dismiss(context, id);
                store.addEvent("done", alarm.optString("task"), alarm.optString("label"), id);
                SyncJob.now(context);
            }
        } else {
            // Reinício, troca de hora, de fuso ou atualização do app apagam ou deslocam os alarmes.
            scheduleAll(context);
            SyncJob.periodic(context);
        }
    }

    private static PendingIntent broadcast(Context context, String action, String id) {
        Intent intent = new Intent(context, AlarmReceiver.class).setAction(action).setData(Uri.fromParts("alarm", id, null));
        return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    public static void scheduleAll(Context context) {
        synchronized (LinkStore.class) {
            LinkStore store = new LinkStore(context);
            JSONArray alarms = store.alarms(), receipts = new JSONArray();
            for (int i = 0; i < alarms.length(); i++) {
                JSONObject alarm = alarms.optJSONObject(i);
                if (alarm == null) continue;
                String status;
                try { status = schedule(context, alarm); }
                catch (SecurityException | IllegalStateException error) { status = "error"; }
                try {
                    receipts.put(new JSONObject().put("id", alarm.optString("id"))
                            .put("revision", alarm.optLong("updated")).put("status", status));
                } catch (org.json.JSONException impossible) { throw new IllegalStateException(impossible); }
            }
            if (store.linked()) store.saveReceipts(receipts);
        }
    }

    /** Retira só os avisos e agendamentos que mudaram ou deixaram de existir. */
    static void cancelRemoved(Context context, JSONArray incoming) {
        JSONArray alarms = new LinkStore(context).alarms();
        AlarmManager manager = context.getSystemService(AlarmManager.class);
        for (int i = 0; i < alarms.length(); i++) {
            JSONObject old = alarms.optJSONObject(i);
            String id = old.optString("id");
            boolean keep = false;
            for (int j = 0; j < incoming.length(); j++) {
                JSONObject item = incoming.optJSONObject(j);
                if (id.equals(item.optString("id")) && old.optLong("updated") == item.optLong("updated")) keep = true;
            }
            if (!keep) {
                manager.cancel(broadcast(context, RING, id));
                dismiss(context, id);
            }
        }
    }
    static void cancelAll(Context context) { cancelRemoved(context, new JSONArray()); }

    private static String schedule(Context context, JSONObject alarm) {
        String date = alarm.isNull("date") ? null : alarm.optString("date");
        long next = AlarmRules.next(alarm.optString("time"), alarm.optInt("days"), date, Calendar.getInstance());
        if (next < 0) return "expired";
        Intent intent = new Intent(context, AlarmReceiver.class).setAction(RING)
                .setData(Uri.fromParts("alarm", alarm.optString("id"), null)).putExtra(VERSION, alarm.optLong("updated"));
        PendingIntent ring = PendingIntent.getBroadcast(context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        AlarmManager manager = context.getSystemService(AlarmManager.class);
        if (Build.VERSION.SDK_INT >= 31 && !manager.canScheduleExactAlarms()) {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, ring); // pode atrasar alguns minutos
            return "approximate";
        }
        // setAlarmClock toca na hora mesmo com o aparelho em repouso.
        PendingIntent home = PendingIntent.getActivity(context, 0, new Intent(context, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        manager.setAlarmClock(new AlarmManager.AlarmClockInfo(next, home), ring);
        return "scheduled";
    }

    public static Context localized(Context context) {
        String language = context.getSharedPreferences("settings", Context.MODE_PRIVATE).getString("language", "pt");
        Configuration configuration = new Configuration(context.getResources().getConfiguration());
        configuration.setLocale(Locale.forLanguageTag(language));
        return context.createConfigurationContext(configuration);
    }

    private static boolean show(Context context, JSONObject alarm) {
        Context words = localized(context);
        String id = alarm.optString("id");
        int index = LinkStore.index(alarm.optString("task"));
        String title = index < 0 ? "⭐ " + alarm.optString("label")
                : words.getString(words.getResources().getIdentifier(LinkStore.labelResource(index), "string", context.getPackageName()));

        NotificationManager manager = context.getSystemService(NotificationManager.class);
        // Som curto de notificação, mas no volume de alarme: chama sem assustar.
        Uri sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
        AudioAttributes audio = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
        Notification.Builder notice;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(CHANNEL, words.getString(R.string.link_channel), NotificationManager.IMPORTANCE_HIGH);
            channel.setSound(sound, audio);
            channel.enableVibration(true);
            manager.createNotificationChannel(channel);
            notice = new Notification.Builder(context, CHANNEL);
        } else notice = new Notification.Builder(context).setPriority(Notification.PRIORITY_HIGH)
                .setSound(sound, audio).setVibrate(new long[]{0, 300, 200, 300});
        notice.setSmallIcon(R.drawable.ic_notification).setColor(context.getColor(R.color.royal))
                .setCategory(Notification.CATEGORY_ALARM).setAutoCancel(true)
                .setContentTitle(title).setContentText(words.getString(R.string.link_notice));
        if (Build.VERSION.SDK_INT >= 26) {
            Calendar midnight = Calendar.getInstance();
            midnight.add(Calendar.DAY_OF_MONTH, 1);
            midnight.set(Calendar.HOUR_OF_DAY, 0);
            midnight.set(Calendar.MINUTE, 0);
            midnight.set(Calendar.SECOND, 0);
            notice.setTimeoutAfter(Math.max(1L, midnight.getTimeInMillis() - System.currentTimeMillis()));
        }
        if (index >= 0) {
            PendingIntent start = PendingIntent.getActivity(context, 0, timer(context, alarm, index),
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            notice.setContentIntent(start).addAction(new Notification.Action.Builder(null, words.getString(R.string.action_start), start).build());
        } else {
            // Tarefa livre não tem timer; o aviso fica até a criança responder.
            notice.setAutoCancel(false).setContentIntent(PendingIntent.getActivity(context, 0,
                    new Intent(context, MainActivity.class), PendingIntent.FLAG_IMMUTABLE));
        }
        // A identidade inclui data e revisão. Uma ação antiga não pode confirmar a tarefa nova.
        Intent done = new Intent(context, AlarmReceiver.class).setAction(DONE)
                .setData(Uri.fromParts("alarm", id, alarm.optLong("updated") + "-" + LinkStore.today()))
                .putExtra(VERSION, alarm.optLong("updated")).putExtra(DAY, LinkStore.today())
                .putExtra(LINK, new LinkStore(context).generation());
        PendingIntent confirm = PendingIntent.getBroadcast(context, 0, done,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        notice.addAction(new Notification.Action.Builder(null, words.getString(R.string.confirm_done), confirm).build());
        manager.notify(id, 1, notice.build());
        return canNotify(context);
    }

    public static void dismiss(Context context, String alarmId) {
        if (alarmId != null) context.getSystemService(NotificationManager.class).cancel(alarmId, 1);
    }

    public static boolean canNotify(Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 24 && !manager.areNotificationsEnabled()) return false;
        if (Build.VERSION.SDK_INT < 26) return true;
        NotificationChannel channel = manager.getNotificationChannel(CHANNEL);
        return channel == null || channel.getImportance() != NotificationManager.IMPORTANCE_NONE;
    }

    private static Intent timer(Context context, JSONObject alarm, int index) {
        // A hora do toque deixa cada aviso único; sem ela o Android reabriria o timer já concluído de ontem.
        return new Intent(context, TimerActivity.class)
                .setData(Uri.fromParts("alarm", alarm.optString("id"), String.valueOf(System.currentTimeMillis())))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(MainActivity.EXTRA_ACTIVITY_NAME, LinkStore.name(index))
                .putExtra("activity_label", LinkStore.labelResource(index))
                .putExtra(MainActivity.EXTRA_DURATION_SECONDS, new RoutineStore(context).minutes(index) * 60)
                .putExtra(MainActivity.EXTRA_IS_FREE_PLAY, false)
                .putExtra(VERSION, alarm.optLong("updated")).putExtra(DAY, LinkStore.today())
                .putExtra(LINK, new LinkStore(context).generation())
                .putExtra(EXTRA_ALARM, alarm.optString("id"));
    }
}
