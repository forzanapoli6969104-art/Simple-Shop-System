package it.tuoserver.simpleshop;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

public class ShopHolder implements InventoryHolder {

    public enum MenuType {
        CATEGORIES,
        ITEMS,
        SEARCH
    }

    private final MenuType menuType;
    private final String categoryId;
    private final int page;
    private final String searchQuery;

    public ShopHolder(MenuType menuType, String categoryId, int page, String searchQuery) {
        this.menuType = menuType;
        this.categoryId = categoryId;
        this.page = page;
        this.searchQuery = searchQuery;
    }

    public MenuType getMenuType() {
        return menuType;
    }

    public String getCategoryId() {
        return categoryId;
    }

    public int getPage() {
        return page;
    }

    public String getSearchQuery() {
        return searchQuery;
    }

    @Override
    public Inventory getInventory() {
        return null;
    }
}
