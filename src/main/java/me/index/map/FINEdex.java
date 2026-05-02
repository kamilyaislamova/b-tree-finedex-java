package me.index.map;

import me.index.Holder;
import me.index.algo.LRM;
import me.index.algo.Regression;

import java.util.ArrayList;
import java.util.List;


import me.index.Holder;
import me.index.algo.LRM;
import me.index.algo.Regression;
import me.index.algo.TConsumer;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public class FINEdex implements Storage {


    private static class Segment {
        long[] keys;
        boolean[] deleted;
        int size;
        LRM lrm;
        long minKey;
        long maxKey;

        Segment(List<Long> keyList, LRM lrm, long minKey, long maxKey) {
            this.size = keyList.size();
            this.keys = new long[size * 2 + 1];
            this.deleted = new boolean[size * 2 + 1];
            for (int i = 0; i < size; i++) {
                this.keys[i] = keyList.get(i);
                this.deleted[i] = false;
            }
            this.lrm = lrm;
            this.minKey = minKey;
            this.maxKey = maxKey;
        }


        int findKey(long key) {
            int lo = 0, hi = size - 1;
            while (lo <= hi) {
                int mid = (lo + hi) >>> 1;
                if (keys[mid] == key) return mid;
                else if (keys[mid] < key) lo = mid + 1;
                else hi = mid - 1;
            }
            return -1;
        }

        int findKeyByModel(long key) {
            int predicted = Regression.predict(lrm.k(), lrm.b(), key);
            predicted = Math.min(Math.max(predicted, 0), size - 1);

            int lo = Math.max(0, predicted - lrm.maxErr() - 1);
            int hi = Math.min(size - 1, predicted + lrm.maxErr() + 1);

            System.out.println("[DEBUG] findKeyByModel key=" + key
                    + " predicted=" + predicted
                    + " maxErr=" + lrm.maxErr()
                    + " lo=" + lo + " hi=" + hi
                    + " size=" + size);


            while (lo <= hi) {
                int mid = (lo + hi) >>> 1;
                if (keys[mid] == key) return mid;
                else if (keys[mid] < key) lo = mid + 1;
                else hi = mid - 1;
            }
            return -1;
        }

        int insertPos(long key) {
            int lo = 0, hi = size - 1;
            while (lo <= hi) {
                int mid = (lo + hi) >>> 1;
                if (keys[mid] < key) lo = mid + 1;
                else hi = mid - 1;
            }
            return lo;
        }

        int liveSize() {
            int cnt = 0;
            for (int i = 0; i < size; i++)
                if (!deleted[i]) cnt++;
            return cnt;
        }

        void rebuildModel(int maxErr) {
            List<Long> liveKeys = new ArrayList<>(size);
            for (int i = 0; i < size; i++)
                if (!deleted[i]) liveKeys.add(keys[i]);

            if (liveKeys.size() <= 1) {
                lrm = new LRM(0, 0, 0);
                return;
            }

            Regression reg = new Regression();
            LRM[] result = new LRM[1];
            reg.split(liveKeys, maxErr, (start, end, l) -> {
                if (result[0] == null) result[0] = l;
            });
            if (result[0] != null) lrm = result[0];
        }
    }
    //    private final TreeMap<Long, Object> root;
//
//    public LIndex() {
//        this.root = new TreeMap<>();
//    }
    private Segment[] segments;
    private int segCount;
    private int maxErr;

    //public LIndex() {
    //}

    @Override
    public void init(List<Long> keys, List<Object> values, int maxErr) {
//        List<Long> min_keys = new ArrayList<>();
//        List<Long> max_keys = new ArrayList<>();
//        List<Model> models = new ArrayList<>();
//
//        TConsumer<Integer, Integer, LRM> lambda = (start, end, lrm) -> {
//            min_keys.add((start != 0 ? keys.get(start) : Long.MIN_VALUE));
//            max_keys.add((end < keys.size() ? (keys.get(end) - 1) : Long.MAX_VALUE));
//            models.add(new Model(keys.subList(start, end), values.subList(start, end), lrm, maxErr));
//        };
//
//        Regression regression = new Regression();
//
//        regression.split(keys, maxErr, lambda);
//
//        new Models(min_keys, max_keys, models);
//
//        for (int i = 0; i < keys.size(); i++)
//            this.insert(keys.get(i), values.get(i));
        this.maxErr = maxErr;

        if (keys.isEmpty()) {
            segments = new Segment[0];
            segCount = 0;
            return;
        }

        List<Segment> segList = new ArrayList<>();
        Regression regression = new Regression();
        regression.split(keys, maxErr, (start, end, lrm) -> {
            long minKey = (start == 0) ? Long.MIN_VALUE : keys.get(start);
            long maxKey = (end >= keys.size()) ? Long.MAX_VALUE : keys.get(end) - 1;
            segList.add(new Segment(keys.subList(start, end), lrm, minKey, maxKey));
        });

        segments = segList.toArray(new Segment[0]);
        segCount = segments.length;
    }

    @Override
    public int find(long key, Holder<Object> result) {
        System.out.println("[DEBUG] find key=" + key);
//        int si = findSegment(key);
//        if (si < 0) return FAIL;
//        Segment seg = segments[si];
//
//        // предсказываем позицию моделью
//        int predicted = Regression.predict(seg.lrm.k(), seg.lrm.b(), key);
//        predicted = Math.min(Math.max(predicted, 0), seg.size - 1);
//
//        // ищем в диапазоне [predicted - maxErr, predicted + maxErr]
//        int lo = Math.max(0, predicted - seg.lrm.maxErr());
//        int hi = Math.min(seg.size - 1, predicted + seg.lrm.maxErr());
//
//        // бинарный поиск в диапазоне
//        while (lo <= hi) {
//            int mid = (lo + hi) >>> 1;
//            if (seg.keys[mid] == key) {
//                if (seg.deleted[mid]) return FAIL;
//                result.v = key;
//                return OK;
//            } else if (seg.keys[mid] < key) lo = mid + 1;
//            else hi = mid - 1;
//        }
//        return FAIL;
        int si = findSegment(key);
        if (si < 0) return FAIL;
        Segment seg = segments[si];

        // ищем через модель
        int idx = seg.findKeyByModel(key);
        if (idx < 0 || seg.deleted[idx]) return FAIL;
        result.v = key;
        return OK;
    }

    @Override
    public int insert(long key, Object value) {
        System.out.println("[DEBUG] insert key=" + key + " segCount=" + segCount);
        int si = findSegment(key);
        System.out.println("[DEBUG] findSegment=" + si);
        if (segCount == 0) {
            List<Long> single = new ArrayList<>();
            single.add(key);
            segments = new Segment[]{
                    new Segment(single, new LRM(0, 0, 0), Long.MIN_VALUE, Long.MAX_VALUE)
            };
            segCount = 1;
            return OK;
        }

        // int si = findSegment(key);
        if (si < 0) si = 0;
        Segment seg = segments[si];

        // проверяем дубликат через модель
        int idx = seg.findKeyByModel(key);
        if (idx >= 0 && !seg.deleted[idx]) return FAIL;

        // если ключ был удалён — снимаем флаг
        if (idx >= 0 && seg.deleted[idx]) {
            seg.deleted[idx] = false;
            return OK;
        }

        // точная позиция вставки
        int pos = seg.insertPos(key);

        // расширяем массив если нужно
        if (seg.size >= seg.keys.length) {
            int newCap = seg.size * 2 + 1;
            long[] newKeys = new long[newCap];
            boolean[] newDel = new boolean[newCap];
            System.arraycopy(seg.keys, 0, newKeys, 0, seg.size);
            System.arraycopy(seg.deleted, 0, newDel, 0, seg.size);
            seg.keys = newKeys;
            seg.deleted = newDel;
        }

        // сдвигаем и вставляем
        System.arraycopy(seg.keys, pos, seg.keys, pos + 1, seg.size - pos);
        System.arraycopy(seg.deleted, pos, seg.deleted, pos + 1, seg.size - pos);
        seg.keys[pos] = key;
        seg.deleted[pos] = false;
        seg.size++;

        // обновляем границы
        if (key < seg.minKey) seg.minKey = key;
        if (key > seg.maxKey) seg.maxKey = key;

        // проверяем ошибку модели — если слишком большая, пересчитываем
        int predicted = Regression.predict(seg.lrm.k(), seg.lrm.b(), key);
        int threshold = seg.lrm.maxErr() * 2 + 1;
        if (Math.abs(predicted - pos) > threshold) {
            seg.rebuildModel(maxErr);
        }

        return OK;
    }

    @Override
    public int remove(long key) {
        int si = findSegment(key);
        if (si < 0) return FAIL;
        Segment seg = segments[si];

        int idx = seg.findKeyByModel(key);
        if (idx < 0 || seg.deleted[idx]) return FAIL;

        // ленивое удаление
        seg.deleted[idx] = true;
        return OK;
    }

    @Override
    public void resort(List<Long> keys, List<Object> vals) {
        for (int si = 0; si < segCount; si++) {
            Segment seg = segments[si];
            for (int i = 0; i < seg.size; i++) {
                if (!seg.deleted[i]) {
                    keys.add(seg.keys[i]);
                    vals.add(seg.keys[i]); // value == key
                }
            }
        }
    }

    @Override
    public int size() {
        int cnt = 0;
        for (int si = 0; si < segCount; si++)
            cnt += segments[si].liveSize();
        return cnt;
    }

    private int findSegment(long key) {
        int lo = 0, hi = segCount - 1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            if (segments[mid].maxKey < key) lo = mid + 1;
            else if (segments[mid].minKey > key) hi = mid - 1;
            else return mid;
        }
        return -1;
    }

    private record Models(List<Long> min_keys, List<Long> max_keys, List<Model> models) {
    }

    private record Model(List<Long> keys, List<Object> values, LRM lrm, int maxErr) {
    }
}
