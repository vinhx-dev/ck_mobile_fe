package com.example.ecom.core.data;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * AI gợi ý cá nhân hoá trên máy, 3 bước:
 *  1. Chấm điểm sản phẩm từ 10 hoạt động gần nhất (điểm hoạt động × hệ số mới/cũ 0.5→1.0).
 *  2. Dựng hồ sơ sở thích: mỗi giá trị trường for_ai (category, style, gender, color, material, tags)
 *     của sản phẩm đã chấm được cộng điểm của sản phẩm đó. Từ khoá tìm kiếm vào nhóm riêng.
 *  3. Chấm từng ứng viên: Σ trọng_số_trường × điểm_hồ_sơ × độ_giống (trùng = 1, gần giống = tỉ lệ từ chung)
 *     + 6 × cosine(embedding) với từng sản phẩm đã chấm × điểm của nó. Sản phẩm vừa mua ×0.3.
 * Sắp xếp giảm dần; bằng điểm giữ thứ tự backend.
 */
public final class ProductRecommendationEngine {

    // Trọng số từng trường for_ai
    private static final Map<String, Double> FIELD_WEIGHTS = new LinkedHashMap<>();
    static {
        // Giới tính quan trọng nhất (nam ít khi muốn thấy đồ nữ và ngược lại), danh mục giảm xuống
        FIELD_WEIGHTS.put("gender", 10.0);
        FIELD_WEIGHTS.put("category", 5.0);
        FIELD_WEIGHTS.put("style", 5.0);
        FIELD_WEIGHTS.put("tags", 4.0);
        FIELD_WEIGHTS.put("color", 3.0);
        FIELD_WEIGHTS.put("material", 3.0);
    }
    private static final double KEYWORD_WEIGHT = 8.0;
    private static final double EMBEDDING_WEIGHT = 6.0;
    private static final double PURCHASED_FACTOR = 0.3;

    private static final Pattern NON_ALNUM = Pattern.compile("[^a-z0-9]+");
    private static final Pattern DIACRITICS = Pattern.compile("\\p{M}+");

    private ProductRecommendationEngine() {}

    /** Bước 1+2+3. activities = mảng của UserActivityTracker, cũ nhất trước. */
    public static List<ShopProduct> rank(JSONArray activities, List<ShopProduct> candidates) {
        if (candidates == null || candidates.isEmpty()) return Collections.emptyList();
        List<ShopProduct> result = new ArrayList<>(candidates);
        if (activities == null || activities.length() == 0) return result;

        // ----- Bước 1: điểm từng sản phẩm + từ khoá -----
        Map<Integer, Double> productScores = new HashMap<>();
        Map<String, Double> keywordScores = new HashMap<>();
        Set<Integer> purchased = new HashSet<>();
        int n = activities.length();
        for (int i = 0; i < n; i++) {
            JSONObject act = activities.optJSONObject(i);
            if (act == null) continue;
            String type = act.optString("type");
            double score = UserActivityTracker.scoreOf(type) * (0.5 + 0.5 * (i + 1) / n);
            if (score <= 0) continue;
            if (UserActivityTracker.ACTION_SEARCH.equals(type)) {
                String kw = normalize(act.optString("keyword"));
                if (!kw.isEmpty()) keywordScores.merge(kw, score, Double::sum);
                continue;
            }
            int pid = (int) act.optLong("product_id");
            if (pid <= 0) continue;
            productScores.merge(pid, score, Double::sum);
            if (UserActivityTracker.ACTION_BUY_NOW.equals(type) || UserActivityTracker.ACTION_PURCHASE.equals(type)) {
                purchased.add(pid);
            }
        }

        Map<Integer, Features> featureCache = new HashMap<>();
        for (ShopProduct p : candidates) featureCache.put(p.id, Features.of(p.id, p));

        // ----- Bước 2: hồ sơ sở thích -----
        Map<String, Map<String, Double>> profile = new HashMap<>();
        List<double[]> seedVectors = new ArrayList<>();
        List<Double> seedVectorScores = new ArrayList<>();
        for (Map.Entry<Integer, Double> e : productScores.entrySet()) {
            Features f = featureCache.get(e.getKey());
            if (f == null) f = Features.of(e.getKey(), ShopCatalog.get(e.getKey()));
            if (f == null) continue;
            for (Map.Entry<String, List<String>> field : f.fields.entrySet()) {
                Map<String, Double> values = profile.computeIfAbsent(field.getKey(), k -> new HashMap<>());
                for (String v : field.getValue()) values.merge(v, e.getValue(), Double::sum);
            }
            if (f.embedding != null) {
                seedVectors.add(f.embedding);
                seedVectorScores.add(e.getValue());
            }
        }

        // ----- Bước 3: chấm ứng viên -----
        Map<Integer, Double> finalScores = new HashMap<>();
        for (ShopProduct p : candidates) {
            Features f = featureCache.get(p.id);
            double total = 0;
            for (Map.Entry<String, Double> fw : FIELD_WEIGHTS.entrySet()) {
                Map<String, Double> values = profile.get(fw.getKey());
                List<String> mine = f.fields.get(fw.getKey());
                if (values == null || mine == null) continue;
                double best = 0;
                for (String v : mine) {
                    double s = 0;
                    for (Map.Entry<String, Double> pv : values.entrySet()) {
                        double sim = "gender".equals(fw.getKey()) ? genderSimilarity(v, pv.getKey()) : similarity(v, pv.getKey());
                        s += pv.getValue() * sim;
                    }
                    best = Math.max(best, s);
                }
                total += fw.getValue() * best;
            }
            for (Map.Entry<String, Double> kw : keywordScores.entrySet()) {
                total += KEYWORD_WEIGHT * kw.getValue() * keywordCoverage(kw.getKey(), f.allText);
            }
            if (f.embedding != null) {
                for (int i = 0; i < seedVectors.size(); i++) {
                    Double cos = cosine(f.embedding, seedVectors.get(i));
                    if (cos != null) total += EMBEDDING_WEIGHT * Math.max(0, cos) * seedVectorScores.get(i);
                }
            }
            if (purchased.contains(p.id)) total *= PURCHASED_FACTOR;
            finalScores.put(p.id, total);
        }

        result.sort((a, b) -> Double.compare(finalScores.getOrDefault(b.id, 0.0), finalScores.getOrDefault(a.id, 0.0)));
        return result;
    }

