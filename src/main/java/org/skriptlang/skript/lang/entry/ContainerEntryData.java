package org.skriptlang.skript.lang.entry;

import ch.njol.skript.ScriptLoader;
import ch.njol.skript.config.Node;
import ch.njol.skript.config.SectionNode;
import org.jetbrains.annotations.Nullable;
import org.skriptlang.skript.lang.entry.EntryValidator.EntryValidatorBuilder;

/**
 * An entry data for handling a {@link SectionNode} as the root node of another {@link EntryValidator}.
 * This enables nested entry data validation.
 */
public class ContainerEntryData extends EntryData<EntryContainer> {

	private final EntryValidator entryValidator;

	public ContainerEntryData(String key, boolean optional, EntryValidator entryValidator) {
		super(key, null, optional);
		this.entryValidator = entryValidator;
	}

	public ContainerEntryData(String key, boolean optional, EntryValidatorBuilder validatorBuilder) {
		super(key, null, optional);
		this.entryValidator = validatorBuilder.build();
	}

	public ContainerEntryData(String key, boolean optional, boolean multiple, EntryValidator entryValidator) {
		super(key, null, optional, multiple);
		this.entryValidator = entryValidator;
	}

	public ContainerEntryData(
		String key, boolean optional, boolean multiple, EntryValidatorBuilder validatorBuilder
	) {
		super(key, null, optional, multiple);
		this.entryValidator = validatorBuilder.build();
	}

	public EntryValidator getEntryValidator() {
		return entryValidator;
	}

	@Override
	public @Nullable EntryContainer getValue(Node node) {
		SectionNode section = matchingSection(node);
		return section == null ? null : entryValidator.validate(section);
	}

	@Override
	public boolean canCreateWith(Node node) {
		return getValue(node) != null;
	}

	@Nullable SectionNode matchingSection(Node node) {
		if (!(node instanceof SectionNode section))
			return null;
		String key = node.getKey();
		return key != null && getKey().equalsIgnoreCase(ScriptLoader.replaceOptions(key)) ? section : null;
	}

}
