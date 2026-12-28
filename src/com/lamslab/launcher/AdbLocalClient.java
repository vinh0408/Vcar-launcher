package com.lamslab.launcher;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.math.BigInteger;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import javax.crypto.Cipher;

/**
 * Máy khách ADB TCP nội bộ tối giản (127.0.0.1:5555, thuần Java, không phụ thuộc thư viện ngoài).
 * Dùng làm phương án dự phòng để khởi chạy {@link TaskServer} dưới quyền shell (uid 2000)
 * trên các Android Box chưa root (như Carlinkit Tbox Ultra 2) khi đã bật {@code adb tcpip 5555}.
 */
public final class AdbLocalClient {
    public static final String HOST = "127.0.0.1";
    public static final int DEFAULT_PORT = 5555;

    static final int A_CNXN = 0x4e584e43;
    static final int A_AUTH = 0x48545541;
    static final int A_OPEN = 0x4e45504f;
    static final int A_OKAY = 0x59414b4f;
    static final int A_CLSE = 0x45534c43;
    static final int A_WRTE = 0x45545257;

    static final int AUTH_TOKEN = 1;
    static final int AUTH_SIGNATURE = 2;
    static final int AUTH_RSAPUBLICKEY = 3;

    private static final int ADB_VERSION = 0x01000000;
    private static final int MAX_DATA = 4096;
    private static final int KEY_BITS = 2048;
    private static final int KEY_WORDS = KEY_BITS / 32; // 64
    private static final byte[] SHA1_DIGEST_PREFIX = {
        0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e,
        0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14
    };

    private AdbLocalClient() { }

    /** Kiểm tra nhanh xem cổng ADB nội bộ (127.0.0.1:5555) có đang mở hay không. */
    public static boolean isPortOpen(int port, int timeoutMs) {
        Socket s = new Socket();
        try {
            s.connect(new InetSocketAddress(HOST, port), timeoutMs);
            return true;
        } catch (Throwable ignored) {
            return false;
        } finally {
            try { s.close(); } catch (Throwable ignored) { }
        }
    }

    /** Tạo câu lệnh shell khởi chạy TaskServer an toàn (chỉ dùng đường dẫn APK đã kiểm tra & uid số). */
    public static String buildTaskServerShellCmd(String apkPath, int uid) {
        if (apkPath == null || !apkPath.matches("^[A-Za-z0-9_./=+~\\-]+$") || uid <= 0) return "";
        return "pkill -f 'lamslab[.]launcher[.]TaskServer'; "
                + "C=com.lamslab.launcher; "
                + "CLASSPATH='" + apkPath + "' nohup app_process /system/bin $C.TaskServer " + uid
                + " >>/data/local/tmp/lams_taskserver.log 2>&1 </dev/null &";
    }

