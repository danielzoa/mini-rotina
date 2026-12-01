package br.com.timerinfantil.activities;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;
import java.util.Set;
import br.com.timerinfantil.R;
import br.com.timerinfantil.rewards.ProgressRules;
import br.com.timerinfantil.rewards.ProgressStore;

public class MainActivity extends Activity {
    public static final String EXTRA_ACTIVITY_NAME = "activity_name";
    public static final String EXTRA_DURATION_SECONDS = "duration_seconds";
    public static final String EXTRA_IS_FREE_PLAY = "is_free_play";
    private final int[] buttons = {R.id.buttonTeethList, R.id.buttonSchool,
        R.id.buttonCleanRoom, R.id.buttonHomework, R.id.buttonReading, R.id.buttonSleep};
    private final String[] names = {"Escovar os dentes", "Ir para escola", "Arrumar quarto",
        "Dever de casa", "Leitura", "Dormir"};
    private final String[] icons = {"🪥", "🎒", "🏠", "✏️", "📚", "🌙"};
    private final int[] minutes = {2,10,15,20,10,5};
    private ProgressStore progress;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_main);
        progress = new ProgressStore(this);
        for (int i = 0; i < buttons.length; i++) {
            final int index = i;
            findViewById(buttons[i]).setOnClickListener(v -> openRoutine(index));
        }
        findViewById(R.id.buttonFreePlay).setOnClickListener(v -> openTimer("Brincadeira livre", 1800, true));
        findViewById(R.id.buttonAchievements).setOnClickListener(v -> showAlbum());
    }
    @Override protected void onResume() {
        super.onResume();
        refreshAdventure();
    }
    private void openRoutine(int index) { openTimer(names[index], minutes[index]*60, false); }
    private void openTimer(String name, int seconds, boolean free) {
        Intent intent = new Intent(this, TimerActivity.class);
        intent.putExtra(EXTRA_ACTIVITY_NAME, name);
        intent.putExtra(EXTRA_DURATION_SECONDS, seconds);
        intent.putExtra(EXTRA_IS_FREE_PLAY, free);
        startActivity(intent);
    }
    private void refreshAdventure() {
        int stars = progress.stars(), stage = ProgressRules.stage(stars);
        TextView mascot = findViewById(R.id.textMascot);
        mascot.setText(stage == 1 ? "🥚" : stage == 2 ? "🐲" : "🐉");
        mascot.setContentDescription(stage == 1 ? "Ovinho do dragão Pingo" : "Dragão Pingo, estágio " + stage);
        ((TextView)findViewById(R.id.textMascotName)).setText(stage == 1 ? "Pingo • Ovinho mágico" :
            stage == 2 ? "Pingo • Dragãozinho" : "Pingo • Dragão aventureiro");
        ((TextView)findViewById(R.id.textStars)).setText("⭐ " + stars + " estrelas  •  " + ProgressRules.xp(stars) + " XP");
        ((TextView)findViewById(R.id.textLevel)).setText("Nível " + ProgressRules.level(stars) + "  •  " +
            ProgressRules.levelProgress(stars) + " / 50 XP");
        ((ProgressBar)findViewById(R.id.levelProgress)).setProgress(ProgressRules.levelProgress(stars));
        Set<String> today = progress.completedToday();
        int count = 0, next = -1;
        for (int i = 0; i < names.length; i++) {
            boolean done = today.contains(names[i]);
            if (done) count++;
            else if (next == -1) next = i;
            ((Button)findViewById(buttons[i])).setText(icons[i] + "  " + names[i] + (done ? "  ✓" : ""));
        }
        ((TextView)findViewById(R.id.textMission)).setText(count >= 3 ?
            "🌈 Você explorou " + count + " aventuras hoje!" : "🌈 Exploração de hoje: " + count + " de 3 (opcional)");
        ((ProgressBar)findViewById(R.id.missionProgress)).setProgress(Math.min(count, 3));
        final int suggested = next;
        ((TextView)findViewById(R.id.textNextAdventure)).setText(next >= 0 ?
            icons[next] + "  " + names[next] : "🌈 Você já explorou todas!");
        Button start = findViewById(R.id.buttonBrushTeeth);
        start.setText(next >= 0 ? "Começar" : "Brincar livremente");
        start.setOnClickListener(v -> {
            if (suggested >= 0) openRoutine(suggested);
            else openTimer("Brincadeira livre", 1800, true);
        });
    }
    private void showAlbum() {
        String[] names = {"Primeira aventura", "Pingo nasceu", "Explorador", "Dragão aventureiro", "Pequenas grandes conquistas"};
        int[] thresholds = {1,5,10,15,25};
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < names.length; i++) {
            text.append(ProgressRules.badge(progress.stars(), thresholds[i]) ? "🏅 " : "○ ")
                .append(names[i]).append(" — ").append(thresholds[i]).append(" ⭐\n\n");
        }
        new AlertDialog.Builder(this).setTitle("Minhas conquistas")
            .setMessage(text + "Cada pequena aventura conta. Descansar nunca tira suas estrelas.")
            .setPositiveButton("Legal!", null).show();
    }
}
