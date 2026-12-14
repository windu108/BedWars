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

package org.screamingsandals.bedwars.bukkit;

import org.bukkit.entity.Villager;
import org.bukkit.entity.WanderingTrader;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.screamingsandals.lib.impl.bukkit.entity.villager.BukkitVillager;
import org.screamingsandals.lib.impl.bukkit.entity.villager.BukkitWanderingTrader;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ShopkeeperAgeTest {
    private final BukkitPlatformService platform = new BukkitPlatformService();
    private final List<String> calls = new ArrayList<>();

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void wanderingTraderCanSpawnWithoutBeingCastToVillager(boolean baby) {
        var trader = new BukkitWanderingTrader(entity(WanderingTrader.class));
        platform.setShopkeeperBaby(trader, baby);
        assertEquals(List.of(baby ? "setBaby" : "setAdult"), calls);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void villagerStillReceivesConfiguredAge(boolean baby) {
        var villager = new BukkitVillager(entity(Villager.class));
        platform.setShopkeeperBaby(villager, baby);
        assertEquals(List.of(baby ? "setBaby" : "setAdult"), calls);
    }

    private <T> T entity(Class<T> type) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, method, args) -> {
            calls.add(method.getName());
            return null;
        }));
    }
}
