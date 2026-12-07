package com.girlkun;

import com.badlogic.gdx.ApplicationListener;
import com.badlogic.gdx.Files;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application;
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration;
import com.badlogic.gdx.graphics.glutils.HdpiMode;

public class DesktopLauncher {
    public static void main(String[] args) {
        Lwjgl3ApplicationConfiguration config = new Lwjgl3ApplicationConfiguration();
        config.setTitle("Chiến Binh Rồng Online - v0");
        config.setWindowedMode(1280, 720);
        config.setResizable(false);
        config.setHdpiMode(HdpiMode.Pixels);
        config.useVsync(true);
        config.setForegroundFPS(60);
        config.setIdleFPS(60);
        config.setBackBufferConfig(8, 8, 8, 8, 16, 1, 13);
        config.setWindowIcon(Files.FileType.Internal, new String[]{"icon.png"});
        try {
            Class<?> mainClass = Class.forName("xk");
            ApplicationListener app = (ApplicationListener) mainClass.getDeclaredConstructor().newInstance();
            new Lwjgl3Application(app, config);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
