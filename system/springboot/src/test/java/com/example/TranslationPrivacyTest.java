package com.example;

import com.example.mapper.IndexTranslationCacheMapper;
import com.example.service.IndexTranslateService;
import com.example.service.TranslationPrivacy;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TranslationPrivacyTest {

    @Test
    void officialRoadInformationIsAllowed() {
        assertTrue(TranslationPrivacy.canTranslatePublicText("Road closed at Station S02 from 10:00 to 12:00"));
        assertTrue(TranslationPrivacy.canTranslatePublicText("道路施工"));
    }

    @Test
    void officialDatesDoNotLookLikePhoneNumbers() {
        assertTrue(TranslationPrivacy.canTranslateOfficialText("Road closed from 2027-01-15 to 2027-01-17"));
        assertFalse(TranslationPrivacy.canTranslatePublicText("Road closed on 2027-01-15"));
        assertFalse(TranslationPrivacy.canTranslateOfficialText("Call 012-3456789 on 2027-01-15"));
        assertFalse(TranslationPrivacy.canTranslateOfficialText("Road closed on 2027-99-99"));
        assertFalse(TranslationPrivacy.canTranslateOfficialText("Date of birth: 2027-01-15"));
    }

    @Test
    void emailAndLinksAreBlocked() {
        assertFalse(TranslationPrivacy.canTranslatePublicText("Contact person@example.test"));
        assertFalse(TranslationPrivacy.canTranslatePublicText("Visit https://example.test/a"));
        assertFalse(TranslationPrivacy.canTranslatePublicText("person＠example.test"));
    }

    @Test
    void phoneAndIdentityNumbersAreBlocked() {
        assertFalse(TranslationPrivacy.canTranslatePublicText("Call +60 12-345 6789"));
        assertFalse(TranslationPrivacy.canTranslatePublicText("900101-07-1234"));
        assertFalse(TranslationPrivacy.canTranslatePublicText("１２３４５６７８"));
    }

    @Test
    void sensitiveLabelsAreBlockedInThreeLanguages() {
        assertFalse(TranslationPrivacy.canTranslatePublicText("My home address is here"));
        assertFalse(TranslationPrivacy.canTranslatePublicText("家庭住址：槟城"));
        assertFalse(TranslationPrivacy.canTranslatePublicText("Alamat rumah saya"));
    }

    @Test
    void sensitiveTextDoesNotReachCacheOrNetwork() {
        IndexTranslateService service = new IndexTranslateService();
        IndexTranslationCacheMapper cache = mock(IndexTranslationCacheMapper.class);
        ReflectionTestUtils.setField(service, "cache", cache);
        ReflectionTestUtils.setField(service, "enabled", true);
        ReflectionTestUtils.setField(service, "apiUrl", "http://127.0.0.1:1");
        assertTrue(service.translate(Map.of("title", "Contact resident@example.test"), "zh").isEmpty());
        verifyNoInteractions(cache);
    }
}
