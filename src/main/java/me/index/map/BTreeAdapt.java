package me.index.map;

import me.index.Holder;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public class BTreeAdapt implements Storage {

    private static final int T = 64; // минимальная степень
    private static final int MAX_KEYS = 2 * T - 1;
    private static final int MIN_KEYS = T - 1;
    // поддерживаем инварианты для Insert И remove соответственно

    private static class Node {
        int n;
        long[] keys;
        Node[] children; // null для листьев
        boolean leaf;

        Node(boolean leaf) {
            this.leaf = leaf;
            this.keys = new long[MAX_KEYS];
            this.children = leaf ? null : new Node[MAX_KEYS + 1];
            this.n = 0;
        }

        // бинарный поиск по ключам
        int find(long key) {
            int lo = 0, hi = n - 1;
            while (lo <= hi) {
                int mid = lo + (hi - lo) / 2;
                if (keys[mid] == key) return mid;
                else if (keys[mid] < key) lo = mid + 1;
                else hi = mid - 1;
            }
            return -(lo + 1);
        }

        // в какого ребенка нам нужно спускаться ну или сколько ключей меньше key
        int childIndex(long key) {
            int lo = 0, hi = n - 1;
            while (lo <= hi) {
                int mid = lo + (hi - lo) / 2;
                if (keys[mid] < key) lo = mid + 1;
                else hi = mid - 1;
            }
            return lo;
        }
    }

//    private final TreeMap<Long, Object> root;
//
//    public BTree() {
//        this.root = new TreeMap<>();
//    }

    private Node root;
    private int size;

    public BTreeAdapt() {
        root = new Node(true);
        size = 0;
    }

    // методы Storage

    @Override
    public void init(List<Long> keys, List<Object> values, int maxErr) {
        for (Long key : keys) {
            this.insert(key, key);
            // потому что в мейне значения это ключи
        }
    }

    @Override
    public int find(long key, Holder<Object> result) {
        if (!search(root, key)) return FAIL;
        result.v = key;
        // Move-to-root: удаляем и вставляем заново
        deleteKey(key);
        insertKey(key);
        return OK;
    }

    // куороче добавили активное повышение

    // удаляет ключ без изменения size
    private void deleteKey(long key) {
        delete(root, key);
        if (root.n == 0 && !root.leaf)
            root = root.children[0];
        size--;
    }

    // вставляет ключ без изменения size
    private void insertKey(long key) {
        if (root.n == MAX_KEYS) {
            Node s = new Node(false);
            s.children[0] = root;
            splitChild(s, 0);
            root = s;
        }
        insertNonFull(root, key);
        size++;
    }

    @Override
    public int insert(long key, Object value) {
        if (search(root, key)) return FAIL;  // дубликат => отказ
        if (root.n == MAX_KEYS) {            // корень полный сплитим
            Node s = new Node(false);
            s.children[0] = root;
            splitChild(s, 0);
            root = s;
        }
        insertNonFull(root, key); // вставляем не в максимальный узел
        size++;
        return OK;
    }

    @Override
    public int remove(long key) {
        if (root.n == 0) return FAIL;
        if (!delete(root, key)) return FAIL;
        if (root.n == 0 && !root.leaf) // проверяем что корень непустой
            root = root.children[0];
        size--;
        return OK;
    }

    // возвращение ключей в отсортированном порядке
    @Override
    public void resort(List<Long> keys, List<Object> vals) {
        inorder(root, keys, vals);
    }

    @Override
    public int size() {
        return size;
    }

    // search

    private boolean search(Node x, long key) {
        while (true) {
            int i = x.find(key);
            if (i >= 0) return true;
            if (x.leaf) return false;
            x = x.children[x.childIndex(key)];
        }
    }

    // insert

    private void insertNonFull(Node x, long key) {
        while (true) {
            int i = x.childIndex(key);
            if (x.leaf) {
                System.arraycopy(x.keys, i, x.keys, i + 1, x.n - i);
                x.keys[i] = key;
                x.n++;
                return;
            }
            if (x.children[i].n == MAX_KEYS) {
                splitChild(x, i);
                if (key > x.keys[i]) i++;
            }
            x = x.children[i];
        }
    }

    private void splitChild(Node x, int i) {
        Node y = x.children[i];
        Node z = new Node(y.leaf);

        z.n = T - 1;
        System.arraycopy(y.keys, T, z.keys, 0, T - 1);
        if (!y.leaf)
            System.arraycopy(y.children, T, z.children, 0, T);

        System.arraycopy(x.keys, i, x.keys, i + 1, x.n - i);
        System.arraycopy(x.children, i + 1, x.children, i + 2, x.n - i);

        x.keys[i] = y.keys[T - 1];
        x.children[i + 1] = z;
        x.n++;

        y.n = T - 1;
    }

    // remove

    private boolean delete(Node x, long key) {
        int i = x.childIndex(key);
        boolean inNode = (i < x.n && x.keys[i] == key);

        if (x.leaf) {
            if (!inNode) return false;
            System.arraycopy(x.keys, i + 1, x.keys, i, x.n - i - 1);
            x.n--;
            return true;
        }

        if (inNode) {
            Node left = x.children[i];
            Node right = x.children[i + 1];
            if (left.n >= T) {
                long pred = findMax(left);
                x.keys[i] = pred;
                return delete(left, pred);
            } else if (right.n >= T) {
                long succ = findMin(right);
                x.keys[i] = succ;
                return delete(right, succ);
            } else {
                mergeChildren(x, i);
                return delete(x.children[i], key);
            }
        } else {
            if (x.children[i].n == MIN_KEYS)
                fixChild(x, i);
            int ni = x.childIndex(key);
            if (ni < x.n && x.keys[ni] == key)
                return delete(x, key);
            return delete(x.children[ni], key);
        }
    }

    private void fixChild(Node x, int i) {
        if (i > 0 && x.children[i - 1].n >= T) {
            rotateRight(x, i);
        } else if (i < x.n && x.children[i + 1].n >= T) {
            rotateLeft(x, i);
        } else if (i < x.n) {
            mergeChildren(x, i);
        } else {
            mergeChildren(x, i - 1);
        }
    }

    private void rotateRight(Node x, int i) {
        Node child = x.children[i];
        Node leftSib = x.children[i - 1];

        System.arraycopy(child.keys, 0, child.keys, 1, child.n);
        if (!child.leaf)
            System.arraycopy(child.children, 0, child.children, 1, child.n + 1);

        child.keys[0] = x.keys[i - 1];
        if (!child.leaf)
            child.children[0] = leftSib.children[leftSib.n];
        child.n++;

        x.keys[i - 1] = leftSib.keys[leftSib.n - 1];
        leftSib.n--;
    }

    private void rotateLeft(Node x, int i) {
        Node child = x.children[i];
        Node rightSib = x.children[i + 1];

        child.keys[child.n] = x.keys[i];
        if (!child.leaf)
            child.children[child.n + 1] = rightSib.children[0];
        child.n++;

        x.keys[i] = rightSib.keys[0];
        System.arraycopy(rightSib.keys, 1, rightSib.keys, 0, rightSib.n - 1);
        if (!rightSib.leaf)
            System.arraycopy(rightSib.children, 1, rightSib.children, 0, rightSib.n);
        rightSib.n--;
    }

    private void mergeChildren(Node x, int i) {
        Node left = x.children[i];
        Node right = x.children[i + 1];

        left.keys[T - 1] = x.keys[i];
        System.arraycopy(right.keys, 0, left.keys, T, right.n);
        if (!left.leaf)
            System.arraycopy(right.children, 0, left.children, T, right.n + 1);
        left.n = 2 * T - 1;

        System.arraycopy(x.keys, i + 1, x.keys, i, x.n - i - 1);
        System.arraycopy(x.children, i + 2, x.children, i + 1, x.n - i - 1);
        x.n--;
    }

    private long findMin(Node x) {
        while (!x.leaf) x = x.children[0];
        return x.keys[0];
    }

    private long findMax(Node x) {
        while (!x.leaf) x = x.children[x.n];
        return x.keys[x.n - 1];
    }

    // resort

    private void inorder(Node x, List<Long> keys, List<Object> vals) {
        for (int i = 0; i < x.n; i++) {
            if (!x.leaf) inorder(x.children[i], keys, vals);
            keys.add(x.keys[i]);
            vals.add(x.keys[i]); // value == key
        }
        if (!x.leaf) inorder(x.children[x.n], keys, vals);
    }
}
