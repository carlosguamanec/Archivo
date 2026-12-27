package dev.archivo.plus;

import org.junit.Test;

import java.net.HttpURLConnection;
import java.net.URI;
import java.util.Map;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class LoopbackTest {
    @Test public void browserRedirectReachesTheLoopbackListener() throws Exception {
        try (Loopback callback = new Loopback()) {
            FutureTask<Map<String, String>> result = new FutureTask<>(() -> callback.await("expected"));
            new Thread(result).start();
            var browser = (HttpURLConnection) URI.create(callback.redirectUri()
                    + "?state=expected&code=fixture&client_id=fixture-client").toURL().openConnection();
            browser.setReadTimeout(3000);
            try {
                assertEquals(200, browser.getResponseCode());
                assertEquals("fixture-client", result.get(3, TimeUnit.SECONDS).get("client_id"));
            } finally {
                browser.disconnect();
            }
        }
    }

    @Test public void callbackMustMatchStateAndPath() {
        assertNull(Loopback.parseRequestLine("GET /auth/callback?state=other&code=fixture HTTP/1.1", "expected"));
        assertNull(Loopback.parseRequestLine("GET /bad?state=expected&code=fixture HTTP/1.1", "expected"));
        assertNull(Loopback.parseRequestLine(
                "GET /auth/callback?state=expected&state=expected&code=fixture HTTP/1.1", "expected"));
    }
}
