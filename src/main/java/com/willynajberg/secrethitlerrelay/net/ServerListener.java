package com.willynajberg.secrethitlerrelay.net;

import com.esotericsoftware.kryonet.Connection;
import com.esotericsoftware.kryonet.Listener;
import com.willynajberg.secrethitlerrelay.net.Packets.IRelayPacket;
import com.willynajberg.secrethitlerrelay.net.Packets.PacketContainer;
import com.willynajberg.secrethitlerrelay.net.ServerRelay.RelayConnection;

public class ServerListener implements Listener {
	public ServerRelay sr;
	
	public ServerListener(ServerRelay sr) {
		this.sr = sr;
	}

    public void connected(Connection c) {}

    public void disconnected(Connection c) {
    	sr.addTask(() -> {
			RelayConnection rc = (RelayConnection) c;

			if (sr.servers != null) {
				if (sr.servers.containsKey(c.getID())) {
					for (int cid : rc.connections) {
						sr.server.sendToTCP(cid, new Packets.HostTimedOut());
					}

					sr.servers.remove(c.getID());
					sr.hosts.remove(c.getID());
				} else if (rc.connected > -1) {
					RelayConnection host = sr.hosts.get(rc.connected);

					if (host != null) {
						host.connections.remove(rc.getID());

						Packets.PlayerDisconnected packet = new Packets.PlayerDisconnected();

						PacketContainer relayedPacket = new PacketContainer();
						relayedPacket.packet = packet;
						relayedPacket.origin = rc.getID();

						sr.server.sendToTCP(rc.connected, relayedPacket);
					}
				}
			}
		});
    }

    public void received (Connection c, Object o) {
        if (o instanceof IRelayPacket) {
            ((IRelayPacket) o).handle(sr, c);
        }
    }
}
