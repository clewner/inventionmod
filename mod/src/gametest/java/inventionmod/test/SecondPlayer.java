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
	private final ServerPlayer player;
	private final EmbeddedChannel channel;

	private SecondPlayer(ServerPlayer player, EmbeddedChannel channel) {
		this.player = player;
		this.channel = channel;
	}

	static SecondPlayer join(MinecraftServer server) {
		CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "SecondPlayer"), false);
		ServerPlayer player = new ServerPlayer(server, server.overworld(), cookie.gameProfile(), cookie.clientInformation());
		Connection connection = new Connection(PacketFlow.SERVERBOUND);
		SecondPlayer secondPlayer = new SecondPlayer(player, new EmbeddedChannel(connection));
		server.getPlayerList().placeNewPlayer(connection, player, cookie);
		return secondPlayer;
	}

	ServerPlayer player() {
		return player;
	}

	List<String> listMessages() {
		channel.runPendingTasks();
		return channel.outboundMessages().stream().map(String::valueOf).toList();
	}
}
