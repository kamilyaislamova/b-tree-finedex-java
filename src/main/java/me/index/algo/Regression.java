package me.index.algo;

import java.util.List;

public class Regression implements Splittable {
    public Regression() {
    }

    private long x0 = 0;

    // жадно расширяем сегмент пока нам позволяет это функция can_expand
    @Override
    public void split(List<Long> keys, int maxErr, TConsumer<Integer, Integer, LRM> lambda) {
        int start = 0;
        while (start < keys.size()) {
            int i = 0;
            // cf[0] = k_min, cf[1] = k_max
            double[] cf = new double[]{0.0, 0.0};
            while (start + i < keys.size() && can_expand(keys.get(start + i), i, maxErr, cf)) {
                i++;
            }

            // итоговая модель: k = среднее конуса, b из первой точки
            double k = (cf[0] + cf[1]) / 2.0;
            long x_mid = keys.get(start + i / 2);
            int pos_mid = i / 2;
            double b = pos_mid - k * x_mid;

            // считаем ошибку --- максимальная ошибка для всех ключей сегмента
            int err = 0;
            for (int j = start; j < start + i; j++)
                err = Math.max(err, Math.abs(predict(k, b, keys.get(j)) - (j - start)));


            //LRM lrm = new LRM(cf[0], cf[1], err);
            LRM lrm = new LRM(k, b, err);
            if (lrm.maxErr() > 1000) {
                System.out.println("[WARNING] large error due to the limited precision of doubles in LRM, "
                        + "found: " + lrm.maxErr() + ", expected: " + maxErr);
            }
            lambda.accept(start, start + i, lrm);
            start += i;
        }
    }

    public boolean can_expand(long key, int pos, int maxErr, double[] cf) {
        if (pos == 0) {
            x0 = key;
            cf[0] = Double.NEGATIVE_INFINITY;
            cf[1] = Double.POSITIVE_INFINITY;
            return true;
        }

        double dx = key - x0;

        // границы допустимого наклона для этой точки
        double new_k_max = (pos + maxErr) / dx;
        double new_k_min = (pos - maxErr) / dx;

        // сужаем конус
        cf[0] = Math.max(cf[0], new_k_min);
        cf[1] = Math.min(cf[1], new_k_max);

        return cf[0] <= cf[1];
    }

    // предсказанная позиция
    public static int predict(double k, double b, long x) {
        int pos = (int) (k * x + b);
        return Math.max(pos, 0);
    }
}
