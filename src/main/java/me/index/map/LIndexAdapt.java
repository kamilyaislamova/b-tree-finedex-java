package me.index.map;

import me.index.Holder;
import me.index.algo.LRM;
import me.index.algo.Regression;

import java.util.ArrayList;
import java.util.List;

public class LIndexAdapt implements Storage {

    private static final int REBUILD_THRESHOLD = 32;

    private static class Segment {
        BTree[] trees;
        int size;
        LRM lrm;
        long minKey;
        long maxKey;
        int accessCount; // счётчик обращений!!!!!!!!

        Segment(List<Long> keyList, LRM lrm, long minKey, long maxKey) {
            this.size = keyList.size();
            this.trees = new BTree[size];
            for (int i = 0; i < size; i++) {
                this.trees[i] = new BTree();
                this.trees[i].insert(keyList.get(i), keyList.get(i));
            }
            this.lrm = lrm;
            this.minKey = minKey;
            this.maxKey = maxKey;
            this.accessCount = 0;
        }

        int predict(long key) {
            int predicted = Regression.predict(lrm.k(), lrm.b(), key);
            return Math.min(Math.max(predicted, 0), size - 1);
        }


        void rebuildModel(int maxErr) {
            // все живые ключи из всех деревьев
            List<Long> allKeys = new ArrayList<>();
            List<Object> allVals = new ArrayList<>();
            for (int i = 0; i < size; i++)
                trees[i].resort(allKeys, allVals);

            if (allKeys.size() <= 1) {
                lrm = new LRM(0, 0, 0);
                return;
            }

            // новая модель
            Regression reg = new Regression();
            LRM[] result = new LRM[1];
            reg.split(allKeys, allKeys.size(), (start, end, l) -> {
                if (result[0] == null) result[0] = l;
            });
            if (result[0] != null) lrm = result[0];
            accessCount = 0; // !!!!!
        }
    }

    private Segment[] segments;
    private int segCount;
    private int maxErr;

    public LIndexAdapt() {
    }

    @Override
    public void init(List<Long> keys, List<Object> values, int maxErr) {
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
        int si = findSegment(key);
        if (si < 0) return FAIL;
        Segment seg = segments[si];

        // !!!!
        seg.accessCount++;

        int predicted = seg.predict(key);
        int lo = Math.max(0, predicted - seg.lrm.maxErr() - 1);
        int hi = Math.min(seg.size - 1, predicted + seg.lrm.maxErr() + 1);

        for (int i = lo; i <= hi; i++) {
            int r = seg.trees[i].find(key, result);
            if (r == OK) return OK;
        }
        return FAIL;
    }

    @Override
    public int insert(long key, Object value) {
        if (segCount == 0) {
            List<Long> single = new ArrayList<>();
            single.add(key);
            segments = new Segment[]{
                    new Segment(single, new LRM(0, 0, 0), Long.MIN_VALUE, Long.MAX_VALUE)
            };
            segCount = 1;
            return OK;
        }

        int si = findSegment(key);
        if (si < 0) si = 0;
        Segment seg = segments[si];

        // увеличиваем счётчик
        seg.accessCount++;

        int predicted = seg.predict(key);
        int lo = Math.max(0, predicted - seg.lrm.maxErr() - 1);
        int hi = Math.min(seg.size - 1, predicted + seg.lrm.maxErr() + 1);

        // дубликат
        Holder<Object> tmp = new Holder<>();
        for (int i = lo; i <= hi; i++) {
            if (seg.trees[i].find(key, tmp) == OK) return FAIL;
        }

        seg.trees[predicted].insert(key, key);

        if (key < seg.minKey) seg.minKey = key;
        if (key > seg.maxKey) seg.maxKey = key;

        // сегмент горячий
        if (seg.accessCount >= REBUILD_THRESHOLD) {
            seg.rebuildModel(maxErr);
        }

        return OK;
    }

    @Override
    public int remove(long key) {
        int si = findSegment(key);
        if (si < 0) return FAIL;
        Segment seg = segments[si];

        // !!!!
        seg.accessCount++;

        int predicted = seg.predict(key);
        int lo = Math.max(0, predicted - seg.lrm.maxErr() - 1);
        int hi = Math.min(seg.size - 1, predicted + seg.lrm.maxErr() + 1);

        for (int i = lo; i <= hi; i++) {
            if (seg.trees[i].remove(key) == OK) return OK;
        }
        return FAIL;
    }

    @Override
    public void resort(List<Long> keys, List<Object> vals) {
        for (int si = 0; si < segCount; si++) {
            Segment seg = segments[si];
            for (int i = 0; i < seg.size; i++)
                seg.trees[i].resort(keys, vals);
        }
    }

    @Override
    public int size() {
        int cnt = 0;
        for (int si = 0; si < segCount; si++)
            for (int i = 0; i < segments[si].size; i++)
                cnt += segments[si].trees[i].size();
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
}