    /** Giới tính: trùng = 1; Unisex với Nam/Nữ (hoặc ngược lại) = 0.5 vì ai mặc cũng hợp; Nam với Nữ = 0. */
    static double genderSimilarity(String a, String b) {
        if (a.isEmpty() || b.isEmpty()) return 0;
        if (a.equals(b)) return 1;
        return "unisex".equals(a) || "unisex".equals(b) ? 0.5 : 0;
    }

    /** Trùng hẳn = 1, gần giống = số từ chung / tổng số từ. */
    static double similarity(String a, String b) {
        if (a.isEmpty() || b.isEmpty()) return 0;
        if (a.equals(b)) return 1;
        Set<String> sa = new HashSet<>(Arrays.asList(a.split(" ")));
        Set<String> sb = new HashSet<>(Arrays.asList(b.split(" ")));
        Set<String> union = new HashSet<>(sa);
        union.addAll(sb);
        sa.retainAll(sb);
        return (double) sa.size() / union.size();
    }

    /** Tỉ lệ từ của từ khoá xuất hiện trong tên + for_ai của sản phẩm. */
    private static double keywordCoverage(String keyword, Set<String> words) {
        String[] tokens = keyword.split(" ");
        int hit = 0;
        for (String t : tokens) if (words.contains(t)) hit++;
        return (double) hit / tokens.length;
    }

    private static Double cosine(double[] a, double[] b) {
        if (a.length != b.length) return null;
        double dot = 0, na = 0, nb = 0;
        for (int i = 0; i < a.length; i++) { dot += a[i] * b[i]; na += a[i] * a[i]; nb += b[i] * b[i]; }
        if (na == 0 || nb == 0) return null;
        return dot / (Math.sqrt(na) * Math.sqrt(nb));
    }

    static String normalize(String input) {
        if (input == null || input.trim().isEmpty()) return "";
        String s = Normalizer.normalize(input.replace('đ', 'd').replace('Đ', 'D'), Normalizer.Form.NFD);
        return NON_ALNUM.matcher(DIACRITICS.matcher(s).replaceAll("").toLowerCase(Locale.ROOT)).replaceAll(" ").trim();
    }

    /** Các trường chấm điểm của 1 sản phẩm, lấy từ for_ai (thiếu thì dùng dữ liệu thường của sản phẩm). */
    private static final class Features {
        final Map<String, List<String>> fields = new HashMap<>();
        final Set<String> allText = new HashSet<>();
        double[] embedding;

        static Features of(int id, ShopProduct p) {
            String raw = ShopCatalog.getForAi(id);
            if (p == null && (raw == null || raw.trim().isEmpty())) return null;
            Features f = new Features();
            JSONObject auto = new JSONObject(), manual = new JSONObject();
            try {
                // forAI = { item: { auto: {embedding, category, sub_category, primary_color},
                //                  manual: {gender, style, material, tags} } }
                JSONObject json = new JSONObject(raw);
                JSONObject item = json.optJSONObject("item");
                if (item == null) item = json;
                auto = item.optJSONObject("auto") != null ? item.optJSONObject("auto") : item;
                manual = item.optJSONObject("manual") != null ? item.optJSONObject("manual") : item;
            } catch (Exception ignored) {
            }

            String category = (auto.optString("category") + " " + auto.optString("sub_category")).trim();
            f.put("category", category.isEmpty() && p != null ? p.category : category);
            f.put("style", first(manual.optString("style"), p != null ? p.style : ""));
            f.put("gender", manual.optString("gender"));
            f.put("color", first(auto.optString("primary_color", auto.optString("color")), p != null ? p.color : ""));
            f.put("material", first(manual.optString("material"), p != null ? p.material : ""));
            JSONArray tags = manual.optJSONArray("tags");
            if (tags != null) for (int i = 0; i < tags.length(); i++) f.put("tags", tags.optString(i));
            else if (p != null && p.tags != null) for (String t : p.tags) f.put("tags", t);

            if (p != null) f.allText.addAll(Arrays.asList(normalize(p.name).split(" ")));

            JSONArray vec = auto.optJSONArray("embedding");
            if (vec == null) vec = auto.optJSONArray("image_vector");
            if (vec != null && vec.length() > 0) {
                f.embedding = new double[vec.length()];
                for (int i = 0; i < vec.length(); i++) f.embedding[i] = vec.optDouble(i, 0);
            }
            return f;
        }

        private void put(String field, String value) {
            String v = normalize(value);
            if (v.isEmpty()) return;
            fields.computeIfAbsent(field, k -> new ArrayList<>()).add(v);
            allText.addAll(Arrays.asList(v.split(" ")));
        }

        private static String first(String a, String b) {
            return a != null && !a.trim().isEmpty() ? a : (b == null ? "" : b);
        }
    }
}
