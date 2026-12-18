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

package org.screamingsandals.bedwars.game;

import org.screamingsandals.bedwars.api.events.TargetInvalidationReason;
import org.screamingsandals.bedwars.api.game.GameStatus;
import org.screamingsandals.bedwars.game.target.TargetBlockImpl;
import org.screamingsandals.bedwars.inventories.ModsInventory;
import org.screamingsandals.bedwars.player.BedWarsPlayer;
import org.screamingsandals.bedwars.utils.BedUtils;
import org.screamingsandals.lib.Server;
import org.screamingsandals.lib.entity.Entities;
import org.screamingsandals.lib.item.builder.ItemStackFactory;
import org.screamingsandals.lib.item.meta.PotionEffectType;
import org.screamingsandals.lib.spectator.Component;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.IntPredicate;

/** One ballot per arena. A null result means the ballot is still open. */
public final class GameMods {
    private static final int BED_BREAK_SECONDS = 15;
    private static final int PEARL_INTERVAL_SECONDS = 60;

    public enum Mode {
        NORMAL("Normal", "red_bed", 1, "Play with the usual BedWars rules."),
        REVENGE("Revenge", "iron_sword", 3, "Gain Strength II when your team loses its bed.", "Lasts for the rest of the match."),
        SUDDEN_DEATH("Sudden Death", "barrier", 5, "All beds break " + BED_BREAK_SECONDS + " seconds after the start."),
        PORTAL_CHAOS("Portal Chaos", "ender_pearl", 7, "Every minute, each living player gets an Ender Pearl.");

        public final String title;
        public final String icon;
        public final int slot;
        public final List<String> description;

        Mode(String title, String icon, int slot, String... description) {
            this.title = title;
            this.icon = icon;
            this.slot = slot;
            this.description = List.of(description);
        }
    }

    private final Map<UUID, Mode> votes = new HashMap<>();
    private final Set<TeamImpl> revengeTeams = new HashSet<>();
    private Mode result;
    private int elapsedSeconds;
    private ModsInventory menu;

    static int freeSlot(int preferred, int reserved, IntPredicate empty) {
        if (preferred < 0 || preferred > 8) return -1;
        for (int offset = 0; offset < 9; offset++) {
            int slot = (preferred + offset) % 9;
            if (slot != reserved && empty.test(slot)) return slot;
        }
        return -1;
    }

    void join(UUID id) {
        if (result != null || votes.containsKey(id)) return;
        votes.put(id, Mode.NORMAL);
        if (menu != null) menu.refresh();
    }

    void leave(UUID id) {
        if (votes.remove(id) == null || menu == null) return;
        if (votes.isEmpty()) {
            closeMenu();
        } else {
            menu.removeViewer(id);
            menu.refresh();
        }
    }

    public boolean canVote(UUID id) {
        return result == null && votes.containsKey(id);
    }

    public boolean vote(UUID id, Mode choice) {
        if (!canVote(id) || choice == null) return false;
        votes.put(id, choice);
        if (menu != null) menu.refresh();
        return true;
    }

    public Mode choice(UUID id) {
        return votes.get(id);
    }

    public int count(Mode mode) {
        return (int) votes.values().stream().filter(choice -> choice == mode).count();
    }

    public int majority() {
        return votes.size() / 2 + 1;
    }

    public void open(BedWarsPlayer player) {
        var game = player.getGame();
        if (game == null || game.getMods() != this || game.getStatus() != GameStatus.WAITING
                || player.isSpectator() || !canVote(player.getUniqueId())) return;
        if (menu == null) menu = new ModsInventory(game);
        menu.open(player);
    }

    Mode lock() {
        if (result != null) return result;
        result = Mode.NORMAL;
        for (var mode : Mode.values()) {
            if (count(mode) >= majority()) {
                result = mode;
                break;
            }
        }
        closeMenu();
        return result;
    }

    void bedLost(TeamImpl team) {
        if (result != Mode.REVENGE || !revengeTeams.add(team)) return;
        for (var player : team.getPlayers()) {
            if (!player.isSpectator()) {
                player.sendMessage(Component.fromLegacy("§cRevenge §8» §fYour bed is gone. You now have §cStrength II§f!"));
            }
        }
        applyStrength(team);
    }

    int secondsUntilBedBreak(int normalDelay) {
        return result == Mode.SUDDEN_DEATH ? BED_BREAK_SECONDS - elapsedSeconds : normalDelay;
    }

    // Called once per running second, independently of changes to the match countdown.
    void tick(GameImpl game) {
        if (result == null || game.getStatus() != GameStatus.RUNNING) return;
        elapsedSeconds++;
        switch (result) {
            case SUDDEN_DEATH -> {
                if (elapsedSeconds == BED_BREAK_SECONDS) breakBeds(game);
            }
            case PORTAL_CHAOS -> {
                if (elapsedSeconds % PEARL_INTERVAL_SECONDS == 0) givePearls(game);
            }
            case REVENGE -> revengeTeams.forEach(this::applyStrength);
            case NORMAL -> { }
        }
    }

    static void breakBeds(GameImpl game) {
        for (var team : game.getActiveTeams()) {
            if (team.getTarget() instanceof TargetBlockImpl target && target.isValid()
                    && BedUtils.isBedBlock(target.getTargetBlock().getBlock())) {
                // Follow normal expiry so both bed halves, events and arena restoration stay in sync.
                game.internalProcessInvalidation(team, target, null, TargetInvalidationReason.TIMEOUT);
            }
        }
    }

    private void givePearls(GameImpl game) {
        for (var player : game.getConnectedPlayers()) {
            if (player.getGame() != game || !player.isOnline() || player.isSpectator()
                    || player.isDead() || game.getPlayerTeam(player) == null) continue;
            var pearl = ItemStackFactory.build("ender_pearl");
            var overflow = player.getPlayerInventory().addItem(pearl);
            overflow.forEach(item -> Entities.dropItem(item, player.getLocation()));
        }
    }

    private void applyStrength(TeamImpl team) {
        for (var player : team.getPlayers()) {
            if (player.isSpectator() || player.getGame() != team.getGame()) continue;
            if (player.getActivePotionEffects().stream().anyMatch(effect ->
                    effect.type().is("strength") && effect.amplifier() >= 1)) continue;
            // Infinite duration was introduced in 1.19.4. The amplifier is zero-based.
            int duration = Server.isVersion(1, 19, 4) ? -1 : Integer.MAX_VALUE;
            player.addPotionEffect(PotionEffectType.of("strength").asEffect(duration, 1));
        }
    }

    void reset() {
        closeMenu();
        votes.clear();
        revengeTeams.clear();
        result = null;
        elapsedSeconds = 0;
    }

    private void closeMenu() {
        if (menu != null) {
            menu.close();
            menu = null;
        }
    }
}
