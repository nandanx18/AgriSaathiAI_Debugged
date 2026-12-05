import javax.crypto.Mac;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class UserRepository {

    public static class User {
        public final int id;
        public String name;
        public String email;
        public String passwordHash;
        public final String createdAt;

        public User(int id, String name, String email, String passwordHash, String createdAt) {
            this.id = id;
            this.name = name;
            this.email = email;
            this.passwordHash = passwordHash;
            this.createdAt = createdAt;
        }
    }

    public static class DecisionRecord {
        public final int id;
        public final int userId;
        public final String crop;
        public final String stage;
        public final String action;
        public final String riskLevel;
        public final String createdAt;

        public DecisionRecord(int id, int userId, String crop, String stage,
                              String action, String riskLevel, String createdAt) {
            this.id = id;
            this.userId = userId;
            this.crop = crop;
            this.stage = stage;
            this.action = action;
            this.riskLevel = riskLevel;
            this.createdAt = createdAt;
        }
    }

    private static class ResetEntry {
        final int userId;
        final Instant expiresAt;
        boolean used;

        ResetEntry(int userId, Instant expiresAt) {
            this.userId = userId;
            this.expiresAt = expiresAt;
        }
    }

    private final Path dataDir;
    private final Path usersFile;
    private final Path decisionsFile;
    private final Path notesFile;
    private final SecureRandom random = new SecureRandom();
    private final Map<String, String> envVars = new HashMap<>();

    private final List<User> users = new ArrayList<>();
    private final List<DecisionRecord> decisions = new ArrayList<>();
    private final Map<Integer, String> notesByUser = new HashMap<>();
    private final Map<Integer, String> notesUpdatedAt = new HashMap<>();
    private final Map<String, ResetEntry> resetTokens = new HashMap<>();

    private int nextUserId = 1;
    private int nextDecisionId = 1;

    public UserRepository(String dataFolder) {
        this.dataDir = Paths.get(dataFolder);
        this.usersFile = dataDir.resolve("users.dat");
        this.decisionsFile = dataDir.resolve("decisions.dat");
        this.notesFile = dataDir.resolve("notes.dat");
        loadEnvFiles();
        try {
            Files.createDirectories(dataDir);
            loadAll();
        } catch (IOException e) {
            System.err.println("Could not initialize data directory: " + e.getMessage());
        }
    }

    public String getConfig(String key, String fallback) {
        String sys = System.getenv(key);
        if (sys != null && !sys.isBlank()) {
            return sys.trim();
        }
        String fromFile = envVars.get(key);
        if (fromFile != null && !fromFile.isBlank()) {
            return fromFile.trim();
        }
        return fallback;
    }

    private void loadEnvFiles() {
        Path[] candidates = new Path[]{
            Paths.get(".env"),
            Paths.get("backend", ".env")
        };
        for (Path p : candidates) {
            if (!Files.exists(p)) continue;
            try {
                for (String line : Files.readAllLines(p, StandardCharsets.UTF_8)) {
                    String trimmed = line.trim();
                    if (trimmed.isEmpty() || trimmed.startsWith("#")) continue;
                    int eq = trimmed.indexOf('=');
                    if (eq <= 0) continue;
                    String k = trimmed.substring(0, eq).trim();
                    String v = trimmed.substring(eq + 1).trim();
                    if ((v.startsWith("\"") && v.endsWith("\"")) || (v.startsWith("'") && v.endsWith("'"))) {
                        if (v.length() >= 2) {
                            v = v.substring(1, v.length() - 1);
                        }
                    }
                    envVars.putIfAbsent(k, v);
                }
            } catch (IOException ignored) {
            }
        }
    }

    public synchronized User register(String name, String email, String password) {
        String normalizedEmail = email.trim().toLowerCase();
        if (findByEmailLocked(normalizedEmail) != null) {
            throw new IllegalStateException("An account with this email already exists.");
        }
        User user = new User(
                nextUserId++,
                name.trim(),
                normalizedEmail,
                hashPassword(password),
                Instant.now().toString()
        );
        users.add(user);
        saveUsersLocked();
        return user;
    }

    public synchronized User authenticate(String email, String password) {
        User user = findByEmailLocked(email.trim().toLowerCase());
        if (user == null) return null;
        return verifyPassword(password, user.passwordHash) ? user : null;
    }

    public synchronized User getOrCreateDemoUser() {
        String demoEmail = "demo@agrisaathi.ai";
        User existing = findByEmailLocked(demoEmail);
        if (existing != null) return existing;
        byte[] rnd = new byte[16];
        random.nextBytes(rnd);
        String pwd = Base64.getUrlEncoder().withoutPadding().encodeToString(rnd);
        User user = new User(nextUserId++, "Demo Farmer", demoEmail, hashPassword(pwd), Instant.now().toString());
        users.add(user);
        saveUsersLocked();
        return user;
    }

    public synchronized User findById(int id) {
        for (User u : users) {
            if (u.id == id) return u;
        }
        return null;
    }

    public synchronized User findByEmail(String email) {
        return findByEmailLocked(email.trim().toLowerCase());
    }

    public synchronized User updateProfile(int userId, String name, String email) {
        String normalized = email.trim().toLowerCase();
        User target = null;
        for (User u : users) {
            if (u.id == userId) {
                target = u;
            } else if (u.email.equals(normalized)) {
                throw new IllegalStateException("That email is already in use.");
            }
        }
        if (target == null) return null;
        target.name = name.trim();
        target.email = normalized;
        saveUsersLocked();
        return target;
    }

    public synchronized String createResetToken(String email) {
        User user = findByEmailLocked(email.trim().toLowerCase());
        if (user == null) return null;
        byte[] raw = new byte[24];
        random.nextBytes(raw);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        resetTokens.put(token, new ResetEntry(user.id, Instant.now().plus(30, ChronoUnit.MINUTES)));
        return token;
    }

    public synchronized boolean resetPassword(String token, String newPassword) {
        ResetEntry entry = resetTokens.get(token);
        if (entry == null || entry.used || Instant.now().isAfter(entry.expiresAt)) {
            return false;
        }
        User user = findById(entry.userId);
        if (user == null) return false;
        entry.used = true;
        user.passwordHash = hashPassword(newPassword);
        saveUsersLocked();
        return true;
    }

    public synchronized DecisionRecord addDecision(int userId, String crop, String stage, String action, String riskLevel) {
        DecisionRecord rec = new DecisionRecord(
                nextDecisionId++,
                userId,
                crop.trim(),
                stage.trim(),
                action.trim(),
                riskLevel.trim(),
                Instant.now().toString()
        );
        decisions.add(rec);
        saveDecisionsLocked();
        return rec;
    }

    public synchronized List<DecisionRecord> listDecisions(int userId) {
        List<DecisionRecord> out = new ArrayList<>();
        for (int i = decisions.size() - 1; i >= 0; i--) {
            DecisionRecord d = decisions.get(i);
            if (d.userId == userId) {
                out.add(d);
                if (out.size() >= 30) break;
            }
        }
        return out;
    }

    public synchronized Map<String, String> getNotes(int userId) {
        Map<String, String> map = new HashMap<>();
        map.put("notes", notesByUser.getOrDefault(userId, ""));
        map.put("updated_at", notesUpdatedAt.getOrDefault(userId, ""));
        return map;
    }

    public synchronized Map<String, String> saveNotes(int userId, String notes) {
        String ts = Instant.now().toString();
        notesByUser.put(userId, notes == null ? "" : notes);
        notesUpdatedAt.put(userId, ts);
        saveNotesLocked();
        return getNotes(userId);
    }

    public String createToken(int userId) {
        String payload = String.valueOf(userId);
        String sig = hmacHex(payload);
        String combined = payload + "." + sig;
        return Base64.getUrlEncoder().encodeToString(combined.getBytes(StandardCharsets.UTF_8));
    }

    public Integer verifyToken(String token) {
        if (token == null || token.isBlank()) return null;
        try {
            byte[] decoded = Base64.getUrlDecoder().decode(token.trim());
            String text = new String(decoded, StandardCharsets.UTF_8);
            int dot = text.indexOf('.');
            if (dot <= 0) return null;
            String idPart = text.substring(0, dot);
            String sigPart = text.substring(dot + 1);
            String expected = hmacHex(idPart);
            if (!MessageDigest.isEqual(sigPart.getBytes(StandardCharsets.UTF_8), expected.getBytes(StandardCharsets.UTF_8))) {
                return null;
            }
            return Integer.parseInt(idPart);
        } catch (Exception e) {
            return null;
        }
    }

    private String hmacHex(String payload) {
        try {
            String secret = getConfig("FARMSENSE_SESSION_SECRET", "local-development-session-secret");
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return toHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new RuntimeException("Token signing error", e);
        }
    }

    private String hashPassword(String password) {
        try {
            byte[] salt = new byte[16];
            random.nextBytes(salt);
            PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, 65536, 256);
            byte[] hash = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            return toHex(salt) + ":" + toHex(hash);
        } catch (Exception e) {
            throw new RuntimeException("Password hashing error", e);
        }
    }

    private boolean verifyPassword(String password, String stored) {
        if (stored == null || !stored.contains(":")) return false;
        try {
            String[] parts = stored.split(":", 2);
            byte[] salt = fromHex(parts[0]);
            byte[] expected = fromHex(parts[1]);
            PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, 65536, 256);
            byte[] actual = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            return MessageDigest.isEqual(expected, actual);
        } catch (Exception e) {
            return false;
        }
    }

    private User findByEmailLocked(String normalizedEmail) {
        for (User u : users) {
            if (u.email.equals(normalizedEmail)) return u;
        }
        return null;
    }

    private void loadAll() throws IOException {
        if (Files.exists(usersFile)) {
            for (String line : Files.readAllLines(usersFile, StandardCharsets.UTF_8)) {
                if (line.isBlank()) continue;
                String[] p = line.split("\\|");
                if (p.length < 5) continue;
                int id = Integer.parseInt(p[0]);
                users.add(new User(id, b64Dec(p[1]), b64Dec(p[2]), b64Dec(p[3]), b64Dec(p[4])));
                if (id >= nextUserId) nextUserId = id + 1;
            }
        }
        if (Files.exists(decisionsFile)) {
            for (String line : Files.readAllLines(decisionsFile, StandardCharsets.UTF_8)) {
                if (line.isBlank()) continue;
                String[] p = line.split("\\|");
                if (p.length < 7) continue;
                int id = Integer.parseInt(p[0]);
                int uid = Integer.parseInt(p[1]);
                decisions.add(new DecisionRecord(id, uid, b64Dec(p[2]), b64Dec(p[3]), b64Dec(p[4]), b64Dec(p[5]), b64Dec(p[6])));
                if (id >= nextDecisionId) nextDecisionId = id + 1;
            }
        }
        if (Files.exists(notesFile)) {
            for (String line : Files.readAllLines(notesFile, StandardCharsets.UTF_8)) {
                if (line.isBlank()) continue;
                String[] p = line.split("\\|");
                if (p.length < 3) continue;
                int uid = Integer.parseInt(p[0]);
                notesByUser.put(uid, b64Dec(p[1]));
                notesUpdatedAt.put(uid, b64Dec(p[2]));
            }
        }
    }

    private void saveUsersLocked() {
        List<String> lines = new ArrayList<>();
        for (User u : users) {
            lines.add(u.id + "|" + b64Enc(u.name) + "|" + b64Enc(u.email) + "|" + b64Enc(u.passwordHash) + "|" + b64Enc(u.createdAt));
        }
        writeLines(usersFile, lines);
    }

    private void saveDecisionsLocked() {
        List<String> lines = new ArrayList<>();
        for (DecisionRecord d : decisions) {
            lines.add(d.id + "|" + d.userId + "|" + b64Enc(d.crop) + "|" + b64Enc(d.stage)
                    + "|" + b64Enc(d.action) + "|" + b64Enc(d.riskLevel) + "|" + b64Enc(d.createdAt));
        }
        writeLines(decisionsFile, lines);
    }

    private void saveNotesLocked() {
        List<String> lines = new ArrayList<>();
        for (Map.Entry<Integer, String> entry : notesByUser.entrySet()) {
            int uid = entry.getKey();
            lines.add(uid + "|" + b64Enc(entry.getValue()) + "|" + b64Enc(notesUpdatedAt.getOrDefault(uid, "")));
        }
        writeLines(notesFile, lines);
    }

    private void writeLines(Path file, List<String> lines) {
        try {
            Files.createDirectories(dataDir);
            Files.write(file, lines, StandardCharsets.UTF_8);
        } catch (IOException e) {
            System.err.println("Storage write failed for " + file.getFileName() + ": " + e.getMessage());
        }
    }

    private static String b64Enc(String s) {
        return Base64.getEncoder().encodeToString((s == null ? "" : s).getBytes(StandardCharsets.UTF_8));
    }

    private static String b64Dec(String s) {
        return new String(Base64.getDecoder().decode(s), StandardCharsets.UTF_8);
    }

    private static String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }

    private static byte[] fromHex(String hex) {
        int len = hex.length();
        byte[] out = new byte[len / 2];
        for (int i = 0; i < len; i += 2) {
            out[i / 2] = (byte) Integer.parseInt(hex.substring(i, i + 2), 16);
        }
        return out;
    }

    public List<User> snapshotUsers() {
        return Collections.unmodifiableList(users);
    }
}
