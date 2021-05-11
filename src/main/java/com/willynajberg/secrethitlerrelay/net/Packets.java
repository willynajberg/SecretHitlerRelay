package com.willynajberg.secrethitlerrelay.net;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Iterator;

import com.esotericsoftware.kryo.Kryo;
import com.esotericsoftware.kryonet.Connection;
import com.esotericsoftware.kryonet.EndPoint;
import com.willynajberg.secrethitlerrelay.net.Packets.GameEnded.GameResult;
import com.willynajberg.secrethitlerrelay.net.ServerRelay.Color;
import com.willynajberg.secrethitlerrelay.net.ServerRelay.RelayConnection;
import com.willynajberg.secrethitlerrelay.net.ServerRelay.ServerInfo;

public class Packets {

    public static void registerPackets(EndPoint endPoint) {
        Kryo kryo = endPoint.getKryo();
        kryo.register(Login.class, 14);
        kryo.register(AddPlayer.class, 15);
        kryo.register(RemovePlayer.class, 16);
        kryo.register(Player.class, 17);
        kryo.register(ServerInfoRequest.class, 18);
        kryo.register(SendTextMessage.class, 19);
        kryo.register(Login.ConnectionResult.class, 20);
        kryo.register(NewHost.class, 21);
        kryo.register(ServerInfo.class, 22);
        kryo.register(ConnectionRequest.class, 23);
        kryo.register(PacketContainer.class, 24);
        kryo.register(StartGame.class, 25);
        kryo.register(HostTimedOut.class, 26);
        kryo.register(PlayerDisconnected.class, 27);
        kryo.register(CloseConnection.class, 28);
        kryo.register(UpdatePlayers.class, 29);
        kryo.register(ServerListRequest.class, 30);
        kryo.register(Color.class, 31);
        kryo.register(AssignedRole.class, 32);
        kryo.register(FascistList.class, 33);
        kryo.register(int[].class, 34);
        kryo.register(ShuffleCards.class, 35);
        kryo.register(NewPresident.class, 36);
        kryo.register(NewChancellor.class, 37);
        kryo.register(CastVote.class, 38);
        kryo.register(VoteEnded.class, 39);
        kryo.register(DrawPolicies.class, 40);
        kryo.register(PresidentDiscarded.class, 41);
        kryo.register(ChancellorEnacted.class, 42);
        kryo.register(PolicyEnacted.class, 43);
        kryo.register(ExaminePolicies.class, 44);
        kryo.register(ExaminePartyRequest.class, 45);
        kryo.register(ExamineParty.class, 46);
        kryo.register(NewCandidateRequest.class, 47);
        kryo.register(SetPlayerAwaiting.class, 48);
        kryo.register(ExecutionRequest.class, 49);
        kryo.register(ExecutePlayer.class, 50);
        kryo.register(VetoRequest.class, 51);
        kryo.register(VetoRequestResponse.class, 52);
        kryo.register(GameEnded.class, 53);
        kryo.register(GameResult.class, 54);
        kryo.register(RevealPlayerRole.class, 55);
        kryo.register(String[].class, 56);
        kryo.register(SyncGame.class, 57);
        kryo.register(KickPlayer.class, 58);
        kryo.register(BanRequest.class, 59);
        kryo.register(GameFinished.class, 60);
        kryo.register(StatsRequest.class, 61);
        kryo.register(PlayerStatsRequest.class, 62);
        kryo.register(UnbanRequest.class, 63);
        kryo.register(byte[].class, 64);
    }
	
    public static class NewHost implements IRelayPacket {
    	public ServerInfo serverInfo;
    	public int serverConnectionID;
    	public String token;
    	
