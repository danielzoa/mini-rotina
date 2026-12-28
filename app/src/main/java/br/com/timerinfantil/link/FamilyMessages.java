package br.com.timerinfantil.link;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.Toast;
import br.com.timerinfantil.R;
import br.com.timerinfantil.activities.MainActivity;
import org.json.JSONObject;

/** Recados com frases prontas. A criança escolhe a resposta sem sair do timer. */
public final class FamilyMessages {
    private static final String CHANNEL = "family_messages";
    private static final int NOTICE = 4;
    private static long pushedAt;
    private static final String[] REPLIES = {"ok", "callme", "help", "love"};
    private final Activity screen;
    private final LinkStore store;
    private final Button button;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable expire = this::refresh;
    private final SharedPreferences.OnSharedPreferenceChangeListener changes = (prefs, key) -> refresh();
    private boolean sending;
    private boolean visible;
    private long waitUntil;
    private AlertDialog conversation;
    // Durante uma conversa aberta, busca a resposta sem exigir que a criança saia do timer.
    private final Runnable poll = new Runnable() {
        @Override public void run() {
            if (!visible || !store.linked() || android.os.SystemClock.elapsedRealtime() >= waitUntil) return;
            SyncJob.now(screen);
            handler.postDelayed(this, 20000L);
        }
    };

    public FamilyMessages(Activity screen) {
        this.screen = screen;
        store = new LinkStore(screen);
        button = screen.findViewById(R.id.buttonFamily);
        button.setOnClickListener(v -> open());
    }

    public void listen(boolean active) {
        visible = active;
        store.listen(changes, active);
        if (active) {
            refresh();
            if (waitUntil > android.os.SystemClock.elapsedRealtime()) handler.post(poll);
        }
        else {
            handler.removeCallbacks(expire);
            handler.removeCallbacks(poll);
            if (conversation != null) conversation.dismiss();
        }
    }

    private String describe(JSONObject message) {
        if (message == null) return screen.getString(R.string.family_talk);
        int phrase;
        switch (message.optString("phrase")) {
            case "check": phrase = R.string.family_check; break;
            case "call": phrase = R.string.family_call; break;
            case "coming": phrase = R.string.family_coming; break;
            case "calling": phrase = R.string.family_calling; break;
            case "love": phrase = R.string.family_love; break;
            case "ok": phrase = R.string.family_ok; break;
            case "callme": phrase = R.string.family_callme; break;
            case "help": phrase = R.string.family_help; break;
            default: return screen.getString(R.string.family_talk);
        }
        int source = "parent".equals(message.optString("sender")) ? R.string.family_from : R.string.family_sent;
        String time = android.text.format.DateFormat.getTimeFormat(screen).format(new java.util.Date(message.optLong("at")));
        return screen.getString(source, screen.getString(phrase), time);
    }

    private void refresh() {
        handler.removeCallbacks(expire);
        button.setVisibility(store.linked() && !store.pairing().isEmpty() ? View.VISIBLE : View.GONE);
        JSONObject message = store.latestMessage();
        if (message == null) dismiss(screen);
        if (conversation == null && message != null && "parent".equals(message.optString("sender"))) {
            handler.removeCallbacks(poll);
            waitUntil = 0;
        }
        button.setText(message == null ? describe(null) : describe(message) + "\n" + screen.getString(R.string.family_talk));
        button.setEnabled(!sending);
        if (conversation != null && conversation.isShowing()) {
            if (!store.linked()) conversation.dismiss();
            else conversation.setTitle(describe(message) + "\n" + screen.getString(R.string.family_delay));
        }
        if (message != null) handler.postDelayed(expire, Math.max(1, message.optLong("expires") - System.currentTimeMillis()));
    }

    private void open() {
        dismiss(screen);
        String pairing = store.pairing();
        String number = screen.getSharedPreferences("link", Context.MODE_PRIVATE).getString("phone", "");
        String[] choices = {screen.getString(R.string.family_ok), screen.getString(R.string.family_callme),
                screen.getString(R.string.family_help), screen.getString(R.string.family_love)};
        AlertDialog.Builder dialog = new AlertDialog.Builder(screen)
                .setTitle(describe(store.latestMessage()) + "\n" + screen.getString(R.string.family_delay))
                .setItems(choices, (d, index) -> {
                    if (sending || !store.pairing().equals(pairing)) return;
                    sending = true;
                    button.setEnabled(false);
                    SyncJob.send(screen, REPLIES[index], pairing, error -> {
                        if (screen.isDestroyed()) return;
                        sending = false;
                        // Após uma resposta, aguarda o retorno por até dois minutos com a tela aberta.
                        if (error == null) {
                            waitUntil = android.os.SystemClock.elapsedRealtime() + 120000L;
                            handler.removeCallbacks(poll);
                            if (visible) handler.postDelayed(poll, 20000L);
                        }
                        if (visible) refresh();
                        Toast.makeText(screen, error == null ? R.string.family_saved : R.string.family_failed, Toast.LENGTH_LONG).show();
                    });
                })
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.family_refresh, (d, which) -> SyncJob.now(screen));
        if (!number.isEmpty()) dialog.setNeutralButton(R.string.family_dial, (d, which) -> {
            if (!store.pairing().equals(pairing)) return;
            try { screen.startActivity(new Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null))); }
            catch (android.content.ActivityNotFoundException unavailable) {
                Toast.makeText(screen, R.string.family_no_dial, Toast.LENGTH_LONG).show();
            }
        });
        conversation = dialog.show();
        conversation.setOnDismissListener(d -> {
            handler.removeCallbacks(poll);
            waitUntil = 0;
            conversation = null;
        });
        handler.removeCallbacks(poll);
        waitUntil = android.os.SystemClock.elapsedRealtime() + 120000L;
        handler.post(poll);
    }

    /** A prévia da tela bloqueada não expõe o conteúdo. */
    static void notifyParentMessage(Context context, long expires, boolean fromPush) {
        // O aviso do Firebase e a busca que ele dispara falam do mesmo recado: só o primeiro toca.
        long now = android.os.SystemClock.elapsedRealtime();
        boolean repeated = !fromPush && pushedAt > 0 && now - pushedAt < 60000L;
        pushedAt = fromPush ? now : 0;
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 24 && !manager.areNotificationsEnabled()) return;
        Context words = AlarmReceiver.localized(context);
        Notification.Builder notice;
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(new NotificationChannel(CHANNEL,
                    words.getString(R.string.family_notice), NotificationManager.IMPORTANCE_DEFAULT));
            notice = new Notification.Builder(context, CHANNEL).setTimeoutAfter(Math.max(1, expires - System.currentTimeMillis()));
        } else notice = new Notification.Builder(context);
        PendingIntent home = PendingIntent.getActivity(context, NOTICE, new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT), PendingIntent.FLAG_IMMUTABLE);
        manager.notify(NOTICE, notice.setSmallIcon(R.drawable.ic_notification).setAutoCancel(true)
                .setOnlyAlertOnce(repeated).setContentTitle(words.getString(R.string.family_notice)).setContentIntent(home).build());
    }

    static void dismiss(Context context) { context.getSystemService(NotificationManager.class).cancel(NOTICE); }
}
