package com.carorpati.smp.util;

import org.bukkit.inventory.ItemStack;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/**
 * Paper 1.21.11 safe binary ItemStack serializer preserving all data components,
 * enchantments, lore, custom names, potions, and attributes.
 */
public final class ItemSerializer {
    private ItemSerializer() {}

    public static byte[] serializeItem(ItemStack item) {
        if (item == null || item.getType().isAir()) {
            throw new IllegalArgumentException("Cannot serialize null or AIR ItemStack");
        }
        return item.serializeAsBytes();
    }

    public static ItemStack deserializeItem(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            throw new IllegalArgumentException("Cannot deserialize empty ItemStack payload");
        }
        return ItemStack.deserializeBytes(bytes);
    }

    public static byte[] serializeContents(ItemStack[] contents) throws IOException {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream();
             DataOutputStream dos = new DataOutputStream(baos)) {
            dos.writeInt(contents.length);
            for (ItemStack item : contents) {
                if (item == null || item.getType().isAir()) {
                    dos.writeInt(0);
                } else {
                    byte[] raw = item.serializeAsBytes();
                    dos.writeInt(raw.length);
                    dos.write(raw);
                }
            }
            return baos.toByteArray();
        }
    }

    public static ItemStack[] deserializeContents(byte[] payload) throws IOException {
        if (payload == null || payload.length == 0) {
            return new ItemStack[0];
        }
        try (DataInputStream dis = new DataInputStream(new ByteArrayInputStream(payload))) {
            int length = dis.readInt();
            if (length < 0 || length > 256) {
                throw new IOException("Corrupt inventory length: " + length);
            }
            ItemStack[] items = new ItemStack[length];
            for (int i = 0; i < length; i++) {
                int len = dis.readInt();
                if (len == 0) {
                    items[i] = null;
                } else {
                    byte[] raw = dis.readNBytes(len);
                    items[i] = ItemStack.deserializeBytes(raw);
                }
            }
            return items;
        }
    }

    public static String describe(ItemStack item) {
        if (item == null) {
            return "Unknown Item";
        }
        if (item.hasItemMeta() && item.getItemMeta().hasDisplayName()) {
            return TextUtil.plain(item.getItemMeta().displayName());
        }
        return item.getType().name().replace('_', ' ');
    }
}
