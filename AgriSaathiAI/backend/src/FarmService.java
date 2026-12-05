import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class FarmService {

    private final UserRepository repo;
    private final HttpClient http;

    public FarmService(UserRepository repo) {
        this.repo = repo;
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(12))
                .build();
    }

    public String getCropsJson(String lang) {
        boolean kn = "kn".equals(lang);
        String name = kn ? "ಟೊಮೆಟೊ" : "Tomato";
        String summary = kn
                ? "ಹೆಚ್ಚು ಬೇಡಿಕೆ ಇರುವ ಸಾಮಾನ್ಯ ತರಕಾರಿ ಬೆಳೆ; ಎಲೆಯ ಲಕ್ಷಣಗಳು ಸುಲಭವಾಗಿ ಕಾಣುತ್ತವೆ."
                : "Common vegetable crop with strong demand and visible leaf symptoms.";
        return "[{\"id\":\"tomato\",\"name\":\"" + esc(name) + "\",\"summary\":\"" + esc(summary) + "\"}]";
    }

    public String getCropGuideJson(String cropId, String lang) {
        if (!"tomato".equalsIgnoreCase(cropId)) {
            return null;
        }
        boolean kn = "kn".equals(lang);
        Map<String, String> guide = new LinkedHashMap<>();
        if (kn) {
            guide.put("soil", "ಚೆನ್ನಾಗಿ ನೀರು ಹೊರಹೋಗುವ ಲೋಮಿ ಮಣ್ಣು, pH ಸುಮಾರು 6.0 ರಿಂದ 7.0.");
            guide.put("climate", "ಬೆಚ್ಚಗಿನ ಹವಾಮಾನ ಮತ್ತು ಉತ್ತಮ ಸೂರ್ಯಕಿರಣ ಅಗತ್ಯ; ನೀರು ನಿಲ್ಲುವುದನ್ನು ತಪ್ಪಿಸಿ.");
            guide.put("water", "ಮಣ್ಣು ತೇವವಾಗಿರಲಿ, ನೀರು ನಿಲ್ಲದಂತೆ ನೋಡಿ. ಹೂ ಬಿಡುವ ಸಮಯದಲ್ಲಿ ನೀರು ಹೆಚ್ಚಿಸಿ.");
            guide.put("nutrients", "ಸಮತೋಲನ NPK ಮತ್ತು ಸಾವಯವ ಗೊಬ್ಬರ ಬಳಸಿ.");
            guide.put("harvest", "ಸಾಮಾನ್ಯವಾಗಿ ನೆಟ್ಟ 70-90 ದಿನಗಳಲ್ಲಿ ಕೊಯ್ಲು.");
        } else {
            guide.put("soil", "Well-drained loamy soil with pH around 6.0 to 7.0.");
            guide.put("climate", "Warm climate with good sunlight; avoid prolonged waterlogging.");
            guide.put("water", "Keep soil moist, not flooded. Increase watering during flowering and fruit set.");
            guide.put("nutrients", "Use balanced NPK with organic manure in split doses.");
            guide.put("harvest", "Usually ready 70-90 days after transplanting depending on variety.");
        }
        StringBuilder sb = new StringBuilder();
        sb.append("{\"id\":\"tomato\",\"name\":\"").append(kn ? "ಟೊಮೆಟೊ" : "Tomato").append("\",\"guide\":{");
        int i = 0;
        for (Map.Entry<String, String> e : guide.entrySet()) {
            if (i++ > 0) sb.append(",");
            sb.append("\"").append(e.getKey()).append("\":\"").append(esc(e.getValue())).append("\"");
        }
        sb.append("},\"disclaimer\":\"Guidance is general and may vary by local field conditions.\"}");
        return sb.toString();
    }

    public String getConditionJson(String conditionId, String lang) {
        boolean kn = "kn".equals(lang);
        if ("tomato_early_blight".equalsIgnoreCase(conditionId)) {
            return "{\"id\":\"tomato_early_blight\",\"crop_id\":\"tomato\",\"name\":\""
                    + (kn ? "ಸಂಭಾವ್ಯ ಆರಂಭಿಕ ಬ್ಲೈಟ್" : "Possible Early Blight")
                    + "\",\"type\":\"fungal\",\"details\":{\"symptoms\":\""
                    + esc(kn ? "ಹಳೆಯ ಎಲೆಗಳಲ್ಲಿ ಕಂದು ಚುಕ್ಕೆಗಳು ಕಾಣಿಸಿಕೊಳ್ಳಬಹುದು." : "Brown circular spots with concentric rings on older leaves.")
                    + "\",\"prevention\":\""
                    + esc(kn ? "ಬೆಳೆ ಚಕ್ರ ಪಾಲನೆ ಮಾಡಿ ಮತ್ತು ಹೊಲ ಸ್ವಚ್ಛತೆ ಕಾಪಾಡಿ." : "Use crop rotation, avoid overhead watering, and keep field clean.")
                    + "\"}}";
        }
        if ("tomato_leaf_curl".equalsIgnoreCase(conditionId)) {
            return "{\"id\":\"tomato_leaf_curl\",\"crop_id\":\"tomato\",\"name\":\""
                    + (kn ? "ಸಂಭಾವ್ಯ ಎಲೆ ಮುರುಕು" : "Possible Leaf Curl")
                    + "\",\"type\":\"viral\",\"details\":{\"symptoms\":\""
                    + esc(kn ? "ಎಲೆಗಳು ಮೇಲೆ ಮುರಿಯುವುದು ಮತ್ತು ಹಳದಿ ಬಣ್ಣ." : "Upward curling leaves, stunted growth, and yellowing.")
                    + "\",\"prevention\":\""
                    + esc(kn ? "ಆರೋಗ್ಯಕರ ಸಸಿಗಳನ್ನು ಬಳಸಿ ಮತ್ತು ವೈಟ್‌ಫ್ಲೈ ನಿಯಂತ್ರಿಸಿ." : "Use healthy seedlings and control whitefly vectors.")
                    + "\"}}";
        }
        return null;
    }

    public String handleChat(String cropId, String question, String lang) {
        String cleanLang = ("kn".equals(lang) || "hi".equals(lang)) ? lang : "en";
        String apiKey = repo.getConfig("GROQ_API_KEY", "");
        String model = repo.getConfig("GROQ_MODEL", "llama-3.1-8b-instant");

        if (!apiKey.isBlank()) {
            try {
                String answer = callGroqChat(apiKey, model, cropId, question, cleanLang);
                if (answer != null && !answer.isBlank()) {
                    return "{\"answer\":\"" + esc(answer) + "\",\"model\":\"" + esc(model) + "\",\"demo\":false}";
                }
            } catch (Exception e) {
                System.err.println("Groq chat fallback triggered: " + e.getMessage());
            }
        }

        String local = buildLocalChatReply(cropId, question, cleanLang);
        return "{\"answer\":\"" + esc(local) + "\",\"model\":\"java-local-engine\",\"demo\":true}";
    }

    private String callGroqChat(String apiKey, String model, String cropId, String question, String lang) throws Exception {
        String langName = "kn".equals(lang) ? "Kannada" : ("hi".equals(lang) ? "Hindi" : "English");
        String systemPrompt = "You are FarmSena AI inside AgriSaathi AI, a practical agriculture assistant for farmers in India. "
                + "Reply in " + langName + ". Crop context: " + (cropId == null || cropId.isBlank() ? "general" : cropId) + ". "
                + "Give clear step-by-step advice. Do not invent pesticide dosages; advise checking labels and consulting a local expert when uncertain.";

        String payload = "{\"model\":\"" + esc(model) + "\",\"messages\":["
                + "{\"role\":\"system\",\"content\":\"" + esc(systemPrompt) + "\"},"
                + "{\"role\":\"user\",\"content\":\"" + esc(question) + "\"}"
                + "],\"max_tokens\":900}";

        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create("https://api.groq.com/openai/v1/chat/completions"))
                .timeout(Duration.ofSeconds(30))
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(payload))
                .build();

        HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() != 200) {
            throw new RuntimeException("Groq HTTP " + res.statusCode());
        }
        return extractGroqContent(res.body());
    }

    private String buildLocalChatReply(String cropId, String question, String lang) {
        String q = question == null ? "" : question.toLowerCase();
        String cropLabel = (cropId == null || cropId.isBlank()) ? "your crop" : cropId;

        if ("kn".equals(lang)) {
            if (q.contains("water") || q.contains("irrigat") || q.contains("ನೀರು")) {
                return cropLabel + " ಬೆಳೆಗೆ ಬೆಳಿಗ್ಗೆ ಬೇರು ಭಾಗಕ್ಕೆ ನಿಯಮಿತವಾಗಿ ನೀರು ಹಾಯಿಸಿ. ಮುಂದಿನ 24 ಗಂಟೆಯಲ್ಲಿ ಮಳೆ ನಿರೀಕ್ಷೆಯಿದ್ದರೆ ನೀರಾವರಿ ಮುಂದೂಡಿ.";
            }
            if (q.contains("disease") || q.contains("blight") || q.contains("spot") || q.contains("ರೋಗ")) {
                return "ಹಳೆಯ ಎಲೆಗಳಲ್ಲಿ ಚುಕ್ಕೆ ಅಥವಾ ಮುರುಕು ಕಂಡರೆ ತೀವ್ರವಾಗಿ ಬಾಧಿತ ಎಲೆಗಳನ್ನು ತೆಗೆದುಹಾಕಿ. ಯಾವುದೇ ಔಷಧಿ ಬಳಸುವ ಮುನ್ನ ಸ್ಥಳೀಯ ಕೃಷಿ ತಜ್ಞರ ಸಲಹೆ ಪಡೆಯಿರಿ.";
            }
            return "FarmSena AI (Java Backend): " + cropLabel + " ಬೆಳೆಗೆ ಮಣ್ಣಿನ ತೇವಾಂಶ, ಹವಾಮಾನ ಮತ್ತು ಬೆಳೆ ಹಂತವನ್ನು ಗಮನಿಸಿ ಕ್ರಮ ಕೈಗೊಳ್ಳಿ. ಲೈವ್ LLM ಉತ್ತರಕ್ಕಾಗಿ backend/.env ನಲ್ಲಿ GROQ_API_KEY ಸೇರಿಸಿ.";
        }

        if (q.contains("water") || q.contains("irrigat") || q.contains("moisture")) {
            return "Irrigation advice for " + cropLabel + ":\n"
                    + "1. Check moisture 3-4 inches below the soil surface before watering.\n"
                    + "2. Water early in the morning at the root zone to cut evaporation and avoid wet foliage.\n"
                    + "3. Skip irrigation if moderate-to-heavy rain is expected within 24 hours.";
        }
        if (q.contains("blight") || q.contains("spot") || q.contains("disease") || q.contains("yellow") || q.contains("curl")) {
            return "Plant health checklist for " + cropLabel + ":\n"
                    + "1. Inspect both sides of lower and new leaves across several plants.\n"
                    + "2. Prune heavily affected foliage and avoid evening overhead watering.\n"
                    + "3. Match symptoms in the Disease Guide and confirm with a local agronomist before spraying.";
        }
        if (q.contains("fertil") || q.contains("npk") || q.contains("nutrient")) {
            return "Nutrient management for " + cropLabel + ":\n"
                    + "1. Base NPK doses on a recent soil test and current growth stage.\n"
                    + "2. Split nitrogen applications rather than applying everything at once.\n"
                    + "3. Avoid top-dressing right before heavy rainfall to prevent nutrient runoff.";
        }
        return "FarmSena AI guidance for " + cropLabel + ":\n"
                + "Combine your Farm Profile soil moisture, forecast rainfall, and growth stage before taking action. "
                + "Check lower leaves weekly for early stress signs, and consult a local agriculture officer before applying crop protection products.\n\n"
                + "(Tip: Add GROQ_API_KEY in backend/.env to enable live LLM responses.)";
    }

    public String analyzePlantImage(byte[] imageBytes, String contentType, String crop, String symptoms, String lang) {
        String apiKey = repo.getConfig("GROQ_API_KEY", "");
        String visionModel = repo.getConfig("GROQ_VISION_MODEL", "");
        String cleanCrop = (crop == null || crop.isBlank()) ? "plant" : crop.trim();
        String cleanSymptoms = symptoms == null ? "" : symptoms.trim();

        if (!apiKey.isBlank() && !visionModel.isBlank() && imageBytes != null && imageBytes.length > 0) {
            try {
                String answer = callGroqVision(apiKey, visionModel, imageBytes, contentType, cleanCrop, cleanSymptoms, lang);
                if (answer != null && !answer.isBlank()) {
                    return "{\"connected\":true,\"demo\":false,\"condition\":\"Possible condition - review details\",\"explanation\":\""
                            + esc(answer)
                            + "\",\"advice\":\"This is AI-assisted visual screening, not a confirmed lab diagnosis. Verify with a local agriculture expert before treatment.\"}";
                }
            } catch (Exception e) {
                System.err.println("Groq vision fallback triggered: " + e.getMessage());
            }
        }

        String lower = cleanSymptoms.toLowerCase();
        String condition;
        String explanation;
        String advice;

        if (lower.contains("spot") || lower.contains("brown") || lower.contains("blight") || lower.contains("ring")) {
            condition = "Possible fungal leaf-spot or blight pattern";
            explanation = "Image received (" + (imageBytes == null ? 0 : imageBytes.length / 1024) + " KB) for "
                    + cleanCrop + ". Reported spotting matches common foliar fungal stress seen under humid conditions.";
            advice = "Remove heavily spotted lower leaves, irrigate at the root zone in the morning, improve airflow, and consult a local expert before applying fungicide.";
        } else if (lower.contains("curl") || lower.contains("whitefly") || lower.contains("insect") || lower.contains("aphid")) {
            condition = "Possible sucking-pest or viral curl pattern";
            explanation = "Image received for " + cleanCrop + ". Leaf curling and pest notes point toward whitefly, thrips, or aphid pressure.";
            advice = "Check leaf undersides for small insects, install yellow sticky traps, clear border weeds, and follow local IPM guidance.";
        } else if (lower.contains("yellow") || lower.contains("pale") || lower.contains("wilt")) {
            condition = "Possible nutrient or moisture stress";
            explanation = "Image received for " + cleanCrop + ". Yellowing or wilting can come from uneven watering, poor drainage, or nitrogen deficit.";
            advice = "Check root-zone drainage and soil moisture first. Confirm nutrient gaps with a soil test before top-dressing.";
        } else {
            condition = "Image received - symptom-based screening";
            explanation = "Photo uploaded for " + cleanCrop + " (" + (imageBytes == null ? 0 : imageBytes.length / 1024)
                    + " KB). Add specific symptoms like brown spots, curling, or yellowing for sharper guidance, or set GROQ_VISION_MODEL in backend/.env for live vision AI.";
            advice = "Compare the affected leaves against the Disease Guide and consult a local agricultural officer if spread is rapid.";
        }

        return "{\"connected\":true,\"demo\":true,\"condition\":\"" + esc(condition)
                + "\",\"explanation\":\"" + esc(explanation)
                + "\",\"advice\":\"" + esc(advice) + "\"}";
    }

    private String callGroqVision(String apiKey, String model, byte[] imageBytes, String contentType,
                                  String crop, String symptoms, String lang) throws Exception {
        String langName = "kn".equals(lang) ? "Kannada" : ("hi".equals(lang) ? "Hindi" : "English");
        String prompt = "You are AgriSaathi Plant Doctor. Reply in " + langName
                + ". Crop: " + crop + ". Farmer symptoms: " + (symptoms.isBlank() ? "none" : symptoms)
                + ". Give concise screening notes: Possible condition, What the image suggests, and Next steps. State uncertainty and do not invent pesticide dosages.";
        String dataUrl = "data:" + (contentType == null ? "image/jpeg" : contentType)
                + ";base64," + Base64.getEncoder().encodeToString(imageBytes);

        String payload = "{\"model\":\"" + esc(model) + "\",\"messages\":[{\"role\":\"user\",\"content\":["
                + "{\"type\":\"text\",\"text\":\"" + esc(prompt) + "\"},"
                + "{\"type\":\"image_url\",\"image_url\":{\"url\":\"" + dataUrl + "\"}}"
                + "]}],\"max_tokens\":600}";

        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create("https://api.groq.com/openai/v1/chat/completions"))
                .timeout(Duration.ofSeconds(40))
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(payload))
                .build();

        HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() != 200) {
            throw new RuntimeException("Groq Vision HTTP " + res.statusCode());
        }
        return extractGroqContent(res.body());
    }

    public String analyzeSoilPhoto(String crop, String soilType, String currentMoisture, int fileSize) {
        int moisture = 35;
        try {
            moisture = Integer.parseInt(currentMoisture.trim());
        } catch (Exception ignored) {
        }
        String band = moisture < 30 ? "Dry surface band" : (moisture <= 65 ? "Moderate moisture band" : "Wet / high moisture band");
        String explanation = "Soil surface photo received (" + (fileSize / 1024) + " KB) for "
                + (crop.isBlank() ? "your crop" : crop) + " on " + (soilType.isBlank() ? "loamy" : soilType)
                + " soil. Visual check pairs with your recorded " + moisture + "% field reading.";
        String rec = moisture < 35
                ? "Plan light morning root-zone irrigation unless rain is forecast within 24 hours."
                : (moisture > 70 ? "Hold irrigation and verify field drainage." : "Current moisture looks balanced; re-check tomorrow.");

        return "{\"moistureBand\":\"" + esc(band)
                + "\",\"explanation\":\"" + esc(explanation)
                + "\",\"recommendation\":\"" + esc(rec) + "\"}";
    }

    private String extractGroqContent(String responseJson) {
        int idx = responseJson.indexOf("\"message\"");
        String scope = idx >= 0 ? responseJson.substring(idx) : responseJson;
        Pattern p = Pattern.compile("\"content\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"");
        Matcher m = p.matcher(scope);
        if (!m.find()) return null;
        return unescape(m.group(1));
    }

    public static String esc(String s) {
        if (s == null) return "";
        StringBuilder out = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            switch (ch) {
                case '\\': out.append("\\\\"); break;
                case '"': out.append("\\\""); break;
                case '\n': out.append("\\n"); break;
                case '\r': out.append("\\r"); break;
                case '\t': out.append("\\t"); break;
                default:
                    if (ch < 0x20) {
                        out.append(String.format("\\u%04x", (int) ch));
                    } else {
                        out.append(ch);
                    }
            }
        }
        return out.toString();
    }

    public static String unescape(String s) {
        if (s == null) return "";
        StringBuilder out = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '\\' && i + 1 < s.length()) {
                char next = s.charAt(++i);
                switch (next) {
                    case 'n': out.append('\n'); break;
                    case 'r': out.append('\r'); break;
                    case 't': out.append('\t'); break;
                    case '"': out.append('"'); break;
                    case '\\': out.append('\\'); break;
                    case '/': out.append('/'); break;
                    case 'u':
                        if (i + 4 < s.length()) {
                            String hex = s.substring(i + 1, i + 5);
                            try {
                                out.append((char) Integer.parseInt(hex, 16));
                                i += 4;
                            } catch (NumberFormatException e) {
                                out.append("\\u");
                            }
                        }
                        break;
                    default: out.append(next);
                }
            } else {
                out.append(ch);
            }
        }
        return out.toString();
    }
}
