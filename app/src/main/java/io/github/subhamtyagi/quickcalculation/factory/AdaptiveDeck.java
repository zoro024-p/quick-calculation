package io.github.subhamtyagi.quickcalculation.factory;

import android.content.Context;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import io.github.subhamtyagi.quickcalculation.utils.Utils;

public class AdaptiveDeck {

    private static final int MAX_ENUMERATED_PAIRS = 2000;
    private static final int MAX_REQUEUES_PER_PAIR = 3;
    private static final int DUPLICATE_WINDOW = 8;
    private static final int RECENT_HISTORY_LIMIT = 12;
    private static final float WEAK_POOL_THRESHOLD = 1.0f;

    private final WeaknessStore store;
    private final String operation;
    private final int lo1, hi1, lo2, hi2;
    private final boolean isPairMode;
    private final boolean isEnumerated;
    private final Random random = new Random();

    private final LinkedList<Pair> queue = new LinkedList<>();
    private final Map<String, Integer> requeueCounts = new HashMap<>();
    private final Deque<String> recentKeys = new ArrayDeque<>();
    private Pair lastServedPair = null;

    public AdaptiveDeck(Context context, String operation, int min1, int max1, int min2, int max2) {
        this.store = new WeaknessStore(context);
        this.operation = operation;
        this.lo1 = Math.min(min1, max1);
        this.hi1 = Math.max(min1, max1);
        this.lo2 = Math.min(min2, max2);
        this.hi2 = Math.max(min2, max2);

        this.isPairMode = Utils.MULTIPLICATION.equals(operation)
                || Utils.SUM.equals(operation)
                || Utils.SUBSTRACT.equals(operation)
                || Utils.DIVISION.equals(operation);

        long span1 = (long) hi1 - lo1 + 1;
        long span2 = (long) hi2 - lo2 + 1;
        long rawCount = span1 * span2;
        if ((Utils.MULTIPLICATION.equals(operation) || Utils.SUM.equals(operation))
                && lo1 == lo2 && hi1 == hi2) {
            rawCount = span1 * (span1 + 1) / 2;
        }
        this.isEnumerated = isPairMode && rawCount > 0 && rawCount <= MAX_ENUMERATED_PAIRS;

        resetSession();
    }

    public void resetSession() {
        queue.clear();
        requeueCounts.clear();
        recentKeys.clear();
        lastServedPair = null;
        if (isEnumerated) {
            rebuildEnumeratedDeck();
        }
    }

    public Question nextQuestion() {
        if (!isPairMode) {
            lastServedPair = null;
            return generateNonPairQuestion();
        }

        Pair pair;
        if (isEnumerated) {
            if (queue.isEmpty()) {
                rebuildEnumeratedDeck();
                if (queue.size() > 1 && lastServedPair != null
                        && queue.peekFirst().key.equals(lastServedPair.key)) {
                    queue.addLast(queue.pollFirst());
                }
            }
            pair = queue.isEmpty() ? rollRandomPair() : queue.pollFirst();
        } else {
            if (!queue.isEmpty()) {
                pair = queue.pollFirst();
            } else {
                pair = drawLargeRangePair();
            }
        }

        lastServedPair = pair;
        rememberKey(pair.key);
        return buildQuestion(pair);
    }

    public void recordResult(Question question, boolean isCorrect, boolean isSkipped, long elapsedMs) {
        if (!isPairMode || lastServedPair == null) {
            return;
        }

        String factKey = question != null ? question.getFactKey() : lastServedPair.key;
        int outcome = store.recordResult(
                operation, lo1, hi1, lo2, hi2,
                factKey, isCorrect, isSkipped, elapsedMs
        );

        if (outcome == WeaknessStore.OUTCOME_FAST_CORRECT) {
            return;
        }

        Pair target = lastServedPair;
        int count = requeueCounts.containsKey(target.key) ? requeueCounts.get(target.key) : 0;
        if (count >= MAX_REQUEUES_PER_PAIR) {
            return;
        }

        if (isAlreadyQueuedSoon(target.key, DUPLICATE_WINDOW)) {
            return;
        }

        requeueCounts.put(target.key, count + 1);
        int offset = (outcome == WeaknessStore.OUTCOME_WRONG_OR_SKIP)
                ? 3 + random.nextInt(2)
                : 6 + random.nextInt(2);
        int insertIndex = Math.min(offset, queue.size());
        queue.add(insertIndex, target);
    }

