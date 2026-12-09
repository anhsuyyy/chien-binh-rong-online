package com.girlkun;

import com.badlogic.gdx.ApplicationListener;
import com.badlogic.gdx.Files;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.badlogic.gdx.graphics.glutils.HdpiMode;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.util.Date;

public class DesktopLauncher {
    private static void logCrash(String source, Throwable t) {
        try {
            if (t != null) t.printStackTrace(System.err);
            try (PrintWriter pw = new PrintWriter(new FileWriter("client_crash.log", false))) {
                pw.println("=== TLR Client Crash (" + source + ") @ " + new Date() + " ===");
                if (t != null) t.printStackTrace(pw);
            }
        } catch (Throwable ignored) {}
    }

    public static void main(String[] args) {
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread thread, Throwable throwable) {
                logCrash("thread:" + (thread != null ? thread.getName() : "unknown"), throwable);
            }
        });
        Lwjgl3ApplicationConfiguration config = new Lwjgl3ApplicationConfiguration();
        config.setTitle("Chiến Binh Rồng Online - v0");
        config.setWindowedMode(1280, 720);
        config.setResizable(false);
        config.setHdpiMode(HdpiMode.Pixels);
        config.useVsync(true);
        config.setForegroundFPS(60);
        config.setIdleFPS(15);
        config.setBackBufferConfig(8, 8, 8, 8, 16, 1, 0);
        config.setWindowIcon(Files.FileType.Internal, new String[]{"icon.png"});
        try {
            Class<?> mainClass = Class.forName("xk");
            ApplicationListener app = (ApplicationListener) mainClass.getDeclaredConstructor().newInstance();
            new Lwjgl3Application(app, config);
        } catch (Throwable t) {
            logCrash("main", t);
            System.exit(1);
        }
    }
}
