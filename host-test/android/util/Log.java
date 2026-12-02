package android.util;

/** Host-only stub of android.util.Log so the REAL LocalHttpServer.java can run off-device. */
public final class Log {
    private Log() {}
    public static int i(String tag, String msg) { System.out.println("[I/" + tag + "] " + msg); return 0; }
    public static int w(String tag, String msg) { System.out.println("[W/" + tag + "] " + msg); return 0; }
    public static int w(String tag, String msg, Throwable tr) {
        System.out.println("[W/" + tag + "] " + msg + " " + tr);
        return 0;
    }
    public static int e(String tag, String msg) { System.out.println("[E/" + tag + "] " + msg); return 0; }
    public static int d(String tag, String msg) { System.out.println("[D/" + tag + "] " + msg); return 0; }
}