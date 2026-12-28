package br.com.timerinfantil.tests;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.graphics.Rect;
import android.view.MotionEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;
import br.com.timerinfantil.R;
import br.com.timerinfantil.activities.MainActivity;
import br.com.timerinfantil.activities.TimerActivity;
import br.com.timerinfantil.activities.ParentsActivity;
import br.com.timerinfantil.rewards.ProgressStore;
import br.com.timerinfantil.rewards.RoutineStore;
import java.util.Arrays;

/** Device regressions for language persistence, timer recreation and exactly-once rewards.
 * Run on a dedicated emulator: this suite clears the test installation's local preferences.
 */
public class SmokeInstrumentation extends Instrumentation {
    private int checks;

    private boolean parentsServer, productionPush;

    @Override public void onCreate(Bundle args) {
        super.onCreate(args);
        parentsServer = args != null && "true".equals(args.getString("parents"));
        productionPush = args != null && "true".equals(args.getString("productionPush"));
        start();
    }

    private void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        checks++;
        Bundle status = new Bundle();
        status.putString("stream", "OK " + checks + " " + message + "\n");
        sendStatus(0, status);
    }

    private Activity launch(Class<?> type, int seconds, boolean free) {
        return launch(type, seconds, free, false);
    }

    private Activity launch(Class<?> type, int seconds, boolean free, boolean sleep) {
        Intent intent = new Intent(getTargetContext(), type).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        intent.putExtra(MainActivity.EXTRA_ACTIVITY_NAME, sleep ? "Dormir" : "Escovar os dentes");
        intent.putExtra("activity_label", sleep ? "activity_sleep" : "activity_brush_teeth");
        intent.putExtra(MainActivity.EXTRA_DURATION_SECONDS, seconds);
        intent.putExtra(MainActivity.EXTRA_IS_FREE_PLAY, free);
        Activity activity = startActivitySync(intent);
        waitForIdleSync();
        return activity;
    }

    private Activity recreate(Activity activity) {
        ActivityMonitor monitor = addMonitor(activity.getClass().getName(), null, false);
        runOnMainSync(activity::recreate);
        Activity restored = waitForMonitorWithTimeout(monitor, 5000);
        removeMonitor(monitor);
        check(restored != null, "Activity recreated");
        waitForIdleSync();
        return restored;
    }

    private void close(Activity activity) { runOnMainSync(activity::finish); waitForIdleSync(); }

    private void screenshot(String name) throws java.io.IOException {
        waitForIdleSync();
        // Activity/dialog exit animations can outlive the main queue being idle.
        SystemClock.sleep(1000);
        android.graphics.Bitmap bitmap = getUiAutomation().takeScreenshot();
        if (bitmap == null) throw new java.io.IOException("Screenshot unavailable");
        java.io.File output = new java.io.File(getTargetContext().getExternalCacheDir(), name + ".png");
        try (java.io.FileOutputStream stream = new java.io.FileOutputStream(output)) {
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, stream);
        }
        bitmap.recycle();
    }

    private android.view.View find(android.view.View view, Class<?> type, String text) {
        if (type.isInstance(view) && (text == null || (view instanceof TextView &&
                text.contentEquals(((TextView) view).getText())))) return view;
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                android.view.View match = find(group.getChildAt(i), type, text);
                if (match != null) return match;
            }
        }
        return null;
    }

    private Activity chooseLanguage(Activity home, String language) {
        ActivityMonitor monitor = addMonitor(MainActivity.class.getName(), null, false);
        chooseDialogItem(home, R.id.buttonLanguage, language);
        Activity restored = waitForMonitorWithTimeout(monitor, 10000);
        removeMonitor(monitor);
        check(restored != null, "Language selection recreates home");
        waitForIdleSync();
        check(restored != home, "Language switch replaces the previous home");
        return restored;
    }

    private void sendPointer(long downTime, int action, Rect bounds) {
        MotionEvent event = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action,
                bounds.centerX(), bounds.centerY(), 0);
        try { sendPointerSync(event); } finally { event.recycle(); }
    }

    /**
     * A row can be visible to accessibility while a system window still covers it for touch. Android then
     * rejects the press without delivering it, so pressing again cannot tap twice.
     */
    private long pressWhenReachable(Rect bounds) {
        long deadline = SystemClock.uptimeMillis() + 5000;
        while (true) {
            long downTime = SystemClock.uptimeMillis();
            try {
                sendPointer(downTime, MotionEvent.ACTION_DOWN, bounds);
                return downTime;
            } catch (IllegalArgumentException covered) {
                if (SystemClock.uptimeMillis() >= deadline) throw covered;
                SystemClock.sleep(100);
            }
        }
    }

    /** Mostra o que cobria a tela quando o item esperado não apareceu. */
    private String texts(AccessibilityNodeInfo node) {
        if (node == null) return "";
        StringBuilder all = new StringBuilder(node.getText() == null ? "" : "[" + node.getText() + "]");
        for (int i = 0; i < node.getChildCount(); i++) all.append(texts(node.getChild(i)));
        return all.toString();
    }

    private void chooseDialogItem(Activity home, int button, String label) {
        getUiAutomation();
        runOnMainSync(() -> home.findViewById(button).performClick());
        waitForIdleSync();
        // Wait for the dialog row itself. The home window may still be active during the transition.
        AccessibilityNodeInfo root = null;
        Rect bounds = new Rect();
        long deadline = SystemClock.uptimeMillis() + 10000;
        while (bounds.isEmpty() && SystemClock.uptimeMillis() < deadline) {
            root = getUiAutomation().getRootInActiveWindow();
            if (root != null) {
                for (AccessibilityNodeInfo row : root.findAccessibilityNodeInfosByText(label)) {
                    if (label.contentEquals(row.getText() == null ? "" : row.getText()) && row.isVisibleToUser()) {
                        row.getBoundsInScreen(bounds);
                        if (!bounds.isEmpty()) break;
                    }
                }
            }
            if (!bounds.isEmpty()) break;
            SystemClock.sleep(100);
        }
        check(root != null, "Dialog accessibility root available");
        check(!bounds.isEmpty(), "Dialog choice visible: " + label
                + (bounds.isEmpty() ? " / active window: " + root.getPackageName() + " " + texts(root) : ""));
        int dialogWindow = root.getWindowId();
        // List rows can handle touch even when their text node exposes no accessibility click action.
        long downTime = pressWhenReachable(bounds);
        sendPointer(downTime, MotionEvent.ACTION_UP, bounds);
        long closeDeadline = SystemClock.uptimeMillis() + 5000;
        while (SystemClock.uptimeMillis() < closeDeadline) {
            AccessibilityNodeInfo active = getUiAutomation().getRootInActiveWindow();
            if (active != null && active.getWindowId() != dialogWindow) {
                waitForIdleSync();
                return;
            }
            SystemClock.sleep(50);
        }
        throw new AssertionError("Dialog stayed open after selecting " + label);
    }

    private org.json.JSONObject server(String path, String token, String data) throws Exception {
        java.net.HttpURLConnection http = (java.net.HttpURLConnection) new java.net.URL(
                br.com.timerinfantil.BuildConfig.PARENTS_URL + "/api" + path).openConnection();
        http.setRequestProperty("Authorization", "Bearer " + token);
        if (data != null) {
            http.setRequestMethod("POST");
            http.setDoOutput(true);
            http.getOutputStream().write(data.getBytes("UTF-8"));
        }
        try (java.util.Scanner in = new java.util.Scanner(http.getInputStream(), "UTF-8").useDelimiter("\\A")) {
            return new org.json.JSONObject(in.next());
        }
    }

    private interface Condition { boolean met() throws Exception; }
    private void await(String message, int seconds, Condition condition) throws Exception {
        long end = SystemClock.elapsedRealtime() + seconds * 1000L;
        while (!condition.met() && SystemClock.elapsedRealtime() < end) SystemClock.sleep(500);
        check(condition.met(), message);
    }

    private void shell(String command) throws Exception {
        try (java.io.InputStream in = new android.os.ParcelFileDescriptor.AutoCloseInputStream(
                getUiAutomation().executeShellCommand(command))) { while (in.read() >= 0) { /* espera terminar */ } }
    }

    /** Caminho completo com o servidor real: conectar, receber, tocar com a tela apagada e confirmar. */
    private void checkParentsAlarm(Context context) throws Exception {
        String parent = server("/family", "", "{\"child\":\"Teste CI\"}").getString("token");
        try {
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                getUiAutomation().grantRuntimePermission(context.getPackageName(), "android.permission.POST_NOTIFICATIONS");
            }
            String code = server("/code", parent, "{\"role\":\"child\"}").getString("code");
            Activity screen = launch(ParentsActivity.class, 1, false);
            runOnMainSync(() -> {
                ((TextView) screen.findViewById(R.id.linkCode)).setText(code);
                screen.findViewById(R.id.linkConnect).performClick();
            });
            br.com.timerinfantil.link.LinkStore link = new br.com.timerinfantil.link.LinkStore(context);
            await("Child phone connects with the code", 30, link::linked);
            await("Child nickname received", 30, () -> link.child().equals("Teste CI"));

            java.util.Calendar soon = java.util.Calendar.getInstance();
            soon.add(java.util.Calendar.SECOND, 100); // sobra pelo menos 40 s para o alarme chegar
            String date = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(soon.getTime());
            String time = new java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(soon.getTime());
            server("/alarm", parent, "{\"task\":\"teeth\",\"time\":\"" + time + "\",\"days\":0,\"date\":\"" + date + "\"}");
            br.com.timerinfantil.link.SyncJob.now(context);
            await("New alarm reaches the child phone", 30, () -> link.alarms().length() == 1);
            // O pareamento termina a configuração inicial. O acesso seguinte usa código.
            if (!screen.isFinishing()) close(screen);
            waitForIdleSync();
            screenshot("parents-linked");
            shell("input keyevent KEYCODE_SLEEP");

            android.app.NotificationManager notices = context.getSystemService(android.app.NotificationManager.class);
            await("Alarm notifies on time with the screen off", 130, () -> notices.getActiveNotifications().length == 1);
            String rang = new java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(new java.util.Date());
            check(rang.equals(time), "Alarm rings in the chosen minute: " + time + " / " + rang);
            shell("input keyevent KEYCODE_WAKEUP");
            shell("wm dismiss-keyguard");
            shell("cmd statusbar expand-notifications");
            screenshot("parents-alarm");
            shell("cmd statusbar collapse");
            android.app.Notification notice = notices.getActiveNotifications()[0].getNotification();
            check(notice.actions.length == 2, "Notification offers start and done");
            notice.actions[1].actionIntent.send();
            await("Done removes the notification", 10, () -> notices.getActiveNotifications().length == 0);
            await("Parents see the task as done", 60, () -> {
                org.json.JSONArray events = server("/state?day=" + date, parent, null).getJSONArray("events");
                return events.length() == 2 && events.getJSONObject(1).getString("kind").equals("done");
            });
            check(new ProgressStore(context).completedToday().contains("Escovar os dentes"),
                    "Notification confirmation updates the local mission");
            if (br.com.timerinfantil.BuildConfig.PARENTS_URL.startsWith("http://127.0.0.1")) {
                checkLocalFamily(context, parent, link, notices);
                return;
            }
            if (productionPush) {
                String settingsCode = server("/settings/code", parent, "{}").getString("code");
                check(server("/child/settings", link.token(), "{\"code\":\""+settingsCode+"\"}").getBoolean("ok"),
                        "Linked Android accepts a code issued by the published dashboard");
                await("Android registers for push", 40, () -> !context.getSharedPreferences("link", Context.MODE_PRIVATE)
                        .getString("push_sent", "").isEmpty());
                await("Device has a pairing ID", 20, () -> !link.pairing().isEmpty());
                shell("input keyevent KEYCODE_SLEEP");
                try {
                    server("/message",parent,"{\"id\":\"" + java.util.UUID.randomUUID() + "\",\"phrase\":\"check\",\"pairing\":\"" + link.pairing() + "\"}");
                    await("Push arrives with screen off",25,() -> Arrays.stream(notices.getActiveNotifications())
                            .anyMatch(n -> n.getId() == 4));
                } finally {
                    shell("input keyevent KEYCODE_WAKEUP");
                    shell("wm dismiss-keyguard");
                }
            }
        } finally {
            server("/family/delete", parent, "{}");
        }
        br.com.timerinfantil.link.SyncJob.now(context);
        br.com.timerinfantil.link.LinkStore link = new br.com.timerinfantil.link.LinkStore(context);
        await("Deleted family disconnects the child phone", 30, () -> !link.linked());
    }

    /** Usa apenas o Worker local para não enviar recados a famílias reais. */
    private void checkLocalFamily(Context context, String parent, br.com.timerinfantil.link.LinkStore link,
                                  android.app.NotificationManager notices) throws Exception {
        java.lang.reflect.Method sync = br.com.timerinfantil.link.SyncJob.class.getDeclaredMethod("sync", Context.class);
        sync.setAccessible(true);
        String id = link.alarms().getJSONObject(0).getString("id");
        String edit = "{\"id\":\"" + id + "\",\"days\":127,\"time\":\"21:00\",\"task\":\"";
        server("/alarm",parent,edit + "reading\"}");
        sync.invoke(null,context);
        check(server("/state",parent,null).getJSONObject("device").getJSONArray("receipts")
                .getJSONObject(0).getString("status").equals("scheduled"), "Phone acknowledges the scheduled revision");
        Intent ring = new Intent("br.com.timerinfantil.RING").setData(android.net.Uri.fromParts("alarm",id,null));
        br.com.timerinfantil.link.AlarmReceiver receiver = new br.com.timerinfantil.link.AlarmReceiver();
        runOnMainSync(() -> receiver.onReceive(context,ring));
        await("Reading notification posted",5,() -> notices.getActiveNotifications().length == 1);
        android.app.Notification old = notices.getActiveNotifications()[0].getNotification();
        server("/alarm",parent,edit + "sleep\"}");
        sync.invoke(null,context);
        await("Old notification removed after edit",5,() -> notices.getActiveNotifications().length == 0);
        old.actions[1].actionIntent.send();
        SystemClock.sleep(500);
        sync.invoke(null,context);
        org.json.JSONArray events = server("/state?day=" + br.com.timerinfantil.link.LinkStore.today(),parent,null).getJSONArray("events");
        int done = 0;
        for (int n = 0; n < events.length(); n++) if ("done".equals(events.getJSONObject(n).getString("kind"))) done++;
        check(done == 1,"An old action cannot complete a new task");
        server("/message",parent,"{\"id\":\"family-message-test\",\"phrase\":\"check\",\"pairing\":\"" + link.pairing() + "\"}");
        sync.invoke(null,context);
        await("Family message notification",5,() -> notices.getActiveNotifications().length == 1);
        check(!server("/state",parent,null).getJSONArray("messages").getJSONObject(0).isNull("received"),"Device receipt recorded");
        Activity home = launch(MainActivity.class,1,false);
        TextView contact = home.findViewById(R.id.buttonFamily);
        check(contact.isShown() && contact.getText().toString().contains("Tudo bem?"), "Message on the home screen");
        screenshot("family-message");
        chooseDialogItem(home,R.id.buttonFamily,"Preciso de ajuda");
        await("Caregiver sees child request",15,() -> "help".equals(server("/state",parent,null).getJSONArray("messages")
                .getJSONObject(0).getString("phrase")));
        close(home);
        runOnMainSync(() -> receiver.onReceive(context,ring));
        await("Active notice before unlink",5,() -> notices.getActiveNotifications().length == 1);
        br.com.timerinfantil.link.SyncJob.disconnect(context);
        await("Disconnect removes old notices",5,() -> notices.getActiveNotifications().length == 0);
        await("Local disconnect reaches parents",30,() -> server("/state",parent,null).isNull("device"));
    }

    private void screen(boolean on) throws Exception {
        shell("input keyevent " + (on ? "KEYCODE_WAKEUP" : "KEYCODE_SLEEP"));
        if (on) shell("wm dismiss-keyguard");
        android.os.PowerManager power = getTargetContext().getSystemService(android.os.PowerManager.class);
        await(on ? "Screen on" : "Screen off", 10, () -> power.isInteractive() == on);
        SystemClock.sleep(1500); // tempo para a tela do timer parar ou voltar
    }

    /** Com a tela apagada a música continua e o fim do timer avisa na hora. */
    private void checkScreenOff(Context context, java.lang.reflect.Field player) throws Exception {
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            getUiAutomation().grantRuntimePermission(context.getPackageName(), "android.permission.POST_NOTIFICATIONS");
        }
        Activity sleep = launch(TimerActivity.class, 60, false, true);
        await("Lullaby starts", 5, () -> player.get(null) != null);
        screen(false);
        SystemClock.sleep(3000);
        android.media.MediaPlayer music = (android.media.MediaPlayer) player.get(null);
        check(music != null && music.isPlaying(), "Lullaby keeps playing with the screen off");
        screen(true);
        runOnMainSync(sleep::finish);
        await("Leaving sleep stops the lullaby", 10, () -> player.get(null) == null);

        android.app.NotificationManager notices = context.getSystemService(android.app.NotificationManager.class);
        Activity timer = launch(TimerActivity.class, 12, false);
        screen(false);
        check(notices.getActiveNotifications().length == 0, "No notice before the timer ends");
        await("Timer end notifies with the screen off", 20, () -> notices.getActiveNotifications().length == 1);
        screen(true);
        await("Returning to the timer removes the notice", 10, () -> notices.getActiveNotifications().length == 0);
        close(timer);
    }

    /** Alarmes apagados pelo sistema voltam ao abrir o app, e cada toque abre um timer novo. */
    private void checkAlarmsSurvive(Context context) throws Exception {
        String alarm = "{\"id\":\"teste\",\"task\":\"teeth\",\"label\":\"\",\"time\":\"12:00\",\"days\":127,\"date\":null}";
        android.content.SharedPreferences link = context.getSharedPreferences("link", Context.MODE_PRIVATE);
        link.edit().putString("alarms", "[" + alarm + "]").commit();
        android.app.AlarmManager manager = context.getSystemService(android.app.AlarmManager.class);
        check(manager.getNextAlarmClock() == null, "No system alarm before opening");
        close(launch(MainActivity.class, 1, false));
        await("Opening the app restores the alarms", 5, () -> manager.getNextAlarmClock() != null);
        Class<?> receiver = br.com.timerinfantil.link.AlarmReceiver.class;
        java.lang.reflect.Method cancel = receiver.getDeclaredMethod("cancelAll", Context.class);
        cancel.setAccessible(true);
        cancel.invoke(null, context);
        link.edit().clear().commit();

        java.lang.reflect.Method timer = receiver.getDeclaredMethod("timer", Context.class, org.json.JSONObject.class, int.class);
        timer.setAccessible(true);
        Intent first = (Intent) timer.invoke(null, context, new org.json.JSONObject(alarm), 0);
        SystemClock.sleep(5);
        check(!first.filterEquals((Intent) timer.invoke(null, context, new org.json.JSONObject(alarm), 0)),
                "Each ring opens its own timer");
    }

    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            Context context = getTargetContext();
            // Um aviso do sistema ("não está respondendo") em emulador lento cobriria os diálogos do app.
            shell("settings put global hide_error_dialogs 1");
            // O pedido de avisos ao iniciar um timer cobriria as telas em teste.
            if (android.os.Build.VERSION.SDK_INT >= 33) {
                getUiAutomation().grantRuntimePermission(context.getPackageName(), "android.permission.POST_NOTIFICATIONS");
            }
            for (String name : new String[]{"settings", "routine", "rewards", "link"}) {
                context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().commit();
            }
            // Old balances survive the new session protocol.
            context.getSharedPreferences("rewards", Context.MODE_PRIVATE).edit().putInt("stars", 7).commit();
            ProgressStore progress = new ProgressStore(context);
            String a = progress.beginSession();
            check(progress.complete(a, "Escovar os dentes"), "A completes");
            String b = progress.beginSession();
            check(progress.complete(b, "Leitura"), "B completes");
            check(!progress.complete(a, "Escovar os dentes"), "Old A rejected after B");
            check(progress.complete(b, "Leitura"), "B retry acknowledged");
            check(progress.stars() == 9, "A B A B awards twice and preserves old balance");
            check(progress.completedToday().size() == 2, "Distinct daily tasks");

            String c = progress.beginSession(), d = progress.beginSession();
            check(progress.complete(d, "Leitura") && progress.complete(c, "Leitura") && !progress.complete(d, "Leitura"),
                    "Two open timers award one star each");
            context.getSharedPreferences("rewards", Context.MODE_PRIVATE).edit().putInt("stars", 9).commit();

            RoutineStore routine = new RoutineStore(context);
            check(routine.save(Arrays.asList(4, 0, 1, 2, 3, 5), new int[]{3, 10, 15, 20, 7, 5}), "Routine saves");
            check(new RoutineStore(context).order().get(0) == 4 && routine.minutes(0) == 3, "Routine reloads");
            check(!routine.save(Arrays.asList(4, 0, 1, 2, 3, 5), new int[]{0, 10, 15, 20, 7, 5}), "Invalid duration rejected");

            Activity home = launch(MainActivity.class, 1, false);
            check(home.getString(R.string.action_start).equals("Começar"), "Portuguese default");
            home = chooseLanguage(home, "English");
            check(context.getSharedPreferences("settings", Context.MODE_PRIVATE).getString("language", "").equals("en"), "Selector persists English");
            close(home);
            home = launch(MainActivity.class, 1, false);
            check(home.getString(R.string.action_start).equals("Start"), "English after reopening");
            check(((TextView) home.findViewById(R.id.textNextAdventure)).getText().toString().contains("school"), "Saved order and legacy completions honored in English");
            close(home);

            Activity parents = launch(ParentsActivity.class, 1, false);
            Activity editor = parents;
            runOnMainSync(() -> ((android.widget.EditText) find(editor.getWindow().getDecorView(), android.widget.EditText.class, null)).setText("0"));
            runOnMainSync(() -> find(editor.getWindow().getDecorView(), android.widget.Button.class, editor.getString(R.string.save)).performClick());
            check(!parents.isFinishing() && routine.minutes(4) == 7, "Editor rejects invalid draft without saving");
            runOnMainSync(() -> ((android.widget.EditText) find(editor.getWindow().getDecorView(), android.widget.EditText.class, null)).setText("9"));
            parents = recreate(parents);
            screenshot("parents-en");
            Activity restoredEditor = parents;
            check(((android.widget.EditText) find(parents.getWindow().getDecorView(), android.widget.EditText.class, null)).getText().toString().equals("9"), "Editor draft survives recreation");
            runOnMainSync(() -> find(restoredEditor.getWindow().getDecorView(), android.widget.Button.class, restoredEditor.getString(R.string.save)).performClick());
            waitForIdleSync();
            check(routine.minutes(4) == 9 && parents.isFinishing(), "Editor saves draft and returns");

            Activity timer = launch(TimerActivity.class, 1, false);
            SystemClock.sleep(1500);
            waitForIdleSync();
            check(progress.stars() == 9, "Timer expiry waits for confirmation");
            check(((TextView) timer.findViewById(R.id.buttonPause)).getText().toString().equals("I finished"), "English confirmation");
            timer = recreate(timer);
            SystemClock.sleep(1000);
            screenshot("timer-en");
            Activity confirm = timer;
            runOnMainSync(() -> confirm.findViewById(R.id.buttonPause).performClick());
            check(progress.stars() == 10, "Confirmation awards once");
            timer = recreate(timer);
            check(progress.stars() == 10, "Completed recreation does not repeat reward");
            close(timer);

            timer = launch(TimerActivity.class, 10, false);
            Activity pause = timer;
            runOnMainSync(() -> pause.findViewById(R.id.buttonPause).performClick());
            timer = recreate(timer);
            check(((TextView) timer.findViewById(R.id.buttonPause)).getText().toString().equals("Resume"), "Pause survives recreation");
            close(timer);
            check(progress.stars() == 10, "Abandoning paused timer awards nothing");

            timer = launch(TimerActivity.class, 10, false);
            SystemClock.sleep(1200);
            timer = recreate(timer);
            check(!((TextView) timer.findViewById(R.id.textTimerTime)).getText().toString().equals("00:10"), "Running recreation keeps elapsed time");
            close(timer);

            timer = launch(TimerActivity.class, 1, true);
            SystemClock.sleep(1500);
            waitForIdleSync();
            check(progress.stars() == 10, "Free play awards nothing");
            close(timer);
            context.getSharedPreferences("rewards", Context.MODE_PRIVATE).edit().putString("mission_date", "2000-01-01").commit();
            check(progress.completedToday().isEmpty() && progress.stars() == 10, "New day resets missions and keeps stars");
            home = launch(MainActivity.class, 1, false);
            home = chooseLanguage(home, "Português");
            check(home.getString(R.string.action_start).equals("Começar"), "Switch back to Portuguese");
            screenshot("home-pt");
            chooseDialogItem(home, R.id.buttonChoosePet, "Tigrinho");
            check(home.findViewById(R.id.imageMascot).getContentDescription().toString()
                    .startsWith("Tigrinho"), "Pet picker displays selected tiger");
            close(home);

            home = launch(MainActivity.class, 1, false);
            check(home.findViewById(R.id.imageMascot).getContentDescription().toString()
                    .startsWith("Tigrinho"), "Selected pet persists on reopening");
            for (String pet : new String[]{"Dragão lilás", "Tigrinho", "Leãozinho", "Lobinho azul", "Lobinho caramelo"}) {
                chooseDialogItem(home, R.id.buttonChoosePet, pet);
                android.widget.ImageView portrait = home.findViewById(R.id.imageMascot);
                java.util.Set<android.graphics.Bitmap> poses = new java.util.HashSet<>();
                for (String mood : new String[]{"Feliz", "Carinho", "Triste", "Soninho"}) {
                    chooseDialogItem(home, R.id.buttonPetMood, mood);
                    check((pet + ", " + mood).contentEquals(portrait.getContentDescription())
                            && poses.add(((android.graphics.drawable.BitmapDrawable) portrait.getDrawable()).getBitmap()),
                            "Distinct pose and label for " + pet + " / " + mood);
                }
            }
            chooseDialogItem(home, R.id.buttonChoosePet, "Pingo");
            chooseDialogItem(home, R.id.buttonPetMood, "Carinho");
            CharSequence affection = home.findViewById(R.id.imageMascot).getContentDescription();
            check("Pingo, Carinho".contentEquals(affection), "Pingo shows affection: " + affection);
            chooseDialogItem(home, R.id.buttonPetMood, "Triste");
            check(home.findViewById(R.id.imageMascot).getContentDescription().toString()
                    .equals("Pingo, Triste") && progress.stars() == 10, "Sadness changes art without affecting progress");
            home = recreate(home);
            check("Pingo, Triste".contentEquals(home.findViewById(R.id.imageMascot).getContentDescription()),
                    "Selected mood survives screen recreation");
            Activity affectionHome = home;
            runOnMainSync(() -> affectionHome.findViewById(R.id.imageMascot).performClick());
            check("Pingo, Carinho".contentEquals(home.findViewById(R.id.imageMascot).getContentDescription()),
                    "Touch shows affection");
            SystemClock.sleep(2300);
            waitForIdleSync();
            check("Pingo, Triste".contentEquals(home.findViewById(R.id.imageMascot).getContentDescription())
                    && progress.stars() == 10, "Touch restores selected mood without changing progress");
            close(home);

            Activity sleep = launch(TimerActivity.class, 2, false, true);
            check(sleep.findViewById(R.id.imageTimerMascot).getContentDescription().toString()
                    .equals("Pingo, Soninho"), "Sleep opens immediately with sleepy Pingo");
            java.lang.reflect.Field player = br.com.timerinfantil.sounds.LullabyService.class.getDeclaredField("player");
            player.setAccessible(true);
            await("Sleep starts local music", 5, () -> player.get(null) != null);
            Object firstPlayer = player.get(null);
            SystemClock.sleep(2300);
            waitForIdleSync();
            check(((TextView) sleep.findViewById(R.id.textTimerFeedback)).getText().toString()
                    .equals("A criança já dormiu?"), "Sleep asks the caregiver");
            screenshot("sleep-pt");
            runOnMainSync(() -> sleep.findViewById(R.id.buttonSleepNotYet).performClick());
            check(sleep.findViewById(R.id.buttonSleepNotYet).getVisibility() == android.view.View.GONE
                    && player.get(null) == firstPlayer, "No restarts countdown and keeps the same music");
            SystemClock.sleep(2300);
            waitForIdleSync();
            runOnMainSync(() -> sleep.findViewById(R.id.buttonPause).performClick());
            await("Yes releases the music", 5, () -> player.get(null) == null);
            check(progress.stars() == 11, "Sleep confirmation awards only once");
            SystemClock.sleep(1150);
            Activity restoredSleep = recreate(sleep);
            check(player.get(null) == null
                    && ((TextView) restoredSleep.findViewById(R.id.textTimerTime)).getText().toString()
                    .equals("00:00:04") && progress.stars() == 11,
                    "Sleep result survives recreation without awarding a second star");
            close(restoredSleep);
            Activity unanswered = launch(TimerActivity.class, 1, false, true);
            SystemClock.sleep(1300);
            waitForIdleSync();
            java.lang.reflect.Field answerDeadline = TimerActivity.class.getDeclaredField("sleepAnswerDeadline");
            answerDeadline.setAccessible(true);
            long grace = answerDeadline.getLong(unanswered) - SystemClock.elapsedRealtime();
            check(grace > 290_000 && grace <= 300_000, "Unanswered sleep prompt allows five extra minutes");
            runOnMainSync(() -> {
                try {
                    answerDeadline.setLong(unanswered, SystemClock.elapsedRealtime() + 100);
                    java.lang.reflect.Method schedule = TimerActivity.class.getDeclaredMethod("scheduleSleepTimeout");
                    schedule.setAccessible(true);
                    schedule.invoke(unanswered);
                } catch (ReflectiveOperationException error) {
                    throw new AssertionError(error);
                }
            });
            SystemClock.sleep(1000);
            waitForIdleSync();
            check(unanswered.isFinishing() && player.get(null) == null && progress.stars() == 11,
                    "Unanswered sleep prompt closes silently without points");
            // Simulate restoring a running session one minute after its original countdown expired.
            Activity overdue = launch(TimerActivity.class, 120, false, true);
            java.lang.reflect.Field deadline = TimerActivity.class.getDeclaredField("deadline");
            deadline.setAccessible(true);
            long originalEnd = SystemClock.elapsedRealtime() - 60_000;
            deadline.setLong(overdue, originalEnd);
            overdue = recreate(overdue);
            check(answerDeadline.getLong(overdue) == originalEnd + 300_000,
                    "Restoring an overdue timer keeps the original five-minute cutoff");
            close(overdue);
            checkScreenOff(context, player);
            checkAlarmsSurvive(context);
            if (parentsServer) checkParentsAlarm(context);
            result.putString("stream", checks + " device checks passed\n");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable error) {
            result.putString("stream", "FAILED after " + checks + " checks: " + android.util.Log.getStackTraceString(error));
            finish(Activity.RESULT_CANCELED, result);
        }
    }
}
