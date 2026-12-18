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

import org.screamingsandals.bedwars.api.game.GameStatus;
import org.screamingsandals.bedwars.player.BedWarsPlayer;
import org.screamingsandals.lib.particle.Particle;
import org.screamingsandals.lib.particle.ParticleType;
import org.screamingsandals.lib.spectator.Component;
import org.screamingsandals.lib.world.Location;

/** Only affects this match's participants, even when multiple arenas share a world. */
public final class GameFinale {
    static final int BEDS = 30 * 60;
    static final int SHRINK = 35 * 60;
    static final int MATCH_LIMIT = 45 * 60;
    private static final int FINAL_MINUTE = MATCH_LIMIT - 60;
    private static final double FINAL_RADIUS = 5;
    private static final double DAMAGE = 2;

    private GameFinale() {}

    public enum Phase { BEDS_BREAK, SUDDEN_DEATH, GAME_END }

    public record Countdown(Phase phase, int seconds) {}

    /** The next match event for scoreboards, using the same clocks as tick() and the vote. */
    public static Countdown next(GameImpl game) {
        int remaining = Math.max(0, game.getTimeLeft());
        int elapsed = game.getGameTime() - remaining;
        int beds = game.getMods().secondsUntilBedBreak(BEDS - elapsed);
        if (beds > 0 && beds < remaining && game.getActiveTeams().stream()
                .anyMatch(team -> team.getTarget() != null && team.getTarget().isValid())) {
            return new Countdown(Phase.BEDS_BREAK, beds);
        }
        int shrink = SHRINK - elapsed;
        if (shrink > 0 && shrink < remaining) {
            return new Countdown(Phase.SUDDEN_DEATH, shrink);
        }
        return new Countdown(Phase.GAME_END, remaining);
    }

    static void announce(GameImpl game, String message) {
        for (var player : game.getConnectedPlayers()) {
            if (player.getGame() == game) player.sendMessage(Component.fromLegacy(message));
        }
    }

    static void tick(GameImpl game, int elapsed) {
        if (game.getStatus() != GameStatus.RUNNING || elapsed < BEDS - 60) return;
        if (elapsed == BEDS - 60 && game.getGameTime() > BEDS
                && game.getActiveTeams().stream().anyMatch(team -> team.getTarget() != null && team.getTarget().isValid())) {
            announce(game, "§eAll remaining beds will break in 1 minute!");
        }
        if (elapsed == BEDS) {
            GameMods.breakBeds(game);
        }
        if (elapsed == SHRINK - 60 && game.getGameTime() > SHRINK) {
            announce(game, "§eSudden death in 1 minute! Move toward the center.");
        }
        if (elapsed < SHRINK || elapsed >= game.getGameTime()) return;
        var a = game.getPos1();
        var b = game.getPos2();
        if (a == null || b == null) return;
        var zone = Zone.at(a, b, elapsed);
        if (elapsed == SHRINK) {
            announce(game, "§c§lSudden Death! §fMove toward " + zone.center() + ". The safe zone is shrinking.");
        } else if (elapsed == FINAL_MINUTE) {
            announce(game, "§cOne minute left! §fThe safe zone is now 5 blocks from center.");
        }

        for (var player : game.getConnectedPlayers()) {
            if (player.getGame() != game || !player.isOnline() || player.isSpectator() || player.isDead()
                    || game.getPlayerTeam(player) == null) continue;
            var loc = player.getLocation();
            if (!a.getWorld().equals(loc.getWorld())) continue;
            double outside = zone.outsideDistance(loc);
            String status = outside > 0 ? "§cReturn " + (int) Math.ceil(outside) + " blocks" : "§aSafe";
            player.sendActionBar(Component.fromLegacy(status + " §8| §fCenter " + zone.center()
                    + " §8| §bRadius " + (int) Math.ceil(zone.radius())));
            if (outside > 0) player.damage(DAMAGE);
            if (Math.abs(outside) <= 16) zone.showEdge(player, loc);
        }
    }

    record Zone(double x, double z, double radius) {
        static Zone at(Location a, Location b, int elapsed) {
            double x = (a.getBlockX() + b.getBlockX() + 1) / 2.0;
            double z = (a.getBlockZ() + b.getBlockZ() + 1) / 2.0;
            double start = Math.hypot(Math.abs(a.getBlockX() - b.getBlockX()) + 1,
                    Math.abs(a.getBlockZ() - b.getBlockZ()) + 1) / 2;
            double progress = Math.max(0, Math.min(1, (elapsed - SHRINK) / (double) (FINAL_MINUTE - SHRINK)));
            return new Zone(x, z, start + (Math.min(start, FINAL_RADIUS) - start) * progress);
        }

        String center() {
            return "X " + (int) Math.floor(x) + " Z " + (int) Math.floor(z);
        }

        double outsideDistance(Location loc) {
            return Math.hypot(loc.getX() - x, loc.getZ() - z) - radius;
        }

        // Only render the nearby arc at the viewer's height, never a world-wide border.
        void showEdge(BedWarsPlayer player, Location loc) {
            var type = ParticleType.ofNullable("minecraft:flame");
            if (type == null) return;
            var marker = new Particle(type);
            double facing = Math.atan2(loc.getZ() - z, loc.getX() - x);
            int steps = Math.min(15, (int) (Math.PI * radius));
            for (int i = -steps; i <= steps; i++) {
                double angle = facing + i / radius;
                player.sendParticle(marker, new Location(x + radius * Math.cos(angle), loc.getY() + 0.5,
                        z + radius * Math.sin(angle), 0, 0, loc.getWorld()));
            }
        }
    }
}
