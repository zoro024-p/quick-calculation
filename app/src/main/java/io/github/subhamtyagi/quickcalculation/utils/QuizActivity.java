package io.github.subhamtyagi.quickcalculation;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.gridlayout.widget.GridLayout;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.color.DynamicColors;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Locale;

import io.github.subhamtyagi.quickcalculation.factory.AdaptiveDeck;
import io.github.subhamtyagi.quickcalculation.factory.Question;
import io.github.subhamtyagi.quickcalculation.utils.SpUtil;
import io.github.subhamtyagi.quickcalculation.utils.Utils;

public class QuizActivity extends AppCompatActivity {

    private static final int DEFAULT_TIMER_SECONDS = 60;
    private static final int[] OPTION_BUTTON_IDS = {R.id.button0, R.id.button1, R.id.button2, R.id.button3};

    private View reportCard;
    private GridLayout optionsGrid;
    private EditText answerInput;
    private final Button[] optionButtons = new Button[OPTION_BUTTON_IDS.length];
    private TextView scoreText, timerText, questionText, resultText;
    private TextView totalAttemptText, totalCorrectText;
    private QuestionReviewAdapter adapter;

    private Vibrator vibrator; // null when vibration is turned off in settings
    private CountDownTimer countDownTimer;

    private AdaptiveDeck deck;
    private Question question;
    private final ArrayList<QuestionResult> results = new ArrayList<>();

    private int timerSeconds;
    private boolean keyboardMode;
    private boolean quizEnded;
    private int correctCount;
    private int totalCount;

    private long questionStartMs;
    private long pausedAtMs;
    private long accumulatedPauseMs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        DynamicColors.applyToActivityIfAvailable(this);
        setContentView(R.layout.activity_quiz);
        SystemBarInsets.apply(this, findViewById(R.id.quiz));
        SpUtil.getInstance().init(this);

        optionsGrid = findViewById(R.id.options);
        answerInput = findViewById(R.id.et_answer_input);
        reportCard = findViewById(R.id.results);
        resultText = findViewById(R.id.resultText);
        questionText = findViewById(R.id.question);
        timerText = findViewById(R.id.timer);
        scoreText = findViewById(R.id.score);
        totalAttemptText = findViewById(R.id.tv_total_attempt_result);
        totalCorrectText = findViewById(R.id.tv_total_correct_result);

        for (int i = 0; i < OPTION_BUTTON_IDS.length; i++) {
            optionButtons[i] = findViewById(OPTION_BUTTON_IDS[i]);
            optionButtons[i].setOnClickListener(this::checkForAnswer);
        }

        RecyclerView recycler = findViewById(R.id.rv_results);
        recycler.setLayoutManager(new LinearLayoutManager(this));
        adapter = new QuestionReviewAdapter();
        recycler.setAdapter(adapter);

        if (SpUtil.getInstance().getBoolean(getString(R.string.pf_vibration_switch), true)) {
            vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
        }

        Intent intent = getIntent();
        String operation = intent.getStringExtra(Utils.OPERATIONS);
        if (operation == null) {
            operation = Utils.MIX;
        }
        timerSeconds = parseTimer(intent.getStringExtra(Utils.TIME));
        keyboardMode = intent.getBooleanExtra(LaunchActivity.EXTRA_KEYBOARD_MODE, false);

        deck = new AdaptiveDeck(
                this,
                operation,
                intent.getIntExtra(Utils.LOWER_1, 11),
                intent.getIntExtra(Utils.UPPER_1, 99),
                intent.getIntExtra(Utils.LOWER_2, 11),
                intent.getIntExtra(Utils.UPPER_2, 99)
        );

        optionsGrid.setVisibility(keyboardMode ? View.GONE : View.VISIBLE);
        answerInput.setVisibility(keyboardMode ? View.VISIBLE : View.GONE);

