package org.skriptlang.skript.fabric;

import ch.njol.skript.Skript;
import ch.njol.skript.config.SectionNode;
import ch.njol.skript.config.SimpleNode;
import ch.njol.skript.effects.EffEnchant;
import ch.njol.skript.expressions.ExprAppliedEnchantments;
import ch.njol.skript.expressions.ExprChatFormat;
import ch.njol.skript.expressions.ExprChatRecipients;
import ch.njol.skript.expressions.ExprEnchantItem;
import ch.njol.skript.expressions.ExprEnchantingExpCost;
import ch.njol.skript.expressions.ExprEnchantmentBonus;
import ch.njol.skript.expressions.ExprEnchantmentOffer;
import ch.njol.skript.expressions.ExprEvtInitiator;
import ch.njol.skript.expressions.ExprMendingRepairAmount;
import ch.njol.skript.expressions.ExprMetadata;
import ch.njol.skript.expressions.ExprSpawnEggEntity;
import ch.njol.skript.lang.Effect;
import ch.njol.skript.lang.Expression;
import ch.njol.skript.lang.ParseContext;
import ch.njol.skript.lang.SkriptParser.ParseResult;
import ch.njol.skript.lang.TriggerItem;
import ch.njol.skript.lang.parser.ParserInstance;
import ch.njol.skript.lang.util.SimpleLiteral;
import ch.njol.skript.registrations.Classes;
import ch.njol.util.Kleenean;
import com.mojang.authlib.GameProfile;
import kim.biryeong.skriptFabric.mixin.MappedRegistryAccessor;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.impl.launch.knot.Knot;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.FilterMask;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.ChatVisiblity;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.skriptlang.skript.bukkit.base.types.EnchantmentClassInfo;
import org.skriptlang.skript.fabric.compat.DynamicRegistryUnfreezer;
import org.skriptlang.skript.fabric.compat.EnchantmentType;
import org.skriptlang.skript.fabric.compat.FabricEntitySnapshot;
import org.skriptlang.skript.fabric.compat.FabricEventCompatHandles.*;
import org.skriptlang.skript.fabric.compat.FabricMetadataStore;
import org.skriptlang.skript.fabric.compat.FabricPlayerEventHandles.Chat;
import org.skriptlang.skript.fabric.compat.SkriptFabricEventBridge;
import org.skriptlang.skript.lang.arithmetic.Arithmetics;
import org.skriptlang.skript.lang.arithmetic.Operator;
import org.skriptlang.skript.lang.event.SkriptEvent;
import org.skriptlang.skript.util.event.EventRegistry;

import java.io.File;
import java.net.URI;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static ch.njol.skript.classes.Changer.ChangeMode.*;
import static org.junit.jupiter.api.Assertions.*;

class FabricCompatAuditFixTest {

	private static HolderLookup.Provider registries;
	private static Holder.Reference<Enchantment> sharpness;
	private static Holder.Reference<Enchantment> mending;

