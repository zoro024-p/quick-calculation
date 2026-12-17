package io.github.subhamtyagi.quickcalculation.factory;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import io.github.subhamtyagi.quickcalculation.utils.Utils;

public class WeaknessStore {

    public static final int OUTCOME_FAST_CORRECT = 0;
    public static final int OUTCOME_SLOW_CORRECT = 1;
    public static final int OUTCOME_WRONG_OR_SKIP = 2;

    private static final String PREFS_NAME = "qc_adaptive_weakness";
    private static final String PREFIX_WEAK = "w:";
    private static final String PREFIX_BASE = "b:";

    private static final float MAX_SCORE = 10.0f;
    private static final float WRONG_PENALTY = 3.0f;
    private static final float SLOW_PENALTY = 1.5f;
    private static final float FAST_DECAY = 0.65f;
    private static final float PRUNE_THRESHOLD = 0.2f;
    private static final float SLOW_MULTIPLIER = 1.35f;
    private static final long MIN_SLOW_THRESHOLD_MS = 1200L;

    private final SharedPreferences prefs;

    public WeaknessStore(Context context) {
        this.prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static void clearAll(Context context) {
        context.getApplicationContext()
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .clear()
                .apply();
    }

    public static String canonicalFactKey(String op, int a, int b) {
        if (Utils.MULTIPLICATION.equals(op) || Utils.SUM.equals(op)) {
            int lo = Math.min(a, b);
            int hi = Math.max(a, b);
            return op + ":" + lo + ":" + hi;
        }
        return op + ":" + a + ":" + b;
    }

    public static String baselineKey(String op, int min1, int max1, int min2, int max2) {
        int lo1 = Math.min(min1, max1);
        int hi1 = Math.max(min1, max1);
        int lo2 = Math.min(min2, max2);
        int hi2 = Math.max(min2, max2);

        if (Utils.MULTIPLICATION.equals(op) || Utils.SUM.equals(op)) {
            if (lo2 < lo1 || (lo2 == lo1 && hi2 < hi1)) {
                int tmpLo = lo1;
                int tmpHi = hi1;
                lo1 = lo2;
                hi1 = hi2;
                lo2 = tmpLo;
                hi2 = tmpHi;
            }
        }
        return PREFIX_BASE + op + ":" + lo1 + "-" + hi1 + ":" + lo2 + "-" + hi2;
    }

    public static float defaultBaselineMs(String op, int min1, int max1, int min2, int max2) {
        double mid1 = Math.max(2.0, (Math.abs((double) min1) + Math.abs((double) max1)) / 2.0);
        double mid2 = Math.max(2.0, (Math.abs((double) min2) + Math.abs((double) max2)) / 2.0);
        double log1 = Math.log10(mid1);
        double log2 = Math.log10(mid2);

        double base;
        if (Utils.MULTIPLICATION.equals(op) || Utils.DIVISION.equals(op)) {
            base = 900.0 + 1100.0 * log1 * log2;
        } else if (Utils.SUM.equals(op) || Utils.SUBSTRACT.equals(op)) {
            base = 900.0 + 600.0 * (log1 + log2);
        } else {
            base = 1.5 * (900.0 + 600.0 * (log1 + log2));
        }
        return (float) Math.max(1200.0, base);
    }

    public float getBaselineMs(String op, int min1, int max1, int min2, int max2) {
        return prefs.getFloat(
                baselineKey(op, min1, max1, min2, max2),
                defaultBaselineMs(op, min1, max1, min2, max2));
    }

    public float getScore(String factKey) {
        if (factKey == null) return 0f;
        return prefs.getFloat(PREFIX_WEAK + factKey, 0f);
    }

    public int recordResult(
            String op,
            int min1, int max1,
            int min2, int max2,
            String factKey,
            boolean isCorrect,
            boolean isSkipped,
            long elapsedMs
    ) {
        String baseKey = baselineKey(op, min1, max1, min2, max2);
        float baseline = prefs.getFloat(baseKey, defaultBaselineMs(op, min1, max1, min2, max2));
        long slowThreshold = Math.max(MIN_SLOW_THRESHOLD_MS, Math.round(SLOW_MULTIPLIER * baseline));

        int outcome;
        if (!isCorrect || isSkipped) {
            outcome = OUTCOME_WRONG_OR_SKIP;
        } else if (elapsedMs > slowThreshold) {
            outcome = OUTCOME_SLOW_CORRECT;
        } else {
            outcome = OUTCOME_FAST_CORRECT;
        }

        SharedPreferences.Editor editor = prefs.edit();

        if (isCorrect && !isSkipped && elapsedMs > 0) {
            float clamped = Math.max(0.5f * baseline, Math.min(2.0f * baseline, (float) elapsedMs));
            float updatedBaseline = 0.90f * baseline + 0.10f * clamped;
            editor.putFloat(baseKey, updatedBaseline);
        }

        if (factKey != null) {
            String prefKey = PREFIX_WEAK + factKey;
            float current = prefs.getFloat(prefKey, 0f);
            float updated;
            if (outcome == OUTCOME_WRONG_OR_SKIP) {
                updated = Math.min(MAX_SCORE, current + WRONG_PENALTY);
            } else if (outcome == OUTCOME_SLOW_CORRECT) {
                updated = Math.min(MAX_SCORE, current + SLOW_PENALTY);
            } else {
                updated = current * FAST_DECAY;
            }

            if (updated < PRUNE_THRESHOLD) {
                editor.remove(prefKey);
            } else {
                editor.putFloat(prefKey, updated);
            }
        }

        editor.apply();
        return outcome;
    }

    public List<int[]> getWeakPairsInRange(String op, int lo1, int hi1, int lo2, int hi2, float minScore) {
        List<int[]> matches = new ArrayList<>();
        String prefix = PREFIX_WEAK + op + ":";
        boolean commutative = Utils.MULTIPLICATION.equals(op) || Utils.SUM.equals(op);

        Map<String, ?> all = prefs.getAll();
        for (Map.Entry<String, ?> entry : all.entrySet()) {
            String k = entry.getKey();
            if (!k.startsWith(prefix)) continue;
            Object val = entry.getValue();
            if (!(val instanceof Float) || (Float) val < minScore) continue;

            String rest = k.substring(prefix.length());
            int sep = rest.indexOf(':', 1); // start at 1: the first number may be negative
            if (sep < 0 || rest.indexOf(':', sep + 1) >= 0) continue;
            try {
                int a = Integer.parseInt(rest.substring(0, sep));
                int b = Integer.parseInt(rest.substring(sep + 1));
                boolean inRange = (a >= lo1 && a <= hi1 && b >= lo2 && b <= hi2)
                        || (commutative && b >= lo1 && b <= hi1 && a >= lo2 && a <= hi2);
                if (inRange) {
                    if (Utils.DIVISION.equals(op) && b == 0) continue;
                    matches.add(new int[]{a, b});
                }
            } catch (NumberFormatException ignored) {
            }
        }
        return matches;
    }
}
