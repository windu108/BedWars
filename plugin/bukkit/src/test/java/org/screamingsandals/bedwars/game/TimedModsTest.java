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

import org.junit.jupiter.api.Test;
import org.screamingsandals.bedwars.api.events.TargetInvalidationReason;
import org.screamingsandals.bedwars.api.game.GameStatus;
import org.screamingsandals.bedwars.api.game.target.Target;
import org.screamingsandals.bedwars.game.target.TargetBlockImpl;
import org.screamingsandals.bedwars.player.BedWarsPlayer;
import org.screamingsandals.lib.block.Block;
import org.screamingsandals.lib.block.BlockPlacement;
import org.screamingsandals.lib.container.PlayerContainer;
import org.screamingsandals.lib.item.ItemStack;
import org.screamingsandals.lib.item.ItemStackView;
import org.screamingsandals.lib.item.builder.ItemStackBuilder;
import org.screamingsandals.lib.item.builder.ItemStackFactory;
import org.screamingsandals.lib.player.Player;
import org.screamingsandals.lib.world.Location;
import org.screamingsandals.lib.world.World;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.screamingsandals.bedwars.game.GameMods.Mode.*;

class TimedModsTest {
    private final List<TeamImpl> invalidated = new ArrayList<>();
    private final GameImpl game = new GameImpl(UUID.randomUUID()) {
        @Override
        public boolean internalProcessInvalidation(TeamImpl team, Target target, Player destroyer,
                                                   TargetInvalidationReason reason) {
            assertNull(destroyer);
            assertEquals(TargetInvalidationReason.TIMEOUT, reason);
            invalidated.add(team);
            return true;
        }
    };

    private static <T> T stub(Class<T> type, InvocationHandler handler) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler));
    }

    private void start(GameMods.Mode mode) {
        var id = UUID.randomUUID();
        var mods = game.getMods();
        mods.join(id);
        assertTrue(mods.vote(id, mode));
        assertEquals(mode, mods.lock());
        game.setStatus(GameStatus.RUNNING);
    }

    private void advance(int seconds) {
        for (int i = 0; i < seconds; i++) game.getMods().tick(game);
    }

    private TeamImpl addTeam(boolean bed, boolean valid) {
        var block = stub(Block.class, (p, m, a) -> bed);
        var placement = stub(BlockPlacement.class, (p, m, a) -> block);
        var target = new TargetBlockImpl(new Location(0, 0, 0, 0, 0, stub(World.class, (p, m, a) -> null)) {
            @Override public BlockPlacement getBlock() { return placement; }
        });
        target.setValid(valid);
        var team = new TeamImpl();
        team.setGame(game);
        team.setTarget(target);
        game.getTeamsInGame().add(team);
        return team;
    }

    @Test
    void suddenDeathExpiresEachRemainingBedOnceAtFifteenSeconds() {
        var red = addTeam(true, true);
        addTeam(true, false);
        addTeam(false, true);
        var blue = addTeam(true, true);
        game.setStatus(GameStatus.WAITING);
        advance(30);
        start(SUDDEN_DEATH);
        advance(14);
        assertTrue(invalidated.isEmpty());
        advance(1);
        assertEquals(List.of(red, blue), invalidated);
        advance(120);
        assertEquals(2, invalidated.size());
    }

    @Test
    void portalChaosChecksWhoIsAliveAtEveryMinuteAndResetsBetweenRounds() {
        var pearl = stub(ItemStack.class, (p, m, a) -> { throw new AssertionError(m); });
        new ItemStackFactory() {
            {
                itemConverter.registerP2W(String.class, name -> {
                    assertEquals("ender_pearl", name);
                    return pearl;
                });
            }
            @Override protected ItemStackBuilder builder0() { throw new AssertionError(); }
            @Override protected ItemStackView asView0(ItemStack stack) { throw new AssertionError(); }
        };

        class Participant extends BedWarsPlayer {
            boolean dead;
            int received;
            Participant(TeamImpl team) {
                super(stub(Player.class, (p, m, a) -> { throw new AssertionError(m); }));
                TimedModsTest.this.game.getPlayers().add(this);
                if (team != null) team.getPlayers().add(this);
            }
            @Override public boolean isOnline() { return true; }
            @Override public boolean isDead() { return dead; }
            @Override public GameImpl getGame() { return TimedModsTest.this.game; }
            @Override public PlayerContainer getPlayerInventory() {
                return stub(PlayerContainer.class, (p, method, args) -> {
                    assertEquals("addItem", method.getName());
                    var items = (ItemStack[]) args[0];
                    assertEquals(1, items.length);
                    assertSame(pearl, items[0]);
                    received++;
                    return List.of();
                });
            }
        }
        var team = addTeam(true, true);
        var alive = new Participant(team);
        var respawning = new Participant(team);
        var spectator = new Participant(team);
        var unassigned = new Participant(null);
        respawning.dead = true;
        spectator.setSpectator(true);
        start(PORTAL_CHAOS);
        advance(59);
        assertEquals(0, alive.received);
        advance(1);
        assertEquals(1, alive.received);
        assertEquals(0, respawning.received);
        respawning.dead = false;
        advance(60);
        assertEquals(2, alive.received);
        assertEquals(1, respawning.received);
        assertEquals(0, spectator.received);
        assertEquals(0, unassigned.received);
        assertTrue(invalidated.isEmpty());
        advance(45);
        game.setStatus(GameStatus.GAME_END_CELEBRATING);
        advance(60);
        assertEquals(2, alive.received);
        game.getMods().reset();
        start(PORTAL_CHAOS);
        advance(59);
        assertEquals(2, alive.received);
        advance(1);
        assertEquals(3, alive.received);
    }

    @Test
    void splitVoteFallsBackToNormalEvenWithAPlurality() {
        var mods = game.getMods();
        for (var mode : List.of(SUDDEN_DEATH, SUDDEN_DEATH, PORTAL_CHAOS, REVENGE, NORMAL)) {
            var id = UUID.randomUUID();
            mods.join(id);
            mods.vote(id, mode);
        }
        assertEquals(NORMAL, mods.lock());
    }
}
