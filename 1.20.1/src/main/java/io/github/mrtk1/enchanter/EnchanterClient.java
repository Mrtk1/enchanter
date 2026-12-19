package io.github.mrtk1.enchanter;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.world.GameMode;

import java.util.Locale;

/**
 * Enchanter (Minecraft 1.20.1, Fabric) - client-side /enchanter komutu.
 *
 * <p>Sadece Yaratıcı modda çalışır; hem singleplayer hem multiplayer'da
 * sunucuya ek kurulum gerektirmeden çalışır. Büyüler 1.20.1'in NBT biçimiyle
 * ({@code Enchantments: [{id:"minecraft:sharpness", lvl:5}, ...]}) yazılır ve
 * değişiklik yaratıcı slot paketi ile sunucuya senkronize edilir.
 */
public class EnchanterClient implements ClientModInitializer {

	/**
	 * Oyuncu envanteri ekranı slot numarası eşlemesi: hotbar slotları 36-44'tür.
	 * {@code CreativeInventoryActionC2SPacket} bu slot numarasını bekler.
	 */
	private static final int HOTBAR_MENU_SLOT_OFFSET = 36;

	private static final String NBT_ENCHANTMENTS = "Enchantments";

	/** Yazım tamamlama: kayıtlı tüm büyü kimlikleri. */
	private static final SuggestionProvider<FabricClientCommandSource> ENCHANTMENT_SUGGESTIONS = (context, builder) -> {
		String remaining = builder.getRemaining().toLowerCase(Locale.ROOT);
		for (Enchantment enchantment : Registries.ENCHANTMENT) {
			Identifier id = Registries.ENCHANTMENT.getId(enchantment);
			if (id != null && id.toString().startsWith(remaining)) {
				builder.suggest(id.toString());
			}
		}
		return builder.buildFuture();
	};

