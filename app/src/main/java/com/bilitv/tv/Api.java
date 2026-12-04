package com.bilitv.tv;

import android.net.Uri;
import android.text.TextUtils;
import android.util.Xml;

import org.json.JSONArray;
import org.json.JSONObject;
import org.xmlpull.v1.XmlPullParser;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.StringReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.GZIPInputStream;
import java.util.zip.Inflater;

public final class Api {
    public static final String UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36";
    public static final String REFERER = "https://www.bilibili.com/";

    private static final int[] MIXIN_KEY_ENC_TAB = {
            46, 47, 18, 2, 53, 8, 23, 32, 15, 50, 10, 31, 58, 3, 45, 35,
            27, 43, 5, 49, 33, 9, 42, 19, 29, 28, 14, 39, 12, 38, 41, 13,
            37, 48, 7, 16, 24, 55, 40, 61, 26, 17, 0, 1, 60, 51, 30, 4,
            22, 25, 54, 21, 56, 59, 6, 63, 57, 62, 11, 36, 20, 34, 44, 52
    };

    private Api() {
    }

    public static String enc(String s) {
        try {
            return URLEncoder.encode(s, "UTF-8").replace("+", "%20");
        } catch (Exception e) {
            return s;
        }
    }

    private static String readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    private static String request(String url) throws IOException {
        return request(url, REFERER);
    }