    /** Chạy lệnh shell qua ADB localhost (127.0.0.1:5555). Trả về null nếu gửi thành công, hoặc thông báo lỗi. */
    public static String runShell(File keyDir, int port, String shellCmd, int timeoutMs) {
        if (shellCmd == null || shellCmd.length() == 0) return "Lệnh shell rỗng";
        Socket s = null;
        try {
            KeyPair kp = loadOrCreateKey(keyDir);
            s = new Socket();
            s.connect(new InetSocketAddress(HOST, port), timeoutMs);
            s.setSoTimeout(timeoutMs);
            OutputStream out = s.getOutputStream();
            DataInputStream in = new DataInputStream(s.getInputStream());

            sendPacket(out, A_CNXN, ADB_VERSION, MAX_DATA, "host::VcarLauncher\0".getBytes("UTF-8"));
            boolean sentPubKey = false;
            boolean connected = false;

            for (int step = 0; step < 6; step++) {
                Packet p = readPacket(in);
                if (p.cmd == A_CNXN) {
                    connected = true;
                    break;
                }
                if (p.cmd == A_AUTH && p.arg0 == AUTH_TOKEN) {
                    if (!sentPubKey) {
                        byte[] sig = signToken(kp.getPrivate(), p.data);
                        sendPacket(out, A_AUTH, AUTH_SIGNATURE, 0, sig);
                        sentPubKey = true;
                    } else {
                        byte[] pub = encodeAdbPublicKey((RSAPublicKey) kp.getPublic(), "vcar@launcher");
                        sendPacket(out, A_AUTH, AUTH_RSAPUBLICKEY, 0, pub);
                    }
                }
            }
            if (!connected) return "ADB chưa chấp nhận xác thực (hãy bấm Cho phép gỡ lỗi USB trên màn hình)";

            int localId = 1;
            byte[] dest = ("shell:" + shellCmd + "\0").getBytes("UTF-8");
            sendPacket(out, A_OPEN, localId, 0, dest);
            for (int step = 0; step < 12; step++) {
                Packet p = readPacket(in);
                if (p.cmd == A_OKAY) {
                    // Đợi ngắn cho lệnh nền kịp tách ra rồi đóng stream
                    try { Thread.sleep(250); } catch (InterruptedException ignored) { }
                    sendPacket(out, A_CLSE, localId, p.arg0, new byte[0]);
                    return null;
                }
                if (p.cmd == A_CLSE) return null;
                if (p.cmd == A_WRTE) sendPacket(out, A_OKAY, localId, p.arg0, new byte[0]);
            }
            return null;
        } catch (Throwable t) {
            return "ADB lỗi: " + (t.getMessage() != null ? t.getMessage() : t.getClass().getSimpleName());
        } finally {
            if (s != null) try { s.close(); } catch (Throwable ignored) { }
        }
    }

