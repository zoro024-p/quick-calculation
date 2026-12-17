package io.github.subhamtyagi.quickcalculation.factory;

import java.util.Random;

public class GenerateQuestion {

    private static final Random RANDOM = new Random();

    // Every answer (and every intermediate value) must stay within +/- 1 billion so that int
    // math and the distractor options in Question can never overflow.
    private static final long MAX_ABS = 1_000_000_000L;
    private static final int MAX_ATTEMPTS = 50;

    private static int randInRange(int min, int max) {
        long lo = Math.min(min, max);
        long hi = Math.max(min, max);
        long span = hi - lo + 1; // computed in long: int math overflows for wide ranges
        long offset = (long) (RANDOM.nextDouble() * span);
        return (int) (lo + Math.min(offset, span - 1));
    }

    private static long check(long value) {
        if (Math.abs(value) > MAX_ABS) {
            throw new ArithmeticException("value out of range");
        }
        return value;
    }

    private static Question fallback() {
        return new Question("1 + 1", 2, true);
    }

    public static Question multiplication(int range_min, int range_max, int range_min2, int range_max2) {
        for (int i = 0; i < MAX_ATTEMPTS; i++) {
            int a = randInRange(range_min, range_max);
            int b = randInRange(range_min2, range_max2);
            long answer = (long) a * b;
            if (Math.abs(answer) <= MAX_ABS) {
                return new Question(a + " x " + b, (int) answer, a >= 0 && b >= 0);
            }
        }
        return fallback();
    }

    public static Question subtract(int range_min, int range_max, int range_min2, int range_max2) {
        for (int i = 0; i < MAX_ATTEMPTS; i++) {
            int a = randInRange(range_min, range_max);
            int b = randInRange(range_min2, range_max2);
            long answer = (long) a - b;
            if (Math.abs(answer) <= MAX_ABS) {
                return new Question(a + " - " + b, (int) answer, false);
            }
        }
        return fallback();
    }

    public static Question addition(int range_min, int range_max, int range_min2, int range_max2) {
        for (int i = 0; i < MAX_ATTEMPTS; i++) {
            int a = randInRange(range_min, range_max);
            int b = randInRange(range_min2, range_max2);
            long answer = (long) a + b;
            if (Math.abs(answer) <= MAX_ABS) {
                return new Question(a + " + " + b, (int) answer, a >= 0 && b >= 0);
            }
        }
        return fallback();
    }

