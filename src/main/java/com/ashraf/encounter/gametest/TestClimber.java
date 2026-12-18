package com.ashraf.encounter.gametest;

import com.mojang.authlib.GameProfile;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayer;

import java.util.UUID;

/**
 * A server player for GameTests that, unlike NeoForge's {@link FakePlayer}, can ride (FakePlayer refuses
 * {@code startRiding}, and climbing is riding). It borrows a FakePlayer's do-nothing network handler, so
 * packets sent to it go nowhere and it never needs a real connection.
 */
final class TestClimber extends ServerPlayer {
    TestClimber(ServerLevel level, String name) {
        super(level.getServer(), level, new GameProfile(UUID.randomUUID(), name), ClientInformation.createDefault());
        this.connection = new FakePlayer(level, new GameProfile(UUID.randomUUID(), name + "_net")).connection;
    }

    @Override public boolean isSpectator() { return false; }
    @Override public boolean isCreative() { return false; }
}
