package org.skriptlang.skript.lang.properties;

import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;
import org.skriptlang.skript.lang.properties.handlers.base.PropertyHandler;

import java.util.AbstractMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * A map of property handlers for different classes. Useful for storing which classes have which property handlers.
 * Caches the closest matching class for faster lookup.
 *
 * @param <Handler> The type of PropertyHandler.
 */
@ApiStatus.Experimental
public class PropertyMap<Handler extends PropertyHandler<?>> extends AbstractMap<Class<?>, Property.PropertyInfo<Handler>> {

	private final Map<Class<?>, Property.PropertyInfo<Handler>> registered = new HashMap<>();
	// Caching the resolved key keeps replacements through Map.Entry visible.
	private final Map<Class<?>, Class<?>> resolved = new HashMap<>();

	@Override
	public Set<Entry<Class<?>, Property.PropertyInfo<Handler>>> entrySet() {
		return registered.entrySet();
	}

	@Override
	public Property.PropertyInfo<Handler> get(Object key) {
		return registered.get(key);
	}

	@Override
	public Property.PropertyInfo<Handler> put(Class<?> key, Property.PropertyInfo<Handler> info) {
		resolved.clear();
		return registered.put(key, info);
	}

	@Override
	public Property.PropertyInfo<Handler> remove(Object key) {
		resolved.clear();
		return registered.remove(key);
	}

	@Override
	public void clear() {
		resolved.clear();
		registered.clear();
	}

	/**
	 * Get the appropriate handler for the given input class.
	 * This method will find the closest matching class in the map that is assignable from the actual class.
	 * The result is cached for faster lookup next time.
	 *
	 * @param inputClass the class to get the handler for
	 * @return the handler for the given class, or null if no handler is found
	 */
	public @Nullable Handler getHandler(Class<?> inputClass) {
		var info = get(inputClass);
		return info == null ? null : info.handler();
	}

	/**
	 * Get the property info for the given actual class.
	 * This method will find the closest matching class in the map that is assignable from the actual class.
	 * The result is cached for faster lookup next time.
	 *
	 * @param actualClass The actual class to get the property info for.
	 * @return The property info for the given class, or null if no property info is found.
	 */
	public @Nullable Property.PropertyInfo<Handler> get(Class<?> actualClass) {
		return registered.get(resolve(actualClass));
	}

	@Nullable Class<?> resolve(Class<?> actualClass) {
		if (registered.containsKey(actualClass))
			return actualClass;
		if (resolved.containsKey(actualClass)) {
			Class<?> cached = resolved.get(actualClass);
			// A collection view may have removed the cached key.
			if (cached == null || registered.containsKey(cached))
				return cached;
		}

		Class<?> closestClass = null;
		for (Class<?> candidateClass : registered.keySet()) {
			// need to make sure we get the closest match
			if (candidateClass.isAssignableFrom(actualClass)) {
				if (closestClass == null || closestClass.isAssignableFrom(candidateClass)) {
					closestClass = candidateClass;
				}
			}
		}

		resolved.put(actualClass, closestClass);
		return closestClass;
	}

}
