package br.com.timerinfantil.activities;

import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import br.com.timerinfantil.rewards.ProgressStore;
import android.view.View;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;

import br.com.timerinfantil.R;

public class TimerActivity extends LocalizedActivity {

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

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_timer);

        bindViews();
        readActivityData();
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
        if (savedInstanceState != null) {
            isPaused = savedInstanceState.getBoolean("paused");
            completed = savedInstanceState.getBoolean("completed");
            awaitingConfirmation = savedInstanceState.getBoolean("awaiting");
            rewardSaved = savedInstanceState.getBoolean("rewardSaved");
            remainingMillis = savedInstanceState.getLong("remaining", totalMillis);
            if (!isPaused && !completed && !awaitingConfirmation) remainingMillis = Math.max(0L, Math.min(totalMillis,
                savedInstanceState.getLong("deadline") - SystemClock.elapsedRealtime()));
        }
        updateScreen();
        if (completed) showCompletion();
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
        out.putString("session", sessionId);
        out.putBoolean("paused", isPaused);
        out.putBoolean("completed", completed);
        out.putBoolean("awaiting", awaitingConfirmation);
        out.putBoolean("rewardSaved", rewardSaved);
        out.putLong("remaining", remainingMillis);
        out.putLong("deadline", deadline);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        stopTimer();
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
        activityNameText.setText(labelId == 0 ? activityName : getString(labelId));
        progressBar.setMax(100);
    }

    private void setupButtons() {
        pauseButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                if (awaitingConfirmation) {
                    saveRewardStar();
                    if (rewardSaved) {
                        awaitingConfirmation = false;
                        completed = true;
                        showCompletion();
                    } else feedbackText.setText(R.string.reward_error);
                } else toggleTimer();
            }
        });

        findViewById(R.id.buttonBackHome).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                finish();
            }
        });
    }

    // CountDownTimer e nativo do Android e consome pouco para este fluxo simples.
    private void startTimer() {
        isPaused = false;
        pauseButton.setText(R.string.action_pause);
        feedbackText.setText(R.string.timer_feedback_start);

        deadline = SystemClock.elapsedRealtime() + remainingMillis;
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

    private void toggleTimer() {
        if (remainingMillis <= 0) {
            return;
        }

        if (isPaused) {
            startTimer();
        } else {
            remainingMillis = Math.max(0L, deadline - SystemClock.elapsedRealtime());
            stopTimer();
            if (remainingMillis == 0) { updateScreen(); finishActivityTimer(); return; }
            isPaused = true;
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

        timeText.setText(String.format("%02d:%02d", minutes, secondsOnly));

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
            showConfirmation();
        }
        playSoftAlarm();
    }

    private void showConfirmation() {
        pauseButton.setText(R.string.confirm_done);
        pauseButton.setEnabled(true);
        feedbackText.setText(R.string.await_done);
    }

    private void showCompletion() {
        pauseButton.setEnabled(false);
        feedbackText.setText(isFreePlay ? getString(R.string.feedback_free_play) :
                getString(R.string.feedback_done) + "\n+1 ⭐  +10 XP");
    }

    // Volume baixo sinaliza o fim do timer sem assustar a crianca.
    private void playSoftAlarm() {
        final ToneGenerator toneGenerator = new ToneGenerator(AudioManager.STREAM_MUSIC, 45);
        toneGenerator.startTone(ToneGenerator.TONE_PROP_BEEP2, 500);

        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override
            public void run() {
                toneGenerator.release();
            }
        }, 700);
    }

    // Uma estrela por conclusao e suficiente para reforco positivo no MVP.
    private void saveRewardStar() {
        if (rewardSaved) {
            return;
        }

        rewardSaved = new ProgressStore(this).complete(sessionId, getIntent().getStringExtra(MainActivity.EXTRA_ACTIVITY_NAME));
    }
}
