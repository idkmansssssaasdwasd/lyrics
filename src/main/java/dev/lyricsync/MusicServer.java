package dev.lyricsync;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayOutputStream;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Minimal HTTP listener on 127.0.0.1 that the browser extension posts playback state to.
 * Written on raw sockets so it does not depend on optional JDK modules.
 * Only loopback connections are accepted and POSTs must carry an X-LyricSync header,
 * which ordinary web pages cannot send cross-origin without a CORS preflight we never allow.
 */
public final class MusicServer {
    private static ServerSocket socket;
    private static ExecutorService pool;
    private static volatile boolean running;

    private MusicServer() {
    }

    public static boolean isRunning() {
        return running;
    }

    public static synchronized void start(int port) {
        stop();
        try {
            socket = new ServerSocket(port, 16, InetAddress.getByAddress(new byte[]{127, 0, 0, 1}));
            pool = Executors.newFixedThreadPool(3, r -> {
                Thread t = new Thread(r, "LyricSync-HTTP");
                t.setDaemon(true);
                return t;
            });
            running = true;
            Thread acceptor = new Thread(() -> {
                while (running && !socket.isClosed()) {
                    try {
                        Socket s = socket.accept();
                        pool.execute(() -> handle(s));
                    } catch (IOException e) {
                        if (running) {
                            LyricSyncMod.LOGGER.debug("accept failed", e);
                        }
                    }
                }
            }, "LyricSync-Accept");
            acceptor.setDaemon(true);
            acceptor.start();
            LyricSyncMod.LOGGER.info("LyricSync listening on 127.0.0.1:{}", port);
        } catch (IOException e) {
            running = false;
            LyricSyncMod.LOGGER.error("LyricSync could not open port {} (is another program using it?)", port, e);
        }
    }

    public static synchronized void stop() {
        running = false;
        try {
            if (socket != null) {
                socket.close();
            }
        } catch (IOException ignored) {
        }
        if (pool != null) {
            pool.shutdownNow();
        }
        socket = null;
        pool = null;
    }

    private static void handle(Socket s) {
        try (s) {
            s.setSoTimeout(3000);
            InputStream in = new BufferedInputStream(s.getInputStream());
            OutputStream out = s.getOutputStream();
            String requestLine = readLine(in);
            if (requestLine == null) {
                return;
            }
            int contentLength = 0;
            boolean hasHeader = false;
            String line;
            while ((line = readLine(in)) != null && !line.isEmpty()) {
                int i = line.indexOf(':');
                if (i < 0) continue;
                String k = line.substring(0, i).trim().toLowerCase(Locale.ROOT);
                String v = line.substring(i + 1).trim();
                if (k.equals("content-length")) {
                    contentLength = Integer.parseInt(v);
                } else if (k.equals("x-lyricsync")) {
                    hasHeader = true;
                }
            }
            String[] parts = requestLine.split(" ");
            if (parts.length < 2) {
                reply(out, 400, "bad request");
                return;
            }
            if (parts[0].equals("GET")) {
                reply(out, 200, "LyricSync is running");
                return;
            }
            if (!parts[0].equals("POST") || !parts[1].startsWith("/update")) {
                reply(out, 405, "method not allowed");
                return;
            }
            if (!hasHeader) {
                reply(out, 403, "forbidden");
                return;
            }
            if (contentLength <= 0 || contentLength > 16384) {
                reply(out, 400, "bad length");
                return;
            }
            byte[] body = in.readNBytes(contentLength);
            JsonObject o = JsonParser.parseString(new String(body, StandardCharsets.UTF_8)).getAsJsonObject();
            PlayerTracker.I.update(o);
            reply(out, 200, "ok");
        } catch (Exception ignored) {
            // malformed request or client went away: nothing to do
        }
    }

    private static String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        int b;
        while ((b = in.read()) != -1) {
            if (b == '\n') {
                break;
            }
            if (b != '\r') {
                buf.write(b);
            }
            if (buf.size() > 8192) {
                throw new IOException("line too long");
            }
        }
        if (b == -1 && buf.size() == 0) {
            return null;
        }
        return buf.toString(StandardCharsets.UTF_8);
    }

    private static void reply(OutputStream out, int code, String text) throws IOException {
        byte[] body = text.getBytes(StandardCharsets.UTF_8);
        String head = "HTTP/1.1 " + code + " X\r\nContent-Type: text/plain; charset=utf-8\r\nContent-Length: "
                + body.length + "\r\nConnection: close\r\n\r\n";
        out.write(head.getBytes(StandardCharsets.US_ASCII));
        out.write(body);
        out.flush();
    }
}
