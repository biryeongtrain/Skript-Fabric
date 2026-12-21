package org.skriptlang.skript.fabric.compat;

import org.jetbrains.annotations.Nullable;

import java.lang.ref.Reference;
import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.UnaryOperator;

/** Identity-scoped metadata. Values live until removal, holder collection or server shutdown. */
public final class FabricMetadataStore {

	private static final ReferenceQueue<Object> COLLECTED = new ReferenceQueue<>();
	private static volatile ConcurrentHashMap<IdentityKey, ConcurrentHashMap<String, Object>> store =
			new ConcurrentHashMap<>();

	private FabricMetadataStore() {}

	private static final class IdentityKey extends WeakReference<Object> {
		private final int hash;

		IdentityKey(Object holder, @Nullable ReferenceQueue<Object> queue) {
			super(Objects.requireNonNull(holder), queue);
			hash = System.identityHashCode(holder);
		}

		@Override
		public int hashCode() {
			return hash;
		}

		@Override
		public boolean equals(Object other) {
			if (this == other) return true;
			Object holder = get();
			return holder != null && other instanceof IdentityKey key && key.refersTo(holder);
		}
	}

	private static void expungeCollected() {
		Reference<?> key;
		while ((key = COLLECTED.poll()) != null) store.remove(key);
	}

	public static @Nullable Object get(Object holder, String key) {
		expungeCollected();
		try {
			var values = store.get(new IdentityKey(holder, null));
			return values == null ? null : values.get(key);
		} finally {
			Reference.reachabilityFence(holder);
		}
	}

	public static boolean has(Object holder, String key) {
		return get(holder, key) != null;
	}

	public static void set(Object holder, String key, Object value) {
		update(holder, key, ignored -> Objects.requireNonNull(value));
	}

	/** Serialize modifications and empty-map eviction together for a given holder. */
	public static void update(Object holder, String key, UnaryOperator<Object> change) {
		expungeCollected();
		try {
			store.compute(new IdentityKey(holder, COLLECTED), (ignored, values) -> {
				if (values == null) values = new ConcurrentHashMap<>();
				values.compute(key, (name, old) -> change.apply(old));
				return values.isEmpty() ? null : values;
			});
		} finally {
			Reference.reachabilityFence(holder);
		}
	}

	public static void remove(Object holder, String key) {
		expungeCollected();
		try {
			store.computeIfPresent(new IdentityKey(holder, null), (ignored, values) -> {
				values.remove(key);
				return values.isEmpty() ? null : values;
			});
		} finally {
			Reference.reachabilityFence(holder);
		}
	}

	public static void clear(Object holder) {
		expungeCollected();
		store.remove(new IdentityKey(holder, null));
		Reference.reachabilityFence(holder);
	}

	public static void clearAll() {
		// Publish a new generation at once, including when a previous update is still running.
		store = new ConcurrentHashMap<>();
		expungeCollected();
	}
}
