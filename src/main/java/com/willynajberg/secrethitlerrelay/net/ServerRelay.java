package com.willynajberg.secrethitlerrelay.net;

import java.io.IOException;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import javax.crypto.Mac;

import com.esotericsoftware.kryonet.Connection;
import com.esotericsoftware.kryonet.Server;
import com.willynajberg.secrethitlerrelay.main.Application;
import com.willynajberg.secrethitlerrelay.net.Packets.GameEnded.GameResult;
import org.apache.commons.codec.binary.Hex;

public class ServerRelay implements AutoCloseable {

	HashMap<Integer, ServerInfo> servers;
	HashMap<Integer, RelayConnection> hosts;
	public Server server;
	public Mac mac;
	public Statement st;
	
    public volatile boolean running;
    // One queue owns lobby state, the JDBC connection, and HMAC state.
    private final ExecutorService tasks = Executors.newSingleThreadExecutor(runnable ->
            new Thread(runnable, "relay-tasks"));
	public ServerRelay(Mac mac, Statement st) {
		this(mac, st, Application.NET_PORT_TCP, Application.NET_PORT_UDP);
	}

	public ServerRelay(Mac mac, Statement st, int tcpPort, int udpPort) {
		servers = new HashMap<>();
		hosts = new HashMap<>();
		
		this.mac = mac;
		this.st = st;
		
		server = new Server() {
            protected Connection newConnection () {
                return new RelayConnection();
            }
        };
        Packets.registerPackets(server);
        server.addListener(new ServerListener(this));
        
        running = true;
        try {
            server.bind(tcpPort, udpPort);
            server.start();
        } catch (IOException e) {
            close();
            throw new IllegalStateException("Could not bind relay ports", e);
        }
    }

    public void addTask(Runnable runnable) {
        if (!running) return;
        try {
            tasks.execute(() -> {
                try {
                    runnable.run();
                } catch (RuntimeException e) {
                    // A malformed request must not prevent later requests from running.
                    e.printStackTrace();
                }
            });
        } catch (RejectedExecutionException e) {
            if (running) throw e;
        }
    }

    public void addRequest(Runnable runnable) {
        addTask(runnable);
    }

