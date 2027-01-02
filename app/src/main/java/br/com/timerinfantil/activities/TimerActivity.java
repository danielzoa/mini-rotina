package br.com.timerinfantil.activities;

import android.os.Bundle;
import android.os.CountDownTimer;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.View;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;

import br.com.timerinfantil.R;
import br.com.timerinfantil.link.AlarmReceiver;
import br.com.timerinfantil.link.LinkStore;
import br.com.timerinfantil.rewards.ProgressStore;
import br.com.timerinfantil.sounds.LullabyService;
import br.com.timerinfantil.timers.TimerEndReceiver;

public class TimerActivity extends LocalizedActivity {
    private static final long SLEEP_ANSWER_TIMEOUT_MS = 5 * 60 * 1000L;

    private TextView activityNameText;
    private TextView timeText;
    private TextView feedbackText;
    private ProgressBar progressBar;
    private Button pauseButton;

    private CountDownTimer countDownTimer;
    private long totalMillis;
    private long remainingMillis;
    private boolean isPaused;
    private boolean isFreePlay;
    private boolean rewardSaved;
    private String sessionId;
    private long deadline;
    private boolean completed;
    private boolean awaitingConfirmation;
    private boolean sleepActivity;
    private long sleepElapsedMillis;
    private long sleepAnswerDeadline;
    private final Handler sleepHandler = new Handler(Looper.getMainLooper());
    private final Runnable sleepTimeout = this::expireSleepQuestion;
    private boolean away;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_timer);
        LinkStore link = new LinkStore(this);
        String alarmId = getIntent().getStringExtra(AlarmReceiver.EXTRA_ALARM);
        if (savedInstanceState == null && alarmId != null && !validAlarm(link, alarmId)) {
            finish();
            return;
        }
        if (alarmId == null) {
            String owner = savedInstanceState == null ? link.generation() : savedInstanceState.getString(AlarmReceiver.LINK, "");
            getIntent().putExtra(AlarmReceiver.LINK, owner);
        }

        bindViews();
        readActivityData();
        Pet.selected(this).show(findViewById(R.id.imageTimerMascot),
                sleepActivity ? Pet.Mood.SLEEPY : Pet.Mood.READY);
        if (sleepActivity) applyBedtimePalette();
        setupButtons();
        sessionId = savedInstanceState == null ? null : savedInstanceState.getString("session");
        if (sessionId == null) {
            sessionId = new ProgressStore(this).beginSession();
            if (sessionId == null) {
                android.widget.Toast.makeText(this, R.string.session_error, android.widget.Toast.LENGTH_LONG).show();
                finish();
                return;
            }
        }
        if (savedInstanceState == null && alarmId != null) {
            synchronized (LinkStore.class) {
                if (validAlarm(link, alarmId)) {
                    AlarmReceiver.dismiss(this, alarmId);
                    LinkStore.taskStarted(this, getIntent().getStringExtra(MainActivity.EXTRA_ACTIVITY_NAME), alarmId);
                }
            }
        }
        if (savedInstanceState != null) {
            isPaused = savedInstanceState.getBoolean("paused");
            completed = savedInstanceState.getBoolean("completed");
            awaitingConfirmation = savedInstanceState.getBoolean("awaiting");
            rewardSaved = savedInstanceState.getBoolean("rewardSaved");
            sleepElapsedMillis = savedInstanceState.getLong("sleepElapsedMillis");
            sleepAnswerDeadline = savedInstanceState.getLong("sleepAnswerDeadline");
            remainingMillis = savedInstanceState.getLong("remaining", totalMillis);
            deadline = savedInstanceState.getLong("deadline");
            if (!isPaused && !completed && !awaitingConfirmation) {
                remainingMillis = Math.max(0L, Math.min(totalMillis, deadline - SystemClock.elapsedRealtime()));
            }
        }
        updateScreen();
        if (sleepActivity && completed) showSleepResult();
        else if (completed) showCompletion();
        else if (awaitingConfirmation) showConfirmation();
        else if (remainingMillis == 0) finishActivityTimer();
        else if (isPaused) {
            pauseButton.setText(R.string.action_resume);
            feedbackText.setText(R.string.feedback_pause);
        } else startTimer();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString(AlarmReceiver.LINK, getIntent().getStringExtra(AlarmReceiver.LINK));
        out.putString("session", sessionId);
        out.putBoolean("paused", isPaused);
        out.putBoolean("completed", completed);
        out.putBoolean("awaiting", awaitingConfirmation);
        out.putBoolean("rewardSaved", rewardSaved);
        out.putLong("remaining", remainingMillis);
        out.putLong("deadline", deadline);
        out.putLong("sleepElapsedMillis", sleepElapsedMillis);
        out.putLong("sleepAnswerDeadline", sleepAnswerDeadline);
    }

    @Override protected void onStart() {
        super.onStart();
        if (isFinishing()) return;
        away = false;
        TimerEndReceiver.cancel(this, sessionId);
        if (sleepActivity && awaitingConfirmation) scheduleSleepTimeout();
        if (sleepActivity && !completed && !isPaused && !isFinishing()) playLullaby();
    }

    @Override protected void onStop() {
        sleepHandler.removeCallbacks(sleepTimeout);
        away = true;
        // Tela apagada: a música continua. Saiu do timer: a música para.
        if (isFinishing() || getSystemService(PowerManager.class).isInteractive()) stopLullaby();
        boolean running = !isPaused && !completed && !awaitingConfirmation;
        if (running && !sleepActivity && !isFinishing() && sessionId != null) {
            TimerEndReceiver.schedule(this, sessionId, deadline, activityNameText.getText().toString(), isFreePlay);
        }
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        sleepHandler.removeCallbacks(sleepTimeout);
        stopTimer();
        if (isFinishing()) {
            stopLullaby();
            TimerEndReceiver.cancel(this, sessionId);
        }
        super.onDestroy();
    }

    private void applyBedtimePalette() {
        int sky = getColor(R.color.bedtime_sky);
        int cream = getColor(R.color.bedtime_text);
        findViewById(R.id.timerSurface).setBackgroundColor(sky);
        ((TextView) findViewById(R.id.timerBrand)).setTextColor(cream);
        activityNameText.setTextColor(cream);
        feedbackText.setTextColor(cream);
        timeText.setTextColor(cream);
        progressBar.setProgressTintList(android.content.res.ColorStateList.valueOf(getColor(R.color.activity_yellow)));
        progressBar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(getColor(R.color.bedtime_track)));
        pauseButton.setBackgroundTintList(android.content.res.ColorStateList.valueOf(getColor(R.color.activity_yellow)));
    }

    private void bindViews() {
        activityNameText = findViewById(R.id.textTimerActivityName);
        timeText = findViewById(R.id.textTimerTime);
        feedbackText = findViewById(R.id.textTimerFeedback);
        progressBar = findViewById(R.id.progressTimer);
        pauseButton = findViewById(R.id.buttonPause);
    }

    // Reaproveita esta tela para todas as atividades escolhidas na tela inicial.
    private void readActivityData() {
        String activityName = getIntent().getStringExtra(MainActivity.EXTRA_ACTIVITY_NAME);
        int durationSeconds = getIntent().getIntExtra(MainActivity.EXTRA_DURATION_SECONDS, 60);

        if (activityName == null) {
            activityName = getString(R.string.activity_default);
        }

        isFreePlay = getIntent().getBooleanExtra(MainActivity.EXTRA_IS_FREE_PLAY, false);
        totalMillis = Math.max(1, Math.min(7200, durationSeconds)) * 1000L;
        remainingMillis = totalMillis;

        String labelName = getIntent().getStringExtra("activity_label");
        int labelId = labelName == null ? 0 : getResources().getIdentifier(labelName, "string", getPackageName());
        sleepActivity = labelId == R.string.activity_sleep && !isFreePlay;
        activityNameText.setText(labelId == 0 ? activityName : getString(labelId));
        progressBar.setMax(100);
    }

    private void setupButtons() {
        pauseButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                if (awaitingConfirmation) {
                    if (expireSleepQuestion()) return;
                    saveRewardStar();
                    if (rewardSaved) {
                        awaitingConfirmation = false;
                        completed = true;
                        if (sleepActivity) {
                            sleepHandler.removeCallbacks(sleepTimeout);
                            stopLullaby();
                            showSleepResult();
                        } else showCompletion();
                    } else feedbackText.setText(R.string.reward_error);
                } else toggleTimer();
            }
        });

        findViewById(R.id.buttonSleepNotYet).setOnClickListener(view -> {
            if (expireSleepQuestion()) return;
            sleepHandler.removeCallbacks(sleepTimeout);
            sleepElapsedMillis += totalMillis;
            awaitingConfirmation = false;
            view.setVisibility(View.GONE);
            remainingMillis = totalMillis;
            updateScreen();
            startTimer();
            playLullaby();
        });

        findViewById(R.id.buttonBackHome).setOnClickListener(view -> finish());
    }

    // CountDownTimer e nativo do Android e consome pouco para este fluxo simples.
    private void startTimer() {
        isPaused = false;
        pauseButton.setText(R.string.action_pause);
        feedbackText.setText(R.string.timer_feedback_start);

        deadline = SystemClock.elapsedRealtime() + remainingMillis;
        askToNotify();
        countDownTimer = new CountDownTimer(remainingMillis, 1000) {
            @Override
            public void onTick(long millisUntilFinished) {
                remainingMillis = millisUntilFinished;
                updateScreen();
            }

            @Override
            public void onFinish() {
                remainingMillis = 0;
                updateScreen();
                finishActivityTimer();
            }
        }.start();
    }

    // Sem a permissão, o fim do timer com a tela apagada vira só um bipe. Pede uma vez.
    private void askToNotify() {
        if (sleepActivity || android.os.Build.VERSION.SDK_INT < 33
                || checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                        == android.content.pm.PackageManager.PERMISSION_GRANTED) return;
        android.content.SharedPreferences prefs = getSharedPreferences("settings", MODE_PRIVATE);
        if (prefs.getBoolean("asked_notifications", false)) return;
        prefs.edit().putBoolean("asked_notifications", true).apply();
        requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 2);
    }

    private void toggleTimer() {
        if (remainingMillis <= 0) {
            return;
        }

        if (isPaused) {
            startTimer();
            if (sleepActivity) playLullaby();
        } else {
            remainingMillis = Math.max(0L, deadline - SystemClock.elapsedRealtime());
            stopTimer();
            if (remainingMillis == 0) { updateScreen(); finishActivityTimer(); return; }
            isPaused = true;
            if (sleepActivity) stopLullaby();
            pauseButton.setText(R.string.action_resume);
            feedbackText.setText(R.string.feedback_pause);
        }
    }

    private void stopTimer() {
        if (countDownTimer != null) {
            countDownTimer.cancel();
            countDownTimer = null;
        }
    }

    private void updateScreen() {
        int seconds = (int) ((remainingMillis + 999L) / 1000L);
        int minutes = seconds / 60;
        int secondsOnly = seconds % 60;

        timeText.setText(String.format(java.util.Locale.ROOT, "%02d:%02d", minutes, secondsOnly));

        int progress = 100;
        if (totalMillis > 0) {
            long elapsedMillis = totalMillis - remainingMillis;
            progress = (int) ((elapsedMillis * 100) / totalMillis);
        }
        progressBar.setProgress(progress);
    }

    // Brincadeira livre recebe feedback leve, sem cobranca nem competicao.
    private void finishActivityTimer() {
        if (completed) return;
        stopTimer();
        if (isFreePlay) {
            completed = true;
            showCompletion();
        } else {
            awaitingConfirmation = true;
            // A delayed callback or recreated screen must use the original end of the interval.
            if (sleepActivity) sleepAnswerDeadline = deadline + SLEEP_ANSWER_TIMEOUT_MS;
            showConfirmation();
            if (sleepActivity) scheduleSleepTimeout();
        }
        // Fora da tela quem avisa é o TimerEndReceiver.
        if (!sleepActivity && !away) TimerEndReceiver.beep();
    }

    private void showConfirmation() {
        pauseButton.setText(sleepActivity ? R.string.sleep_yes : R.string.confirm_done);
        pauseButton.setEnabled(true);
        feedbackText.setText(sleepActivity ? R.string.sleep_question : R.string.await_done);
        if (sleepActivity) findViewById(R.id.buttonSleepNotYet).setVisibility(View.VISIBLE);
    }

    private void showSleepResult() {
        progressBar.setVisibility(View.INVISIBLE);
        findViewById(R.id.buttonSleepNotYet).setVisibility(View.GONE);
        pauseButton.setVisibility(View.GONE);
        long seconds = (sleepElapsedMillis + totalMillis) / 1000;
        timeText.setText(String.format(java.util.Locale.ROOT, "%02d:%02d:%02d",
                seconds / 3600, seconds / 60 % 60, seconds % 60));
        activityNameText.setText(R.string.sleep_elapsed);
        showCompletion();
    }

    private void scheduleSleepTimeout() {
        sleepHandler.removeCallbacks(sleepTimeout);
        if (!expireSleepQuestion()) {
            sleepHandler.postDelayed(sleepTimeout, sleepAnswerDeadline - SystemClock.elapsedRealtime());
        }
    }

    private boolean expireSleepQuestion() {
        if (!sleepActivity || !awaitingConfirmation
                || SystemClock.elapsedRealtime() < sleepAnswerDeadline) return false;
        awaitingConfirmation = false;
        stopLullaby();
        finish();
        return true;
    }

    // Para sozinha no fim do prazo da pergunta, mesmo que ninguém ligue a tela.
    private void playLullaby() {
        LullabyService.play(this, sessionId,
                awaitingConfirmation ? sleepAnswerDeadline : deadline + SLEEP_ANSWER_TIMEOUT_MS);
    }

    private void stopLullaby() { LullabyService.stop(this, sessionId); }

    private void showCompletion() {
        pauseButton.setEnabled(false);
        pauseButton.setVisibility(View.GONE); // o fundo branco não mostra o estado desativado
        feedbackText.setText(isFreePlay ? getString(R.string.feedback_free_play) :
                getString(R.string.feedback_done) + "\n" + getString(R.string.reward_line));
    }

    // Uma estrela por conclusao e suficiente para reforco positivo no MVP.
    private boolean validAlarm(LinkStore store, String alarmId) {
        return store.generation().equals(getIntent().getStringExtra(AlarmReceiver.LINK))
                && store.current(alarmId, getIntent().getLongExtra(AlarmReceiver.VERSION,-1),
                        getIntent().getStringExtra(AlarmReceiver.DAY));
    }

    private void saveRewardStar() {
        if (rewardSaved) {
            return;
        }

        rewardSaved = new ProgressStore(this).complete(sessionId, getIntent().getStringExtra(MainActivity.EXTRA_ACTIVITY_NAME));
        synchronized (LinkStore.class) {
            LinkStore store = new LinkStore(this);
            String id = getIntent().getStringExtra(AlarmReceiver.EXTRA_ALARM);
            if (rewardSaved && store.generation().equals(getIntent().getStringExtra(AlarmReceiver.LINK))) {
                // Uma tarefa alterada ou da noite anterior continua como atividade avulsa.
                LinkStore.taskDone(this, getIntent().getStringExtra(MainActivity.EXTRA_ACTIVITY_NAME),
                        id != null && validAlarm(store, id) ? id : null);
            }
        }
    }
}
