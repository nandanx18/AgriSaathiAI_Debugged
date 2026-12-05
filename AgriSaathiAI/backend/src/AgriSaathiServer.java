import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class AgriSaathiServer {

    private final UserRepository repo;
    private final FarmService farmService;

    public AgriSaathiServer() {
        this.repo = new UserRepository("data");
        this.farmService = new FarmService(repo);
    }

    public void start() throws IOException {
        int port = 8000;
        try {
            port = Integer.parseInt(repo.getConfig("PORT", "8000"));
        } catch (NumberFormatException ignored) {
        }

        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/api/", this::handleApi);
        server.setExecutor(Executors.newFixedThreadPool(8));
        server.start();

        System.out.println("AgriSaathi AI Java API running at http://127.0.0.1:" + port);
        System.out.println("Health check: http://127.0.0.1:" + port + "/api/health");
    }

    private void handleApi(HttpExchange ex) throws IOException {
        addCorsHeaders(ex);
        String method = ex.getRequestMethod().toUpperCase();
        if ("OPTIONS".equals(method)) {
            ex.sendResponseHeaders(204, -1);
            ex.close();
            return;
        }

        String path = ex.getRequestURI().getPath();
        Map<String, String> query = parseQuery(ex.getRequestURI().getRawQuery());

        try {
            if ("GET".equals(method) && "/api/health".equals(path)) {
                sendJson(ex, 200, "{\"status\":\"ok\",\"service\":\"AgriSaathi AI Java backend\"}");
                return;
            }

            if ("POST".equals(method) && "/api/auth/register".equals(path)) {
                handleRegister(ex);
                return;
            }
            if ("POST".equals(method) && "/api/auth/login".equals(path)) {
                handleLogin(ex);
                return;
            }
            if ("POST".equals(method) && "/api/auth/demo".equals(path)) {
                UserRepository.User demo = repo.getOrCreateDemoUser();
                String token = repo.createToken(demo.id);
                sendJson(ex, 200, "{\"demo\":true,\"user\":" + userJson(demo) + ",\"token\":\"" + token + "\"}");
                return;
            }
            if ("GET".equals(method) && "/api/auth/me".equals(path)) {
                UserRepository.User user = requireAuth(ex);
                if (user == null) return;
                sendJson(ex, 200, userJson(user));
                return;
            }
            if ("PUT".equals(method) && "/api/auth/profile".equals(path)) {
                handleProfileUpdate(ex);
                return;
            }
            if ("POST".equals(method) && "/api/auth/forgot-password".equals(path)) {
                String body = readBodyString(ex);
                String email = jsonField(body, "email");
                String resetToken = repo.createResetToken(email);
                boolean demoMode = "true".equalsIgnoreCase(repo.getConfig("FARMSENSE_DEMO_MODE", "true"));
                StringBuilder res = new StringBuilder("{\"message\":\"If the account exists, a reset request was created.\"");
                if (resetToken != null && demoMode) {
                    res.append(",\"demo_reset_token\":\"").append(FarmService.esc(resetToken)).append("\"");
                }
                res.append("}");
                sendJson(ex, 200, res.toString());
                return;
            }
            if ("POST".equals(method) && "/api/auth/reset-password".equals(path)) {
                String body = readBodyString(ex);
                String token = jsonField(body, "token");
                String pass = jsonField(body, "password");
                if (pass.length() < 8) {
                    sendError(ex, 400, "Password must be at least 8 characters.");
                    return;
                }
                if (!repo.resetPassword(token, pass)) {
                    sendError(ex, 400, "Reset token is invalid or expired.");
                    return;
                }
                sendJson(ex, 200, "{\"message\":\"Password reset successfully.\"}");
                return;
            }

            if ("GET".equals(method) && "/api/workspace/decisions".equals(path)) {
                UserRepository.User user = requireAuth(ex);
                if (user == null) return;
                List<UserRepository.DecisionRecord> items = repo.listDecisions(user.id);
                StringBuilder sb = new StringBuilder("{\"items\":[");
                for (int i = 0; i < items.size(); i++) {
                    UserRepository.DecisionRecord d = items.get(i);
                    if (i > 0) sb.append(",");
                    sb.append("{\"id\":").append(d.id)
                      .append(",\"crop\":\"").append(FarmService.esc(d.crop))
                      .append("\",\"stage\":\"").append(FarmService.esc(d.stage))
                      .append("\",\"action\":\"").append(FarmService.esc(d.action))
                      .append("\",\"risk_level\":\"").append(FarmService.esc(d.riskLevel))
                      .append("\",\"created_at\":\"").append(FarmService.esc(d.createdAt)).append("\"}");
                }
                sb.append("]}");
                sendJson(ex, 200, sb.toString());
                return;
            }
            if ("POST".equals(method) && "/api/workspace/decisions".equals(path)) {
                UserRepository.User user = requireAuth(ex);
                if (user == null) return;
                String body = readBodyString(ex);
                String crop = jsonField(body, "crop");
                String stage = jsonField(body, "stage");
                String action = jsonField(body, "action");
                String risk = jsonField(body, "risk_level");
                if (crop.isBlank() || action.isBlank()) {
                    sendError(ex, 400, "Crop and action are required.");
                    return;
                }
                UserRepository.DecisionRecord rec = repo.addDecision(user.id, crop, stage, action, risk.isBlank() ? "LOW" : risk);
                sendJson(ex, 200, "{\"id\":" + rec.id + ",\"status\":\"saved\"}");
                return;
            }
            if ("GET".equals(method) && "/api/workspace/notes".equals(path)) {
                UserRepository.User user = requireAuth(ex);
                if (user == null) return;
                Map<String, String> notes = repo.getNotes(user.id);
                sendJson(ex, 200, "{\"notes\":\"" + FarmService.esc(notes.get("notes"))
                        + "\",\"updated_at\":\"" + FarmService.esc(notes.get("updated_at")) + "\"}");
                return;
            }
            if ("PUT".equals(method) && "/api/workspace/notes".equals(path)) {
                UserRepository.User user = requireAuth(ex);
                if (user == null) return;
                String body = readBodyString(ex);
                String notesText = jsonField(body, "notes");
                Map<String, String> saved = repo.saveNotes(user.id, notesText);
                sendJson(ex, 200, "{\"notes\":\"" + FarmService.esc(saved.get("notes"))
                        + "\",\"updated_at\":\"" + FarmService.esc(saved.get("updated_at")) + "\"}");
                return;
            }

            if ("GET".equals(method) && "/api/crops".equals(path)) {
                String lang = query.getOrDefault("lang", "en");
                sendJson(ex, 200, farmService.getCropsJson(lang));
                return;
            }
            if ("GET".equals(method) && path.startsWith("/api/crops/") && path.endsWith("/guide")) {
                String cropId = path.substring("/api/crops/".length(), path.length() - "/guide".length());
                String guide = farmService.getCropGuideJson(cropId, query.getOrDefault("lang", "en"));
                if (guide == null) {
                    sendError(ex, 404, "Crop guide not found.");
                    return;
                }
                sendJson(ex, 200, guide);
                return;
            }
            if ("GET".equals(method) && path.startsWith("/api/conditions/")) {
                String condId = path.substring("/api/conditions/".length());
                String cond = farmService.getConditionJson(condId, query.getOrDefault("lang", "en"));
                if (cond == null) {
                    sendError(ex, 404, "Condition not found.");
                    return;
                }
                sendJson(ex, 200, cond);
                return;
            }

            if ("POST".equals(method) && "/api/chat".equals(path)) {
                String body = readBodyString(ex);
                String question = jsonField(body, "question");
                String cropId = jsonField(body, "crop_id");
                String lang = jsonField(body, "lang");
                if (lang.isBlank()) lang = query.getOrDefault("lang", "en");
                if (question.isBlank()) {
                    sendError(ex, 400, "Question is required.");
                    return;
                }
                sendJson(ex, 200, farmService.handleChat(cropId, question, lang));
                return;
            }

            if ("POST".equals(method) && "/api/plant/analyze".equals(path)) {
                handlePlantAnalyze(ex);
                return;
            }
            if ("POST".equals(method) && "/api/soil/analyze".equals(path)) {
                handleSoilAnalyze(ex);
                return;
            }

            sendError(ex, 404, "Endpoint not found.");
        } catch (IllegalStateException conflict) {
            sendError(ex, 409, conflict.getMessage());
        } catch (Exception err) {
            err.printStackTrace();
            sendError(ex, 500, "Internal server error.");
        }
    }

    private void handleRegister(HttpExchange ex) throws IOException {
        String body = readBodyString(ex);
        String name = jsonField(body, "name").trim();
        String email = jsonField(body, "email").trim();
        String password = jsonField(body, "password");

        if (name.isEmpty()) {
            sendError(ex, 400, "Name is required.");
            return;
        }
        if (email.length() < 5 || !email.contains("@")) {
            sendError(ex, 400, "Valid email is required.");
            return;
        }
        if (password.length() < 8) {
            sendError(ex, 400, "Password must be at least 8 characters.");
            return;
        }

        UserRepository.User user = repo.register(name, email, password);
        String token = repo.createToken(user.id);
        sendJson(ex, 200, "{\"user\":" + userJson(user) + ",\"token\":\"" + token + "\"}");
    }

    private void handleLogin(HttpExchange ex) throws IOException {
        String body = readBodyString(ex);
        String email = jsonField(body, "email").trim();
        String password = jsonField(body, "password");
        UserRepository.User user = repo.authenticate(email, password);
        if (user == null) {
            sendError(ex, 401, "Invalid email or password.");
            return;
        }
        String token = repo.createToken(user.id);
        sendJson(ex, 200, "{\"user\":" + userJson(user) + ",\"token\":\"" + token + "\"}");
    }

    private void handleProfileUpdate(HttpExchange ex) throws IOException {
        UserRepository.User current = requireAuth(ex);
        if (current == null) return;
        String body = readBodyString(ex);
        String name = jsonField(body, "name").trim();
        String email = jsonField(body, "email").trim();
        if (name.length() < 2 || !email.contains("@")) {
            sendError(ex, 400, "Enter a valid name and email.");
            return;
        }
        UserRepository.User updated = repo.updateProfile(current.id, name, email);
        sendJson(ex, 200, "{\"user\":" + userJson(updated) + "}");
    }

    private void handlePlantAnalyze(HttpExchange ex) throws IOException {
        MultipartPayload mp = parseMultipart(ex);
        if (mp == null || mp.fileBytes == null || mp.fileBytes.length == 0) {
            sendError(ex, 400, "Please upload an image file.");
            return;
        }
        if (mp.fileBytes.length > 8 * 1024 * 1024) {
            sendError(ex, 413, "Image must be 8 MB or smaller.");
            return;
        }
        String crop = mp.fields.getOrDefault("crop", "unknown");
        String symptoms = mp.fields.getOrDefault("symptoms", "");
        String lang = mp.fields.getOrDefault("language", "en");
        String result = farmService.analyzePlantImage(mp.fileBytes, mp.fileContentType, crop, symptoms, lang);
        sendJson(ex, 200, result);
    }

    private void handleSoilAnalyze(HttpExchange ex) throws IOException {
        MultipartPayload mp = parseMultipart(ex);
        if (mp == null || mp.fileBytes == null || mp.fileBytes.length == 0) {
            sendError(ex, 400, "Please upload a soil photo.");
            return;
        }
        String crop = mp.fields.getOrDefault("crop", "");
        String soilType = mp.fields.getOrDefault("soilType", "");
        String moisture = mp.fields.getOrDefault("currentMoisture", "35");
        String result = farmService.analyzeSoilPhoto(crop, soilType, moisture, mp.fileBytes.length);
        sendJson(ex, 200, result);
    }

    private UserRepository.User requireAuth(HttpExchange ex) throws IOException {
        String auth = ex.getRequestHeaders().getFirst("Authorization");
        if (auth == null || !auth.toLowerCase().startsWith("bearer ")) {
            sendError(ex, 401, "Sign in is required for this action.");
            return null;
        }
        Integer userId = repo.verifyToken(auth.substring(7).trim());
        UserRepository.User user = userId == null ? null : repo.findById(userId);
        if (user == null) {
            sendError(ex, 401, "Session is invalid or expired.");
            return null;
        }
        return user;
    }

    private static class MultipartPayload {
        final Map<String, String> fields = new HashMap<>();
        byte[] fileBytes;
        String fileContentType = "image/jpeg";
    }

    private MultipartPayload parseMultipart(HttpExchange ex) throws IOException {
        String contentType = ex.getRequestHeaders().getFirst("Content-Type");
        if (contentType == null || !contentType.contains("boundary=")) {
            return null;
        }
        String boundary = contentType.substring(contentType.indexOf("boundary=") + 9).trim();
        int semi = boundary.indexOf(';');
        if (semi >= 0) boundary = boundary.substring(0, semi).trim();
        if (boundary.startsWith("\"") && boundary.endsWith("\"") && boundary.length() >= 2) {
            boundary = boundary.substring(1, boundary.length() - 1);
        }

        byte[] rawBytes = readBodyBytes(ex);
        String latin = new String(rawBytes, StandardCharsets.ISO_8859_1);
        String delimiter = "--" + boundary;
        String[] parts = latin.split(Pattern.quote(delimiter));

        MultipartPayload payload = new MultipartPayload();
        for (String part : parts) {
            if (part.isEmpty() || part.startsWith("--")) continue;
            int headerEnd = part.indexOf("\r\n\r\n");
            if (headerEnd < 0) continue;
            String headerBlock = part.substring(0, headerEnd);
            String bodyPart = part.substring(headerEnd + 4);
            if (bodyPart.endsWith("\r\n")) {
                bodyPart = bodyPart.substring(0, bodyPart.length() - 2);
            }

            Matcher nameMatcher = Pattern.compile("name=\"([^\"]+)\"").matcher(headerBlock);
            if (!nameMatcher.find()) continue;
            String fieldName = nameMatcher.group(1);

            if (headerBlock.contains("filename=\"")) {
                payload.fileBytes = bodyPart.getBytes(StandardCharsets.ISO_8859_1);
                Matcher typeMatcher = Pattern.compile("Content-Type:\\s*([^\\r\\n]+)", Pattern.CASE_INSENSITIVE).matcher(headerBlock);
                if (typeMatcher.find()) {
                    payload.fileContentType = typeMatcher.group(1).trim();
                }
            } else {
                String utf8Value = new String(bodyPart.getBytes(StandardCharsets.ISO_8859_1), StandardCharsets.UTF_8);
                payload.fields.put(fieldName, utf8Value);
            }
        }
        return payload;
    }

    private String userJson(UserRepository.User u) {
        return "{\"id\":" + u.id
                + ",\"name\":\"" + FarmService.esc(u.name)
                + "\",\"email\":\"" + FarmService.esc(u.email) + "\"}";
    }

    private void addCorsHeaders(HttpExchange ex) {
        Headers h = ex.getResponseHeaders();
        String origin = ex.getRequestHeaders().getFirst("Origin");
        h.set("Access-Control-Allow-Origin", origin != null && !origin.isBlank() ? origin : "*");
        h.set("Access-Control-Allow-Credentials", "true");
        h.set("Access-Control-Allow-Methods", "GET, POST, PUT, DELETE, OPTIONS");
        h.set("Access-Control-Allow-Headers", "Content-Type, Authorization");
    }

    private void sendError(HttpExchange ex, int status, String detail) throws IOException {
        sendJson(ex, status, "{\"detail\":\"" + FarmService.esc(detail) + "\"}");
    }

    private void sendJson(HttpExchange ex, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = ex.getResponseBody()) {
            out.write(bytes);
        }
    }

    private byte[] readBodyBytes(HttpExchange ex) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try (InputStream in = ex.getRequestBody()) {
            byte[] chunk = new byte[8192];
            int n;
            while ((n = in.read(chunk)) != -1) {
                buffer.write(chunk, 0, n);
            }
        }
        return buffer.toByteArray();
    }

    private String readBodyString(HttpExchange ex) throws IOException {
        return new String(readBodyBytes(ex), StandardCharsets.UTF_8);
    }

    private Map<String, String> parseQuery(String raw) {
        Map<String, String> map = new HashMap<>();
        if (raw == null || raw.isBlank()) return map;
        for (String pair : raw.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0) {
                String k = URLDecoder.decode(pair.substring(0, eq), StandardCharsets.UTF_8);
                String v = URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8);
                map.put(k, v);
            }
        }
        return map;
    }

    private String jsonField(String json, String key) {
        if (json == null || json.isBlank()) return "";
        Pattern p = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"");
        Matcher m = p.matcher(json);
        return m.find() ? FarmService.unescape(m.group(1)) : "";
    }

    public static void main(String[] args) throws IOException {
        new AgriSaathiServer().start();
    }
}
