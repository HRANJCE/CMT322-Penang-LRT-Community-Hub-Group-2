package com.example.service;

import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class TranslationPrivacy {

    private static final Pattern CONTACT = Pattern.compile(
            "[\\p{L}\\p{N}._%+\\-]+\\s*@\\s*[\\p{L}\\p{N}.\\-]+|(?:https?://|www\\.)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern LONG_NUMBER = Pattern.compile("(?:\\d[\\s().+\\-]*){7,}");
    private static final Pattern ISO_DATE = Pattern.compile("(?<![\\d-])\\d{4}-\\d{2}-\\d{2}(?![\\d-])");
    private static final Pattern SENSITIVE_LABEL = Pattern.compile(
            "\\b(?:password|passcode|otp|passport|mykad|ic number|identity number|bank account|"
                    + "personal address|home address|phone number|mobile number|email address|date of birth|"
                    + "kata laluan|nombor telefon|nombor kad pengenalan|alamat rumah|emel)\\b"
                    + "|身份证|护照|电话号码|手机号|电子邮箱|邮箱地址|家庭住址|密码|验证码|银行账户|出生日期",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

    private TranslationPrivacy() {
    }

    public static boolean canTranslateOfficialText(String text) {
        if (text == null || text.isBlank()) {
            return false;
        }
        String normalized = Normalizer.normalize(text, Normalizer.Form.NFKC);
        // Valid construction dates are not phone numbers. This exception is only for official records.
        Matcher matcher = ISO_DATE.matcher(normalized);
        StringBuilder screened = new StringBuilder();
        while (matcher.find()) {
            String value = matcher.group();
            try {
                LocalDate.parse(value);
                matcher.appendReplacement(screened, " [date] ");
            } catch (DateTimeParseException e) {
                matcher.appendReplacement(screened, Matcher.quoteReplacement(value));
            }
        }
        matcher.appendTail(screened);
        return canTranslatePublicText(screened.toString());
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
