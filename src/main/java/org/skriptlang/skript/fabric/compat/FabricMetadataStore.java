package org.skriptlang.skript.fabric.compat;

import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory metadata store replacing Bukkit's Metadatable system.
 * Uses identity hash code of objects as keys.
 */
public final class FabricMetadataStore {

	private static final ConcurrentHashMap<Integer, Map<String, Object>> STORE = new ConcurrentHashMap<>();

	private FabricMetadataStore() {}

	public static @Nullable Object get(Object holder, String key) {
		Map<String, Object> map = STORE.get(System.identityHashCode(holder));
		if (map == null) return null;
		return map.get(key);
	}

	public static void set(Object holder, String key, Object value) {
		STORE.computeIfAbsent(System.identityHashCode(holder), k -> new ConcurrentHashMap<>())
				.put(key, value);
	}

	public static void remove(Object holder, String key) {
		Map<String, Object> map = STORE.get(System.identityHashCode(holder));
		if (map != null) {
			map.remove(key);
			if (map.isEmpty()) {
				STORE.remove(System.identityHashCode(holder));
			}
		}
	}

	public static void clear(Object holder) {
		STORE.remove(System.identityHashCode(holder));
	}

}
