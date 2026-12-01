package net.milchmann77.milifi.core;

import java.util.AbstractList;
import java.util.List;
import java.util.RandomAccess;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMaps;

/**
 * Hüllen für Map und Liste von {@code BiomeCache}, siehe {@link BiomeCacheTransformer}. Beide sperren über den
 * BiomeCache selbst, also über dieselbe Sperre wie das dann {@code synchronized} gemachte {@code cleanupCache}.
 */
public final class BiomeCacheFix {

    private BiomeCacheFix() {
    }

    public static <V> Long2ObjectMap<V> map(Long2ObjectMap<V> map, Object lock) {
        try {
            return Long2ObjectMaps.synchronize(map, lock);
        } catch (NoSuchMethodError e) {
            // Ältere fastutil ohne eigene Sperre: Jede Operation bleibt einzeln gesperrt, nur nicht über den BiomeCache.
            return Long2ObjectMaps.synchronize(map);
        }
    }

    public static <E> List<E> list(List<E> list, Object lock) {
        return new LockedList<>(list, lock);
    }

    /** Wie {@code Collections.synchronizedList}, aber mit vorgegebener Sperre. Genutzt werden nur Index-Zugriffe. */
    static final class LockedList<E> extends AbstractList<E> implements RandomAccess {

        private final List<E> list;
        private final Object lock;

        LockedList(List<E> list, Object lock) {
            this.list = list;
            this.lock = lock;
        }

        @Override
        public E get(int index) {
            synchronized (this.lock) {
                return this.list.get(index);
            }
        }

        @Override
        public E set(int index, E element) {
            synchronized (this.lock) {
                return this.list.set(index, element);
            }
        }

        @Override
        public boolean add(E element) {
            synchronized (this.lock) {
                return this.list.add(element);
            }
        }

        @Override
        public void add(int index, E element) {
            synchronized (this.lock) {
                this.list.add(index, element);
            }
        }

        @Override
        public E remove(int index) {
            synchronized (this.lock) {
                return this.list.remove(index);
            }
        }

        @Override
        public int size() {
            synchronized (this.lock) {
                return this.list.size();
            }
        }

        @Override
        public void clear() {
            synchronized (this.lock) {
                this.list.clear();
            }
        }
    }
}
