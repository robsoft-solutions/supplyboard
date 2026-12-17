package com.robsoft.orders.lite;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;

import java.util.ArrayList;
import java.util.List;

/** Loads messages.yml (MiniMessage format) and renders texts with placeholders. */
public final class Messages {

    private static final MiniMessage MM = MiniMessage.miniMessage();
    private final YamlConfiguration yaml;

    public Messages(YamlConfiguration yaml) {
        this.yaml = yaml;
    }

    /** Placeholders are given as pairs: "amount", "64", "price", "$8.00", ... */
    public Component get(String key, String... placeholders) {
        // getString(key) without a fallback also looks in the built-in defaults (see OrdersLitePlugin.loadFiles).
        String raw = yaml.getString(key);
        if (raw == null) raw = "<red>Missing message: " + key;
        return MM.deserialize(raw, resolver(placeholders));
    }

    /** Plain text value (no formatting), e.g. labels inserted into other messages. */
    public String raw(String key) {
        String raw = yaml.getString(key);
        return raw == null ? key : raw;
    }

    /** Item names and lore: same as {@link #get} but without the default italic style. */
    public Component item(String key, String... placeholders) {
        return Component.empty().decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false)
                .append(get(key, placeholders));
    }

    public List<Component> itemLore(String key, String... placeholders) {
        List<Component> lines = new ArrayList<>();
        for (String raw : yaml.getStringList(key)) {
            lines.add(Component.empty().decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false)
                    .append(MM.deserialize(raw, resolver(placeholders))));
        }
        return lines;
    }

    public void send(CommandSender to, String key, String... placeholders) {
        to.sendMessage(get("prefix").append(get(key, placeholders)));
    }

    private static TagResolver resolver(String... placeholders) {
        TagResolver.Builder builder = TagResolver.builder();
        for (int i = 0; i + 1 < placeholders.length; i += 2) {
            builder.resolver(Placeholder.unparsed(placeholders[i], placeholders[i + 1]));
        }
        return builder.build();
    }
}
