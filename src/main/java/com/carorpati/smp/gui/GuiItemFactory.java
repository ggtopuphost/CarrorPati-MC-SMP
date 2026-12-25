package com.carorpati.smp.gui;

import com.carorpati.smp.util.TextUtil;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.Arrays;
import java.util.List;

public final class GuiItemFactory {
    private GuiItemFactory() {}

    public static ItemStack button(Material material, String name, String... loreLines) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(TextUtil.mini(name));
        if (loreLines.length > 0) {
            List<net.kyori.adventure.text.Component> lore = Arrays.stream(loreLines)
                .map(TextUtil::mini)
                .toList();
            meta.lore(lore);
        }
        stack.setItemMeta(meta);
        return stack;
    }

    public static ItemStack filler(Material material) {
        return button(material, " ");
    }
}
