package com.willynajberg.secrethitlerrelay.util;

import java.net.InetAddress;
import java.net.UnknownHostException;

public class Encoder {

    private static final String characters = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ!?#$@&*/+=_-";
    private static final int length = characters.length();

    public static byte[] intToBytes(int num) {
        return new byte[] {
                (byte)((num >> 24) & 0xFF),
                (byte)((num >> 16) & 0xFF),
                (byte)((num >> 8) & 0xFF),
                (byte)((num >> 0) & 0xFF),
        };
    }

    public static int bytesToInt(byte[] bytes) {
        int result = 0;

        for (int i = 0; i <= 3; i++)
            result = (result << 8) + (bytes[i] & 0xFF);
        return result;
    }

    public static String reverseString(String str) {
        StringBuilder builder = new StringBuilder();
        builder.append(str);
        builder.reverse();
        return builder.toString();
    }

    public static String encode(InetAddress address) {
        return encode(bytesToInt(address.getAddress()));
    }

    public static String encode(int number) {
        String result = "";
        int index = 0;

        while (number >= Math.pow(length, index))
        {
            index++;
        }

        while (index-- > 0)
        {
            int pow = (int) Math.pow(length, index);
            int div = number / pow;
            result += characters.charAt(div);
            number -= pow * div;
        }

        return result;
    }

    public static int decode(String str) {
        int result = 0;

        char[] chars = reverseString(str).toCharArray();

        for (int i = 0; i < chars.length; i++) {
            int pow = (int) Math.pow(length, i);
            int ind = characters.indexOf(chars[i]);
            result += (pow * ind);
        }

        return result;
    }

    public static InetAddress decodeToIP(String str) {
        int result = decode(str);

        try {
            return InetAddress.getByAddress(intToBytes(result));
        } catch (UnknownHostException e) {
            return null;
        }
    }
}
