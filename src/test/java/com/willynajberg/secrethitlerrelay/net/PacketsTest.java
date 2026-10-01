package com.willynajberg.secrethitlerrelay.net;

import com.esotericsoftware.kryonet.Server;
import com.willynajberg.secrethitlerrelay.net.ServerRelay.RelayConnection;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class PacketsTest {
    private final ServerRelay relay = new ServerRelay(null, null, 0, 0);
    private final RecordingServer network = new RecordingServer();
    private final RelayConnection host = connection(10);
    private final RelayConnection guest = connection(20);

    PacketsTest() throws Exception {
        // Replace socket delivery only; handlers and the ordered worker remain real.
        relay.server.dispose();
        relay.server = network;
        host.isHost = true;
        host.connections.add(20);
        host.connections.add(21);
        guest.connected = 10;
        relay.hosts.put(10, host);
        ServerRelay.ServerInfo info = new ServerRelay.ServerInfo();
        info.maxPlayers = 10;
        info.players = 3;
        relay.servers.put(10, info);
    }

    @AfterEach
    void close() { relay.close(); }

    private static RelayConnection connection(int id) {
        return new RelayConnection() {
            @Override public int getID() { return id; }
        };
    }

    private void handle(Packets.IRelayPacket packet, RelayConnection sender) throws Exception {
        packet.handle(relay, sender);
        CountDownLatch done = new CountDownLatch(1);
        relay.addTask(done::countDown);
        assertTrue(done.await(5, TimeUnit.SECONDS), "Relay worker did not finish");
    }

    private Packets.PacketContainer message(int destination) {
        Packets.PacketContainer message = new Packets.PacketContainer();
        message.dest = destination;
        message.packet = new Packets.SendTextMessage();
        return message;
    }

    @Test
    void hostRouting() throws Exception {
        Packets.PacketContainer message = message(20);
        handle(message, host);
        assertEquals(List.of(20), network.destinations);
        assertSame(message.packet, network.packets.getFirst());
    }

    @Test
    void broadcast() throws Exception {
        handle(message(0), host);
        assertEquals(2, network.destinations.size());
        assertTrue(network.destinations.containsAll(List.of(20, 21)));
    }

    @Test
    void otherLobby() throws Exception {
        handle(message(99), host);
        assertTrue(network.packets.isEmpty());
    }

    @Test
    void guestRouting() throws Exception {
        Packets.PacketContainer message = message(99);
        message.origin = 123; // A client cannot choose its sender identity.
        handle(message, guest);
        assertEquals(List.of(10), network.destinations);
        Packets.PacketContainer forwarded = (Packets.PacketContainer) network.packets.getFirst();
        assertEquals(20, forwarded.origin);
        assertSame(message.packet, forwarded.packet);
    }

    @Test
    void unjoinedGuest() throws Exception {
        host.connections.remove(20);
        handle(message(0), guest);
        assertTrue(network.packets.isEmpty());
    }

    @Test
    void relayCommand() throws Exception {
        Packets.PacketContainer message = message(0);
        message.packet = new Packets.CloseConnection();
        handle(message, guest);
        assertTrue(network.packets.isEmpty());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 5, 10})
    void playerCount(int count) throws Exception {
        Packets.UpdatePlayers update = new Packets.UpdatePlayers();
        update.players = count;
        handle(update, host);
        assertEquals(count, relay.servers.get(10).players);
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 11})
    void invalidCount(int count) throws Exception {
        Packets.UpdatePlayers update = new Packets.UpdatePlayers();
        update.players = count;
        handle(update, host);
        assertEquals(3, relay.servers.get(10).players);
    }

    @Test
    void guestCount() throws Exception {
        relay.servers.put(20, relay.servers.get(10));
        Packets.UpdatePlayers update = new Packets.UpdatePlayers();
        update.players = 9;
        handle(update, guest);
        assertEquals(3, relay.servers.get(10).players);
    }

    private static class RecordingServer extends Server {
        final List<Integer> destinations = new ArrayList<>();
        final List<Object> packets = new ArrayList<>();

        @Override
        public void sendToTCP(int destination, Object packet) {
            destinations.add(destination);
            packets.add(packet);
        }
    }
}
