package server;

import com.sun.net.httpserver.*;
import java.io.*;
import java.net.InetSocketAddress;
import java.nio.file.*;
import java.util.*;

public class Main {

    public static void main(String[] args) throws IOException {

        int port = 9090;

        HttpServer server = HttpServer.create(new InetSocketAddress("0.0.0.0", port), 0);

        server.createContext("/", new FileHandler());
        server.createContext("/movies-list", new MovieListHandler());
        server.createContext("/upload", new UploadHandler());
        server.createContext("/delete", new DeleteHandler());

        server.setExecutor(null);

        System.out.println("Server running on: http://localhost:" + port);

        server.start();
    }

    // ================= FILE HANDLER =================
    static class FileHandler implements HttpHandler {
        public void handle(HttpExchange exchange) throws IOException {

            String path = exchange.getRequestURI().getPath();
            if (path.equals("/")) path = "/index.html";

            File file;

            if (path.startsWith("/movies")) {
                file = new File("movies" + path.replace("/movies", ""));
            } else {
                file = new File("website" + path);
            }

            if (!file.exists()) {
                String response = "404 Not Found";
                exchange.sendResponseHeaders(404, response.length());
                exchange.getResponseBody().write(response.getBytes());
                exchange.close();
                return;
            }

            String contentType = getContentType(path);
            exchange.getResponseHeaders().add("Content-Type", contentType);

            if (contentType.equals("video/mp4")) {

                String range = exchange.getRequestHeaders().getFirst("Range");
                long fileLength = file.length();

                if (range != null && range.startsWith("bytes=")) {

                    String[] parts = range.replace("bytes=", "").split("-");
                    long start = Long.parseLong(parts[0]);
                    long end = (parts.length > 1 && !parts[1].isEmpty())
                            ? Long.parseLong(parts[1])
                            : fileLength - 1;

                    long contentLength = end - start + 1;

                    exchange.getResponseHeaders().add("Content-Range",
                            "bytes " + start + "-" + end + "/" + fileLength);
                    exchange.getResponseHeaders().add("Accept-Ranges", "bytes");

                    exchange.sendResponseHeaders(206, contentLength);

                    RandomAccessFile raf = new RandomAccessFile(file, "r");
                    raf.seek(start);

                    OutputStream os = exchange.getResponseBody();
                    byte[] buffer = new byte[8192];
                    long remaining = contentLength;

                    int bytesRead;
                    while ((bytesRead = raf.read(buffer, 0,
                            (int)Math.min(buffer.length, remaining))) != -1 && remaining > 0) {

                        os.write(buffer, 0, bytesRead);
                        remaining -= bytesRead;
                    }

                    raf.close();
                    os.close();

                } else {
                    exchange.getResponseHeaders().add("Accept-Ranges", "bytes");
                    exchange.sendResponseHeaders(200, fileLength);

                    FileInputStream fis = new FileInputStream(file);
                    OutputStream os = exchange.getResponseBody();

                    byte[] buffer = new byte[8192];
                    int bytesRead;

                    while ((bytesRead = fis.read(buffer)) != -1) {
                        os.write(buffer, 0, bytesRead);
                    }

                    fis.close();
                    os.close();
                }

            } else {
                byte[] data = Files.readAllBytes(file.toPath());
                exchange.sendResponseHeaders(200, data.length);
                exchange.getResponseBody().write(data);
                exchange.close();
            }
        }

        private String getContentType(String path) {
            if (path.endsWith(".html")) return "text/html";
            if (path.endsWith(".css")) return "text/css";
            if (path.endsWith(".js")) return "application/javascript";
            if (path.endsWith(".jpg")) return "image/jpeg";
            if (path.endsWith(".png")) return "image/png";
            if (path.endsWith(".mp4")) return "video/mp4";
            return "text/plain";
        }
    }

    // ================= MOVIE LIST =================
    static class MovieListHandler implements HttpHandler {
        public void handle(HttpExchange exchange) throws IOException {

            File folder = new File("movies");
            File[] files = folder.listFiles();

            List<String> movies = new ArrayList<>();

            if (files != null) {
                for (File file : files) {
                    if (file.getName().endsWith(".mp4")) {
                        movies.add(file.getName());
                    }
                }
            }

            String json = "[\"" + String.join("\",\"", movies) + "\"]";

            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, json.length());
            exchange.getResponseBody().write(json.getBytes());
            exchange.close();
        }
    }

    // ================= UPLOAD =================
    static class UploadHandler implements HttpHandler {
        public void handle(HttpExchange exchange) throws IOException {

            if (!exchange.getRequestMethod().equalsIgnoreCase("POST")) {
                exchange.sendResponseHeaders(405, -1);
                return;
            }

            InputStream is = exchange.getRequestBody();

            File file = new File("movies/upload_" + System.currentTimeMillis() + ".mp4");
            FileOutputStream fos = new FileOutputStream(file);

            byte[] buffer = new byte[8192];
            int bytesRead;

            while ((bytesRead = is.read(buffer)) != -1) {
                fos.write(buffer, 0, bytesRead);
            }

            fos.close();

            exchange.sendResponseHeaders(200, 0);
            exchange.close();
        }
    }

    // ================= DELETE =================
    static class DeleteHandler implements HttpHandler {
        public void handle(HttpExchange exchange) throws IOException {

            String name = exchange.getRequestURI().getQuery().replace("name=", "");

            File video = new File("movies/" + name);
            File image = new File("movies/" + name.replace(".mp4",".jpg"));

            if (video.exists()) video.delete();
            if (image.exists()) image.delete();

            exchange.sendResponseHeaders(200, 0);
            exchange.close();
        }
    }
}