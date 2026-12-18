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
    void naturalBedExpirySkipsGoneBedsAndWorksWithoutAVote() {
        var remaining = addTeam(true, true);
        addTeam(true, false);
        addTeam(false, true);
        start(NORMAL);
        GameFinale.tick(game, 1799);
        assertTrue(invalidated.isEmpty());
        GameFinale.tick(game, 1800);
        assertEquals(List.of(remaining), invalidated);
        GameFinale.tick(game, 1801);
        game.setStatus(GameStatus.GAME_END_CELEBRATING);
        GameFinale.tick(game, 1800);
        assertEquals(1, invalidated.size());
    }

    @Test
    void scoreboardFollowsBedBreakShrinkAndActualEnd() {
        addTeam(true, true);
        start(NORMAL);
        game.setGameTime(2700);
        game.setCountdown(2700);
        assertEquals(new GameFinale.Countdown(GameFinale.Phase.BEDS_BREAK, 1800), GameFinale.next(game));
        game.setCountdown(900);
        assertEquals(new GameFinale.Countdown(GameFinale.Phase.SUDDEN_DEATH, 300), GameFinale.next(game));
        game.setCountdown(601);
        assertEquals(new GameFinale.Countdown(GameFinale.Phase.SUDDEN_DEATH, 1), GameFinale.next(game));
        game.setCountdown(600);
        assertEquals(new GameFinale.Countdown(GameFinale.Phase.GAME_END, 600), GameFinale.next(game));
        game.setGameTime(600);
        assertEquals(new GameFinale.Countdown(GameFinale.Phase.GAME_END, 600), GameFinale.next(game));
    }

    @Test
    void scoreboardUsesTheVotedBedTimerOnlyOnce() {
        addTeam(true, true);
        start(SUDDEN_DEATH);
        game.setGameTime(2700);
        game.setCountdown(2700);
        assertEquals(new GameFinale.Countdown(GameFinale.Phase.BEDS_BREAK, 15), GameFinale.next(game));
        advance(15);
        game.setCountdown(2685);
        assertEquals(new GameFinale.Countdown(GameFinale.Phase.SUDDEN_DEATH, 2085), GameFinale.next(game));
    }

    @Test
    void arenaCenterAndBorderIgnoreHeightAndCornerOrder() {
        var world = stub(World.class, (p, m, a) -> null);
        var a = new Location(-60, 2, 10, 0, 0, world);
        var b = new Location(19, 120, 69, 0, 0, world);
        var start = GameFinale.Zone.at(a, b, 2100);
        assertEquals(-20, start.x());
        assertEquals(40, start.z());
        assertEquals(50, start.radius(), 0.0001);
        assertEquals(27.5, GameFinale.Zone.at(b, a, 2370).radius(), 0.0001);
        var last = GameFinale.Zone.at(b, a, 2640);
        assertEquals(5, last.radius(), 0.0001);
        assertEquals(last, GameFinale.Zone.at(a, b, 2699));
        assertEquals(0, last.outsideDistance(new Location(-17, 180, 44, 0, 0, world)), 0.0001);
        assertTrue(last.outsideDistance(new Location(-14, 0, 40, 0, 0, world)) > 0);
    }

    @Test
    void matchLimitPreservesShorterRoundsAndOriginalArenaSettings() {
        game.setGameTime(3600);
        assertEquals(2700, game.getGameTime());
        assertEquals(3600, game.getConfiguredGameTime());
        game.setGameTime(600);
        assertEquals(600, game.getGameTime());
    }

    @Test
    void shorterGeneratorCyclesKeepProgressAndDisplayFractionalSeconds() {
        assertEquals(120, ItemSpawnerImpl.scaledProgress(320 + 160, 320, 240));
        assertEquals(0, ItemSpawnerImpl.scaledProgress(320, 320, 240));
        assertEquals(29, ItemSpawnerImpl.scaledProgress(39, 40, 30));
        assertEquals("1.5", ItemSpawnerImpl.formatSeconds(30));
        assertEquals("12", ItemSpawnerImpl.formatSeconds(240));
    }

    @Test
    void diamondForgeIsPerGoldSpawnerRollsFivePercentAndResets() {
        var location = new Location(0, 0, 0, 0, 0, stub(World.class, (p, m, a) -> null));
        var gold = new ItemSpawnerImpl(location, new ItemSpawnerTypeHolderImpl("gold"));
        var second = new ItemSpawnerImpl(location, new ItemSpawnerTypeHolderImpl("gold"));
        var diamond = new ItemSpawnerImpl(location, new ItemSpawnerTypeHolderImpl("diamond"));
        assertFalse(gold.bonusDiamond(0));
        assertFalse(diamond.enableDiamondForge());
        assertTrue(gold.enableDiamondForge());
        assertFalse(gold.enableDiamondForge());
        assertFalse(second.bonusDiamond(0));
        int successes = 0;
        for (int i = 0; i < 10000; i++) if (gold.bonusDiamond(i / 10000.0)) successes++;
        assertEquals(500, successes);
        assertFalse(gold.bonusDiamond(0.05));
        gold.destroy();
        assertFalse(gold.bonusDiamond(0));
        assertTrue(gold.enableDiamondForge());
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
