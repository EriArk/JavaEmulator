// SPDX-License-Identifier: GPL-3.0-only
package ru.playsoftware.j2meloader.catalog;

import android.content.Context;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import org.json.JSONObject;
import org.junit.Test;
import ru.playsoftware.j2meloader.MainActivity;
import ru.playsoftware.j2meloader.R;
import static org.junit.Assert.*;

public class GameArchiveLoadingTest {
    private static boolean shows(View view, Object wanted) {
        if (view.getVisibility() != View.VISIBLE) return false;
        if (wanted instanceof Class && ((Class<?>)wanted).isInstance(view)) return true;
        if (view instanceof TextView && ((TextView)view).getText().toString().equals(wanted)) return true;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup)view;
            for (int i=0; i<group.getChildCount(); i++) if (shows(group.getChildAt(i),wanted)) return true;
        }
        return false;
    }

    @Test public void waitingTimeoutRetryAndSavedResult() throws Exception {
        ExecutorService worker = Executors.newSingleThreadExecutor();
        try (ServerSocket listener = new ServerSocket(0, 2, InetAddress.getByName("127.0.0.1"));
             ActivityScenario<MainActivity> scene = ActivityScenario.launch(MainActivity.class)) {
            listener.setSoTimeout(6000);
            String endpoint = "http://127.0.0.1:"+listener.getLocalPort()+"/v1/card";
            JSONObject query = new JSONObject().put("language","en").put("title","test-"+System.nanoTime());
            GameArchiveSection[] section = new GameArchiveSection[1];
            boolean[] original = new boolean[1];
            Runnable mount = () -> scene.onActivity(a -> {
                FrameLayout frame = a.findViewById(android.R.id.content);
                if (section[0] != null) frame.removeView(section[0]);
                section[0] = new GameArchiveSection(a,query,endpoint);
                frame.addView(section[0]);
                section[0].start();
                if (!listener.isClosed()) assertTrue(shows(section[0],ProgressBar.class));
            });
            scene.onActivity(a -> {
                android.content.SharedPreferences p = a.getSharedPreferences("game-archive-v1",Context.MODE_PRIVATE);
                original[0]=p.getBoolean("online",false);
                p.edit().putBoolean("online",true).commit();
            });
            try {
                mount.run();
                try (Socket stalled = listener.accept()) {
                    SystemClock.sleep(4300);
                    scene.onActivity(a -> assertTrue(shows(section[0],a.getString(R.string.archive_wait))));
                    SystemClock.sleep(14300);
                    scene.onActivity(a -> {
                        assertTrue(shows(section[0],a.getString(R.string.archive_timeout)));
                        assertFalse(shows(section[0],ProgressBar.class));
                        assertTrue(shows(section[0],a.getString(R.string.system_retry)));
                    });
                }
                Future<?> served = worker.submit(() -> {
                    try (Socket client=listener.accept()) {
                        client.setSoTimeout(3000);
                        BufferedReader in=new BufferedReader(new InputStreamReader(client.getInputStream(),StandardCharsets.UTF_8));
                        String line; int length=0;
                        while ((line=in.readLine())!=null && !line.isEmpty()) {
                            if (line.toLowerCase(java.util.Locale.ROOT).startsWith("content-length:"))
                                length=Integer.parseInt(line.substring(line.indexOf(':')+1).trim());
                        }
                        for(int i=0;i<length;i++) in.read();
                        String response="{\"schema\":1,\"status\":\"found\",\"title\":\"Fixture\",\"language\":\"en\",\"fields\":{},\"sources\":[\"https://example.org/test\"]}";
                        client.getOutputStream().write(("HTTP/1.1 200 OK\r\nContent-Length: "+response.length()+"\r\nConnection: close\r\n\r\n"+response).getBytes(StandardCharsets.UTF_8));
                    }
                    return null;
                });
                scene.onActivity(a -> {
                    java.util.ArrayList<View> buttons=new java.util.ArrayList<>();
                    section[0].findViewsWithText(buttons,a.getString(R.string.system_retry),View.FIND_VIEWS_WITH_TEXT);
                    assertTrue(buttons.get(0).performClick());
                });
                served.get(5,TimeUnit.SECONDS);
                long until=SystemClock.uptimeMillis()+3000; boolean[] visible={false};
                do {
                    scene.onActivity(a -> visible[0]=shows(section[0],"Fixture"));
                    if (!visible[0]) SystemClock.sleep(50);
                } while (!visible[0] && SystemClock.uptimeMillis()<until);
                assertTrue(visible[0]);
                listener.close();
                mount.run();
                scene.onActivity(a -> {
                    assertTrue(shows(section[0],"Fixture"));
                    assertTrue(shows(section[0],a.getString(R.string.archive_saved)));
                    assertFalse(shows(section[0],ProgressBar.class));
                });
            } finally {
                scene.onActivity(a -> a.getSharedPreferences("game-archive-v1",Context.MODE_PRIVATE)
                        .edit().remove(GameArchiveSection.cacheKey(endpoint + "\n" + query)).putBoolean("online",original[0]).commit());
            }
        } finally { worker.shutdownNow(); }
    }
}