		@Override
		public void handle(ServerRelay sr, Connection c) {
			sr.addTask(() -> {
				NewHost packet = new NewHost();

				if (token == null) {
					token = sr.generateNewToken((RelayConnection)c);
				} else {
					sr.validateToken((RelayConnection) c, token);
				}

				if (token != null && ((RelayConnection) c).dbUserId != 0) {
					if (!sr.servers.containsKey(c.getID()) && serverInfo.maxPlayers >= 5 && serverInfo.maxPlayers <= 10) {
						serverInfo.address = c.getRemoteAddressTCP().getAddress().getHostAddress();
						serverInfo.accessKey = sr.getUniqueKey();

						sr.servers.put(c.getID(), serverInfo);
						sr.hosts.put(c.getID(), (RelayConnection) c);

						packet.serverConnectionID = c.getID();
						packet.serverInfo = serverInfo;
						packet.token = token;

						((RelayConnection) c).accessKey = serverInfo.accessKey;
						((RelayConnection) c).isHost = true;
					}
				}

				c.sendTCP(packet);
			});
		}
    	
    }
    
    public static class ConnectionRequest implements IRelayPacket {
    	public String address, name, password, token;
    	public boolean res;
		@Override
		public void handle(ServerRelay sr, Connection c) {
			sr.addTask(() -> {
				ConnectionRequest packet = new ConnectionRequest();
				packet.res = false;

				if (((RelayConnection) c).connected == -1) {
					if (address != null && address.length() == 6) {
						if (token == null) {
							token = sr.generateNewToken((RelayConnection)c);
						} else {
							sr.validateToken((RelayConnection) c, token);
						}

						if (token != null && ((RelayConnection) c).dbUserId != 0) {
							for (Connection con : sr.server.getConnections()) {
								if (con instanceof RelayConnection) {
									RelayConnection rc = (RelayConnection) con;

									if (rc.isHost) {
										if (rc.accessKey.equals(address) && sr.servers.containsKey(rc.getID())) {
											if (!sr.checkBanned(rc.dbUserId, ((RelayConnection) c).dbUserId)) {
												((RelayConnection) c).connected = rc.getID();

												packet.res = true;
												packet.name = name;
												packet.password = password;
												packet.address = address;
												packet.token = token;

												rc.connections.add(c.getID());
											}
										}
									}
								}
							}
						}
					}
				}

				c.sendTCP(packet);
			});
		}
    }
    
    public static class StatsRequest implements IRelayPacket {
    	public int id;
    	public int sendTo;
    	public String token;
    	
    	public int plyGamesPlayed, plyGamesPlayedF, plyGamesPlayedH, plyGamesPlayedL, plyGamesWonF, plyGamesWonH, plyGamesWonL;
    	public int globalGamesPlayed, globalGamesWonF, globalGamesWonL, globalUsers;
    	
		@Override
		public void handle(ServerRelay sr, Connection c) {
			sr.addRequest(() -> {
				boolean doGlobal = false;

				if (((RelayConnection) c).dbUserId == 0 && token != null) {
					sr.validateToken((RelayConnection) c, token);
				}

				if (id == 0) {
					doGlobal = true;
					id = c.getID();
				} else if (!((RelayConnection) c).isHost) return;

				try {
					PreparedStatement prepSt = sr.st.getConnection().prepareStatement("SELECT " +
							"COUNT(gameId) AS games_played, " +
							"COUNT(CASE role WHEN \"f\" THEN 1 ELSE NULL END) as games_played_fascist, " +
							"COUNT(CASE role WHEN \"h\" THEN 1 ELSE NULL END) as games_played_hitler, " +
							"COUNT(CASE role WHEN \"l\" THEN 1 ELSE NULL END) as games_played_liberal, " +
							"COUNT(CASE WHEN role = \"f\" AND result IN (\"fe\", \"fp\") THEN 1 ELSE NULL END) as games_won_fascist, " +
							"COUNT(CASE WHEN role = \"h\" AND result IN (\"fe\", \"fp\") THEN 1 ELSE NULL END) as games_won_hitler, " +
							"COUNT(CASE WHEN role = \"l\" AND result IN (\"lk\", \"lp\") THEN 1 ELSE NULL END) as games_won_liberal " +
							"FROM users_games INNER JOIN games on gameId = id WHERE userId = ? LIMIT 1;");
					prepSt.setLong(1, ((RelayConnection) sr.getConnectionById(id)).dbUserId);
					ResultSet rs = prepSt.executeQuery();

					StatsRequest p = new StatsRequest();

					while (rs.next()) {
						p.plyGamesPlayed = rs.getInt("games_played");
						p.plyGamesPlayedF = rs.getInt("games_played_fascist");
						p.plyGamesPlayedH = rs.getInt("games_played_hitler");
						p.plyGamesPlayedL = rs.getInt("games_played_liberal");
						p.plyGamesWonF = rs.getInt("games_won_fascist");
						p.plyGamesWonH = rs.getInt("games_won_hitler");
						p.plyGamesWonL = rs.getInt("games_won_liberal");
					}

					if (sendTo != 0 && ((RelayConnection) c).isHost && ((RelayConnection) c).connections.contains(sendTo)) {
						sr.server.sendToTCP(sendTo, p);
						return;
					}

					if (doGlobal) {
						rs = sr.st.executeQuery("SELECT COUNT(id) FROM games LIMIT 1");
						if (rs.next()) p.globalGamesPlayed = rs.getInt(1);

						rs = sr.st.executeQuery("SELECT COUNT(id) FROM users LIMIT 1");
						if (rs.next()) p.globalUsers = rs.getInt(1);

						rs = sr.st.executeQuery("SELECT result, COUNT(result) FROM games GROUP BY result;");

						while (rs.next()) {
							if (rs.getString(1).equals("lk") || rs.getString(1).equals("lp")) {
								p.globalGamesWonL += rs.getInt(2);
							} else if (rs.getString(1).equals("fe") || rs.getString(1).equals("fp")) {
								p.globalGamesWonF += rs.getInt(2);
							}
						}
					}

					sr.server.sendToTCP(id, p);
				} catch (SQLException e) {
					e.printStackTrace();
				}
			});
			
		}
    }
    