	@Override
	public void onInitializeClient() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> registerCommands(dispatcher));
	}

	private static void registerCommands(CommandDispatcher<FabricClientCommandSource> dispatcher) {
		dispatcher.register(ClientCommandManager.literal("enchanter")
			.executes(ctx -> showUsage(ctx.getSource()))

			// /enchanter all-possible <max|seviye>
			// Elindeki eşyaya uygulanabilir tüm büyüler (binding & vanishing hariç).
			.then(ClientCommandManager.literal("all-possible")
				.executes(ctx -> runApply(ctx.getSource(), true, null))
				.then(ClientCommandManager.literal("max")
					.executes(ctx -> runApply(ctx.getSource(), true, null)))
				.then(ClientCommandManager.argument("level", IntegerArgumentType.integer(1, 255))
					.executes(ctx -> runApply(ctx.getSource(), true, IntegerArgumentType.getInteger(ctx, "level")))))

			// /enchanter all <max|seviye>
			// Oyundaki TÜM büyüler (sadece binding hariç).
			.then(ClientCommandManager.literal("all")
				.executes(ctx -> runApply(ctx.getSource(), false, null))
				.then(ClientCommandManager.literal("max")
					.executes(ctx -> runApply(ctx.getSource(), false, null)))
				.then(ClientCommandManager.argument("level", IntegerArgumentType.integer(1, 255))
					.executes(ctx -> runApply(ctx.getSource(), false, IntegerArgumentType.getInteger(ctx, "level")))))

			// /enchanter remove <büyü-adı>
			.then(ClientCommandManager.literal("remove")
				.then(ClientCommandManager.argument("enchantment", StringArgumentType.word())
					.suggests(ENCHANTMENT_SUGGESTIONS)
					.executes(ctx -> runRemove(ctx.getSource(), StringArgumentType.getString(ctx, "enchantment")))))

			// /enchanter one <büyü-adı> <max|seviye>
			.then(ClientCommandManager.literal("one")
				.then(ClientCommandManager.argument("enchantment", StringArgumentType.word())
					.suggests(ENCHANTMENT_SUGGESTIONS)
					.executes(ctx -> runOne(ctx.getSource(), StringArgumentType.getString(ctx, "enchantment"), null))
					.then(ClientCommandManager.literal("max")
						.executes(ctx -> runOne(ctx.getSource(), StringArgumentType.getString(ctx, "enchantment"), null)))
					.then(ClientCommandManager.argument("level", IntegerArgumentType.integer(1, 255))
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
		MinecraftClient client = MinecraftClient.getInstance();
		ClientPlayerEntity player = source.getPlayer();
		if (!checkCreative(source, client, player)) {
			return 0;
		}

		ItemStack stack = player.getMainHandStack();
		if (stack.isEmpty()) {
			source.sendError(Text.translatable("enchanter.error.no_item"));
			return 0;
		}

		boolean armor = stack.getItem() instanceof ArmorItem;
		NbtList enchantments = getEnchantmentsList(stack);

		int applied = 0;
		for (Enchantment enchantment : Registries.ENCHANTMENT) {
			Identifier id = Registries.ENCHANTMENT.getId(enchantment);
			if (id == null) {
				continue;
			}

			// Kurallar:
			//  - binding_curse her iki modda da hariç
			//  - vanishing_curse sadece all-possible'da hariç (all'da eklenir)
			//  - blast_protection zırh üzerine eklenmez
			if (enchantment == Enchantments.BINDING_CURSE) {
				continue;
			}
			if (applicableOnly && enchantment == Enchantments.VANISHING_CURSE) {
				continue;
			}
			if (armor && enchantment == Enchantments.BLAST_PROTECTION) {
				continue;
			}
			if (applicableOnly && !enchantment.isAcceptableItem(stack)) {
				continue;
			}

			int enchantmentLevel = level != null ? level : enchantment.getMaxLevel();
			if (enchantmentLevel < 1) {
				continue;
			}

			setEnchantment(enchantments, id, enchantmentLevel);
			applied++;
		}

		if (applied == 0) {
			source.sendError(Text.translatable("enchanter.error.nothing"));
			return 0;
		}

		Text itemName = stack.getName();
		applyToHand(client, player, stack, enchantments);
		source.sendFeedback(Text.translatable("enchanter.success.applied", applied, itemName));
		return applied;
	}

	/** /enchanter one &lt;büyü&gt; &lt;max|seviye&gt; */
	private static int runOne(FabricClientCommandSource source, String enchantmentName, Integer level) {
		MinecraftClient client = MinecraftClient.getInstance();
		ClientPlayerEntity player = source.getPlayer();
		if (!checkCreative(source, client, player)) {
			return 0;
		}

		ItemStack stack = player.getMainHandStack();
		if (stack.isEmpty()) {
			source.sendError(Text.translatable("enchanter.error.no_item"));
			return 0;
		}

		Enchantment enchantment = resolveEnchantment(enchantmentName);
		if (enchantment == null) {
			source.sendError(Text.translatable("enchanter.error.unknown_enchantment", enchantmentName));
			return 0;
		}

		Identifier id = Registries.ENCHANTMENT.getId(enchantment);
		if (id == null) {
			source.sendError(Text.translatable("enchanter.error.unknown_enchantment", enchantmentName));
			return 0;
		}

		int enchantmentLevel = level != null ? level : enchantment.getMaxLevel();

		NbtList enchantments = getEnchantmentsList(stack);
		setEnchantment(enchantments, id, enchantmentLevel);

		Text itemName = stack.getName();
		applyToHand(client, player, stack, enchantments);
		source.sendFeedback(Text.translatable("enchanter.success.single",
			enchantment.getName(enchantmentLevel), enchantmentLevel, itemName));
		return enchantmentLevel;
	}

	/** /enchanter remove &lt;büyü&gt; */
	private static int runRemove(FabricClientCommandSource source, String enchantmentName) {
		MinecraftClient client = MinecraftClient.getInstance();
		ClientPlayerEntity player = source.getPlayer();
		if (!checkCreative(source, client, player)) {
			return 0;
		}

		ItemStack stack = player.getMainHandStack();
		if (stack.isEmpty()) {
			source.sendError(Text.translatable("enchanter.error.no_item"));
			return 0;
		}

		Enchantment enchantment = resolveEnchantment(enchantmentName);
		if (enchantment == null) {
			source.sendError(Text.translatable("enchanter.error.unknown_enchantment", enchantmentName));
			return 0;
		}

		Identifier id = Registries.ENCHANTMENT.getId(enchantment);
		if (id == null) {
			source.sendError(Text.translatable("enchanter.error.unknown_enchantment", enchantmentName));
			return 0;
		}

		NbtList enchantments = getEnchantmentsList(stack);
		String targetId = id.toString();
		int removed = 0;
		for (int i = enchantments.size() - 1; i >= 0; i--) {
			NbtCompound entry = enchantments.getCompound(i);
			if (targetId.equals(entry.getString("id"))) {
				enchantments.remove(i);
				removed++;
			}
		}

		if (removed == 0) {
			source.sendError(Text.translatable("enchanter.error.not_present", Text.literal(targetId)));
			return 0;
		}

		Text itemName = stack.getName();
		applyToHand(client, player, stack, enchantments);
		source.sendFeedback(Text.translatable("enchanter.success.removed", Text.literal(targetId), itemName));
		return removed;
	}

	private static int showUsage(FabricClientCommandSource source) {
		source.sendFeedback(Text.translatable("enchanter.usage"));
		return 0;
	}

	// ------------------------------------------------------------------
	// Yardımcılar
	// ------------------------------------------------------------------

	private static boolean checkCreative(FabricClientCommandSource source, MinecraftClient client, ClientPlayerEntity player) {
		if (player == null || client.interactionManager == null
			|| client.interactionManager.getCurrentGameMode() != GameMode.CREATIVE) {
			source.sendError(Text.translatable("enchanter.error.creative_only"));
			return false;
		}
		return true;
	}

	/**
	 * Büyüleri eldeki eşyaya yazar: önce client envanterini günceller, sonra
	 * yaratıcı slot paketi ile sunucuyla senkronize eder.
	 */
	private static void applyToHand(MinecraftClient client, ClientPlayerEntity player, ItemStack stack, NbtList enchantments) {
		NbtCompound nbt = stack.getOrCreateNbt();
		if (enchantments.isEmpty()) {
			nbt.remove(NBT_ENCHANTMENTS);
		} else {
			nbt.put(NBT_ENCHANTMENTS, enchantments);
		}
		if (nbt.isEmpty()) {
			stack.setNbt(null);
		}

		int slot = player.getInventory().selectedSlot;
		player.getInventory().setStack(slot, stack);

		if (client.interactionManager != null) {
			// Vanilla'nın kendi senkronizasyon yolu (creative slot paketi gönderir).
			client.interactionManager.clickCreativeStack(stack.copy(), HOTBAR_MENU_SLOT_OFFSET + slot);
		}
	}

	/** Eşyanın mevcut büyü listesi (yoksa boş yeni liste). */
	private static NbtList getEnchantmentsList(ItemStack stack) {
		NbtCompound nbt = stack.getNbt();
		if (nbt != null && nbt.contains(NBT_ENCHANTMENTS, NbtElement.LIST_TYPE)) {
			return nbt.getList(NBT_ENCHANTMENTS, NbtElement.COMPOUND_TYPE);
		}
		return new NbtList();
	}

	/** Listede aynı kimlikli kayıt varsa seviyesini günceller, yoksa yeni kayıt ekler. */
	private static void setEnchantment(NbtList enchantments, Identifier id, int level) {
		String idString = id.toString();
		for (int i = 0; i < enchantments.size(); i++) {
			NbtCompound entry = enchantments.getCompound(i);
			if (idString.equals(entry.getString("id"))) {
				entry.putInt("lvl", level);
				return;
			}
		}
		NbtCompound entry = new NbtCompound();
		entry.putString("id", idString);
		entry.putInt("lvl", level);
		enchantments.add(entry);
	}

	/** "sharpness" veya "minecraft:sharpness" gibi bir adı büyüye çevirir. */
	private static Enchantment resolveEnchantment(String name) {
		Identifier id = Identifier.tryParse(name);
		if (id == null || !Registries.ENCHANTMENT.containsId(id)) {
			return null;
		}
		return Registries.ENCHANTMENT.get(id);
	}
}