        answerInput.setOnEditorActionListener((v, actionId, event) -> {
            boolean submit = actionId == EditorInfo.IME_ACTION_DONE
                    || actionId == EditorInfo.IME_ACTION_NEXT
                    || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                    && event.getAction() == KeyEvent.ACTION_DOWN);
            if (!submit) {
                return false;
            }
            if (!quizEnded) {
                submitTypedAnswer();
            }
            return true;
        });

        findViewById(R.id.btn_skip).setOnClickListener(view -> skipQuestion());
        findViewById(R.id.btn_submit).setOnClickListener(view -> endQuiz());
        findViewById(R.id.btn_play_again).setOnClickListener(view -> play());

        if (Utils.SIMPLIFICATION.equals(operation) || Utils.SIMPLIFICATION_ADVANCE.equals(operation)
                || Utils.MIX.equals(operation) || Utils.SUM_SERIES.equals(operation)) {
            questionText.setTextSize(22);
        }

        play();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (!quizEnded && questionStartMs > 0L && pausedAtMs == 0L) {
            pausedAtMs = SystemClock.elapsedRealtime();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (pausedAtMs > 0L) {
            accumulatedPauseMs += SystemClock.elapsedRealtime() - pausedAtMs;
            pausedAtMs = 0L;
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (countDownTimer != null) {
            countDownTimer.cancel();
        }
    }

    private static int parseTimer(String raw) {
        if (raw == null) {
            return DEFAULT_TIMER_SECONDS;
        }
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException e) {
            return DEFAULT_TIMER_SECONDS;
        }
    }

    /** Time spent on the current question, excluding time the activity was paused. */
    private long getElapsedQuestionMs() {
        long now = SystemClock.elapsedRealtime();
        long activePause = (pausedAtMs > 0L) ? (now - pausedAtMs) : 0L;
        return Math.max(0L, now - questionStartMs - accumulatedPauseMs - activePause);
    }

    private void play() {
        reportCard.animate().cancel();
        reportCard.setVisibility(View.GONE);
        resultText.setText("");
        scoreText.setText("0/0");
        correctCount = 0;
        totalCount = 0;
        quizEnded = false;
        results.clear();
        adapter.submitList(Collections.emptyList());

        deck.resetSession();

        if (keyboardMode) {
            answerInput.setText("");
            showSoftKeyboard(answerInput);
        }

        showNewQuestion();
        startTimer();
    }

    private void showNewQuestion() {
        question = deck.nextQuestion();
        questionStartMs = SystemClock.elapsedRealtime();
        pausedAtMs = 0L;
        accumulatedPauseMs = 0L;

        questionText.setText(question.getQuestion());

        if (!keyboardMode) {
            optionButtons[0].setText(question.getOption1());
            optionButtons[1].setText(question.getOption2());
            optionButtons[2].setText(question.getOption3());
            optionButtons[3].setText(question.getOption4());
        }
    }

    private void startTimer() {
        if (countDownTimer != null) {
            countDownTimer.cancel();
            countDownTimer = null;
        }

        if (timerSeconds <= 0) {
            timerText.setText("∞");
            return;
        }

        countDownTimer = new CountDownTimer(timerSeconds * 1000L + 100L, 1000L) {
            @Override
            public void onTick(long millisLeft) {
                timerText.setText((millisLeft / 1000) + "s");
            }

            @Override
            public void onFinish() {
                endQuiz();
            }
        }.start();
    }

    private void endQuiz() {
        if (quizEnded || isFinishing() || isDestroyed()) {
            return;
        }
        quizEnded = true;

        if (countDownTimer != null) {
            countDownTimer.cancel();
        }
        if (keyboardMode) {
            hideSoftKeyboard();
        }

        resultText.setText(getString(R.string.done));
        totalAttemptText.setText(String.valueOf(totalCount));
        totalCorrectText.setText(String.valueOf(correctCount));
        adapter.submitList(new ArrayList<>(results));

        reportCard.setAlpha(0f);
        reportCard.setVisibility(View.VISIBLE);
        reportCard.animate().alpha(1f).setDuration(500);
    }

    private void checkForAnswer(View view) {
        processAnswer(Integer.parseInt(((Button) view).getText().toString()));
    }

    private void submitTypedAnswer() {
        String input = answerInput.getText().toString().trim();
        if (input.isEmpty() || input.equals("-")) {
            return;
        }
        try {
            processAnswer(Integer.parseInt(input));
        } catch (NumberFormatException e) {
            Toast.makeText(this, "Invalid number!", Toast.LENGTH_SHORT).show();
        }
        answerInput.setText("");
    }

    private void processAnswer(int givenAnswer) {
        if (quizEnded) {
            return;
        }

        boolean isCorrect = givenAnswer == question.getCorrectAnswer();
        if (isCorrect) {
            correctCount++;
            resultText.setText(R.string.correct);
            resultText.setTextColor(ContextCompat.getColor(this, R.color.materialGreen));
        } else {
            resultText.setText(R.string.wrong);
            resultText.setTextColor(ContextCompat.getColor(this, R.color.materialRed));
            vibrateOnWrong();
        }
        advance(String.valueOf(givenAnswer), isCorrect, false);
    }

    private void skipQuestion() {
        if (quizEnded) {
            return;
        }
        resultText.setText(getString(R.string.skip).toUpperCase(Locale.getDefault()));
        resultText.setTextColor(Color.GRAY);
        advance(getString(R.string.skip), false, true);
    }

    /** Records the finished question, updates the score and shows the next question. */
    @SuppressLint("SetTextI18n")
    private void advance(String shownAnswer, boolean isCorrect, boolean isSkipped) {
        long elapsedMs = getElapsedQuestionMs();
        deck.recordResult(question, isCorrect, isSkipped, elapsedMs);
        results.add(new QuestionResult(
                question.getQuestion(), shownAnswer, String.valueOf(question.getCorrectAnswer())));

        totalCount++;
        scoreText.setText(correctCount + "/" + totalCount);
        showNewQuestion();

        if (keyboardMode) {
            answerInput.setText("");
            answerInput.requestFocus();
        }
    }

    private void vibrateOnWrong() {
        if (vibrator == null || !vibrator.hasVibrator()) {
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(100, VibrationEffect.DEFAULT_AMPLITUDE));
        } else {
            vibrator.vibrate(100);
        }
    }

    private void showSoftKeyboard(View view) {
        view.post(() -> {
            if (view.requestFocus()) {
                InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) {
                    imm.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT);
                }
            }
        });
    }

    private void hideSoftKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(answerInput.getWindowToken(), 0);
        }
    }
}
