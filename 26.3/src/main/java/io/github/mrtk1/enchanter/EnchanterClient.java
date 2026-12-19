package io.github.mrtk1.enchanter;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.level.GameType;

import java.util.Locale;
import java.util.function.Predicate;

/**
 * Enchanter - client-side /enchanter komutu.
 *
 * <p>Sadece Yaratıcı modda çalışır; hem singleplayer hem multiplayer'da
 * sunucuya ek kurulum gerektirmeden çalışır (komutlar istemci tarafında
 * kayıtlıdır ve eşya değişikliği yaratıcı slot paketi ile senkronize edilir).
 */
public class EnchanterClient implements ClientModInitializer {

	/**
	 * InventoryMenu slot numarası eşlemesi: hotbar slotları 36-44 aralığındadır.
	 * {@code ServerboundSetCreativeModeSlotPacket} bu slot numarasını bekler.
	 */
	private static final int HOTBAR_MENU_SLOT_OFFSET = 36;

	private static final Identifier BINDING_CURSE = Identifier.withDefaultNamespace("binding_curse");
	private static final Identifier VANISHING_CURSE = Identifier.withDefaultNamespace("vanishing_curse");
	private static final Identifier BLAST_PROTECTION = Identifier.withDefaultNamespace("blast_protection");

	/** Yazım tamamlama: kayıtlı tüm büyü kimlikleri. */
	private static final SuggestionProvider<FabricClientCommandSource> ENCHANTMENT_SUGGESTIONS = (context, builder) -> {
		Registry<Enchantment> registry = enchantmentRegistry();
		if (registry != null) {
			String remaining = builder.getRemaining().toLowerCase(Locale.ROOT);
			for (Identifier id : registry.keySet()) {
				if (id.toString().startsWith(remaining)) {
					builder.suggest(id.toString());
				}
			}
		}
		return builder.buildFuture();
	};

	@Override
	public void onInitializeClient() {
		ClientCommandRegistrationCallback.EVENT.register(EnchanterClient::registerCommands);
	}

	private static void registerCommands(CommandDispatcher<FabricClientCommandSource> dispatcher, CommandBuildContext buildContext) {
		dispatcher.register(ClientCommands.literal("enchanter")
			.executes(ctx -> showUsage(ctx.getSource()))

			// /enchanter all-possible <max|seviye>
			// Elindeki eşyaya uygulanabilir tüm büyüler (binding & vanishing hariç).
			.then(ClientCommands.literal("all-possible")
				.executes(ctx -> runApply(ctx.getSource(), true, null))
				.then(ClientCommands.literal("max")
					.executes(ctx -> runApply(ctx.getSource(), true, null)))
				.then(ClientCommands.argument("level", IntegerArgumentType.integer(1, 255))
					.executes(ctx -> runApply(ctx.getSource(), true, IntegerArgumentType.getInteger(ctx, "level")))))

			// /enchanter all <max|seviye>
			// Oyundaki TÜM büyüler (sadece binding hariç).
			.then(ClientCommands.literal("all")
				.executes(ctx -> runApply(ctx.getSource(), false, null))
				.then(ClientCommands.literal("max")
					.executes(ctx -> runApply(ctx.getSource(), false, null)))
				.then(ClientCommands.argument("level", IntegerArgumentType.integer(1, 255))
					.executes(ctx -> runApply(ctx.getSource(), false, IntegerArgumentType.getInteger(ctx, "level")))))

			// /enchanter remove <büyü-adı>
			.then(ClientCommands.literal("remove")
				.then(ClientCommands.argument("enchantment", StringArgumentType.word())
					.suggests(ENCHANTMENT_SUGGESTIONS)
					.executes(ctx -> runRemove(ctx.getSource(), StringArgumentType.getString(ctx, "enchantment")))))

			// /enchanter one <büyü-adı> <max|seviye>
			.then(ClientCommands.literal("one")
				.then(ClientCommands.argument("enchantment", StringArgumentType.word())
					.suggests(ENCHANTMENT_SUGGESTIONS)
					.executes(ctx -> runOne(ctx.getSource(), StringArgumentType.getString(ctx, "enchantment"), null))
					.then(ClientCommands.literal("max")
						.executes(ctx -> runOne(ctx.getSource(), StringArgumentType.getString(ctx, "enchantment"), null)))
					.then(ClientCommands.argument("level", IntegerArgumentType.integer(1, 255))
						.executes(ctx -> runOne(ctx.getSource(), StringArgumentType.getString(ctx, "enchantment"), IntegerArgumentType.getInteger(ctx, "level"))))))
		);
	}

