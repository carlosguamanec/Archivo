package dev.archivo.plus;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

final class Loopback implements AutoCloseable {
    private static final String PATH = "/auth/callback";
    private final ServerSocket listener;

    Loopback() throws IOException {
        listener = new ServerSocket(0, 4, InetAddress.getByName("127.0.0.1"));
    }

    String redirectUri() {
        return "http://127.0.0.1:" + listener.getLocalPort() + PATH;
    }

    Map<String, String> await(String state) throws IOException {
        long deadline = System.nanoTime() + TimeUnit.MINUTES.toNanos(4);
        while (!Thread.currentThread().isInterrupted() && System.nanoTime() < deadline) {
            long remaining = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime());
            if (remaining <= 0) break;
            listener.setSoTimeout((int) Math.min(remaining, 1000));
            try (Socket connection = listener.accept()) {
                connection.setSoTimeout(2000);
                Map<String, String> values;
                try {
                    values = parse(new BufferedInputStream(connection.getInputStream()), state);
                } catch (IOException ignored) {
                    continue;
                }
                try {
                    reply(connection, values != null);
                } catch (IOException ignored) {
                    // The browser can close after delivering a valid redirect.
                }
                if (values != null) return values;
            } catch (SocketTimeoutException timeout) {
                // Check the deadline and interruption between accepts.
            }
        }
        throw new OpenAi.Failure("Sign-in timed out. Return to Archivo and try again.");
    }

    private static Map<String, String> parse(InputStream source, String state) throws IOException {
        StringBuilder line = new StringBuilder();
        String requestLine = null;
        for (int i = 0; i < 16_384; i++) {
            int next = source.read();
            if (next == -1) return null;
            if (next != '\n') {
                line.append((char) next);
                continue;
            }
            String completedLine = line.toString().trim();
            line.setLength(0);
            if (requestLine == null) {
                requestLine = completedLine;
            } else if (completedLine.isEmpty()) {
                return parseRequestLine(requestLine, state);
            }
        }
        return null;
    }

    static Map<String, String> parseRequestLine(String line, String state) {
        String[] request = line.split(" ", -1);
        if (request.length != 3 || !request[0].equals("GET") || !request[2].startsWith("HTTP/1.")) {
            return null;
        }
        try {
            URI target = URI.create(request[1]);
            if (target.isAbsolute() || target.getRawAuthority() != null
                    || !PATH.equals(target.getRawPath()) || target.getRawQuery() == null) return null;
            Map<String, String> values = new HashMap<>();
            for (String entry : target.getRawQuery().split("&")) {
                String[] pair = entry.split("=", 2);
                if (pair.length != 2) return null;
                String key = URLDecoder.decode(pair[0], "UTF-8");
                String value = URLDecoder.decode(pair[1], "UTF-8");
                if (values.putIfAbsent(key, value) != null) return null;
            }
            String returnedState = values.get("state");
            if (returnedState == null || !MessageDigest.isEqual(
                    returnedState.getBytes(StandardCharsets.UTF_8),
                    state.getBytes(StandardCharsets.UTF_8))) return null;
            if (values.containsKey("code") == values.containsKey("error")) return null;
            return values;
        } catch (IllegalArgumentException | java.io.UnsupportedEncodingException invalid) {
            return null;
        }
    }

    private static void reply(Socket socket, boolean accepted) throws IOException {
        String body = accepted
                ? "<h1>Return to Archivo</h1><p>Close this tab and reopen Archivo to see the sign-in result.</p>"
                : "<h1>This is not an active Archivo sign-in.</h1>";
        String status = accepted ? "200 OK" : "400 Bad Request";
        String response = "HTTP/1.1 " + status + "\r\nContent-Type: text/html; charset=UTF-8\r\n"
                + "Cache-Control: no-store\r\nReferrer-Policy: no-referrer\r\n"
                + "Content-Security-Policy: default-src 'none'\r\nConnection: close\r\n"
                + "Content-Length: " + body.length() + "\r\n\r\n" + body;
        socket.getOutputStream().write(response.getBytes(StandardCharsets.UTF_8));
        socket.getOutputStream().flush();
    }

    @Override public void close() throws IOException {
        listener.close();
    }
}