    @Override
    public synchronized void close() {
        if (!running) return;
        running = false;
        server.stop();
        try {
            server.dispose();
        } catch (IOException e) {
            e.printStackTrace();
        }
        tasks.shutdown();
        try {
            if (!tasks.awaitTermination(5, TimeUnit.SECONDS)) tasks.shutdownNow();
        } catch (InterruptedException e) {
            tasks.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
    public Connection getConnectionById(int cid) {
        if (server != null) {
            for (Connection c : server.getConnections()) {
                if (c.getID() == cid) {
                    return c;
                }
            }
        }

        return null;
    }
    
    public String generateNewToken(RelayConnection rc) {
    	String token = null;
    	
		try {
			st.executeUpdate("INSERT INTO users () VALUES ();", Statement.RETURN_GENERATED_KEYS);
			ResultSet rs = st.getGeneratedKeys();
			long connectionToken = 0;
			
			if (rs.next()) {
				connectionToken = rs.getLong(1);
				token = Hex.encodeHexString(
						mac.doFinal(Long.toString(connectionToken).getBytes()));
				st.executeUpdate("UPDATE users SET token = '" + token + "', lastIP = '" + rc.getRemoteAddressTCP().getHostString()
						+ "', lastOnline = CURRENT_TIMESTAMP() WHERE id = " + connectionToken + ";");
				rc.dbUserId = connectionToken;
			}
		} catch (SQLException e) {
			e.printStackTrace();
		}
		
    	return token;
    }
    
    public boolean validateToken(RelayConnection rc, String token) {
    	try {
			PreparedStatement prepSt = st.getConnection().prepareStatement("SELECT * FROM users WHERE token = ? LIMIT 1;");
			prepSt.setString(1, token);
			ResultSet rs = prepSt.executeQuery();
			
			if (rs.next()) {
				rc.dbUserId = rs.getLong("id");
				
				st.executeUpdate("UPDATE users SET lastIP = '" + rc.getRemoteAddressTCP().getHostString() 
						+ "', lastOnline = CURRENT_TIMESTAMP() WHERE id = " + rc.dbUserId + ";");
				
				return true;
			}
		} catch (SQLException e) {
			e.printStackTrace();
		}
    	
    	return false;
    }
    
    public void banPlayer(long hostId, long toBan, String name) {
    	try {
			PreparedStatement prepSt = st.getConnection().prepareStatement("INSERT INTO bans "
					+ "VALUES (?, ?, CURRENT_TIMESTAMP(), ?);");
			prepSt.setLong(1, hostId);
			prepSt.setLong(2, toBan);
			prepSt.setString(3, name);
			prepSt.executeUpdate();
		} catch (SQLException e) {
			e.printStackTrace();
		}
    }
    
    public void unbanPlayer(long hostId, String name, int id) {
    	try {
			PreparedStatement prepSt = st.getConnection().prepareStatement("SELECT user, nameUsed FROM bans WHERE host = ?");
			prepSt.setLong(1,  hostId);
			ResultSet rs = prepSt.executeQuery();
			
			long userId = 0;
			int i = 0;
			
			while (rs.next()) {
				if (i == id && name.equals(rs.getString("nameUsed"))) {
					userId = rs.getLong(1);
					break;
				}
				
				i++;
			}
			
			if (userId != 0) {
				prepSt = st.getConnection().prepareStatement("DELETE FROM bans WHERE user = ?");
				prepSt.setLong(1, userId);
				prepSt.executeUpdate();
			}
		} catch (SQLException e) {
			e.printStackTrace();
		}
    }
    
    public boolean checkBanned(long hostId, long user) {
    	try {
			PreparedStatement prepSt = st.getConnection().prepareStatement("SELECT * FROM bans WHERE host = ? AND user = ? LIMIT 1;");
			prepSt.setLong(1, hostId);
			prepSt.setLong(2, user);
			ResultSet rs = prepSt.executeQuery();
			
			if (rs.next()) {
				return true;
			}
		} catch (SQLException e) {
			e.printStackTrace();
		}
    	
    	return false;
    }
    
    public void gameEnded(RelayConnection c, GameResult result, int[] activePlayers, int[] playerRoles) {
    	try {
    		PreparedStatement prepSt = st.getConnection().prepareStatement("INSERT INTO games (host, result, timestamp) VALUES "
    				+ "(?, ?, CURRENT_TIMESTAMP());", PreparedStatement.RETURN_GENERATED_KEYS);
    		
    		prepSt.setLong(1, c.dbUserId);
    		prepSt.setString(2, ((result == GameResult.FAS_WIN_ELECTED) ? "fe" : (result == GameResult.FAS_WIN_POLICIES) ? "fp" : 
    			(result == GameResult.LIB_WIN_KILLED) ? "lk" : (result == GameResult.LIB_WIN_POLICIES) ? "lp" : ""));
    		prepSt.executeUpdate();
    		
    		ResultSet rs = prepSt.getGeneratedKeys();
    		
    		if (rs.next()) {
	    		for (int i = 0; i < activePlayers.length; i++) {
	        		PreparedStatement prepSt2 = st.getConnection().prepareStatement("INSERT INTO users_games "
	        				+ "VALUES (?, ?, ?)");
	    			RelayConnection rc = (RelayConnection) getConnectionById(activePlayers[i]);
	    			
	        		prepSt2.setLong(1, rc.dbUserId);
	        		prepSt2.setLong(2, rs.getLong(1));
	        		prepSt2.setString(3, ((playerRoles[i] == Application.ROLE_LIBERAL) ? "l" : 
	        			(playerRoles[i] == Application.ROLE_FASCIST) ? "f" : 
	        				(playerRoles[i] == Application.ROLE_HITLER) ? "h" : ""));
	        		prepSt2.executeUpdate();
	    		}
    		}
    	} catch (SQLException e) {
    		e.printStackTrace();
    	}
    }
    
    public String getUniqueKey() {
    	int leftLimit = 48;
	    int rightLimit = 122;
	    int targetStringLength = 6;
	    Random random = new Random();

	    String generatedString = random.ints(leftLimit, rightLimit + 1)
	      .filter(i -> (i <= 57 || i >= 65) && (i <= 90 || i >= 97))
	      .limit(targetStringLength)
	      .collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append)
	      .toString();

    	return generatedString;
    }
	
    public static class ServerInfo {
        public String name, address, accessKey;
        public int players, maxPlayers;
        public boolean passworded;
    }
    
    public static class Color {
        public float r, g, b;

        public Color() {}

        public Color(float r, float g, float b) {
            this.r = r; this.g = g; this.b = b;
        }
    }
    
    public static class RelayConnection extends Connection {
    	public String accessKey;
    	public long dbUserId;
    	public int connected = -1;
    	public boolean isHost = false;
    	public Set<Integer> connections = new HashSet<>();
    }
}