	// ------------------------------------------------------------------
	// Alt komutlar
	// ------------------------------------------------------------------

	/**
	 * Ekleme modu: {@code applicableOnly} ise sadece eşyanın taşıyabileceği
	 * büyüler eklenir, aksi halde oyundaki tüm büyüler eklenir.
	 */
	private static int runApply(FabricClientCommandSource source, boolean applicableOnly, Integer level) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = source.getPlayer();
		if (!checkCreative(source, mc, player)) {
			return 0;
		}

		Registry<Enchantment> registry = enchantmentRegistry();
		if (registry == null) {
			source.sendError(Component.translatable("enchanter.error.no_registry"));
			return 0;
		}

		ItemStack stack = player.getInventory().getItem(player.getInventory().getSelectedSlot());
		if (stack.isEmpty()) {
			source.sendError(Component.translatable("enchanter.error.no_item"));
			return 0;
		}

		boolean armor = isArmor(stack);
		ItemEnchantments current = stack.get(DataComponents.ENCHANTMENTS);
		ItemEnchantments.Mutable mutable = new ItemEnchantments.Mutable(current != null ? current : ItemEnchantments.EMPTY);

		int applied = 0;
		for (var entry : registry.entrySet()) {
			Identifier id = entry.getKey().identifier();

			// Kurallar:
			//  - binding_curse her iki modda da hariç
			//  - vanishing_curse sadece all-possible'da hariç (all'da eklenir)
			//  - blast_protection zırh üzerine eklenmez
			if (id.equals(BINDING_CURSE)) {
				continue;
			}
			if (applicableOnly && id.equals(VANISHING_CURSE)) {
				continue;
			}
			if (armor && id.equals(BLAST_PROTECTION)) {
				continue;
			}

			Holder<Enchantment> holder = registry.get(id).orElse(null);
			if (holder == null) {
				continue;
			}
			if (applicableOnly && !holder.value().canEnchant(stack)) {
				continue;
			}

			int enchantLevel = level != null ? level : holder.value().getMaxLevel();
			if (enchantLevel < 1) {
				continue;
			}

			mutable.set(holder, enchantLevel);
			applied++;
		}

		if (applied == 0) {
			source.sendError(Component.translatable("enchanter.error.nothing"));
			return 0;
		}