    public static Question division(int range_min, int range_max, int range_min2, int range_max2) {
        int lo2 = Math.min(range_min2, range_max2);
        int hi2 = Math.max(range_min2, range_max2);

        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            int quotient = randInRange(range_min, range_max);
            int divisor;
            if (lo2 == 0 && hi2 == 0) {
                divisor = 1;
            } else {
                divisor = randInRange(lo2, hi2);
                for (int i = 0; i < 30 && divisor == 0; i++) {
                    divisor = randInRange(lo2, hi2);
                }
                if (divisor == 0) divisor = (hi2 != 0) ? hi2 : lo2;
            }

            long dividend = (long) quotient * divisor;
            if (Math.abs(dividend) <= MAX_ABS) {
                return new Question(dividend + "÷" + divisor, quotient, quotient >= 0 && divisor > 0);
            }
        }
        return fallback();
    }

    public static Question mix(int mLowerRange1, int mUpperRange1, int mLowerRange2, int mUpperRange2) {
        int a = RANDOM.nextInt(7);
        switch (a) {
            case 0:
                return multiplication(mLowerRange1, mUpperRange1, mLowerRange2, mUpperRange2);
            case 1:
                return addition(mLowerRange1, mUpperRange1, mLowerRange2, mUpperRange2);
            case 2:
                return subtract(mLowerRange1, mUpperRange1, mLowerRange2, mUpperRange2);
            case 3:
                return simplification(mLowerRange1, mUpperRange1);
            case 4:
                return simplificationAdvance(mLowerRange1, mUpperRange1, mLowerRange2, mUpperRange2);
            case 5:
                return sumSeries(mLowerRange1, mUpperRange1);
            default:
                return division(mLowerRange1, mUpperRange1, mLowerRange2, mUpperRange2);
        }
    }

    public static Question sumSeries(int range_min, int range_max) {
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            try {
                long a = randInRange(range_min, range_max);
                int depth = RANDOM.nextInt(6) + 1;
                long answer = check(a);
                StringBuilder questionBuilder = new StringBuilder();
                questionBuilder.append(a);
                for (int i = 0; i < depth; i++) {
                    questionBuilder.append("+");
                    a = randInRange(range_min, range_max);
                    questionBuilder.append(a);
                    answer = check(answer + a);
                }
                return new Question(questionBuilder.toString(), (int) answer, answer >= 0);
            } catch (ArithmeticException ignored) {
                // too large for this attempt; roll again
            }
        }
        return fallback();
    }

    public static Question simplification(int range_min, int range_max) {
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            try {
                StringBuilder stringBuffer = new StringBuilder();
                int length = RANDOM.nextInt(9) + 2;
                int j = 0;
                long answer = 0;
                int number1;
                boolean sign = false;
                do {
                    number1 = randInRange(range_min, range_max);
                    answer = check(sign ? answer - number1 : answer + number1);
                    sign = RANDOM.nextBoolean();
                    stringBuffer.append(number1);
                    j++;
                    if (j != length) {
                        stringBuffer.append(sign ? "-" : "+");
                    }
                } while (j < length);
                return new Question(stringBuffer.toString(), (int) answer, false);
            } catch (ArithmeticException ignored) {
                // too large for this attempt; roll again
            }
        }
        return fallback();
    }

    public static Question simplificationAdvance(int range_min, int range_max, int range_min2, int range_max2) {
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            try {
                StringBuilder stringBuffer = new StringBuilder();
                int length = RANDOM.nextInt(9) + 2;
                int j = 0;
                long answer = 0;
                boolean sign = false;

                do {
                    int number1 = randInRange(range_min, range_max);
                    int number2 = randInRange(range_min2, range_max2);
                    int number3 = randNonZero(range_min, range_max);

                    int ops = RANDOM.nextInt(4);
                    Node node;
                    switch (ops) {
                        case 2:
                            node = generateTreeNode(number1, number2, number3, "x");
                            break;
                        case 3: {
                            number1 = randNonZero(range_min, range_max);
                            number2 = randNonZero(range_min2, range_max2);
                            node = generateTreeNode(check((long) number1 * number2), number2, number3, "/");
                            break;
                        }
                        default:
                            node = new Node(String.valueOf(number1), number1);
                            break;
                    }
                    long term = node.second;
                    answer = check(sign ? answer - term : answer + term);

                    sign = RANDOM.nextBoolean();
                    stringBuffer.append(node.first);
                    j++;
                    if (j != length) {
                        stringBuffer.append(sign ? "-" : "+");
                    }
                } while (j < length);
                return new Question(stringBuffer.toString(), (int) answer, false);
            } catch (ArithmeticException ignored) {
                // too large for this attempt; roll again
            }
        }
        return fallback();
    }

    private static int randNonZero(int min, int max) {
        int lo = Math.min(min, max);
        int hi = Math.max(min, max);
        if (lo == 0 && hi == 0) return 1;
        int val = randInRange(lo, hi);
        for (int i = 0; i < 30 && val == 0; i++) {
            val = randInRange(lo, hi);
        }
        return val != 0 ? val : (hi != 0 ? hi : lo);
    }

    private static Node generateTreeNode(long n1, long n2, long n3, String operator) {
        int depth = RANDOM.nextInt(8);
        switch (operator) {
            case "x": {
                if (depth < 5) {
                    long product = check(Math.multiplyExact(check(Math.multiplyExact(n1, n2)), n3));
                    return new Node(n1 + "x" + n2 + "x" + n3, product);
                } else {
                    return new Node(n1 + "x" + n2, check(Math.multiplyExact(n1, n2)));
                }
            }
            case "/": {
                if (depth < 3) {
                    long temp = check(Math.multiplyExact(n1, n3));
                    return new Node(temp + "÷" + n2 + "÷" + n3, n1 / n2);
                } else if (depth < 5) {
                    long scaled = check(Math.multiplyExact(n1, n3));
                    return new Node(n1 + "÷" + n2 + "x" + n3, scaled / n2);
                }
                return new Node(n1 + "÷" + n2, n1 / n2);
            }
            default:
                return new Node(String.valueOf(n1), n1);
        }
    }

    private static class Node {
        final String first;
        final long second;

        Node(String s, long i) {
            first = s;
            second = i;
        }
    }
}