    private static String request(String url, String referer) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(25000);
        conn.setRequestProperty("User-Agent", UA);
        conn.setRequestProperty("Referer", referer);
        conn.setRequestProperty("Origin", referer);
        conn.setRequestProperty("Accept", "application/json, text/plain, */*");
        conn.setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9");
        conn.setRequestProperty("Cookie", Prefs.cookieHeader());
        conn.setRequestProperty("Accept-Encoding", "gzip");
        int code = conn.getResponseCode();
        InputStream in = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
        if (in == null) throw new IOException("HTTP " + code);
        if ("gzip".equalsIgnoreCase(conn.getContentEncoding())) {
            in = new GZIPInputStream(in);
        }
        String body = readAll(in);
        in.close();
        if (code >= 400) {
            throw new IOException("HTTP " + code + " " + body);
        }
        return body;
    }

    public static JSONObject getJson(String url) throws Exception {
        return getJson(url, REFERER);
    }

    public static JSONObject getJson(String url, String referer) throws Exception {
        String body = request(url, referer);
        JSONObject obj = new JSONObject(body);
        int code = obj.optInt("code", -1);
        if (code != 0) {
            String msg = obj.optString("message", "未知错误");
            throw new IOException(msg + " (" + code + ")");
        }
        return obj;
    }

    public static JSONObject getJsonAllowError(String url) throws Exception {
        return new JSONObject(request(url));
    }

    // ---------- account ----------

    public static void fetchBuvid() throws Exception {
        JSONObject r = getJson("https://api.bilibili.com/x/frontend/finger/spi");
        JSONObject d = r.optJSONObject("data");
        if (d != null) {
            String b3 = d.optString("b_3", "");
            String b4 = d.optString("b_4", "");
            if (!b3.isEmpty()) Prefs.put("buvid3", b3);
            if (!b4.isEmpty()) Prefs.put("buvid4", b4);
            Prefs.put("b_nut", String.valueOf(System.currentTimeMillis() / 1000));
        }
    }

    public static JSONObject qrGenerate() throws Exception {
        JSONObject r = getJson("https://passport.bilibili.com/x/passport-login/web/qrcode/generate");
        return r.getJSONObject("data");
    }

    public static class QrPollResult {
        public JSONObject data;
        public final List<String> cookies = new ArrayList<>();
    }

    /**
     * Returns poll data. "code" inside data is: 0 success, 86101 waiting, 86090 scanned, 86038 expired.
     * Cookies may arrive in Set-Cookie headers instead of the cross-domain URL.
     */
    public static QrPollResult qrPoll(String key) throws Exception {
        String url = "https://passport.bilibili.com/x/passport-login/web/qrcode/poll?qrcode_key=" + enc(key);
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(25000);
        conn.setRequestProperty("User-Agent", UA);
        conn.setRequestProperty("Referer", REFERER);
        conn.setRequestProperty("Accept", "application/json, text/plain, */*");
        conn.setRequestProperty("Cookie", Prefs.cookieHeader());
        conn.setRequestProperty("Accept-Encoding", "gzip");
        int code = conn.getResponseCode();
        InputStream in = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
        if (in == null) throw new IOException("HTTP " + code);
        if ("gzip".equalsIgnoreCase(conn.getContentEncoding())) {
            in = new GZIPInputStream(in);
        }
        String body = readAll(in);
        in.close();

        QrPollResult out = new QrPollResult();
        for (Map.Entry<String, List<String>> entry : conn.getHeaderFields().entrySet()) {
            if (entry.getKey() != null && entry.getKey().equalsIgnoreCase("Set-Cookie")) {
                out.cookies.addAll(entry.getValue());
            }
        }
        conn.disconnect();

        JSONObject r = new JSONObject(body);
        if (r.optInt("code", -1) != 0) {
            throw new IOException(r.optString("message", "轮询失败"));
        }
        out.data = r.getJSONObject("data");
        return out;
    }

    public static void saveLoginCookies(String crossUrl, List<String> setCookies) {
        if (!TextUtils.isEmpty(crossUrl)) {
            Uri uri = Uri.parse(crossUrl);
            String[] keys = {"SESSDATA", "bili_jct", "DedeUserID", "DedeUserID__ckMd5", "sid"};
            for (String k : keys) {
                String v = uri.getQueryParameter(k);
                if (!TextUtils.isEmpty(v)) Prefs.put(k, v);
            }
        }
        if (setCookies != null) {
            for (String raw : setCookies) {
                int semi = raw.indexOf(';');
                String kv = semi >= 0 ? raw.substring(0, semi) : raw;
                int eq = kv.indexOf('=');
                if (eq <= 0) continue;
                String name = kv.substring(0, eq).trim();
                String value = kv.substring(eq + 1).trim();
                if (name.equals("SESSDATA") || name.equals("bili_jct") || name.equals("DedeUserID")
                        || name.equals("DedeUserID__ckMd5") || name.equals("sid")
                        || name.equals("buvid3") || name.equals("buvid4")) {
                    Prefs.put(name, value);
                }
            }
        }
        Prefs.put("login_time", String.valueOf(System.currentTimeMillis()));
    }

    public static void saveLoginCookies(String crossUrl) {
        saveLoginCookies(crossUrl, null);
    }

    public static JSONObject nav() throws Exception {
        return getJson("https://api.bilibili.com/x/web-interface/nav");
    }

    public static void logout() {
        for (String k : new String[]{"SESSDATA", "bili_jct", "DedeUserID", "DedeUserID__ckMd5", "sid", "uname", "vip"}) {
            Prefs.put(k, "");
        }
    }

    // ---------- content ----------

    public static List<VideoItem> recommendHome(int freshIdx) throws Exception {
        String url = "https://api.bilibili.com/x/web-interface/wbi/index/top/feed/rcmd?ps=12"
                + "&fresh_type=4&feed_version=V8&fresh_idx=" + freshIdx
                + "&fresh_idx_1h=1&homepage_ver=1&brush=0";
        JSONObject r = getJson(url);
        JSONObject data = r.optJSONObject("data");
        JSONArray list = data == null ? null : data.optJSONArray("item");
        List<VideoItem> out = new ArrayList<>();
        if (list == null) return out;
        for (int i = 0; i < list.length(); i++) {
            JSONObject o = list.optJSONObject(i);
            if (o == null) continue;
            if (!"av".equals(o.optString("goto", "av"))) continue;
            String bvid = o.optString("bvid");
            String cid = o.optString("cid");
            if (bvid.isEmpty() || cid.isEmpty()) continue;
            String title = o.optString("title").replaceAll("<[^>]+>", "")
                    .replace("&amp;", "&").replace("&quot;", "\"")
                    .replace("&#39;", "'");
            String pic = o.optString("pic");
            if (pic.startsWith("//")) pic = "https:" + pic;
            pic = pic.replace("http://", "https://");
            VideoItem v = new VideoItem();
            v.bvid = bvid;
            v.aid = o.optLong("id");
            v.title = title;
            v.pic = pic;
            v.duration = o.optInt("duration", 0);
            JSONObject owner = o.optJSONObject("owner");
            if (owner != null) v.owner = owner.optString("name");
            JSONObject stat = o.optJSONObject("stat");
            if (stat != null) v.views = stat.optLong("view");
            out.add(v);
        }
        return out;
    }
    public static List<VideoItem> randomFeed() throws Exception {
        int[] rids = {1, 3, 4, 11, 13, 17, 23, 36, 119, 138, 160, 168, 181, 188, 199, 202, 211, 217, 223, 234, 249, 251, 254, 257};
        List<Integer> pool = new ArrayList<>();
        for (int rid : rids) pool.add(rid);
        Collections.shuffle(pool);
        Random random = new Random();
        List<VideoItem> out = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (int i = 0; i < 6 && i < pool.size(); i++) {
            int rid = pool.get(i);
            int pn = 1 + random.nextInt(5);
            try {
                JSONObject r = getJson("https://api.bilibili.com/x/web-interface/newlist?rid=" + rid
                        + "&pn=" + pn + "&ps=20");
                JSONObject data = r.optJSONObject("data");
                JSONArray arr = data == null ? null : data.optJSONArray("archives");
                if (arr == null) continue;
                int added = 0;
                for (int j = 0; j < arr.length() && added < 6; j++) {
                    JSONObject o = arr.optJSONObject(j);
                    if (o == null) continue;
                    String bvid = o.optString("bvid");
                    String title = o.optString("title");
                    if (bvid.isEmpty() || !safeTitle(title) || !seen.add(bvid)) continue;
                    VideoItem v = new VideoItem();
                    v.bvid = bvid;
                    v.aid = o.optLong("aid");
                    v.title = title;
                    String pic = o.optString("pic");
                    if (pic.isEmpty()) pic = o.optString("cover43");
                    if (pic.startsWith("//")) pic = "https:" + pic;
                    pic = pic.replace("http://", "https://");
                    v.pic = pic;
                    v.duration = o.optInt("duration", 0);
                    if (v.duration <= 0) continue;
                    JSONObject owner = o.optJSONObject("owner");
                    if (owner != null) v.owner = owner.optString("name");
                    JSONObject stat = o.optJSONObject("stat");
                    if (stat != null) v.views = stat.optLong("view");
                    out.add(v);
                    added++;
                }
            } catch (Exception ignored) {
            }
        }
        Collections.shuffle(out);
        return out;
    }
    public static List<VideoItem> popular(int page) throws Exception {
        JSONObject r = getJson("https://api.bilibili.com/x/web-interface/popular?ps=20&pn=" + page);
        JSONArray list = r.getJSONObject("data").optJSONArray("list");
        List<VideoItem> out = new ArrayList<>();
        if (list == null) return out;
        for (int i = 0; i < list.length(); i++) {
            JSONObject o = list.getJSONObject(i);
            VideoItem v = new VideoItem();
            v.bvid = o.optString("bvid");
            v.aid = o.optLong("aid");
            v.title = o.optString("title");
            v.pic = o.optString("pic");
            v.duration = o.optInt("duration");
            v.owner = o.optJSONObject("owner") != null ? o.optJSONObject("owner").optString("name") : "";
            JSONObject stat = o.optJSONObject("stat");
            if (stat != null) {
                v.views = stat.optLong("view");
                v.danmaku = stat.optInt("danmaku");
            }
            out.add(v);
        }
        return out;
    }

    public static JSONObject view(String bvid) throws Exception {
        JSONObject r = getJson("https://api.bilibili.com/x/web-interface/view?bvid=" + enc(bvid));
        return r.getJSONObject("data");
    }

    public static JSONObject playurl(String bvid, String cid, int qn) throws Exception {
        String url = "https://api.bilibili.com/x/player/playurl?bvid=" + enc(bvid)
                + "&cid=" + enc(cid)
                + "&qn=" + qn
                + "&fnver=0&fnval=4048&fourk=1&platform=pc";
        JSONObject r = getJson(url);
        return r.getJSONObject("data");
    }

    public static JSONObject playurlProgressive(String bvid, String cid, int qn) throws Exception {
        String url = "https://api.bilibili.com/x/player/playurl?bvid=" + enc(bvid)
                + "&cid=" + enc(cid)
                + "&qn=" + qn
                + "&fnver=0&fnval=1&fourk=1&platform=html5&high_quality=1";
        JSONObject r = getJson(url);
        return r.getJSONObject("data");
    }

    public static List<DanmakuItem> danmaku(String cid) throws Exception {
        String url = "https://api.bilibili.com/x/v1/dm/list.so?oid=" + enc(cid);
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(25000);
        conn.setRequestProperty("User-Agent", UA);
        conn.setRequestProperty("Referer", REFERER);
        conn.setRequestProperty("Cookie", Prefs.cookieHeader());
        int code = conn.getResponseCode();
        InputStream in = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
        if (in == null) throw new IOException("HTTP " + code);
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
        in.close();
        String xml = inflateText(bos.toByteArray());

        List<DanmakuItem> out = new ArrayList<>();
        XmlPullParser parser = Xml.newPullParser();
        parser.setInput(new StringReader(xml));
        int event;
        while ((event = parser.next()) != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && "d".equals(parser.getName())) {
                String p = parser.getAttributeValue(null, "p");
                String text = parser.nextText();
                if (p == null || text == null || text.isEmpty()) continue;
                String[] a = p.split(",");
                if (a.length < 4) continue;
                try {
                    DanmakuItem d = new DanmakuItem();
                    d.timeMs = (long) (Float.parseFloat(a[0]) * 1000);
                    d.mode = Integer.parseInt(a[1]);
                    d.size = Integer.parseInt(a[2]);
                    d.color = (int) Long.parseLong(a[3]);
                    d.text = text;
                    out.add(d);
                } catch (Exception ignored) {
                }
                if (out.size() >= 8000) break;
            }
        }
        Collections.sort(out, (x, y) -> Long.compare(x.timeMs, y.timeMs));
        return out;
    }

    private static String inflateText(byte[] data) {
        for (int mode = 0; mode < 2; mode++) {
            Inflater inflater = null;
            try {
                inflater = new Inflater(mode == 0);
                inflater.setInput(data);
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                while (!inflater.finished()) {
                    int n = inflater.inflate(buf);
                    if (n == 0) break;
                    bos.write(buf, 0, n);
                }
                String s = new String(bos.toByteArray(), StandardCharsets.UTF_8);
                if (s.contains("<i>") || s.contains("<?xml")) return s;
            } catch (Exception ignored) {
            } finally {
                if (inflater != null) inflater.end();
            }
        }
        return new String(data, StandardCharsets.UTF_8);
    }

    public static List<VideoItem> related(String bvid) throws Exception {
        JSONObject r = getJson("https://api.bilibili.com/x/web-interface/archive/related?bvid=" + enc(bvid));
        JSONArray list = r.optJSONArray("data");
        List<VideoItem> out = new ArrayList<>();
        if (list == null) return out;
        for (int i = 0; i < list.length(); i++) {
            JSONObject o = list.optJSONObject(i);
            if (o == null) continue;
            VideoItem v = new VideoItem();
            v.bvid = o.optString("bvid");
            v.aid = o.optLong("aid");
            v.title = o.optString("title");
            v.pic = o.optString("pic");
            v.duration = o.optInt("duration");
            v.owner = o.optJSONObject("owner") != null ? o.optJSONObject("owner").optString("name") : "";
            JSONObject stat = o.optJSONObject("stat");
            if (stat != null) v.views = stat.optLong("view");
            if (!v.bvid.isEmpty()) out.add(v);
        }
        return out;
    }

    public static Account account() throws Exception {
        JSONObject nav = getJson("https://api.bilibili.com/x/web-interface/nav").getJSONObject("data");
        Account a = new Account();
        a.mid = nav.optLong("mid");
        a.name = nav.optString("uname");
        a.face = nav.optString("face");
        a.coins = nav.optDouble("money", 0);
        JSONObject level = nav.optJSONObject("level_info");
        if (level != null) a.level = level.optInt("current_level", 0);
        a.vip = nav.optInt("vipStatus") == 1;
        a.vipDue = nav.optLong("vipDueDate", 0);
        try {
            JSONObject cardData = getJson("https://api.bilibili.com/x/web-interface/card?mid=" + a.mid).optJSONObject("data");
            if (cardData != null) {
                a.sign = cardData.optString("sign", "");
                a.followers = cardData.optInt("follower", 0);
                JSONObject card = cardData.optJSONObject("card");
                if (card != null) {
                    if (a.face.isEmpty()) a.face = card.optString("face", "");
                    JSONObject li = card.optJSONObject("level_info");
                    if (li != null) a.level = li.optInt("current_level", a.level);
                    if (a.sign.isEmpty()) a.sign = card.optString("sign", "");
                }
            }
        } catch (Exception ignored) {
        }
        try {
            JSONObject rel = getJson("https://api.bilibili.com/x/relation/stat?vmid=" + a.mid).optJSONObject("data");
            if (rel != null) {
                a.following = rel.optInt("following", 0);
                a.followers = rel.optInt("follower", a.followers);
            }
        } catch (Exception ignored) {
        }
        return a;
    }

    public static List<HistoryItem> history() throws Exception {
        JSONObject r = getJson("https://api.bilibili.com/x/web-interface/history/cursor?max=0&view_at=0&ps=30&business=");
        JSONArray list = r.optJSONObject("data") != null ? r.getJSONObject("data").optJSONArray("list") : null;
        List<HistoryItem> out = new ArrayList<>();
        if (list == null) return out;
        for (int i = 0; i < list.length(); i++) {
            JSONObject o = list.optJSONObject(i);
            if (o == null) continue;
            JSONObject h = o.optJSONObject("history");
            HistoryItem item = new HistoryItem();
            item.bvid = h != null ? h.optString("bvid") : o.optString("bvid");
            item.cid = h != null ? h.optString("cid") : o.optString("cid");
            item.page = h != null ? h.optInt("page", 1) : 1;
            item.title = o.optString("title");
            item.pic = o.optString("cover");
            item.owner = o.optString("author_name");
            item.duration = o.optInt("duration");
            item.progress = Math.max(0, o.optInt("progress", 0));
            item.views = 0;
            if (!item.bvid.isEmpty()) out.add(item);
        }
        return out;
    }

    public static List<HistoryItem> watchLater() throws Exception {
        JSONObject r = getJson("https://api.bilibili.com/x/v2/history/toview");
        JSONArray list = r.optJSONObject("data") != null ? r.getJSONObject("data").optJSONArray("list") : null;
        List<HistoryItem> out = new ArrayList<>();
        if (list == null) return out;
        for (int i = 0; i < list.length(); i++) {
            JSONObject o = list.optJSONObject(i);
            if (o == null) continue;
            HistoryItem h = new HistoryItem();
            h.bvid = o.optString("bvid");
            h.aid = o.optLong("aid");
            h.cid = o.optString("cid");
            h.title = o.optString("title");
            h.pic = o.optString("pic");
            h.duration = o.optInt("duration");
            h.progress = Math.max(0, o.optInt("progress", 0));
            JSONObject owner = o.optJSONObject("owner");
            if (owner != null) h.owner = owner.optString("name");
            JSONObject stat = o.optJSONObject("stat");
            if (stat != null) h.views = stat.optLong("view");
            if (!h.bvid.isEmpty()) out.add(h);
        }
        return out;
    }

    public static List<FolderItem> favFolders() throws Exception {
        long mid = Long.parseLong(Prefs.get("DedeUserID", "0"));
        JSONObject r = getJson("https://api.bilibili.com/x/v3/fav/folder/created/list-all?up_mid=" + mid);
        JSONArray list = r.optJSONObject("data") != null ? r.getJSONObject("data").optJSONArray("list") : null;
        List<FolderItem> out = new ArrayList<>();
        if (list == null) return out;
        for (int i = 0; i < list.length(); i++) {
            JSONObject o = list.optJSONObject(i);
            if (o == null) continue;
            FolderItem f = new FolderItem();
            f.id = o.optLong("id");
            f.title = o.optString("title");
            f.count = o.optInt("media_count");
            f.cover = o.optString("cover", "");
            out.add(f);
        }
        return out;
    }

    public static List<HistoryItem> favMedias(long mediaId, int pn) throws Exception {
        JSONObject r = getJson("https://api.bilibili.com/x/v3/fav/resource/list?media_id=" + mediaId
                + "&pn=" + pn + "&ps=20&order=mtime&type=0&tid=0");
        JSONArray list = r.optJSONObject("data") != null ? r.getJSONObject("data").optJSONArray("medias") : null;
        List<HistoryItem> out = new ArrayList<>();
        if (list == null) return out;
        for (int i = 0; i < list.length(); i++) {
            JSONObject o = list.optJSONObject(i);
            if (o == null) continue;
            HistoryItem h = new HistoryItem();
            h.bvid = o.optString("bvid", o.optString("bv_id"));
            h.aid = o.optLong("id");
            h.title = o.optString("title");
            h.pic = o.optString("cover");
            h.duration = o.optInt("duration");
            JSONObject upper = o.optJSONObject("upper");
            if (upper != null) h.owner = upper.optString("name");
            JSONObject cnt = o.optJSONObject("cnt_info");
            if (cnt != null) h.views = cnt.optLong("play");
            JSONObject ugc = o.optJSONObject("ugc");
            if (ugc != null) h.cid = ugc.optString("first_cid");
            if (!h.bvid.isEmpty()) out.add(h);
        }
        return out;
    }

    public static List<VideoItem> ranking() throws Exception {
        JSONObject r = getJson("https://api.bilibili.com/x/web-interface/ranking/v2?rid=0&type=all");
        JSONArray list = r.optJSONObject("data") != null ? r.getJSONObject("data").optJSONArray("list") : null;
        List<VideoItem> out = new ArrayList<>();
        if (list == null) return out;
        for (int i = 0; i < list.length(); i++) {
            JSONObject o = list.optJSONObject(i);
            if (o == null) continue;
            VideoItem v = new VideoItem();
            v.bvid = o.optString("bvid");
            v.aid = o.optLong("aid");
            v.title = o.optString("title");
            v.pic = o.optString("pic");
            v.duration = o.optInt("duration");
            JSONObject owner = o.optJSONObject("owner");
            if (owner != null) v.owner = owner.optString("name");
            JSONObject stat = o.optJSONObject("stat");
            if (stat != null) v.views = stat.optLong("view");
            if (!v.bvid.isEmpty()) out.add(v);
        }
        return out;
    }

    // ---------- interactions ----------

    private static JSONObject post(String url, Map<String, String> form) throws Exception {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : form.entrySet()) {
            if (sb.length() > 0) sb.append('&');
            sb.append(enc(e.getKey())).append('=').append(enc(e.getValue()));
        }
        byte[] body = sb.toString().getBytes(StandardCharsets.UTF_8);
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setRequestMethod("POST");
        conn.setDoOutput(true);
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(20000);
        conn.setRequestProperty("User-Agent", UA);
        conn.setRequestProperty("Referer", REFERER);
        conn.setRequestProperty("Cookie", Prefs.cookieHeader());
        conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8");
        try (OutputStream os = conn.getOutputStream()) {
            os.write(body);
        }
        int code = conn.getResponseCode();
        InputStream in = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
        if (in == null) throw new IOException("HTTP " + code);
        String text = readAll(in);
        in.close();
        JSONObject obj = new JSONObject(text);
        if (obj.optInt("code", -1) != 0) {
            throw new IOException(obj.optString("message", "操作失败") + " (" + obj.optInt("code") + ")");
        }
        return obj;
    }

    private static String csrf() {
        return Prefs.get("bili_jct", "");
    }

    public static int likeStatus(long aid) throws Exception {
        return getJson("https://api.bilibili.com/x/web-interface/archive/has/like?aid=" + aid).optInt("data", 0);
    }

    public static int coinCount(long aid) throws Exception {
        JSONObject d = getJson("https://api.bilibili.com/x/web-interface/archive/coins?aid=" + aid).optJSONObject("data");
        return d == null ? 0 : d.optInt("multiply", 0);
    }

    public static int relation(long fid) throws Exception {
        JSONObject d = getJson("https://api.bilibili.com/x/relation?fid=" + fid).optJSONObject("data");
        return d == null ? 0 : d.optInt("attribute", 0);
    }

    public static void like(long aid, boolean on) throws Exception {
        Map<String, String> f = new java.util.LinkedHashMap<>();
        f.put("aid", String.valueOf(aid));
        f.put("like", on ? "1" : "2");
        f.put("csrf", csrf());
        post("https://api.bilibili.com/x/web-interface/archive/like", f);
    }

    public static void coin(long aid, int n) throws Exception {
        Map<String, String> f = new java.util.LinkedHashMap<>();
        f.put("aid", String.valueOf(aid));
        f.put("multiply", String.valueOf(n));
        f.put("select_like", "0");
        f.put("csrf", csrf());
        post("https://api.bilibili.com/x/web-interface/coin/add", f);
    }

    public static void favorite(long aid, long folderId) throws Exception {
        Map<String, String> f = new java.util.LinkedHashMap<>();
        f.put("rid", String.valueOf(aid));
        f.put("type", "2");
        f.put("add_media_ids", String.valueOf(folderId));
        f.put("del_media_ids", "");
        f.put("csrf", csrf());
        post("https://api.bilibili.com/x/v3/fav/resource/deal", f);
    }

    public static void reportHistory(long aid, String cid, long progressSec) throws Exception {
        Map<String, String> f = new java.util.LinkedHashMap<>();
        f.put("aid", String.valueOf(aid));
        f.put("cid", cid);
        f.put("progress", String.valueOf(progressSec));
        f.put("platform", "web");
        f.put("csrf", csrf());
        post("https://api.bilibili.com/x/v2/history/report", f);
    }

    public static void follow(long fid, boolean on) throws Exception {
        Map<String, String> f = new java.util.LinkedHashMap<>();
        f.put("fid", String.valueOf(fid));
        f.put("act", on ? "1" : "2");
        f.put("re_src", "11");
        f.put("csrf", csrf());
        post("https://api.bilibili.com/x/relation/modify", f);
    }


    private static String md5(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] d = md.digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : d) sb.append(String.format(Locale.US, "%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    private static String fileName(String url) {
        int i = url.lastIndexOf('/');
        String s = i >= 0 ? url.substring(i + 1) : url;
        int dot = s.indexOf('.');
        return dot >= 0 ? s.substring(0, dot) : s;
    }

    private static String mixinKey(String orig) {
        StringBuilder sb = new StringBuilder();
        for (int idx : MIXIN_KEY_ENC_TAB) {
            if (idx < orig.length()) sb.append(orig.charAt(idx));
        }
        return sb.substring(0, Math.min(32, sb.length()));
    }

    public static List<String> hotSearch() throws Exception {
        JSONObject r = getJson("https://api.bilibili.com/x/web-interface/search/square?limit=12");
        List<String> out = new ArrayList<>();
        JSONObject data = r.optJSONObject("data");
        JSONObject trending = data == null ? null : data.optJSONObject("trending");
        JSONArray list = trending == null ? null : trending.optJSONArray("list");
        if (list != null) {
            for (int i = 0; i < list.length(); i++) {
                String k = list.getJSONObject(i).optString("keyword", "");
                if (!k.isEmpty()) out.add(k);
            }
        }
        return out;
    }

    public static List<VideoItem> search(String keyword, int page) throws Exception {
        if (Prefs.get("buvid3", "").isEmpty()) {
            try {
                fetchBuvid();
            } catch (Exception ignored) {
            }
        }
        String url = "https://api.bilibili.com/x/web-interface/search/type?search_type=video&keyword="
                + enc(keyword) + "&page=" + page;
        JSONObject r = getJson(url, "https://search.bilibili.com/");
        JSONObject data = r.optJSONObject("data");
        JSONArray list = data == null ? null : data.optJSONArray("result");
        List<VideoItem> out = new ArrayList<>();
        if (list == null) return out;
        for (int i = 0; i < list.length(); i++) {
            JSONObject o = list.optJSONObject(i);
            if (o == null || o.optString("bvid").isEmpty()) continue;
            VideoItem v = new VideoItem();
            v.bvid = o.optString("bvid");
            v.aid = o.optLong("aid");
            v.title = o.optString("title").replaceAll("<[^>]+>", "")
                    .replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'");
            v.pic = o.optString("pic");
            v.owner = o.optString("author");
            v.duration = parseDuration(o.optString("duration"));
            v.views = o.optLong("play");
            out.add(v);
        }
        return out;
    }

    public static boolean safeTitle(String title) {
        if (title == null) return false;
        String bad = "舞蹈|擦边|性感|身材|纯欲|黑丝|包臀|泳装|美女|热舞|摇胯|诱惑|教程|如何|素材|无水印|自用|模板|合集|健身|肌肉|腹肌|男模|女模|私教|模特|塑形|瑜伽|锻炼|薄肌|运动|短裤|保暖|内衣|贴身|试穿|穿搭|露|前女友|女友|女室友|室友|棉袜|丝袜|脚臭|露脚|缩小|惩罚|同桌|女寝|软色情|福利|萝莉";
        return !title.matches("(?s).*(" + bad + ").*");
    }

    public static List<ShortVideo> shortFeed(int freshIdx) throws Exception {
        String url = "https://api.bilibili.com/x/web-interface/wbi/index/top/feed/rcmd?ps=12"
                + "&fresh_type=4&feed_version=V8&ps=30&fresh_idx=" + freshIdx
                + "&fresh_idx_1h=1&homepage_ver=1&brush=0";
        JSONObject r = getJson(url);
        JSONObject data = r.optJSONObject("data");
        JSONArray list = data == null ? null : data.optJSONArray("item");
        List<ShortVideo> out = new ArrayList<>();
        if (list == null) return out;
        for (int i = 0; i < list.length(); i++) {
            JSONObject o = list.optJSONObject(i);
            if (o == null) continue;
            if (!"av".equals(o.optString("goto", "av"))) continue;
            String bvid = o.optString("bvid");
            if (bvid.isEmpty()) continue;
            String title = o.optString("title").replaceAll("<[^>]+>", "")
                    .replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'");
            if (!safeTitle(title)) continue;
            int dur = o.optInt("duration", 0);
            if (dur <= 0 || dur > 600) continue;
            ShortVideo v = new ShortVideo();
            v.bvid = bvid;
            v.aid = o.optLong("id");
            v.cid = o.optString("cid");
            v.title = title;
            v.pic = o.optString("pic");
            JSONObject owner = o.optJSONObject("owner");
            if (owner != null) {
                v.owner = owner.optString("name");
                v.face = owner.optString("face");
            }
            v.duration = dur;
            JSONObject stat = o.optJSONObject("stat");
            if (stat != null) v.views = stat.optLong("view");
            v.category = "推荐";
            if (!v.cid.isEmpty()) out.add(v);
        }
        return out;
    }

    private static int parseDuration(String s) {
        try {
            String[] p = s.split(":");
            if (p.length == 3) return Integer.parseInt(p[0]) * 3600 + Integer.parseInt(p[1]) * 60 + Integer.parseInt(p[2]);
            if (p.length == 2) return Integer.parseInt(p[0]) * 60 + Integer.parseInt(p[1]);
        } catch (Exception ignored) {
        }
        return 0;
    }
}
