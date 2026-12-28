package com.lamslab.launcher;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.security.KeyPair;
import java.security.interfaces.RSAPublicKey;

/** Unit test cho AdbLocalClient (gói nhị phân ADB, khoá RSA-2048 chuẩn adbd, sinh lệnh an toàn). */
public class AdbLocalClientTest {
    private static int pass = 0, fail = 0;

    private static void check(boolean ok, String name) {
        if (ok) pass++;
        else { fail++; System.out.println("FAIL: " + name); }
    }

    public static void main(String[] args) throws Exception {
        // 1. Packet header format & checksum
        byte[] payload = "host::VcarLauncher\0".getBytes("UTF-8");
        byte[] hdr = AdbLocalClient.buildPacketHeader(AdbLocalClient.A_CNXN, 0x01000000, 4096, payload);
        check(hdr.length == 24, "ADB packet header is 24 bytes");
        ByteBuffer bb = ByteBuffer.wrap(hdr).order(ByteOrder.LITTLE_ENDIAN);
        int cmd = bb.getInt();
        int arg0 = bb.getInt();
        int arg1 = bb.getInt();
        int len = bb.getInt();
        int csum = bb.getInt();
        int magic = bb.getInt();
        check(cmd == AdbLocalClient.A_CNXN && arg0 == 0x01000000 && arg1 == 4096, "CNXN fields match");
        check(len == payload.length && magic == (cmd ^ 0xFFFFFFFF), "length and magic valid");
        int expectSum = 0;
        for (byte b : payload) expectSum += (b & 0xFF);
        check(csum == expectSum, "payload checksum matches");

        // 2. Shell command sanitization
        String goodCmd = AdbLocalClient.buildTaskServerShellCmd("/data/app/~~abc==/com.lamslab.launcher-xyz==/base.apk", 10234);
        check(goodCmd.contains("TaskServer 10234") && goodCmd.contains("nohup app_process"), "valid Android 11+ apk path accepted");
        check("".equals(AdbLocalClient.buildTaskServerShellCmd("/data/app/bad;rm -rf /", 10234)), "shell injection path rejected");
        check("".equals(AdbLocalClient.buildTaskServerShellCmd("/data/app/base.apk", 0)), "uid <= 0 rejected");

        // 3. RSA-2048 ADB key encoding and token signature
        KeyPair kp = AdbLocalClient.loadOrCreateKey(null);
        byte[] adbPub = AdbLocalClient.encodeAdbPublicKey((RSAPublicKey) kp.getPublic(), "vcar@launcher");
        String pubStr = new String(adbPub, "UTF-8");
        check(pubStr.endsWith(" vcar@launcher\0"), "ADB public key ends with comment + NUL");
        check(pubStr.length() > 700, "ADB RSA-2048 Base64 key length > 700");

        byte[] token = new byte[20];
        for (int i = 0; i < 20; i++) token[i] = (byte) (i + 1);
        byte[] sig = AdbLocalClient.signToken(kp.getPrivate(), token);
        check(sig.length == 256, "RSA-2048 signature is 256 bytes");

        System.out.println("AdbLocalClientTest: " + pass + " pass, " + fail + " fail");
        if (fail > 0) System.exit(1);
    }
}
