package inventionmod.test;

import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;

/** A player without a game behind it, which remembers everything the server sends. */
class SecondPlayer {
	private final EmbeddedChannel channel;

	private SecondPlayer(EmbeddedChannel channel) {
		this.channel = channel;
	}

	static SecondPlayer join(MinecraftServer server) {
		CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "SecondPlayer"), false);
		ServerPlayer player = new ServerPlayer(server, server.overworld(), cookie.gameProfile(), cookie.clientInformation());
		Connection connection = new Connection(PacketFlow.SERVERBOUND);
		SecondPlayer secondPlayer = new SecondPlayer(new EmbeddedChannel(connection));
		server.getPlayerList().placeNewPlayer(connection, player, cookie);
		return secondPlayer;
	}

	List<String> listMessages() {
		channel.runPendingTasks();
		return channel.outboundMessages().stream().map(String::valueOf).toList();
	}
}