    static byte[] buildPacketHeader(int cmd, int arg0, int arg1, byte[] data) {
        int len = data != null ? data.length : 0;
        int csum = 0;
        if (data != null) for (byte b : data) csum += (b & 0xFF);
        ByteBuffer bb = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN);
        bb.putInt(cmd);
        bb.putInt(arg0);
        bb.putInt(arg1);
        bb.putInt(len);
        bb.putInt(csum);
        bb.putInt(cmd ^ 0xFFFFFFFF);
        return bb.array();
    }

    private static void sendPacket(OutputStream out, int cmd, int arg0, int arg1, byte[] data) throws Exception {
        out.write(buildPacketHeader(cmd, arg0, arg1, data));
        if (data != null && data.length > 0) out.write(data);
        out.flush();
    }

    private static final class Packet {
        final int cmd, arg0, arg1;
        final byte[] data;
        Packet(int cmd, int arg0, int arg1, byte[] data) {
            this.cmd = cmd; this.arg0 = arg0; this.arg1 = arg1; this.data = data;
        }
    }

    private static Packet readPacket(DataInputStream in) throws Exception {
        byte[] hdr = new byte[24];
        in.readFully(hdr);
        ByteBuffer bb = ByteBuffer.wrap(hdr).order(ByteOrder.LITTLE_ENDIAN);
        int cmd = bb.getInt();
        int arg0 = bb.getInt();
        int arg1 = bb.getInt();
        int len = bb.getInt();
        bb.getInt(); // checksum
        bb.getInt(); // magic
        if (len < 0 || len > 256 * 1024) throw new IllegalStateException("Gói ADB kích thước lạ: " + len);
        byte[] data = new byte[len];
        if (len > 0) in.readFully(data);
        return new Packet(cmd, arg0, arg1, data);
    }

    static KeyPair loadOrCreateKey(File dir) throws Exception {
        if (dir != null) {
            File privF = new File(dir, "adb_rsa.priv");
            File pubF = new File(dir, "adb_rsa.pub");
            if (privF.isFile() && pubF.isFile()) {
                try {
                    KeyFactory kf = KeyFactory.getInstance("RSA");
                    PrivateKey pr = kf.generatePrivate(new PKCS8EncodedKeySpec(readBytes(privF)));
                    RSAPublicKey pu = (RSAPublicKey) kf.generatePublic(new X509EncodedKeySpec(readBytes(pubF)));
                    return new KeyPair(pu, pr);
                } catch (Throwable ignored) { }
            }
            KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
            kpg.initialize(KEY_BITS);
            KeyPair kp = kpg.generateKeyPair();
            try {
                if (!dir.exists()) dir.mkdirs();
                writeBytes(privF, kp.getPrivate().getEncoded());
                writeBytes(pubF, kp.getPublic().getEncoded());
            } catch (Throwable ignored) { }
            return kp;
        }
        KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
        kpg.initialize(KEY_BITS);
        return kpg.generateKeyPair();
    }

    /** Ký token 20 byte từ adbd theo chuẩn RSA/PKCS1 với SHA1 DigestInfo (chuẩn của adbd). */
    static byte[] signToken(PrivateKey priv, byte[] token) throws Exception {
        byte[] digestInfo = new byte[SHA1_DIGEST_PREFIX.length + token.length];
        System.arraycopy(SHA1_DIGEST_PREFIX, 0, digestInfo, 0, SHA1_DIGEST_PREFIX.length);
        System.arraycopy(token, 0, digestInfo, SHA1_DIGEST_PREFIX.length, token.length);
        Cipher c = Cipher.getInstance("RSA/ECB/PKCS1Padding");
        c.init(Cipher.ENCRYPT_MODE, priv);
        return c.doFinal(digestInfo);
    }

    /** Mã hoá khoá công khai RSA-2048 sang định dạng struct RSAPublicKey (524 byte) + Base64 của adbd. */
    static byte[] encodeAdbPublicKey(RSAPublicKey pub, String comment) throws Exception {
        BigInteger n = pub.getModulus();
        BigInteger r32 = BigInteger.ONE.shiftLeft(32);
        BigInteger r = BigInteger.ONE.shiftLeft(KEY_BITS);
        BigInteger rr = r.multiply(r).mod(n);
        int n0inv = n.mod(r32).modInverse(r32).negate().intValue();

        ByteBuffer bb = ByteBuffer.allocate(524).order(ByteOrder.LITTLE_ENDIAN);
        bb.putInt(KEY_WORDS);
        bb.putInt(n0inv);
        BigInteger tmpN = n;
        for (int i = 0; i < KEY_WORDS; i++) {
            bb.putInt(tmpN.mod(r32).intValue());
            tmpN = tmpN.shiftRight(32);
        }
        BigInteger tmpRR = rr;
        for (int i = 0; i < KEY_WORDS; i++) {
            bb.putInt(tmpRR.mod(r32).intValue());
            tmpRR = tmpRR.shiftRight(32);
        }
        bb.putInt(pub.getPublicExponent().intValue());

        String b64 = base64Encode(bb.array());
        return (b64 + " " + comment + "\0").getBytes("UTF-8");
    }

    static String base64Encode(byte[] data) {
        final char[] map = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/".toCharArray();
        StringBuilder sb = new StringBuilder((data.length * 4) / 3 + 4);
        for (int i = 0; i < data.length; i += 3) {
            int b0 = data[i] & 0xFF;
            int b1 = (i + 1 < data.length) ? (data[i + 1] & 0xFF) : 0;
            int b2 = (i + 2 < data.length) ? (data[i + 2] & 0xFF) : 0;
            sb.append(map[b0 >>> 2]);
            sb.append(map[((b0 & 3) << 4) | (b1 >>> 4)]);
            sb.append(i + 1 < data.length ? map[((b1 & 0xF) << 2) | (b2 >>> 6)] : '=');
            sb.append(i + 2 < data.length ? map[b2 & 0x3F] : '=');
        }
        return sb.toString();
    }

    private static byte[] readBytes(File f) throws Exception {
        FileInputStream fis = new FileInputStream(f);
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = fis.read(buf)) > 0) bos.write(buf, 0, n);
            return bos.toByteArray();
        } finally {
            fis.close();
        }
    }

    private static void writeBytes(File f, byte[] b) throws Exception {
        FileOutputStream fos = new FileOutputStream(f);
        try { fos.write(b); } finally { fos.close(); }
    }
}
