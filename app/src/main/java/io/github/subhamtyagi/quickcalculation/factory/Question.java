package io.github.subhamtyagi.quickcalculation.factory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;

public class Question {
    private static final Random RANDOM = new Random();

    private final ArrayList<Integer> options = new ArrayList<>(4);
    private final String question;
    private final int correctAnswer;
    private final String factKey;

    Question(String question, int correctAnswer, Boolean ignoreNegative) {
        this(question, correctAnswer, ignoreNegative, null);
    }

    Question(String question, int correctAnswer, Boolean ignoreNegative, String factKey) {
        this.question = question;
        this.correctAnswer = correctAnswer;
        this.factKey = factKey;

        boolean noNegatives = Boolean.TRUE.equals(ignoreNegative) && correctAnswer >= 0;
        int minAllowed = noNegatives ? 0 : Integer.MIN_VALUE / 2;

        Set<Integer> used = new HashSet<>();
        used.add(correctAnswer);
        options.add(correctAnswer);

        int maxBelow = noNegatives ? Math.min(3, correctAnswer) : 3;
        int belowCount = RANDOM.nextInt(maxBelow + 1);
        int aboveCount = 3 - belowCount;

        int maxSpread = Math.max(8, Math.min(60, Math.abs(correctAnswer) / 8 + 10));

        if (Math.abs(correctAnswer) > 40) {
            int step = (RANDOM.nextInt(3) + 1) * 10;
            boolean tryBelow = belowCount > 0 && (aboveCount == 0 || RANDOM.nextBoolean());
            int trap = tryBelow ? correctAnswer - step : correctAnswer + step;
            if (trap >= minAllowed && used.add(trap)) {
                options.add(trap);
                if (tryBelow) {
                    belowCount--;
                } else {
                    aboveCount--;
                }
            }
        }

        fillDirection(used, belowCount, -1, minAllowed, maxSpread);
        fillDirection(used, aboveCount, 1, minAllowed, maxSpread);

        int fallbackStep = 1;
        while (options.size() < 4) {
            int up = correctAnswer + fallbackStep;
            if (used.add(up)) {
                options.add(up);
                if (options.size() == 4) break;
            }
            int down = correctAnswer - fallbackStep;
            if (down >= minAllowed && used.add(down)) {
                options.add(down);
            }
            fallbackStep++;
        }

        Collections.shuffle(options, RANDOM);
    }

    private void fillDirection(Set<Integer> used, int needed, int dir, int minAllowed, int maxSpread) {
        int added = 0;
        for (int attempt = 0; attempt < 60 && added < needed; attempt++) {
            int offset = RANDOM.nextInt(maxSpread) + 1;
            int candidate = correctAnswer + dir * offset;
            if (candidate < minAllowed) continue;
            if (used.add(candidate)) {
                options.add(candidate);
                added++;
            }
        }
    }

    public String getQuestion() {
        return question;
    }

    public String getOption1() {
        return options.get(0).toString();
    }

    public String getOption2() {
        return options.get(1).toString();
    }

    public String getOption3() {
        return options.get(2).toString();
    }

    public String getOption4() {
        return options.get(3).toString();
    }

    public int getCorrectAnswer() {
        return correctAnswer;
    }

    public String getFactKey() {
        return factKey;
    }
}
