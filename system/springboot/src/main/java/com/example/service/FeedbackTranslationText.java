package com.example.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Private text handling only; public map screening is intentionally unchanged. */
public final class FeedbackTranslationText {
    private FeedbackTranslationText() {}
    private static final Pattern MAIL_URL_NUMBER = Pattern.compile(
        "(?iu)(?:https?://|www\\.)[^\\s<>]+|[\\p{L}\\p{N}._%+\\-]+\\s*@\\s*[\\p{L}\\p{N}.\\-]+|[+\\-]?[\\p{Nd}](?:[\\p{Nd}()., +\\-]*[\\p{Nd}])?");
    private static final Pattern PLACEHOLDER = Pattern.compile("LRTMASK[A-Z]+END");
    private static final Pattern HAN = Pattern.compile("\\p{IsHan}");
    private static final Pattern LETTER = Pattern.compile("\\p{L}");
    private static final Pattern MALAY = Pattern.compile("(?iu)\\b(?:yang|jalan|rosak|tidak|sudah|boleh|kerja|tolong|terima kasih|kami|saya|untuk|dengan|di sini|selamat|adalah)\\b");
    private static final Pattern ENGLISH = Pattern.compile("(?iu)\\b(?:the|is|are|was|were|road|damage|please|thank|work|blocked|could|you|hello|station|problem|done)\\b");

    public static String hash(String raw,String hint) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(("auto-v2:"+Objects.requireNonNullElse(hint,"en")+":"+raw).getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) { throw new IllegalStateException(e); }
    }
    public static String source(String raw,String hint) {
        if (HAN.matcher(raw).find()) return "zh";
        boolean ms=MALAY.matcher(raw).find(), en=ENGLISH.matcher(raw).find();
        if (ms&&!en) return "ms";
        if (en&&!ms) return "en";
        return "ms".equals(hint)?"ms":"en";
    }
    public static boolean neutral(String raw) {
        return !LETTER.matcher(raw).find();
    }
    public static boolean initialHistory(Map<String,Object> h) {
        return "SUBMIT".equals(h.get("actionType")) ||
            ("USER".equals(h.get("operatorRole")) && h.get("oldStatus")==null && "SUBMITTED".equals(h.get("newStatus")));
    }
    public static boolean replyHistory(Map<String,Object> h) {
        return !initialHistory(h) && Set.of("REPLY","STATUS","REQUEST_APPROVAL","APPROVE","REJECT")
            .contains(Objects.toString(h.get("actionType"),"STATUS"));
    }
    public record Prepared(String screened,Map<String,String> tokens) {
        /** Never display a translation with missing or duplicated placeholders. */
        public String restore(String translated) {
            if (translated==null || translated.isBlank()) return null;
            for (String token:tokens.keySet()) {
                int start=translated.indexOf(token);
                if (start<0 || translated.indexOf(token,start+token.length())>=0) return null;
            }
            Matcher unexpected=PLACEHOLDER.matcher(translated);
            while(unexpected.find()) if (!tokens.containsKey(unexpected.group())) return null;
            for (var e:tokens.entrySet()) translated=translated.replace(e.getKey(),e.getValue());
            return translated;
        }
    }
    public static Prepared prepare(String raw) {
        // Check NFKC form before sending, and never accidentally treat user-provided placeholders as ours.
        String normalized=Normalizer.normalize(raw,Normalizer.Form.NFKC);
        if (PLACEHOLDER.matcher(normalized).find()) return null;
        // Mask all numeric spans, emails and URLs, not just long numbers.
        // Match original text too, so the restored spans are byte-for-byte the submitted value.
        Matcher m=MAIL_URL_NUMBER.matcher(raw);
        Map<String,String> tokens=new LinkedHashMap<>();
        StringBuilder text=new StringBuilder();
        while(m.find()) {
            String token="LRTMASK"+letters(tokens.size())+"END";
            tokens.put(token,m.group());
            m.appendReplacement(text,Matcher.quoteReplacement(token));
        }
        m.appendTail(text);
        String screened=text.toString();
        // Credential/identity labels still fail closed. Never send known sensitive raw values.
        if (!TranslationPrivacy.canTranslatePublicText(screened) || screened.length()>5000) return null;
        return new Prepared(screened,Map.copyOf(tokens));
    }
    private static String letters(int n) {
        StringBuilder s=new StringBuilder();
        do { s.append((char)('A'+n%26)); n=n/26-1; } while(n>=0);
        return s.reverse().toString();
    }
}
