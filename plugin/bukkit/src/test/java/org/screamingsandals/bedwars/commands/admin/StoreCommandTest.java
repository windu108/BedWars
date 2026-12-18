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

package org.screamingsandals.bedwars.commands.admin;

import org.junit.jupiter.api.Test;
import org.screamingsandals.lib.world.Location;
import org.screamingsandals.lib.world.World;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class StoreCommandTest {
    private World world() {
        return (World) Proxy.newProxyInstance(World.class.getClassLoader(), new Class[]{World.class},
                (self, method, args) -> method.getName().equals("equals") && self == args[0]);
    }

    @Test
    void removalIncludesTheBoundaryAndRespectsHeightAndWorld() {
        var world = world();
        var player = new Location(0.25, 64, -1, 0, 0, world);
        var near = new Location(1.25, 65, -2, 0, 0, world);
        var edge = new Location(2.25, 64, -1, 90, 0, world);
        var outside = new Location(2.26, 64, -1, 0, 0, world);
        var corner = new Location(2.25, 64, 1, 0, 0, world);
        var above = new Location(0.25, 66.1, -1, 0, 0, world);
        var other = new Location(0.25, 64, -1, 0, 0, world());
        var shops = new ArrayList<>(List.of(player, near, edge, outside, corner, above, other));
        assertTrue(shops.removeIf(shop -> StoreCommand.inRemovalRadius(player, shop)));
        assertEquals(List.of(outside, corner, above, other), shops);
        assertFalse(shops.removeIf(shop -> StoreCommand.inRemovalRadius(player, shop)));
    }
}
