package com.example.service;

import java.text.Normalizer;
import java.util.regex.Pattern;

public final class TranslationPrivacy {

    private static final Pattern CONTACT = Pattern.compile(
            "[\\p{L}\\p{N}._%+\\-]+\\s*@\\s*[\\p{L}\\p{N}.\\-]+|(?:https?://|www\\.)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern LONG_NUMBER = Pattern.compile("(?:\\d[\\s().+\\-]*){7,}");
    private static final Pattern SENSITIVE_LABEL = Pattern.compile(
            "\\b(?:password|passcode|otp|passport|mykad|ic number|identity number|bank account|"
                    + "personal address|home address|phone number|mobile number|email address|"
                    + "kata laluan|nombor telefon|nombor kad pengenalan|alamat rumah|emel)\\b"
                    + "|身份证|护照|电话号码|手机号|电子邮箱|邮箱地址|家庭住址|密码|验证码|银行账户",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private TranslationPrivacy() {
    }

    public static boolean canTranslatePublicText(String text) {
        if (text == null || text.isBlank()) {
            return false;
        }
        String normalized = Normalizer.normalize(text, Normalizer.Form.NFKC);
        return !CONTACT.matcher(normalized).find()
                && !LONG_NUMBER.matcher(normalized).find()
                && !SENSITIVE_LABEL.matcher(normalized).find();
    }
}
