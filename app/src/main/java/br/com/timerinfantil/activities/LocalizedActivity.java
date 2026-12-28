package br.com.timerinfantil.activities;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import java.util.Locale;

/** Applies the saved language before inflating either activity. */
public class LocalizedActivity extends Activity {
    @Override
    protected void onCreate(android.os.Bundle state) {
        super.onCreate(state);
        // Keep controls inside system bars on edge-to-edge Android versions.
        getWindow().getDecorView().setOnApplyWindowInsetsListener((view, insets) -> {
            android.view.View content = findViewById(android.R.id.content);
            content.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                    insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets.consumeSystemWindowInsets();
        });
    }
    // As duas telas infantis compartilham o botão. A tela de configuração não o possui.
    private br.com.timerinfantil.link.FamilyMessages family;
    @Override protected void onStart() {
        super.onStart();
        if (findViewById(br.com.timerinfantil.R.id.buttonFamily) != null) {
            if (family == null) family = new br.com.timerinfantil.link.FamilyMessages(this);
            family.listen(true);
        }
    }
    @Override protected void onStop() {
        if (family != null) family.listen(false);
        super.onStop();
    }

    @Override protected void attachBaseContext(Context base) {
        String language = base.getSharedPreferences("settings", MODE_PRIVATE)
                .getString("language", "pt");
        Configuration configuration = new Configuration(base.getResources().getConfiguration());
        configuration.setLocale(Locale.forLanguageTag(language));
        super.attachBaseContext(base.createConfigurationContext(configuration));
    }
}
