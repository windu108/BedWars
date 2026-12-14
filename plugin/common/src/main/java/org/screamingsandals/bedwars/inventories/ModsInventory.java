/*
 * Copyright (C) 2025 ScreamingSandals
 *
 * This file is part of Screaming BedWars.
 *
 * Screaming BedWars is free software: you can redistribute it and/or modify it
 * under the terms of the GNU Lesser General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Screaming BedWars is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public License
 * along with Screaming BedWars. If not, see <https://www.gnu.org/licenses/>.
 */

package org.screamingsandals.bedwars.inventories;

import org.screamingsandals.bedwars.api.game.GameStatus;
import org.screamingsandals.bedwars.game.GameImpl;
import org.screamingsandals.bedwars.game.GameMods.Mode;
import org.screamingsandals.bedwars.player.BedWarsPlayer;
import org.screamingsandals.lib.item.HideFlags;
import org.screamingsandals.lib.item.builder.ItemStackFactory;
import org.screamingsandals.lib.item.meta.EnchantmentType;
import org.screamingsandals.lib.spectator.Component;
import org.screamingsandals.simpleinventories.SimpleInventoriesCore;
import org.screamingsandals.simpleinventories.inventory.InventorySet;
import org.screamingsandals.simpleinventories.render.InventoryRenderer;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class ModsInventory {
    private final InventorySet inventory;
    private boolean closed;

    public ModsInventory(GameImpl game) {
        var mods = game.getMods();
        var builder = SimpleInventoriesCore.builder().categoryOptions(options -> options
                .prefix(Component.text("Mods")).showPageNumber(false)
                .rows(1).renderActualRows(1).renderOffset(0).renderHeaderStart(54).renderFooterStart(54));

        for (var mode : Mode.values()) {
            var icon = ItemStackFactory.build(mode.icon)
                    .withDisplayName(Component.fromLegacy("§b" + mode.title))
                    .withHideFlags(List.of(HideFlags.ATTRIBUTE_MODIFIERS, HideFlags.ENCHANTMENTS));
            builder.item(icon, item -> item.absolute(mode.slot)
                    .render(event -> {
                        boolean selected = mods.choice(event.getPlayer().getUniqueId()) == mode;
                        var lore = new ArrayList<Component>();
                        for (var line : mode.description) lore.add(Component.fromLegacy("§7" + line));
                        lore.add(Component.empty());
                        lore.add(Component.fromLegacy("§fVotes: §b" + mods.count(mode) + " §8• §7Majority: " + mods.majority()));
                        lore.add(Component.fromLegacy(selected ? "§aYour vote" : "§eClick to vote"));
                        var stack = event.getStack().withItemLore(lore);
                        if (selected) stack = stack.withEnchantment(EnchantmentType.of("unbreaking").asEnchantment(1));
                        event.setStack(stack);
                    })
                    .click(event -> {
                        var player = event.getPlayer().as(BedWarsPlayer.class);
                        if (closed || player.getGame() != game || game.getStatus() != GameStatus.WAITING
                                || player.isSpectator()) return;
                        mods.vote(player.getUniqueId(), mode);
                    }));
        }
        inventory = builder.process().getInventorySet();
    }

    public void open(BedWarsPlayer player) {
        player.openInventory(inventory);
    }

    public void refresh() {
        inventory.getMainSubInventory().forceReload();
    }

    public void removeViewer(UUID id) {
        SimpleInventoriesCore.getAllInventoryRenderersForInventorySet(inventory).stream()
                .filter(renderer -> id.equals(renderer.getPlayer().getUniqueId()))
                .findFirst().ifPresent(InventoryRenderer::close);
    }

    public void close() {
        closed = true;
        SimpleInventoriesCore.getAllInventoryRenderersForInventorySet(inventory).forEach(InventoryRenderer::close);
    }
}
