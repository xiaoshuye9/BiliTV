package com.bilitv.tv;

import org.json.JSONObject;

import java.util.Locale;

public final class MpdBuilder {
    private MpdBuilder() {
    }

    private static String esc(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private static String segUrl(JSONObject rep) {
        String u = rep.optString("baseUrl", "");
        if (u.isEmpty()) u = rep.optString("base_url", "");
        return u;
    }

    private static String[] segBase(JSONObject rep) {
        JSONObject seg = rep.optJSONObject("segment_base");
        if (seg == null) seg = rep.optJSONObject("segmentBase");
        if (seg == null) return null;
        String init = seg.optString("initialization", "");
        String index = seg.optString("index_range", "");
        if (index.isEmpty()) index = seg.optString("indexRange", "");
        if (init.isEmpty() || index.isEmpty()) return null;
        return new String[]{init, index};
    }

    private static String frameRate(String s) {
        try {
            double v;
            if (s.contains("/")) {
                String[] p = s.split("/");
                v = Double.parseDouble(p[0]) / Double.parseDouble(p[1]);
            } else {
                v = Double.parseDouble(s);
            }
            if (v <= 0 || v > 240) return "";
            return String.format(Locale.US, "%.3f", v);
        } catch (Exception e) {
            return "";
        }
    }

    public static String build(JSONObject dash, JSONObject video, JSONObject audio) throws Exception {
        String vUrl = segUrl(video);
        String aUrl = audio == null ? "" : segUrl(audio);
        return build(dash, video, vUrl, audio, aUrl);
    }

    public static String build(JSONObject dash, JSONObject video, String vUrl, JSONObject audio, String aUrl) throws Exception {
        int duration = (int) Math.ceil(dash.optDouble("duration", 0));
        if (duration <= 0) duration = 1;

        String[] vSeg = segBase(video);
        String[] aSeg = audio == null ? null : segBase(audio);
        if (vUrl == null || vUrl.isEmpty() || vSeg == null) return null;
        if (audio != null && (aUrl == null || aUrl.isEmpty() || aSeg == null)) return null;

        int vw = video.optInt("width", 1920);
        int vh = video.optInt("height", 1080);
        String vCodec = video.optString("codecs", "avc1.640032");
        int vBw = Math.max(1, video.optInt("bandwidth", 2000000));
        String fps = frameRate(video.optString("frameRate", ""));

        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        sb.append("<MPD xmlns=\"urn:mpeg:dash:schema:mpd:2011\" ")
                .append("profiles=\"urn:mpeg:dash:profile:isoff-on-demand:2011\" type=\"static\" ")
                .append("mediaPresentationDuration=\"PT").append(duration).append("S\" ")
                .append("minBufferTime=\"PT1.5S\">\n");
        sb.append("  <Period>\n");
        sb.append("    <AdaptationSet contentType=\"video\" mimeType=\"video/mp4\" segmentAlignment=\"true\" startWithSAP=\"1\" ")
                .append("maxWidth=\"").append(vw).append("\" maxHeight=\"").append(vh).append("\">\n");
        sb.append("      <Representation id=\"v\" bandwidth=\"").append(vBw)
                .append("\" codecs=\"").append(esc(vCodec))
                .append("\" width=\"").append(vw).append("\" height=\"").append(vh).append("\"");
        if (!fps.isEmpty()) sb.append(" frameRate=\"").append(esc(fps)).append("\"");
        sb.append(">\n");
        sb.append("        <BaseURL>").append(esc(vUrl)).append("</BaseURL>\n");
        sb.append("        <SegmentBase indexRange=\"").append(esc(vSeg[1])).append("\">")
                .append("<Initialization range=\"").append(esc(vSeg[0])).append("\"/>")
                .append("</SegmentBase>\n");
        sb.append("      </Representation>\n");
        sb.append("    </AdaptationSet>\n");

        if (audio != null) {
            int aBw = Math.max(1, audio.optInt("bandwidth", 128000));
            String aCodec = audio.optString("codecs", "mp4a.40.2");
            sb.append("    <AdaptationSet contentType=\"audio\" mimeType=\"audio/mp4\" segmentAlignment=\"true\">\n");
            sb.append("      <Representation id=\"a\" bandwidth=\"").append(aBw)
                    .append("\" codecs=\"").append(esc(aCodec)).append("\">\n");
            sb.append("        <AudioChannelConfiguration schemeIdUri=\"urn:mpeg:dash:23003:3:audio_channel_configuration:2011\" value=\"2\"/>\n");
            sb.append("        <BaseURL>").append(esc(aUrl)).append("</BaseURL>\n");
            sb.append("        <SegmentBase indexRange=\"").append(esc(aSeg[1])).append("\">")
                    .append("<Initialization range=\"").append(esc(aSeg[0])).append("\"/>")
                    .append("</SegmentBase>\n");
            sb.append("      </Representation>\n");
            sb.append("    </AdaptationSet>\n");
        }

        sb.append("  </Period>\n</MPD>\n");
        return sb.toString();
    }
}
