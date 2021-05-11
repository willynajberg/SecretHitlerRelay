package com.willynajberg.secrethitlerrelay.net;

import com.willynajberg.secrethitlerrelay.net.ServerRelay.Color;

public class Player {
    private int id;
    public String name;
    public Color color;
    public int textureId;
    public byte roleId;
    public boolean active = true, isDead = false, isPresident = false, isChancellor = false, wasPresident = false, wasChancellor = false,
    awaitingAction = false, hasVoted = false, isHost = false, vote;
    public byte[] drawnPolicies;

    public Player() {}

    public Player(int id, String name, Color color) {
        this.id = id;
        this.name = name;
        this.color = color;
        roleId = 0;
    }

    public int getId() { return id; }
}
