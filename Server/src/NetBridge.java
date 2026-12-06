import com.esotericsoftware.kryo.Kryo;

/**
 * Cầu nối gói tin KryoNet ở default package để truy cập lớp {@code aea} trong {@code game-proto.jar}.
 */
public final class NetBridge {
    private NetBridge() {}

    public static void registerKryo(Kryo kryo) {
        kryo.register(aea.class, 75);
        kryo.register(byte[].class, 74);
    }

    public static boolean isPacket(Object obj) {
        return obj instanceof aea;
    }

    public static byte getCmd(Object obj) {
        return ((aea) obj).a;
    }

    public static byte[] getData(Object obj) {
        byte[] d = ((aea) obj).b;
        return d != null ? d : new byte[0];
    }

    public static Object createPacket(int cmd, byte[] data) {
        return new aea((byte) cmd, data != null ? data : new byte[0]);
    }
}