    private void rebuildEnumeratedDeck() {
        List<Pair> allPairs = new ArrayList<>();
        boolean commutative = Utils.MULTIPLICATION.equals(operation) || Utils.SUM.equals(operation);
        Set<String> seen = new HashSet<>();

        for (int a = lo1; a <= hi1; a++) {
            for (int b = lo2; b <= hi2; b++) {
                if (Utils.DIVISION.equals(operation) && b == 0) {
                    continue;
                }
                String key = WeaknessStore.canonicalFactKey(operation, a, b);
                if (commutative && !seen.add(key)) {
                    continue;
                }
                allPairs.add(new Pair(a, b, key));
            }
        }

        if (allPairs.isEmpty()) {
            allPairs.add(new Pair(1, 1, WeaknessStore.canonicalFactKey(operation, 1, 1)));
        }

        List<ScoredPair> weakPool = new ArrayList<>();
        List<Pair> normalPool = new ArrayList<>();

        for (Pair p : allPairs) {
            float score = store.getScore(p.key);
            if (score >= WEAK_POOL_THRESHOLD) {
                float jitter = (random.nextFloat() - 0.5f) * 1.2f;
                weakPool.add(new ScoredPair(p, score + jitter));
            } else {
                normalPool.add(p);
            }
        }

        Collections.sort(weakPool, new Comparator<ScoredPair>() {
            @Override
            public int compare(ScoredPair o1, ScoredPair o2) {
                return Float.compare(o2.sortScore, o1.sortScore);
            }
        });
        Collections.shuffle(normalPool, random);

        queue.clear();
        int wi = 0;
        int ni = 0;
        while (wi < weakPool.size() || ni < normalPool.size()) {
            for (int k = 0; k < 3 && wi < weakPool.size(); k++) {
                queue.add(weakPool.get(wi++).pair);
            }
            for (int k = 0; k < 2 && ni < normalPool.size(); k++) {
                queue.add(normalPool.get(ni++));
            }
        }
    }

    private Pair drawLargeRangePair() {
        List<int[]> weakCandidates = store.getWeakPairsInRange(operation, lo1, hi1, lo2, hi2, WEAK_POOL_THRESHOLD);
        if (!weakCandidates.isEmpty() && random.nextFloat() < 0.40f) {
            Collections.shuffle(weakCandidates, random);
            for (int[] pair : weakCandidates) {
                String key = WeaknessStore.canonicalFactKey(operation, pair[0], pair[1]);
                if (!recentKeys.contains(key)) {
                    return new Pair(pair[0], pair[1], key);
                }
            }
        }

        for (int attempt = 0; attempt < 30; attempt++) {
            Pair candidate = rollRandomPair();
            if (!recentKeys.contains(candidate.key)) {
                return candidate;
            }
        }
        return rollRandomPair();
    }

    private Pair rollRandomPair() {
        int a = randomInRange(lo1, hi1);
        int b = randomInRange(lo2, hi2);
        if (Utils.DIVISION.equals(operation)) {
            if (lo2 == 0 && hi2 == 0) {
                b = 1;
            } else {
                for (int i = 0; i < 30 && b == 0; i++) {
                    b = randomInRange(lo2, hi2);
                }
                if (b == 0) b = (hi2 != 0) ? hi2 : lo2;
            }
        }
        return new Pair(a, b, WeaknessStore.canonicalFactKey(operation, a, b));
    }

    private Question buildQuestion(Pair pair) {
        int a = pair.a;
        int b = pair.b;
        boolean flip = (Utils.MULTIPLICATION.equals(operation) || Utils.SUM.equals(operation))
                && a != b && random.nextBoolean();
        int left = flip ? b : a;
        int right = flip ? a : b;

        switch (operation) {
            case Utils.SUM:
                return new Question(left + " + " + right, left + right, lo1 >= 0 && lo2 >= 0, pair.key);
            case Utils.SUBSTRACT:
                return new Question(a + " - " + b, a - b, false, pair.key);
            case Utils.MULTIPLICATION:
                return new Question(left + " x " + right, left * right, lo1 >= 0 && lo2 >= 0, pair.key);
            case Utils.DIVISION: {
                int divisor = (b == 0) ? 1 : b;
                int dividend = a * divisor;
                return new Question(dividend + "÷" + divisor, a, lo1 >= 0 && lo2 >= 0, pair.key);
            }
            default:
                return generateNonPairQuestion();
        }
    }

    private Question generateNonPairQuestion() {
        switch (operation) {
            case Utils.SUM_SERIES:
                return GenerateQuestion.sumSeries(lo1, hi1);
            case Utils.SIMPLIFICATION:
                return GenerateQuestion.simplification(lo1, hi1);
            case Utils.SIMPLIFICATION_ADVANCE:
                return GenerateQuestion.simplificationAdvance(lo1, hi1, lo2, hi2);
            default:
                return GenerateQuestion.mix(lo1, hi1, lo2, hi2);
        }
    }

    private boolean isAlreadyQueuedSoon(String key, int window) {
        int idx = 0;
        for (Pair p : queue) {
            if (idx >= window) break;
            if (p.key.equals(key)) return true;
            idx++;
        }
        return false;
    }

    private void rememberKey(String key) {
        recentKeys.addLast(key);
        while (recentKeys.size() > RECENT_HISTORY_LIMIT) {
            recentKeys.removeFirst();
        }
    }

    private int randomInRange(int min, int max) {
        return random.nextInt(max - min + 1) + min;
    }

    private static class Pair {
        final int a;
        final int b;
        final String key;

        Pair(int a, int b, String key) {
            this.a = a;
            this.b = b;
            this.key = key;
        }
    }

    private static class ScoredPair {
        final Pair pair;
        final float sortScore;

        ScoredPair(Pair pair, float sortScore) {
            this.pair = pair;
            this.sortScore = sortScore;
        }
    }
}
