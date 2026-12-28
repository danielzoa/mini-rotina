package br.com.timerinfantil.link;

import android.content.Context;
import br.com.timerinfantil.R;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

/** O Firebase sinaliza um novo recado. O conteúdo continua na API da família. */
public final class FamilyPushService extends FirebaseMessagingService {
    static void register(Context context) {
        LinkStore store = new LinkStore(context);
        String generation = store.generation();
        if (generation.isEmpty() || android.os.Build.VERSION.SDK_INT < 24
                || !br.com.timerinfantil.BuildConfig.PARENTS_URL.startsWith("https://")) return;
        synchronized (FamilyPushService.class) {
            if (FirebaseApp.getApps(context).isEmpty()) {
                FirebaseApp.initializeApp(context,new FirebaseOptions.Builder()
                        .setApplicationId(context.getString(R.string.google_app_id))
                        .setApiKey(context.getString(R.string.google_api_key))
                        .setProjectId("pet-hour").setGcmSenderId("439894114512").build());
            }
        }
        FirebaseMessaging.getInstance().getToken().addOnSuccessListener(
                token -> SyncJob.registerPush(context, generation, token));
    }

    @Override public void onNewToken(String token) {
        String generation = new LinkStore(this).generation();
        if (!generation.isEmpty()) SyncJob.registerPush(this, generation, token);
    }

    @Override public void onMessageReceived(RemoteMessage message) {
        if (!"family".equals(message.getData().get("petHour")) || !new LinkStore(this).linked()) return;
        // Garante um aviso genérico mesmo se a busca do conteúdo for adiada pelo Android.
        FamilyMessages.notifyParentMessage(this, System.currentTimeMillis()+600000L, true);
        SyncJob.now(this);
    }
}
