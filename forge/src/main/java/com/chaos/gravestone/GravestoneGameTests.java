package com.chaos.gravestone;
import com.chaos.gravestone.client.RegressionTest;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.common.util.FakePlayerFactory;
@GameTestHolder(ChaosGravestone.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GravestoneGameTests {
    @GameTest(templateNamespace = "chaosgravestone", template = "empty", timeoutTicks = 100)
    public static void inventoryRoundtrip(GameTestHelper helper) {
        var player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "GraveTest"));
        BlockPos pos = helper.absolutePos(new BlockPos(3, 3, 3));
        player.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        GravestoneSelfTest.run(player);
        helper.succeed();
    }

    /** Muertes reales: FakePlayer ignora die(), así que se usa un ServerPlayer simulado. */
    @GameTest(templateNamespace = "chaosgravestone", template = "empty", timeoutTicks = 100)
    public static void regressions(GameTestHelper helper) {
        MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, LivingDeathEvent.class, event -> {
            if (RegressionTest.cancelNextDeath && event.getEntity() instanceof ServerPlayer player) {
                player.setHealth(1.0F);
                event.setCanceled(true);
            }
        });
        ServerPlayer player = new ServerPlayer(helper.getLevel().getServer(), helper.getLevel(),
            new GameProfile(UUID.randomUUID(), "RegressionTest"));
        // Conexión en memoria: makeMockServerPlayerInLevel no abre el canal y Forge lo necesita.
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        player.server.getPlayerList().placeNewPlayer(connection, player);
        BlockPos pos = helper.absolutePos(new BlockPos(3, 3, 3));
        player.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        if (net.minecraftforge.fml.ModList.get().isLoaded("ohmega")) com.chaos.gravestone.client.SelfTestCompat.bindOhmega();
        boolean ok = RegressionTest.run(player);
        player.server.getPlayerList().remove(player);
        if (!ok) throw new IllegalStateException("Regression test failed, see [regression] in the log");
        helper.succeed();
    }
}