    public static class PacketContainer implements IRelayPacket {
    	public int dest, origin;
    	public Object packet;
    	
		@Override
		public void handle(ServerRelay sr, Connection c) {
			sr.addTask(() -> {
				if (packet instanceof IPacket || packet instanceof IRelayPacket) {
					if (((RelayConnection) c).isHost) {
						if (dest > 0) {
							if (((RelayConnection) c).connections.contains(dest)) {
								sr.server.sendToTCP(dest, packet);
							}
						} else {
							for (int cid : ((RelayConnection) c).connections) {
								if (cid > 0) {
									sr.server.sendToTCP(cid, packet);
								}
							}
						}
					} else {
						if (packet instanceof IRelayPacket) return;

						RelayConnection host = sr.hosts.get(((RelayConnection) c).connected);

						if (host != null && host.isHost && host.connections.contains(c.getID())) {
							PacketContainer relayedPacket = new PacketContainer();
							relayedPacket.packet = packet;
							relayedPacket.origin = c.getID();
							sr.server.sendToTCP(host.getID(), relayedPacket);
						}
					}
				}
			});
		}
    }
    
    public static class HostTimedOut implements IRelayPacket {
		@Override
		public void handle(ServerRelay sr, Connection c) {}
    }
    
    public static class PlayerDisconnected implements IRelayPacket {
		@Override
		public void handle(ServerRelay sr, Connection c) {}
    }
    
    public static class CloseConnection implements IRelayPacket {
    	int id;
		@Override
		public void handle(ServerRelay sr, Connection c) {
			sr.addTask(() -> {
				if (((RelayConnection) c).isHost) {
					if (((RelayConnection) c).connections.contains(id)) {
						sr.getConnectionById(id).close();
					}
				}
			});
		}
    }
    
    public static class UpdatePlayers implements IRelayPacket {
        int players;

		@Override
		public void handle(ServerRelay sr, Connection c) {
			sr.addRequest(() -> {
				if (((RelayConnection) c).isHost) {
					ServerInfo s = sr.servers.get(c.getID());

					if (s != null && players >= 0 && players <= s.maxPlayers) {
						s.players = players;
					}
				}
			});
		}
    }
    
