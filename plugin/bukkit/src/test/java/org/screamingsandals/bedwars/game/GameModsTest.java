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

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.screamingsandals.bedwars.game.GameMods.Mode.NORMAL;
import static org.screamingsandals.bedwars.game.GameMods.Mode.REVENGE;

class GameModsTest {
    private final GameMods mods = new GameMods();
    private final UUID a = UUID.randomUUID(), b = UUID.randomUUID(), c = UUID.randomUUID();

    @Test
    void normalByDefaultAndOnAnEvenSplit() {
        mods.join(a);
        mods.join(b);
        assertEquals(NORMAL, mods.choice(a));
        assertEquals(2, mods.count(NORMAL));
        assertEquals(2, mods.majority());
        assertTrue(mods.vote(a, REVENGE));
        assertTrue(mods.vote(a, REVENGE));
        assertEquals(1, mods.count(REVENGE));
        assertEquals(NORMAL, mods.lock());
    }

    @Test
    void changedVotesCountOnceAndResultLocksAtStart() {
        mods.join(a);
        mods.join(b);
        mods.join(c);
        assertEquals(2, mods.majority());
        mods.vote(a, REVENGE);
        mods.vote(b, REVENGE);
        mods.vote(b, NORMAL);
        assertEquals(2, mods.count(NORMAL));
        mods.vote(c, REVENGE);
        assertEquals(REVENGE, mods.lock());
        assertFalse(mods.vote(a, NORMAL));
        mods.leave(c);
        assertEquals(REVENGE, mods.lock());
    }

    @Test
    void leaversDoNotCountAndRejoiningStartsOnNormal() {
        mods.join(a);
        mods.join(b);
        mods.join(c);
        mods.vote(a, REVENGE);
        mods.vote(b, REVENGE);
        mods.leave(b);
        assertFalse(mods.vote(b, REVENGE));
        assertEquals(1, mods.count(REVENGE));
        mods.join(b);
        assertEquals(NORMAL, mods.choice(b));
        mods.leave(b);
        mods.leave(c);
        assertEquals(REVENGE, mods.lock());
    }

    @Test
    void separateArenasAndNewRoundsHaveIndependentResults() {
        var other = new GameMods();
        mods.join(a);
        other.join(b);
        assertFalse(mods.vote(b, REVENGE));
        mods.vote(a, REVENGE);
        assertEquals(REVENGE, mods.lock());
        assertEquals(NORMAL, other.lock());
        mods.reset();
        assertFalse(mods.canVote(a));
        mods.join(a);
        assertEquals(NORMAL, mods.choice(a));
        assertEquals(NORMAL, mods.lock());
        mods.reset();
        assertEquals(NORMAL, mods.lock());
    }

    @Test
    void protectsExistingHotbarItemsAndReservedWoolSlot() {
        assertEquals(4, GameMods.freeSlot(4, 1, slot -> true));
        assertEquals(6, GameMods.freeSlot(4, 5, slot -> slot != 4));
        assertEquals(3, GameMods.freeSlot(8, 1, slot -> slot == 3));
        assertEquals(-1, GameMods.freeSlot(4, 1, slot -> false));
    }
}
