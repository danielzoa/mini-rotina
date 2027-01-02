package br.com.timerinfantil.activities;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import java.util.Set;
import br.com.timerinfantil.R;
import br.com.timerinfantil.link.AlarmReceiver;
import br.com.timerinfantil.link.SyncJob;
import br.com.timerinfantil.rewards.ProgressRules;
import br.com.timerinfantil.rewards.ProgressStore;

public class MainActivity extends LocalizedActivity {
    public static final String EXTRA_ACTIVITY_NAME = "activity_name";
    public static final String EXTRA_DURATION_SECONDS = "duration_seconds";
    public static final String EXTRA_IS_FREE_PLAY = "is_free_play";
    private final int[] buttons = {R.id.buttonTeethList, R.id.buttonSchool,
        R.id.buttonCleanRoom, R.id.buttonHomework, R.id.buttonReading, R.id.buttonSleep};
    // Historical storage keys stay stable while the visible labels follow the selected language.
    private final String[] names = {"Escovar os dentes", "Ir para escola", "Arrumar quarto",
        "Dever de casa", "Leitura", "Dormir"};
    private final int[] labels = {R.string.activity_brush_teeth, R.string.activity_school,
        R.string.activity_clean_room, R.string.activity_homework, R.string.activity_reading, R.string.activity_sleep};
    // Mesma ordem dos nomes: o desenho da tarefa repete o do botão no cartão da próxima aventura.
    private final int[] icons = {R.drawable.ic_brush, R.drawable.ic_school, R.drawable.ic_room,
        R.drawable.ic_homework, R.drawable.ic_reading, R.drawable.ic_sleep};
    private br.com.timerinfantil.rewards.RoutineStore routine;
    private ProgressStore progress;
    private Pet.Mood petMood = Pet.Mood.READY;
    private final android.os.Handler affectionHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable endAffection = () -> refreshPet(ProgressRules.stage(progress.stars()));

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) {
            String savedMood = state.getString("petMood");
            for (Pet.Mood mood : Pet.Mood.values()) {
                if (mood.name().equals(savedMood)) petMood = mood;
            }
        }
        setContentView(R.layout.activity_main);
        progress = new ProgressStore(this);
        routine = new br.com.timerinfantil.rewards.RoutineStore(this);
        findViewById(R.id.buttonParents).setOnClickListener(v -> openParents());
        findViewById(R.id.buttonLanguage).setOnClickListener(v -> chooseLanguage());
        for (int i = 0; i < buttons.length; i++) {
            final int index = i;
            findViewById(buttons[i]).setOnClickListener(v -> openRoutine(index));
        }
        findViewById(R.id.buttonFreePlay).setOnClickListener(v -> openTimer("Brincadeira livre", 1800, true));
        findViewById(R.id.buttonAchievements).setOnClickListener(v -> showAlbum());
        findViewById(R.id.buttonChoosePet).setOnClickListener(v -> choosePet());
        findViewById(R.id.buttonPetMood).setOnClickListener(v -> choosePetMood());
        findViewById(R.id.imageMascot).setOnClickListener(v -> showAffection());
        findViewById(R.id.textMascot).setOnClickListener(v -> showAffection());
    }
    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("petMood", petMood.name());
    }

    private final android.content.SharedPreferences.OnSharedPreferenceChangeListener progressChanged =
            (prefs, key) -> { if ("mission_tasks".equals(key)) refreshAdventure(); };

    @Override protected void onResume() {
        super.onResume();
        getSharedPreferences("rewards", MODE_PRIVATE).registerOnSharedPreferenceChangeListener(progressChanged);
        refreshAdventure();
        // "Forçar parada" apaga os alarmes do sistema sem avisar; abrir o app os recria.
        AlarmReceiver.scheduleAll(this);
        // Busca alarmes novos dos pais; não faz nada quando o aparelho não está conectado.
        SyncJob.now(this);
        SyncJob.periodic(this);
        SyncJob.enablePush(this);
    }

    @Override protected void onPause() {
        getSharedPreferences("rewards", MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(progressChanged);
        super.onPause();
    }

    @Override protected void onStop() {
        affectionHandler.removeCallbacks(endAffection);
        super.onStop();
    }

    private void showAffection() {
        affectionHandler.removeCallbacks(endAffection);
        Pet pet = Pet.selected(this);
        ImageView portrait = findViewById(R.id.imageMascot);
        findViewById(R.id.textMascot).setVisibility(View.GONE);
        portrait.setVisibility(View.VISIBLE);
        pet.show(portrait, Pet.Mood.AFFECTION);
        TextView mood = findViewById(R.id.textPetMood);
        mood.setText(R.string.pet_affection_reaction);
        mood.setVisibility(View.VISIBLE);
        affectionHandler.postDelayed(endAffection, 2000);
    }
    private void openParents() {
        br.com.timerinfantil.link.LinkStore link = new br.com.timerinfantil.link.LinkStore(this);
        if (link.linked()) {
            android.widget.EditText code = new android.widget.EditText(this);
            code.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
            code.setHint(R.string.link_code);
            String generation = link.generation();
            AlertDialog dialog = new AlertDialog.Builder(this).setTitle(R.string.parents_gate)
                    .setMessage(R.string.parents_remote_code).setView(code)
                    .setNegativeButton(R.string.cancel, null).setPositiveButton(R.string.continue_action, null).show();
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
                view.setEnabled(false);
                SyncJob.unlockSettings(this, code.getText().toString(), generation, error -> {
                    if (!dialog.isShowing() || isDestroyed() || isFinishing()) return;
                    view.setEnabled(true);
                    if (error == null) {
                        dialog.dismiss();
                        startActivity(new Intent(this, ParentsActivity.class)
                                .putExtra(AlarmReceiver.LINK, generation)
                                .putExtra("settings_until", android.os.SystemClock.elapsedRealtime() + 300000L));
                    } else code.setError(error.isEmpty() ? getString(R.string.link_offline) : error);
                });
            });
            return;
        }
        android.widget.EditText answer = new android.widget.EditText(this);
        answer.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        answer.setHint(R.string.parents_question);
        new AlertDialog.Builder(this).setTitle(R.string.parents_gate).setView(answer)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.continue_action, (dialog, which) -> {
                if ("12".equals(answer.getText().toString().trim())) {
                    startActivity(new Intent(this, ParentsActivity.class));
                } else android.widget.Toast.makeText(this, R.string.wrong_answer, android.widget.Toast.LENGTH_SHORT).show();
            }).show();
    }
    private void chooseLanguage() {
        String current = getSharedPreferences("settings", MODE_PRIVATE).getString("language", "pt");
        new AlertDialog.Builder(this).setTitle(R.string.language)
            .setSingleChoiceItems(new String[]{"Português", "English"}, "en".equals(current) ? 1 : 0,
                (dialog, which) -> {
                    String selected = which == 1 ? "en" : "pt";
                    getSharedPreferences("settings", MODE_PRIVATE).edit().putString("language", selected).apply();
                    dialog.dismiss();
                    if (!selected.equals(current)) recreate();
                }).show();
    }
    private void openRoutine(int index) { openTimer(names[index], routine.minutes(index)*60, false); }

    private void choosePet() {
        Pet[] pets = Pet.values();
        String[] choices = new String[pets.length];
        for (int i = 0; i < pets.length; i++) choices[i] = getString(pets[i].label);
        int iconSize = Math.round(38 * getResources().getDisplayMetrics().density);
        ArrayAdapter<String> options = new ArrayAdapter<String>(
                this, android.R.layout.simple_list_item_single_choice, choices) {
            @Override public View getView(int position, View recycled, ViewGroup parent) {
                TextView row = (TextView) super.getView(position, recycled, parent);
                android.graphics.drawable.Drawable icon = getDrawable(pets[position].portrait);
                icon.setBounds(0, 0, iconSize, iconSize);
                row.setCompoundDrawablePadding(iconSize / 4);
                row.setCompoundDrawablesRelative(icon, null, null, null);
                return row;
            }
        };
        new AlertDialog.Builder(this).setTitle(R.string.pet_choose)
                .setSingleChoiceItems(options, Pet.selected(this).ordinal(), (dialog, which) -> {
                    pets[which].select(this);
                    petMood = Pet.Mood.READY;
                    refreshPet(ProgressRules.stage(progress.stars()));
                    dialog.dismiss();
                }).setNegativeButton(R.string.cancel, null).show();
    }

    private void choosePetMood() {
        Pet.Mood[] moods = Pet.Mood.values();
        String[] choices = new String[moods.length];
        for (int i = 0; i < moods.length; i++) choices[i] = getString(moods[i].label);
        new AlertDialog.Builder(this).setTitle(R.string.pet_feelings)
                .setSingleChoiceItems(choices, petMood.ordinal(), (dialog, which) -> {
                    petMood = moods[which];
                    refreshPet(ProgressRules.stage(progress.stars()));
                    dialog.dismiss();
                }).setNegativeButton(R.string.cancel, null).show();
    }

    private void refreshPet(int stage) {
        affectionHandler.removeCallbacks(endAffection);
        Pet pet = Pet.selected(this);
        boolean egg = pet == Pet.PINGO && stage == 1 && petMood == Pet.Mood.READY;
        findViewById(R.id.textMascot).setVisibility(egg ? android.view.View.VISIBLE : android.view.View.GONE);
        ImageView portrait = findViewById(R.id.imageMascot);
        portrait.setVisibility(egg ? android.view.View.GONE : android.view.View.VISIBLE);
        if (!egg) pet.show(portrait, petMood);
        int name = pet.label;
        if (egg) name = R.string.mascot_egg;
        else if (pet == Pet.PINGO && stage > 1) {
            name = stage == 2 ? R.string.mascot_small : R.string.mascot_big;
        }
        ((TextView) findViewById(R.id.textMascotName)).setText(name);
        TextView mood = findViewById(R.id.textPetMood);
        mood.setText(petMood.label);
        mood.setVisibility(petMood == Pet.Mood.READY ? android.view.View.GONE : android.view.View.VISIBLE);
    }
    private void openTimer(String name, int seconds, boolean free) {
        Intent intent = new Intent(this, TimerActivity.class);
        intent.putExtra(EXTRA_ACTIVITY_NAME, name);
        int label = R.string.activity_free_play;
        for (int i = 0; i < names.length; i++) {
            if (names[i].equals(name)) label = labels[i];
        }
        intent.putExtra("activity_label", getResources().getResourceEntryName(label));
        intent.putExtra(EXTRA_DURATION_SECONDS, seconds);
        intent.putExtra(EXTRA_IS_FREE_PLAY, free);
        startActivity(intent);
    }
    private void refreshAdventure() {
        int stars = progress.stars(), stage = ProgressRules.stage(stars);
        refreshPet(stage);
        ((TextView)findViewById(R.id.textStars)).setText(getString(R.string.stars_summary, stars, ProgressRules.xp(stars)));
        ((TextView)findViewById(R.id.textLevel)).setText(getString(R.string.level_summary, ProgressRules.level(stars), ProgressRules.levelProgress(stars)));
        ((ProgressBar)findViewById(R.id.levelProgress)).setProgress(ProgressRules.levelProgress(stars));
        Set<String> today = progress.completedToday();
        int count = 0, next = -1;
        java.util.List<Integer> pending = new java.util.ArrayList<>();
        for (int i = 0; i < names.length; i++) {
            boolean done = today.contains(names[i]);
            if (done) count++;

            ((Button)findViewById(buttons[i])).setText(getString(labels[i]) + (done ? "  ✓" : ""));
        }
        for (int index : routine.order()) if (!today.contains(names[index])) pending.add(index);
        if (!pending.isEmpty()) next = pending.get(0);
        TextView upcoming = findViewById(R.id.textUpcoming);
        StringBuilder sequence = new StringBuilder();
        for (int i = 1; i < Math.min(3, pending.size()); i++) {
            if (sequence.length() > 0) sequence.append("\n");
            sequence.append(getString(i == 1 ? R.string.after : R.string.later))
                .append(" • ").append(getString(labels[pending.get(i)]));
        }
        upcoming.setText(sequence);
        upcoming.setVisibility(sequence.length() == 0 ? android.view.View.GONE : android.view.View.VISIBLE);
        ((TextView)findViewById(R.id.textMission)).setText(count >= 3 ?
            getString(R.string.mission_done, count) : getString(R.string.mission_progress, count));
        ((ProgressBar)findViewById(R.id.missionProgress)).setProgress(Math.min(count, 3));
        final int suggested = next;
        TextView adventure = findViewById(R.id.textNextAdventure);
        adventure.setText(next >= 0 ? getString(labels[next]) : getString(R.string.all_done));
        adventure.setCompoundDrawablesRelativeWithIntrinsicBounds(next >= 0 ? icons[next] : R.drawable.ic_star, 0, 0, 0);
        Button start = findViewById(R.id.buttonBrushTeeth);
        start.setText(next >= 0 ? R.string.action_start : R.string.action_free);
        start.setOnClickListener(v -> {
            if (suggested >= 0) openRoutine(suggested);
            else openTimer("Brincadeira livre", 1800, true);
        });
    }
    private void showAlbum() {
        int[] badgeLabels = {R.string.badge_first, R.string.badge_born, R.string.badge_explorer, R.string.badge_dragon, R.string.badge_great};
        int[] thresholds = {1,5,10,15,25};
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < badgeLabels.length; i++) {
            text.append(ProgressRules.badge(progress.stars(), thresholds[i]) ? "✓ " : "○ ")
                .append(getResources().getQuantityString(R.plurals.badge_goal, thresholds[i],
                    getString(badgeLabels[i]), thresholds[i])).append("\n\n");
        }
        new AlertDialog.Builder(this).setTitle(R.string.album_title)
            .setMessage(text + getString(R.string.album_message))
            .setPositiveButton(R.string.action_ok, null).show();
    }
}