    public static class ServerListRequest implements IRelayPacket {
        ServerInfo serverInfo;
        boolean last;
		@Override
		public void handle(ServerRelay sr, Connection c) {
			sr.addRequest(() -> {
				int i = 0;
				Iterator<Integer> it = sr.servers.keySet().iterator();

				while (i <= 50 && it.hasNext()) {
					ServerListRequest packet = new ServerListRequest();
					packet.serverInfo = sr.servers.get(it.next());
					c.sendTCP(packet);
					i++;
				}

				ServerListRequest packet = new ServerListRequest();
				packet.last = true;
				c.sendTCP(packet);
			});
		}
    }
    
    public static class GameFinished implements IRelayPacket {
    	public GameResult result;
    	public int[] activePlayers;
    	public int[] playerRoles;
    	
		@Override
		public void handle(ServerRelay sr, Connection c) {
			sr.addTask(() -> {
				if (((RelayConnection) c).dbUserId == 0) return;

				if (((RelayConnection) c).isHost && result != GameResult.PLAYER_LEFT) {
					if (activePlayers != null && playerRoles != null) {
						for (int i = 0; i < activePlayers.length; i++) {
							RelayConnection rc = (RelayConnection) sr.getConnectionById(activePlayers[i]);

							if (rc != null) {
								if (rc.connected != c.getID())
									return;
								if (rc.dbUserId == 0)
									return;
							} else
								return;
						}

						sr.gameEnded((RelayConnection) c, result, activePlayers, playerRoles);
					}
				}
			});

		}
    	
    }
    
    public static class BanRequest implements IRelayPacket {
    	public int cid;
    	public String name;

		@Override
		public void handle(ServerRelay sr, Connection c) {
			sr.addTask(() -> {
				RelayConnection toBan = (RelayConnection)sr.getConnectionById(cid);

				if (toBan != null && toBan != c && ((RelayConnection) c).dbUserId != 0 &&
						toBan.dbUserId != 0 && toBan.connected == c.getID()) {
					sr.banPlayer(((RelayConnection) c).dbUserId, toBan.dbUserId, name);
					toBan.close();
				}
			});
		}
    }
    
    public static class UnbanRequest implements IRelayPacket {
    	public String token;
    	public String name;
    	public int id;
    	
		@Override
		public void handle(ServerRelay sr, Connection c) {
			sr.addRequest(() -> {
				if (((RelayConnection) c).dbUserId == 0 && token != null) {
					sr.validateToken((RelayConnection) c, token);
				}

				if (((RelayConnection) c).dbUserId != 0) {
					sr.unbanPlayer(((RelayConnection) c).dbUserId, name, id);
				}
			});

		}
    }
    
    public static boolean isValid (String value) {
        if (value == null) return false;

        value = value.trim();
        if (value.length() == 0) return false;

        return true;
    }
    
    public interface IPacket {
    	void handle(ServerRelay sr, Connection c);
    }
    
    public interface IRelayPacket {
    	void handle(ServerRelay sr, Connection c);
    }

    public static class Login implements IPacket {
        public enum ConnectionResult {
            CONNECTION_SUCCESS, NAME_TOO_LONG, NAME_EXISTS, NAME_INVALID, PASSWORD_NEEDED, PASSWORD_INCORRECT, SERVER_FULL
        }
        
        public String address;
    	public String name;
        public String password;
        public int numPlayers, localPlayerID;
        public ConnectionResult result;
        
		@Override
		public void handle(ServerRelay sr, Connection c) {}
    }
    
    public static class StartGame implements IPacket {
        public int startingPlayers;

		@Override
		public void handle(ServerRelay sr, Connection c) {}
    }

	public static class AddPlayer implements IPacket {
		public Player player;

		@Override
		public void handle(ServerRelay arg0, Connection arg1) {}
	}
    
    public static class RemovePlayer implements IPacket {
        public int id;

		@Override
		public void handle(ServerRelay sr, Connection c) {}
    }
    
    public static class ServerInfoRequest implements IPacket {
        public String name, address;
        public int players, maxPlayers;
        public boolean passworded;
        
		@Override
		public void handle(ServerRelay sr, Connection c) {}
    }
    
    public static class SendTextMessage implements IPacket {
        public Player player;
        public String text;
        public String[] params;
        
		@Override
		public void handle(ServerRelay sr, Connection c) {}
    }
    
    public static class AssignedRole implements IPacket {
        public byte roleID;

