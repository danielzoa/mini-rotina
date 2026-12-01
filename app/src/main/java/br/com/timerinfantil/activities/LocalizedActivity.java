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
    @Override
    protected void attachBaseContext(Context base) {
        String language = base.getSharedPreferences("settings", MODE_PRIVATE)
                .getString("language", "pt");
        Configuration configuration = new Configuration(base.getResources().getConfiguration());
        configuration.setLocale(Locale.forLanguageTag(language));
        super.attachBaseContext(base.createConfigurationContext(configuration));
    }
}