	@BeforeAll
	static void bootstrap() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		registries = VanillaRegistries.createWorldLookup();
		BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(registries).forEach(pending -> pending.apply());
		var enchantments = registries.lookupOrThrow(Registries.ENCHANTMENT);
		sharpness = enchantments.getOrThrow(Enchantments.SHARPNESS);
		mending = enchantments.getOrThrow(Enchantments.MENDING);
		SkriptFabricBootstrap.initialize();
		SkriptFabricBootstrap.initialize();
	}

	@AfterEach
	void cleanUp() {
		ParserInstance.get().deleteCurrentEvent();
		EnchantmentClassInfo.setServer(null);
		FabricMetadataStore.clearAll();
	}

	private static SkriptEvent event(Object handle) {
		return new SkriptEvent(handle, null, null, null);
	}

	private static boolean init(Expression<?> expression, Expression<?>... inputs) {
		return expression.init(inputs, 0, Kleenean.FALSE, new ParseResult());
	}

	private static <T> SimpleLiteral<T> literal(T value) {
		return new SimpleLiteral<>(value, false);
	}

	public static class RecordEvent extends Effect {
		static final List<SkriptEvent> seen = new ArrayList<>();
		static Class<?>[] context;

		@Override
		public boolean init(Expression<?>[] args, int pattern, Kleenean delayed, ParseResult result) {
			context = getParser().getCurrentEventClasses();
			return true;
		}

		@Override
		protected void execute(SkriptEvent event) {
			seen.add(event);
		}

		@Override
		public String toString(SkriptEvent event, boolean debug) {
			return "record event";
		}
	}

	@Test
	void allFiveSectionsExecuteOnceAndUnregisterOnUnload() {
		Skript.registerEffect(RecordEvent.class, "record event");
		var stack = new ItemStack(Items.IRON_SWORD);
		var hopper = new SimpleContainer(5);
		checkSection("on enchant prepare", SkriptFabricEventBridge.ENCHANT_PREPARE,
				new EnchantPrepare(null, null, stack, 9, new int[]{1, 4, 9}));
		checkSection("on enchant", SkriptFabricEventBridge.ENCHANT_APPLY,
				new EnchantApply(null, null, stack, new LinkedHashMap<>(), 4));
		checkSection("on mending", SkriptFabricEventBridge.MENDING, new Mending(null, stack, 3, 8));
		var move = new InventoryMove(null, stack, hopper, new SimpleContainer(1), hopper);
		checkSection("on inventory move", SkriptFabricEventBridge.INVENTORY_MOVE, move);
		assertSame(hopper, new ExprEvtInitiator().getSingle(event(move)));
		checkSection("on chat", SkriptFabricEventBridge.CHAT, new Chat(null, "hi", Chat.DEFAULT_FORMAT, new HashSet<>()));
	}

	private static void checkSection(String pattern, EventRegistry<SkriptEvent> registry, Object handle) {
		SectionNode section = new SectionNode(pattern);
		section.add(new SimpleNode("record event"));
		var script = ch.njol.skript.lang.SkriptEvent.parse(pattern, section, null);
		assertNotNull(script, pattern);
		var context = event(handle);
		RecordEvent.seen.clear();
		try {
			assertTrue(script.load());
			assertTrue(script.postLoad());
			assertArrayEquals(new Class<?>[]{handle.getClass()}, RecordEvent.context);
			assertTrue(script.check(context));
			assertFalse(script.check(SkriptEvent.EMPTY));
			registry.fire(context);
			assertEquals(List.of(context), RecordEvent.seen);
			assertTrue(script.load());
			registry.fire(context);
			assertEquals(2, RecordEvent.seen.size());
		} finally {
			script.unload();
		}
		registry.fire(context);
		assertEquals(2, RecordEvent.seen.size());
		RecordEvent.seen.clear();
	}

	@Test
	void eventExpressionsRejectEveryUnrelatedContext() {
		Map<Expression<?>, List<Class<?>>> contexts = Map.of(
				new ExprChatFormat(), List.of(Chat.class),
				new ExprChatRecipients(), List.of(Chat.class),
				new ExprEnchantItem(), List.of(EnchantApply.class, EnchantPrepare.class),
				new ExprEnchantmentBonus(), List.of(EnchantPrepare.class),
				new ExprEnchantmentOffer(), List.of(EnchantPrepare.class),
				new ExprAppliedEnchantments(), List.of(EnchantApply.class),
				new ExprEnchantingExpCost(), List.of(EnchantApply.class),
				new ExprMendingRepairAmount(), List.of(Mending.class),
				new ExprEvtInitiator(), List.of(InventoryMove.class));
		for (var pair : contexts.entrySet()) {
			ParserInstance.get().deleteCurrentEvent();
			assertTrue(init(pair.getKey()));
			for (Class<?> type : List.of(Chat.class, EnchantPrepare.class, EnchantApply.class, Mending.class,
					InventoryMove.class, Object.class, String.class)) {
				ParserInstance.get().setCurrentEvent("context", type);
				assertEquals(pair.getValue().contains(type), init(pair.getKey()), pair.getKey().getClass().getName());
			}
		}
	}

	@Test
	void chatSubstitutesOnceAndResetsWithNoDelta() {
		var chat = new Chat(null, "msg %1$s %%", Chat.DEFAULT_FORMAT, new HashSet<>());
		var format = new ExprChatFormat();
		var event = event(chat);
		format.change(event, new Object[]{"[sender] 100% [msg] %2$s"}, SET);
		assertEquals("[player] 100% [message] %2$s", format.getSingle(event));
		assertEquals("name %2$s 100% msg %1$s %% %2$s", chat.formatMessage("name %2$s"));
		format.change(event, null, RESET);
		assertEquals(Chat.DEFAULT_FORMAT, chat.format());
		chat.setFormat("%%%1$s:%2$s%%");
		assertEquals("%x:msg %1$s %%%", chat.formatMessage("x"));
		format.change(event, new Object[0], RESET);
		assertEquals("<[player]> [message]", format.getSingle(event));
	}

	@Test
	void prepareRetainsOffersAndBothHandlesReplaceTheStackWithoutAliasing() {
		var old = new ItemStack(Items.IRON_SWORD);
		int[] costs = {2, 8, 21};
		var prepare = SkriptFabricEventBridge.dispatchEnchantPrepare(null, null, old, 12, costs);
		Arrays.fill(costs, 0);
		assertArrayEquals(new Long[]{2L, 8L, 21L}, offers(prepare));
		assertEquals(12L, new ExprEnchantmentBonus().getSingle(event(prepare)));
		var replacement = new ItemStack(Items.BOOK, 17);
		var apply = SkriptFabricEventBridge.dispatchEnchantApply(null, null, old, new LinkedHashMap<>(), 21);
		for (Enchant handle : List.of(prepare, apply)) {
			var item = new ExprEnchantItem();
			item.change(event(handle), new Object[]{replacement}, SET);
			assertTrue(handle.item().is(Items.BOOK));
			assertNotSame(replacement, handle.item());
			assertSame(handle.item(), item.getSingle(event(handle)));
			assertEquals(1, handle.item().getCount());
			assertEquals(17, replacement.getCount());
			assertTrue(old.is(Items.IRON_SWORD));
		}
	}

	private static Long[] offers(EnchantPrepare handle) {
		var offers = new ExprEnchantmentOffer();
		assertTrue(init(offers));
		return offers.getArray(event(handle));
	}

	@Test
	void mendingResetsToCalculatedRepairAndCostsUseNumbers() {
		var item = new ItemStack(Items.DIAMOND_SWORD);
		item.setDamageValue(40);
		var mend = new Mending(null, item, 7, 20);
		var repair = new ExprMendingRepairAmount();
		repair.change(event(mend), new Object[]{2L}, ADD);
		assertEquals(9, mend.repairAmount());
		repair.change(event(mend), new Object[]{9}, REMOVE);
		assertEquals(0, mend.repairAmount());
		repair.change(event(mend), null, RESET);
		assertEquals(7, mend.repairAmount());
		var apply = new EnchantApply(null, null, item, new HashMap<>(), 30);
		var cost = new ExprEnchantingExpCost();
		cost.change(event(apply), new Object[]{5L}, SET);
		cost.change(event(apply), new Object[]{3}, ADD);
		cost.change(event(apply), new Object[]{1.0}, REMOVE);
		assertEquals(7L, cost.getSingle(event(apply)));
	}

	@Test
	void malformedChangesLeaveValuesUntouched() {
		ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
		ItemStack egg = new ItemStack(Items.PIG_SPAWN_EGG);
		var apply = new EnchantApply(null, null, sword, new HashMap<>(Map.of(sharpness, 3)), 7);
		var chat = new Chat(null, "msg", "format", new HashSet<>());
		var mend = new Mending(null, sword, 3, 2);
		var eggs = new ExprSpawnEggEntity();
		assertTrue(init(eggs, literal(egg)));
		var metadata = new ExprMetadata<>();
		assertTrue(init(metadata, literal("key"), literal(sword)));
		for (Object[] invalid : new Object[][]{null, {}, {null}, {new Object()}}) {
			new ExprChatFormat().change(event(chat), invalid, SET);
			new ExprEnchantItem().change(event(apply), invalid, SET);
			new ExprAppliedEnchantments().change(event(apply), invalid, SET);
			new ExprMendingRepairAmount().change(event(mend), invalid, SET);
			new ExprEnchantingExpCost().change(event(apply), invalid, SET);
			eggs.change(SkriptEvent.EMPTY, invalid, SET);
			metadata.change(SkriptEvent.EMPTY, invalid, ADD);
			if (invalid == null || invalid.length == 0 || invalid[0] == null)
				metadata.change(SkriptEvent.EMPTY, invalid, SET);
		}
		assertSame(sword, apply.item());
		assertEquals(Map.of(sharpness, 3), apply.enchantments());
		assertEquals(7, apply.expLevelCost());
		assertEquals(3, mend.repairAmount());
		assertEquals("format", chat.format());
		assertSame(EntityTypes.PIG, eggs.getSingle(SkriptEvent.EMPTY).getEntityType());
		assertFalse(FabricMetadataStore.has(sword, "key"));
	}

	@Test
	void typedAndRawEnchantmentsResolveToTheActualRegistryHolder() {
		EnchantmentClassInfo.setRegistries(registries);
		assertSame(sharpness.value(), Classes.parse("Sharpness", Enchantment.class, ParseContext.CONFIG));
		var typed = Classes.parse("minecraft:sharpness 4", EnchantmentType.class, ParseContext.DEFAULT);
		assertNotNull(typed);
		assertSame(sharpness, typed.toInstance().enchantment());
		assertSame(sharpness, new EnchantmentType(sharpness.value(), 2).toInstance(registries).enchantment());
		assertNull(Classes.parse("unknown_type 2", EnchantmentType.class, ParseContext.DEFAULT));
		assertNull(Classes.parse("sharpness 256", EnchantmentType.class, ParseContext.DEFAULT));
		var other = VanillaRegistries.createWorldLookup();
		var active = other.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SHARPNESS);
		assertNotSame(sharpness, active);
		assertSame(active, typed.toInstance(other).enchantment());
		EnchantmentClassInfo.setServer(null);
		assertNull(new EnchantmentType(sharpness.value(), 2).toInstance());
		assertSame(sharpness, typed.toInstance().enchantment());
	}

	@Test
	void appliedEnchantmentsValidateWholeReplacementAndSupportAllChanges() {
		EnchantmentClassInfo.setRegistries(registries);
		Map<Holder<Enchantment>, Integer> map = new LinkedHashMap<>(Map.of(mending, 1));
		var apply = new EnchantApply(null, null, new ItemStack(Items.IRON_SWORD), map, 30);
		var event = event(apply);
		var expression = new ExprAppliedEnchantments();
		assertTrue(Arrays.asList(expression.acceptChange(SET)).contains(EnchantmentType[].class));
		expression.change(event, new Object[]{"sharpness 3", "not_an_enchant"}, SET);
		assertEquals(Map.of(mending, 1), map);
		expression.change(event, new Object[]{new EnchantmentType(sharpness, -1)}, SET);
		assertEquals(Map.of(mending, 1), map);
		expression.change(event, new Object[]{new EnchantmentType(sharpness.value(), 4)}, SET);
		assertEquals(Map.of(sharpness, 4), map);
		assertArrayEquals(new String[]{"minecraft:sharpness 4"}, expression.getArray(event));
		expression.change(event, new Object[]{"mending", "minecraft:sharpness 3"}, ADD);
		assertEquals(Map.of(sharpness, 3, mending, 1), map);
		expression.change(event, new Object[]{new EnchantmentType(sharpness, 3)}, REMOVE);
		assertEquals(Map.of(mending, 1), map);
		expression.change(event, new Object[]{mending.value()}, REMOVE);
		assertTrue(map.isEmpty());
		expression.change(event, new Object[]{"sharpness 2"}, SET);
		assertEquals(Map.of(sharpness, 2), map);
		expression.change(event, null, DELETE);
		assertTrue(map.isEmpty());
	}

	@Test
	void enchantEffectChecksDeclaredTypesAndIndividualRuntimeValues() {
		var sword = new ItemStack(Items.DIAMOND_SWORD);
		var type = new EnchantmentType(sharpness, 4);
		var effect = new EffEnchant();
		assertFalse(effect.init(new Expression<?>[]{literal("bad"), literal(type)}, 0, Kleenean.FALSE, new ParseResult()));
		assertFalse(effect.init(new Expression<?>[]{literal(sword), literal("bad")}, 0, Kleenean.FALSE, new ParseResult()));
		assertFalse(effect.init(new Expression<?>[]{literal(sword)}, 0, Kleenean.FALSE, new ParseResult()));
		assertFalse(effect.init(new Expression<?>[]{null}, 1, Kleenean.FALSE, new ParseResult()));
		assertTrue(effect.init(new Expression<?>[]{mixed(ItemStack.class, sword), mixed(EnchantmentType.class, type)},
				0, Kleenean.FALSE, new ParseResult()));
		assertTrue(TriggerItem.walk(effect, SkriptEvent.EMPTY));
		assertEquals(4, sword.getEnchantments().getLevel(sharpness));
		assertTrue(effect.init(new Expression<?>[]{literal(sword)}, 1, Kleenean.FALSE, new ParseResult()));
		assertTrue(TriggerItem.walk(effect, SkriptEvent.EMPTY));
		assertTrue(sword.getEnchantments().isEmpty());
	}

	private static Expression<?> mixed(Class<?> type, Object value) {
		return new ch.njol.skript.lang.util.SimpleExpression<Object>() {
			@Override protected Object[] get(SkriptEvent event) { return new Object[]{null, "bad", value}; }
			@Override public Class<?> getReturnType() { return type; }
			@Override public boolean isSingle() { return false; }
		};
	}

	@Test
	void arithmeticDefaultsPreserveNumericTypesAndWorkFromMissingMetadata() {
		for (Class<?> type : List.of(Number.class, Long.class, Double.class, Integer.class)) {
			assertTrue(Arithmetics.exactOperationExists(Operator.ADDITION, type, type));
			assertTrue(Arithmetics.exactOperationExists(Operator.SUBTRACTION, type, type));
			assertEquals(0.0, ((Number) Arithmetics.getDefaultValue(type)).doubleValue());
		}
		var holder = new Object();
		var metadata = new ExprMetadata<>();
		assertTrue(init(metadata, literal("score"), literal(holder)));
		metadata.change(SkriptEvent.EMPTY, new Object[]{7L}, ADD);
		assertEquals(7L, metadata.getSingle(SkriptEvent.EMPTY));
		metadata.change(SkriptEvent.EMPTY, new Object[]{3L}, REMOVE);
		assertEquals(4L, metadata.getSingle(SkriptEvent.EMPTY));
		assertEquals(9_007_199_254_740_993L, Arithmetics.calculate(Operator.ADDITION,
				9_007_199_254_740_992L, 1, Number.class));
		metadata.change(SkriptEvent.EMPTY, new Object[]{0.25}, ADD);
		assertEquals(4.25, metadata.getSingle(SkriptEvent.EMPTY));
		metadata.change(SkriptEvent.EMPTY, null, DELETE);
		metadata.change(SkriptEvent.EMPTY, new Object[]{3}, REMOVE);
		assertEquals(-3, metadata.getSingle(SkriptEvent.EMPTY));
	}

	@Test
	void pluralMetadataChangesKeepEachHolderAndKeyIncludingHoles() {
		Object a = new String("equal");
		Object b = new String("equal");
		FabricMetadataStore.set(a, "one", 1);
		FabricMetadataStore.set(a, "two", 2);
		FabricMetadataStore.set(b, "two", 3);
		var metadata = new ExprMetadata<>();
		assertTrue(init(metadata, new SimpleLiteral<>(new String[]{"one", "two"}, String.class, true),
				new SimpleLiteral<>(new Object[]{a, b}, Object.class, true)));
		var converted = metadata.getConvertedExpression(Integer.class);
		converted.changeInPlace(SkriptEvent.EMPTY, n -> n == 2 ? null : n * 10, true);
		assertArrayEquals(new Object[]{10, 2, 30}, metadata.getArray(SkriptEvent.EMPTY));
		assertFalse(FabricMetadataStore.has(b, "one"));
		FabricMetadataStore.clear(a);
		assertEquals(30, FabricMetadataStore.get(b, "two"));
		FabricMetadataStore.clearAll();
		assertFalse(FabricMetadataStore.has(b, "two"));
	}

	@Test
	void queuedWeakIdentityKeysAreRemovedWithoutWaitingForAGcCycle() throws Exception {
		Object holder = new Object();
		FabricMetadataStore.set(holder, "key", 1);
		var field = FabricMetadataStore.class.getDeclaredField("store");
		field.setAccessible(true);
		var store = (Map<?, ?>) field.get(null);
		var weak = assertInstanceOf(java.lang.ref.WeakReference.class, store.keySet().iterator().next());
		assertSame(holder, weak.get());
		// Simulate GC clearing and queuing the key without timing-dependent System.gc() assertions.
		assertTrue(weak.enqueue());
		assertFalse(FabricMetadataStore.has(holder, "key"));
		assertTrue(store.isEmpty());
	}

	@Test
	void metadataWritesAndLastKeyRemovalCannotDetachOtherWrites() throws Exception {
		Object holder = new Object();
		try (var pool = Executors.newFixedThreadPool(4)) {
			var tasks = new ArrayList<java.util.concurrent.Future<?>>();
			for (int i = 0; i < 4; i++) {
				String key = "worker" + i;
				tasks.add(pool.submit(() -> {
					for (int round = 0; round < 1000; round++) {
						FabricMetadataStore.set(holder, key, round);
						assertEquals(round, FabricMetadataStore.get(holder, key));
						FabricMetadataStore.remove(holder, key);
					}
				}));
			}
			for (var task : tasks) task.get(10, TimeUnit.SECONDS);
		}
		for (int i = 0; i < 4; i++) assertFalse(FabricMetadataStore.has(holder, "worker" + i));
	}

	@Test
	void snapshotNormalizesIdAndSanitizesNestedEggDataWithoutModifyingSource() {
		CompoundTag root = passengerTree(2);
		var snapshot = FabricEntitySnapshot.of(root, EntityTypes.COW);
		assertEquals("minecraft:cow", snapshot.getData().getStringOr("id", ""));
		assertEquals("minecraft:pig", root.getStringOr("id", ""));
		ItemStack egg = new ItemStack(Items.PIG_SPAWN_EGG);
		var eggs = new ExprSpawnEggEntity();
		assertTrue(init(eggs, literal(egg)));
		eggs.change(SkriptEvent.EMPTY, new Object[]{snapshot}, SET);
		var data = egg.get(DataComponents.ENTITY_DATA);
		assertNotNull(data);
		assertSame(EntityTypes.COW, data.type());
		var sanitized = data.copyTagWithoutId();
		var original = snapshot.getData();
		for (int depth = 2; depth >= 0; depth--) {
			assertEquals(depth, sanitized.getIntOr("depth", -1));
			for (String key : List.of("UUID", "Pos", "Motion", "Rotation")) {
				assertFalse(sanitized.contains(key));
				assertTrue(original.contains(key));
			}
			if (depth > 0) {
				original = (CompoundTag) original.getListOrEmpty("Passengers").getFirst();
				sanitized = (CompoundTag) sanitized.getListOrEmpty("Passengers").getFirst();
				assertEquals("minecraft:pig", sanitized.getStringOr("id", ""));
			}
		}
	}

	private static CompoundTag passengerTree(int depth) {
		var tag = new CompoundTag();
		tag.putString("id", "minecraft:pig");
		tag.putInt("depth", depth);
		for (String key : List.of("UUID", "Pos", "Motion", "Rotation")) tag.putString(key, "data");
		if (depth > 0) {
			var passengers = new ListTag();
			passengers.add(passengerTree(depth - 1));
			tag.put("Passengers", passengers);
		}
		return tag;
	}

	@Test
	void inPlaceEggChangesStayWithTheCorrespondingStack() {
		var cow = new ItemStack(Items.COW_SPAWN_EGG);
		var pig = new ItemStack(Items.PIG_SPAWN_EGG);
		var sword = new ItemStack(Items.IRON_SWORD);
		var eggs = new ExprSpawnEggEntity();
		assertTrue(init(eggs, new SimpleLiteral<>(new ItemStack[]{cow, sword, pig}, ItemStack.class, true)));
		eggs.changeInPlace(SkriptEvent.EMPTY, s -> FabricEntitySnapshot.of(new CompoundTag(),
				s.getEntityType() == EntityTypes.COW ? EntityTypes.SHEEP : EntityTypes.CHICKEN));
		assertSame(EntityTypes.SHEEP, cow.get(DataComponents.ENTITY_DATA).type());
		assertSame(EntityTypes.CHICKEN, pig.get(DataComponents.ENTITY_DATA).type());
		assertFalse(sword.has(DataComponents.ENTITY_DATA));
	}

	// Knot and Minecraft both have process-global state. Exercise transformed code in a fresh,
	// temporary world, independent of the untransformed classes used by the expression tests.
	@Test
	void fabricServerAppliesMixinsAndRunsTransactions(@TempDir Path directory) throws Exception {
		String classpath = System.getProperty("java.class.path");
		if (getClass().getClassLoader() instanceof URLClassLoader loader) {
			classpath = Arrays.stream(loader.getURLs()).map(url -> Path.of(URI.create(url.toString())).toString())
					.collect(Collectors.joining(File.pathSeparator));
		}
		String group = Path.of(SkriptFabric.class.getProtectionDomain().getCodeSource().getLocation().toURI())
				+ File.pathSeparator + Path.of(SkriptFabric.class.getResource("/skript-fabric.mixins.json").toURI()).getParent()
				+ File.pathSeparator + Path.of(getClass().getProtectionDomain().getCodeSource().getLocation().toURI());
		Path log = directory.resolve("audit.log");
		Process process = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
				"-Xmx1G", "-Dfabric.development=true", "-Dfabric.classPathGroups=" + group,
				"-cp", classpath, ServerProbe.class.getName())
				.directory(directory.toFile()).redirectErrorStream(true).redirectOutput(log.toFile()).start();
		try {
			assertTrue(process.waitFor(120, TimeUnit.SECONDS), "Fabric server probe timed out");
			String output = Files.readString(log);
			assertEquals(0, process.exitValue(), output);
			assertTrue(output.contains("Fabric transactions passed"), output);
		} finally {
			if (process.isAlive()) process.destroyForcibly();
		}
	}

	public static final class ServerProbe {
		public static void main(String[] args) throws Exception {
			var loader = new Knot(EnvType.SERVER).init(new String[]{"nogui"});
			Class.forName(ServerChecks.class.getName(), true, loader).getMethod("run").invoke(null);
		}
	}

	public static final class ServerChecks {
		public static void run() throws Exception {
			SharedConstants.tryDetectVersion();
			Bootstrap.bootStrap();
			net.fabricmc.loader.impl.game.minecraft.Hooks.startServer(new File("."), null);
			// Fabric delays the built-in freeze until after mod entrypoints in server Main.
			BuiltInRegistries.bootStrap();
			var access = LevelStorageSource.createDefault(Path.of(".")).createAccess("audit");
			try (var server = GameTestServer.create(Thread.currentThread(), access,
					ServerPacksSource.createPackRepository(access), Optional.empty(), false, 1)) {
				var init = GameTestServer.class.getDeclaredMethod("initServer");
				init.setAccessible(true);
				assertEquals(true, init.invoke(server));
				ServerLevel level = server.overworld();
				var player = new ServerPlayer(server, level, new GameProfile(UUID.randomUUID(), "Audit"), ClientInformation.createDefault());
				var registry = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
				var accessor = assertInstanceOf(MappedRegistryAccessor.class, registry);
				assertTrue(accessor.skript$isFrozen());
				DynamicRegistryUnfreezer.unfreeze(registry);
				assertFalse(accessor.skript$isFrozen());
				DynamicRegistryUnfreezer.refreeze(registry);
				assertTrue(accessor.skript$isFrozen());
				var listener = new RecordingListener(player);
				player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
				checkHopper(level);
				checkSnapshots(level);
				checkMending(level, player);
				checkEnchanting(level, player);
				checkChat(level, player, listener);
				FabricMetadataStore.set(player, "key", 7);
				net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPING.invoker().onServerStopping(server);
				assertFalse(FabricMetadataStore.has(player, "key"));
			} finally {
				net.minecraft.util.Util.shutdownExecutors();
			}
			System.out.println("Fabric transactions passed");
		}

		private static void checkHopper(ServerLevel level) {
			var pos = new BlockPos(0, 90, 0);
			level.setBlockAndUpdate(pos, Blocks.HOPPER.defaultBlockState());
			level.setBlockAndUpdate(pos.above(), Blocks.BARREL.defaultBlockState());
			level.setBlockAndUpdate(pos.below(), Blocks.BARREL.defaultBlockState());
			var hopper = (HopperBlockEntity) level.getBlockEntity(pos);
			var top = (net.minecraft.world.Container) level.getBlockEntity(pos.above());
			var bottom = (net.minecraft.world.Container) level.getBlockEntity(pos.below());
			top.setItem(0, new ItemStack(Items.APPLE, 3));
			var moves = new ArrayList<InventoryMove>();
			SkriptFabricEventBridge.INVENTORY_MOVE.register(e -> moves.add((InventoryMove) e.handle()));
			assertTrue(HopperBlockEntity.suckInItems(level, hopper));
			top.clearContent();
			for (int tick = 0; tick < 8; tick++)
				HopperBlockEntity.pushItemsTick(level, pos, level.getBlockState(pos), hopper);
			assertEquals(2, moves.size());
			assertSame(top, moves.getFirst().source());
			assertSame(hopper, moves.getFirst().destination());
			assertSame(hopper, moves.getLast().source());
			assertSame(bottom, moves.getLast().destination());
			for (var move : moves) {
				assertSame(hopper, move.initiator());
				assertTrue(move.item().is(Items.APPLE));
				assertEquals(1, move.item().getCount());
				assertNotSame(bottom.getItem(0), move.item());
			}
		}

		private static void checkSnapshots(ServerLevel level) {
			var pig = EntityTypes.PIG.create(level, EntitySpawnReason.COMMAND);
			var chicken = EntityTypes.CHICKEN.create(level, EntitySpawnReason.COMMAND);
			pig.setPos(0, 95, 0);
			assertTrue(chicken.startRiding(pig, true, false));
			assertTrue(level.tryAddFreshEntityWithPassengers(pig));
			assertNotNull(FabricEntitySnapshot.of(chicken));
			var snapshot = FabricEntitySnapshot.of(pig);
			assertNotNull(snapshot);
			var spawned = snapshot.spawn(level);
			assertNotNull(spawned);
			assertNotEquals(pig.getUUID(), spawned.getUUID());
			assertNotNull(spawned.getFirstPassenger());
			assertNotEquals(chicken.getUUID(), spawned.getFirstPassenger().getUUID());
			assertSame(spawned.getFirstPassenger(), level.getEntity(spawned.getFirstPassenger().getUUID()));
			assertNotNull(snapshot.spawn(level));
		}

		private static void checkMending(ServerLevel level, ServerPlayer player) {
			var sword = new ItemStack(Items.IRON_SWORD);
			sword.setDamageValue(20);
			sword.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.MENDING), 1);
			player.setItemSlot(EquipmentSlot.MAINHAND, sword);
			var repairs = new ArrayList<Mending>();
			SkriptFabricEventBridge.MENDING.register(e -> {
				var handle = (Mending) e.handle();
				assertSame(sword, handle.item());
				repairs.add(handle);
				handle.setRepairAmount(switch (repairs.size()) {
					case 1 -> 4;
					case 2 -> 0;
					default -> 1;
				});
			});
			var orb = new ExperienceOrb(level, 0, 90, 0, 5);
			player.takeXpDelay = 1;
			orb.playerTouch(player);
			assertTrue(repairs.isEmpty());
			player.takeXpDelay = 0;
			int before = player.totalExperience;
			orb.playerTouch(player);
			assertEquals(10, repairs.getFirst().originalRepairAmount());
			assertEquals(16, sword.getDamageValue());
			assertEquals(3, player.totalExperience - before);
			assertEquals(2, repairs.size());
			assertEquals(3, repairs.getLast().orbExperience());
			player.takeXpDelay = 0;
			new ExperienceOrb(level, 0, 90, 0, 1).playerTouch(player);
			assertEquals(3, repairs.size());
			assertEquals(15, sword.getDamageValue());
			assertEquals(4, player.totalExperience - before);
		}

		private static void checkEnchanting(ServerLevel level, ServerPlayer player) {
			var pos = new BlockPos(4, 90, 4);
			level.setBlockAndUpdate(pos, Blocks.ENCHANTING_TABLE.defaultBlockState());
			level.setBlockAndUpdate(pos.offset(2, 0, 0), Blocks.BOOKSHELF.defaultBlockState());
			var menu = new EnchantmentMenu(1, player.getInventory(), ContainerLevelAccess.create(level, pos));
			var prepares = new ArrayList<EnchantPrepare>();
			var applied = new ArrayList<EnchantApply>();
			var sharpness = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SHARPNESS);
			SkriptFabricEventBridge.ENCHANT_PREPARE.register(e -> {
				var prepare = (EnchantPrepare) e.handle();
				prepares.add(prepare);
				prepare.setItem(new ItemStack(Items.DIAMOND_SWORD));
			});
			int[] displayed = {0};
			java.util.function.Consumer<SkriptEvent> modify = e -> {
				var apply = (EnchantApply) e.handle();
				applied.add(apply);
				assertFalse(apply.enchantments().isEmpty());
				displayed[0] = apply.expLevelCost();
				apply.setExpLevelCost(7);
				apply.setItem(new ItemStack(Items.BOOK, 4));
				apply.enchantments().clear();
				apply.enchantments().put(sharpness, 4);
			};
			SkriptFabricEventBridge.ENCHANT_APPLY.register(modify);
			menu.getSlot(1).set(new ItemStack(Items.LAPIS_LAZULI, 3));
			menu.getSlot(0).set(new ItemStack(Items.APPLE));
			assertTrue(prepares.isEmpty());
			// Slot.set marks the container dirty twice. Exercise one vanilla slotsChanged call.
			menu.getSlot(0).container.setItem(0, new ItemStack(Items.IRON_SWORD));
			assertEquals(1, prepares.size());
			assertEquals(1, prepares.getFirst().bonus());
			assertSame(player, prepares.getFirst().player());
			assertTrue(menu.getSlot(0).getItem().is(Items.DIAMOND_SWORD));
			menu.slotsChanged(new SimpleContainer(2));
			assertEquals(1, prepares.size());
			assertFalse(menu.clickMenuButton(player, 0));
			assertTrue(applied.isEmpty());
			player.setExperienceLevels(40);
			int cost = menu.costs[0];
			assertTrue(cost > 0);
			assertTrue(menu.clickMenuButton(player, 0));
			assertEquals(cost, displayed[0]);
			assertEquals(1, applied.size());
			assertEquals(33, player.experienceLevel);
			assertEquals(2, menu.getSlot(1).getItem().getCount());
			var result = menu.getSlot(0).getItem();
			assertTrue(result.is(Items.ENCHANTED_BOOK));
			assertEquals(1, result.getCount());
			assertEquals(4, result.get(DataComponents.STORED_ENCHANTMENTS).getLevel(sharpness));
			// A stale nonzero offer can pass the button checks while producing no enchantments.
			menu.getSlot(0).container.setItem(0, new ItemStack(Items.APPLE));
			menu.costs[0] = 1;
			assertTrue(menu.clickMenuButton(player, 0));
			assertEquals(1, applied.size());
			assertEquals(33, player.experienceLevel);
			assertEquals(2, menu.getSlot(1).getItem().getCount());
			SkriptFabricEventBridge.ENCHANT_APPLY.unregister(modify);
			menu.getSlot(0).container.setItem(0, new ItemStack(Items.DIAMOND_SWORD));
			java.util.function.Consumer<SkriptEvent> delete = e -> new ExprAppliedEnchantments().change(e, null, DELETE);
			SkriptFabricEventBridge.ENCHANT_APPLY.register(delete);
			assertTrue(menu.clickMenuButton(player, 0));
			assertTrue(menu.getSlot(0).getItem().getEnchantments().isEmpty());
			assertEquals(33, player.experienceLevel);
			assertEquals(2, menu.getSlot(1).getItem().getCount());
			SkriptFabricEventBridge.ENCHANT_APPLY.unregister(delete);
			assertTrue(menu.clickMenuButton(player, 0));
			assertFalse(menu.getSlot(0).getItem().getEnchantments().isEmpty());
			assertEquals(32, player.experienceLevel);
			assertEquals(1, menu.getSlot(1).getItem().getCount());
		}

		private static final class RecordingListener extends ServerGamePacketListenerImpl {
			private final List<String> messages = new ArrayList<>();

			RecordingListener(ServerPlayer player) {
				super(player.level().getServer(), new Connection(PacketFlow.SERVERBOUND), player,
						CommonListenerCookie.createInitial(player.getGameProfile(), false));
			}

			@Override
			public void sendPlayerChatMessage(PlayerChatMessage message, ChatType.Bound type) {
				messages.add(type.decorate(message.decoratedContent()).getString());
			}
		}

		private static void checkChat(ServerLevel level, ServerPlayer sender, RecordingListener listener) throws Exception {
			var defaults = ClientInformation.createDefault();
			var filtered = new ClientInformation("en_us", 8, ChatVisiblity.FULL, true, 0,
					defaults.mainHand(), true, true, defaults.particleStatus());
			var other = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "Listener"), filtered);
			var receiver = new RecordingListener(other);
			var players = level.getServer().getPlayerList().getPlayers();
			players.addAll(List.of(sender, other));
			try {
				SkriptFabricEventBridge.CHAT.register(e -> {
					var chat = (Chat) e.handle();
					chat.setCancelled("cancel".equals(chat.message()));
					new ExprChatRecipients().change(e, new Object[]{sender}, REMOVE);
					chat.setFormat("%1$s 100%% %2$s");
					chat.setMessage("changed");
				});
				var broadcast = ServerGamePacketListenerImpl.class.getDeclaredMethod("broadcastChatMessage", PlayerChatMessage.class);
				broadcast.setAccessible(true);
				var throttler = ServerGamePacketListenerImpl.class.getDeclaredField("chatSpamThrottler");
				throttler.setAccessible(true);
				var counter = throttler.get(listener);
				var count = counter.getClass().getDeclaredField("count");
				count.setAccessible(true);
				var message = PlayerChatMessage.unsigned(sender.getUUID(), "hello");
				broadcast.invoke(listener, message);
				assertEquals(List.of("Audit 100% changed"), receiver.messages);
				assertTrue(listener.messages.isEmpty());
				int after = count.getInt(counter);
				assertTrue(after > 0);
				broadcast.invoke(listener, PlayerChatMessage.unsigned(sender.getUUID(), "cancel"));
				assertTrue(count.getInt(counter) > after);
				broadcast.invoke(listener, message.filter(FilterMask.FULLY_FILTERED));
				assertEquals(1, receiver.messages.size());
				other.updateOptions(new ClientInformation("en_us", 8, ChatVisiblity.HIDDEN, true, 0,
						defaults.mainHand(), false, true, defaults.particleStatus()));
				broadcast.invoke(listener, message);
				assertEquals(1, receiver.messages.size());
			} finally {
				players.removeAll(List.of(sender, other));
			}
		}
	}
}
