package com.carorpati.smp.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

import java.text.DecimalFormat;

public final class TextUtil {
    private static final MiniMessage MINI = MiniMessage.miniMessage();
    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();
    private static final DecimalFormat MONEY_FMT = new DecimalFormat("#,##0.00");

    private TextUtil() {}

    public static Component mini(String input) {
        return MINI.deserialize(input == null ? "" : input)
            .decoration(TextDecoration.ITALIC, false);
    }

    public static String plain(Component component) {
        return component == null ? "" : PLAIN.serialize(component);
    }

    public static String formatMoney(double amount) {
        return "₹" + MONEY_FMT.format(amount);
    }

    public static String formatNumber(double amount) {
        return MONEY_FMT.format(amount);
    }

    public static String wealthTier(double totalWealth) {
        if (totalWealth >= 1_000_000_000.0) return "Sovereign Billionaire";
        if (totalWealth >= 10_000_000.0) return "CarorPati";
        if (totalWealth >= 1_000_000.0) return "Diamond Tycoon";
        if (totalWealth >= 250_000.0) return "Gold Merchant";
        if (totalWealth >= 50_000.0) return "Silver Trader";
        return "Bronze Citizen";
    }
}