		@Override
		public void handle(ServerRelay sr, Connection c) {}
    }

    public static class FascistList implements IPacket {
        public int[] fascists;
        public int secretHitler;
		@Override
		public void handle(ServerRelay sr, Connection c) {}
    }
    

    public static class ShuffleCards implements IPacket {

		@Override
		public void handle(ServerRelay sr, Connection c) {}
    }
    
    public static class NewPresident implements IPacket {
        public int id;
        public boolean lastElectionFailed;

		@Override
		public void handle(ServerRelay sr, Connection c) {}
    }
    
    public static class NewChancellor implements IPacket {
        public int id;

		@Override
		public void handle(ServerRelay sr, Connection c) {}
    }
   
    public static class CastVote implements IPacket {
        public boolean vote;
        public int voterID;
		@Override
		public void handle(ServerRelay sr, Connection c) {}
    }
    
    public static class VoteEnded implements IPacket {
        public boolean success;

		@Override
		public void handle(ServerRelay sr, Connection c) {}
    }
    
    public static class DrawPolicies implements IPacket {
        public int[] policies;
        public boolean fromPresident;
        
		@Override
		public void handle(ServerRelay sr, Connection c) {}
    }
    
    public static class PresidentDiscarded implements IPacket {
        public int id;

		@Override
		public void handle(ServerRelay sr, Connection c) {}
    }
    
    public static class ChancellorEnacted implements IPacket {
        public int id;

		@Override
		public void handle(ServerRelay sr, Connection c) {}
    }
    
    public static class PolicyEnacted implements IPacket {
        public int id;
        public boolean fromFailedElection;
        
		@Override
		public void handle(ServerRelay sr, Connection c) {}
    }
    
    public static class ExaminePolicies implements IPacket {
        public int[] policies;

		@Override
		public void handle(ServerRelay sr, Connection c) {}
    }
    
    public static class ExaminePartyRequest implements IPacket {

		@Override
		public void handle(ServerRelay sr, Connection c) {}
    }
    
    public static class ExamineParty implements IPacket {
        public int id;
        public byte roleId;
        
		@Override
		public void handle(ServerRelay sr, Connection c) {}
    }
    
    public static class NewCandidateRequest implements IPacket {
        public int id;

		@Override
		public void handle(ServerRelay sr, Connection c) {}
    }
    
    public static class SetPlayerAwaiting implements IPacket {
        public int id;
        public boolean awaiting;
        
		@Override
		public void handle(ServerRelay sr, Connection c) {}
    }
    
    public static class ExecutionRequest implements IPacket {
		@Override
		public void handle(ServerRelay sr, Connection c) {}
    }
    
    public static class ExecutePlayer implements IPacket {
        public int id;

		@Override
		public void handle(ServerRelay sr, Connection c) {}
    }
    
    public static class VetoRequest implements IPacket {
		@Override
		public void handle(ServerRelay sr, Connection c) {}
    }
    
    public static class VetoRequestResponse implements IPacket {
        public boolean accepted;

		@Override
		public void handle(ServerRelay sr, Connection c) {}
    }
    
    public static class RevealPlayerRole implements IPacket {
        public int id;
        public byte roleID;
        
		@Override
		public void handle(ServerRelay sr, Connection c) {}
    }
    
    public static class GameEnded implements IPacket {
        public enum GameResult {
            FAS_WIN_POLICIES, FAS_WIN_ELECTED, LIB_WIN_POLICIES, LIB_WIN_KILLED, PLAYER_LEFT
        }

        public GameResult gameResult;

		@Override
		public void handle(ServerRelay sr, Connection c) {}
    }
    
    public static class SyncGame implements IPacket {
        public int fasEnacted, libEnacted, drawPile, failedElections;

		@Override
		public void handle(ServerRelay sr, Connection c) {}
    }
    
    public static class KickPlayer implements IPacket {
        public int id;

		@Override
		public void handle(ServerRelay sr, Connection c) {}
    }
    
    public static class PlayerStatsRequest implements IPacket {
        public int id;

		@Override
		public void handle(ServerRelay sr, Connection c) {}
    }
}
