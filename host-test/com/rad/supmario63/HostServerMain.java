package com.rad.supmario63;

import android.content.res.AssetManager;

import java.io.File;

/** Host harness: runs the SHIPPED LocalHttpServer.java over a plain assets directory. */
public final class HostServerMain {
    public static void main(String[] args) throws Exception {
        File assetsRoot = new File(args[0]);
        AssetManager am = new AssetManager(assetsRoot);
        LocalHttpServer s = new LocalHttpServer(am);
        s.start();
        System.out.println("PORT=" + s.port());
        Thread.sleep(args.length > 1 ? Long.parseLong(args[1]) : 45000L);
        s.stop();
    }
}