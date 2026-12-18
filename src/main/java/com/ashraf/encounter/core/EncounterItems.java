package com.ashraf.encounter.core;

import com.ashraf.encounter.Encounter;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.ItemLore;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Items. 0.5 (D64, D78): boss trophies. The Crown Shard is the Hollow King's trophy, a material for now (later recipes and quests may
 * ask for it); the lore line says where it came from. Trophies sit in the Ingredients tab of the creative menu.
 */
public final class EncounterItems {
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, Encounter.MOD_ID);

    public static final DeferredHolder<Item, Item> CROWN_SHARD = ITEMS.register("crown_shard", () -> new Item(new Item.Properties()
            .rarity(Rarity.EPIC)
            .stacksTo(16)
            .fireResistant()
            .component(DataComponents.LORE, new ItemLore(List.of(
                    Component.translatable("item.encounter.crown_shard.lore").withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.ITALIC))))));

    private EncounterItems() {}

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
        modBus.addListener((BuildCreativeModeTabContentsEvent e) -> {
            if (e.getTabKey() == CreativeModeTabs.INGREDIENTS) e.accept(CROWN_SHARD.get());
        });
    }
}