		Component itemName = stack.getHoverName();
		applyToHand(mc, player, stack, mutable.toImmutable());
		source.sendFeedback(Component.translatable("enchanter.success.applied", applied, itemName));
		return applied;
	}

	/** /enchanter one &lt;büyü&gt; &lt;max|seviye&gt; */
	private static int runOne(FabricClientCommandSource source, String enchantmentName, Integer level) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = source.getPlayer();
		if (!checkCreative(source, mc, player)) {
			return 0;
		}

		Registry<Enchantment> registry = enchantmentRegistry();
		if (registry == null) {
			source.sendError(Component.translatable("enchanter.error.no_registry"));
			return 0;
		}

		ItemStack stack = player.getInventory().getItem(player.getInventory().getSelectedSlot());
		if (stack.isEmpty()) {
			source.sendError(Component.translatable("enchanter.error.no_item"));
			return 0;
		}

		Holder<Enchantment> holder = resolveEnchantment(registry, enchantmentName);
		if (holder == null) {
			source.sendError(Component.translatable("enchanter.error.unknown_enchantment", enchantmentName));
			return 0;
		}

		int enchantLevel = level != null ? level : holder.value().getMaxLevel();

		ItemEnchantments current = stack.get(DataComponents.ENCHANTMENTS);
		ItemEnchantments.Mutable mutable = new ItemEnchantments.Mutable(current != null ? current : ItemEnchantments.EMPTY);
		mutable.set(holder, enchantLevel);

		Component itemName = stack.getHoverName();
		applyToHand(mc, player, stack, mutable.toImmutable());
		source.sendFeedback(Component.translatable("enchanter.success.single",
			Enchantment.getFullname(holder, enchantLevel), enchantLevel, itemName));
		return enchantLevel;
	}

	/** /enchanter remove &lt;büyü&gt; */
	private static int runRemove(FabricClientCommandSource source, String enchantmentName) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = source.getPlayer();
		if (!checkCreative(source, mc, player)) {
			return 0;
		}

		Registry<Enchantment> registry = enchantmentRegistry();
		if (registry == null) {
			source.sendError(Component.translatable("enchanter.error.no_registry"));
			return 0;
		}

		ItemStack stack = player.getInventory().getItem(player.getInventory().getSelectedSlot());
		if (stack.isEmpty()) {
			source.sendError(Component.translatable("enchanter.error.no_item"));
			return 0;
		}

		Holder<Enchantment> holder = resolveEnchantment(registry, enchantmentName);
		if (holder == null) {
			source.sendError(Component.translatable("enchanter.error.unknown_enchantment", enchantmentName));
			return 0;
		}

		Identifier id = holder.unwrapKey().map(key -> key.identifier()).orElse(null);
		if (id == null) {
			source.sendError(Component.translatable("enchanter.error.unknown_enchantment", enchantmentName));
			return 0;
		}

		ItemEnchantments current = stack.get(DataComponents.ENCHANTMENTS);
		if (current == null || current.getLevel(holder) <= 0) {
			source.sendError(Component.translatable("enchanter.error.not_present",
				Component.literal(id.toString())));
			return 0;
		}

		ItemEnchantments.Mutable mutable = new ItemEnchantments.Mutable(current);
		Predicate<Holder<Enchantment>> matches = h -> h.unwrapKey().map(key -> key.identifier().equals(id)).orElse(false);
		mutable.removeIf(matches);

		Component itemName = stack.getHoverName();
		applyToHand(mc, player, stack, mutable.toImmutable());
		source.sendFeedback(Component.translatable("enchanter.success.removed",
			Component.literal(id.toString()), itemName));
		return 1;
	}

	private static int showUsage(FabricClientCommandSource source) {
		source.sendFeedback(Component.translatable("enchanter.usage"));
		return 0;
	}

	// ------------------------------------------------------------------
	// Yardımcılar
	// ------------------------------------------------------------------

	private static boolean checkCreative(FabricClientCommandSource source, Minecraft mc, LocalPlayer player) {
		if (player == null || mc.gameMode == null || mc.gameMode.getPlayerMode() != GameType.CREATIVE) {
			source.sendError(Component.translatable("enchanter.error.creative_only"));
			return false;
		}
		return true;
	}

	/**
	 * Büyüleri eldeki eşyaya yazar: önce client envanterini günceller, sonra
	 * yaratıcı slot paketi ile sunucuyla senkronize eder.
	 */
	private static void applyToHand(Minecraft mc, LocalPlayer player, ItemStack stack, ItemEnchantments enchantments) {
		stack.set(DataComponents.ENCHANTMENTS, enchantments);

		Inventory inventory = player.getInventory();
		int slot = inventory.getSelectedSlot();
		inventory.setItem(slot, stack);

		if (mc.gameMode != null) {
			// Vanilla'nın kendi senkronizasyon yolu (creative slot paketi gönderir).
			mc.gameMode.handleCreativeModeItemAdd(stack.copy(), HOTBAR_MENU_SLOT_OFFSET + slot);
		}
	}

	/** Eldeki eşya zırh mı? (kafa/göğüs/bacak/ayak ekipman slotu) */
	private static boolean isArmor(ItemStack stack) {
		Equippable equippable = stack.get(DataComponents.EQUIPPABLE);
		if (equippable == null) {
			return false;
		}
		EquipmentSlot slot = equippable.slot();
		return slot == EquipmentSlot.HEAD
			|| slot == EquipmentSlot.CHEST
			|| slot == EquipmentSlot.LEGS
			|| slot == EquipmentSlot.FEET;
	 }

	/** "sharpness" veya "minecraft:sharpness" gibi bir adı büyü holder'ına çevirir. */
	private static Holder<Enchantment> resolveEnchantment(Registry<Enchantment> registry, String name) {
		Identifier id = Identifier.tryParse(name);
		if (id == null) {
			id = Identifier.withDefaultNamespace(name);
		}
		if (id == null) {
			return null;
		}
		return registry.get(id).orElse(null);
	}

	/** Büyüleri dinamik registry'den alır (sync edilmiş datapack kayıtları). */
	@SuppressWarnings("unchecked")
	private static Registry<Enchantment> enchantmentRegistry() {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.level == null) {
			return null;
		}
		return (Registry<Enchantment>) mc.level.registryAccess()
			.lookup(Registries.ENCHANTMENT)
			.orElse(null);
	}
}
