package it.tuoserver.simpleshop;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

public class GuiHolder implements InventoryHolder {

    public enum Type {
        KITS,
        DAILY,
        AUCTION_HOUSE,
        ADMIN_MAIN,
        ADMIN_PLAYERS,
        ADMIN_PLAYER_DETAIL,
        ADMIN_OWNER_PERMS,
        CONFIG_MAIN,
        CONFIG_OWNERS,
        CONFIG_DISCOUNT,
        CONFIG_ITEMS_CATS,
        CONFIG_ITEMS_LIST,
        CONFIG_ITEM_EDIT
    }

    private final Type type;
    private final int page;
    private final String extra;

    public GuiHolder(Type type, int page, String extra) {
        this.type = type;
        this.page = page;
        this.extra = extra;
    }

    public Type getType() {
        return type;
    }

    public int getPage() {
        return page;
    }

    public String getExtra() {
        return extra;
    }

    @Override
    public Inventory getInventory() {
        return null;
    }
}
