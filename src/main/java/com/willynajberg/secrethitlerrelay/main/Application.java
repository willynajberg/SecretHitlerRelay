package com.willynajberg.secrethitlerrelay.main;

import com.esotericsoftware.minlog.Log;
import com.willynajberg.secrethitlerrelay.net.ServerRelay;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Timer;
import java.util.TimerTask;

public class Application {

    public static final int NET_PORT_TCP = 46730, NET_PORT_UDP = 46730;

    public static final byte ROLE_LIBERAL = 0, ROLE_FASCIST = 1, ROLE_HITLER = 2;

    public static void main(String[] args) throws SQLException {
        // we want every bit of performance we can get
        Log.set(Log.LEVEL_NONE);

        System.out.println("Starting service...");
        Mac hmac = null;
        Statement st = null;
        try {
            System.out.println("Attempting to create HMAC instance using secret key");
            hmac = Mac.getInstance("HmacSHA256");

            SecretKeySpec secretKey = new SecretKeySpec(System.getenv("SH_SECRET_KEY").getBytes(), "HmacSHA256");
            hmac.init(secretKey);
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            e.printStackTrace();
        }

        System.out.println("Establishing connection with database");
        Connection con = DriverManager.getConnection("jdbc:mysql://" + System.getenv("SH_DATABASE_HOST")
                + ":" + System.getenv("SH_DATABASE_PORT") + "/?autoReconnect=true&user=" +
                System.getenv("SH_DATABASE_USER") + "&password=" +
                System.getenv("SH_DATABASE_PASSWORD"));

        st = con.createStatement();
        st.execute("CREATE DATABASE IF NOT EXISTS shdb;");
        st.execute("USE shdb");

        System.out.println("Creating SQL tables");
        st.execute("CREATE TABLE IF NOT EXISTS users ("
                + "id BIGINT UNSIGNED PRIMARY KEY AUTO_INCREMENT,"
                + "token VARCHAR(64),"
                + "lastIP VARCHAR(15),"
                + "lastOnline TIMESTAMP,"
                + "UNIQUE INDEX token_idx (token)"
                + ");");
        st.execute("CREATE TABLE IF NOT EXISTS bans ("
                + "host BIGINT UNSIGNED NOT NULL,"
                + "user BIGINT UNSIGNED NOT NULL,"
                + "timestamp TIMESTAMP NOT NULL,"
                + "nameUsed VARCHAR(30) NOT NULL,"
                + "FOREIGN KEY (host) REFERENCES users(id) ON DELETE CASCADE ON UPDATE CASCADE,"
                + "FOREIGN KEY (user) REFERENCES users(id) ON DELETE CASCADE ON UPDATE CASCADE,"
                + "PRIMARY KEY (host, user),"
                + "INDEX ban_name_idx (nameUsed)"
                + ");");
        st.execute("CREATE TABLE IF NOT EXISTS games ("
                + "id BIGINT UNSIGNED PRIMARY KEY AUTO_INCREMENT,"
                + "host BIGINT UNSIGNED,"
                + "result ENUM('fp', 'fe', 'lp', 'lk') NOT NULL,"
                + "timestamp TIMESTAMP NOT NULL,"
                + "FOREIGN KEY (host) REFERENCES users(id) ON DELETE SET NULL ON UPDATE CASCADE"
                + ");");
        st.execute("CREATE TABLE IF NOT EXISTS users_games ("
                + "userId BIGINT UNSIGNED NOT NULL,"
                + "gameId BIGINT UNSIGNED NOT NULL,"
                + "role ENUM('f', 'l', 'h') NOT NULL,"
                + "FOREIGN KEY (userId) REFERENCES users(id) ON DELETE CASCADE ON UPDATE CASCADE,"
                + "FOREIGN KEY (gameId) REFERENCES games(id) ON DELETE CASCADE ON UPDATE CASCADE,"
                + "PRIMARY KEY (userId, gameId)"
                + ");");


        System.out.println("Creating relay instance");

        if (hmac != null) {
            ServerRelay sr = new ServerRelay(hmac, st);
            System.out.println("Service started");

            // Should keep the MySQL connection alive
            Timer t = new Timer();
            t.schedule(new TimerTask() {
                @Override
                public void run() {
                    try {
                        sr.addRequest(() -> {
                            try (var result = sr.st.executeQuery("SELECT 1")) {
                                result.next();
                            } catch (SQLException e) {
                                e.printStackTrace();
                            }
                        });
                    } catch (RuntimeException e) {
                        e.printStackTrace();
                    }
                }

            }, 3600000, 3600000);
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                t.cancel();
                sr.close();
                try {
                    con.close();
                } catch (SQLException e) {
                    e.printStackTrace();
                }
            }, "relay-shutdown"));
        } else {
            System.out.println("Relay failed to initialize!");
        }
    }
}
