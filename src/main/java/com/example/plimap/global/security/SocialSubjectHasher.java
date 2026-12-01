package com.example.plimap.global.security;

import com.example.plimap.domain.auth.enums.AuthProvider;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Base64;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 재가입 제한 기록에 저장할 소셜 계정 식별값을 HMAC-SHA256으로 처리한다(정책 4-3).
 * 카카오 회원번호처럼 범위가 좁은 값은 단순 SHA-256이면 역산될 수 있어 서버 비밀키가 필요하다.
 *
 * <p>새 시크릿을 늘리지 않으려고 이미 dev·prod에 등록된 social-token.encryption-key에서 용도 라벨로 하위 키를 파생한다.
 * 그래서 그 키를 교체하면 남아 있는 재가입 제한 기록(최대 14일)은 더 이상 매칭되지 않는다.
 */
@Component
public class SocialSubjectHasher {

    private static final String ALGORITHM = "HmacSHA256";
    private static final byte[] DERIVATION_LABEL = "plimap:withdrawn-ban:v1".getBytes(StandardCharsets.UTF_8);

    private final SecretKeySpec key;

    public SocialSubjectHasher(@Value("${social-token.encryption-key}") String base64Key) {
        byte[] masterKey = Base64.getDecoder().decode(base64Key.trim());
        this.key = new SecretKeySpec(hmac(new SecretKeySpec(masterKey, ALGORITHM), DERIVATION_LABEL), ALGORITHM);
    }

    // 64자 소문자 16진수
    public String hash(AuthProvider provider, String providerSubject) {
        byte[] message = (provider.name() + ":" + providerSubject).getBytes(StandardCharsets.UTF_8);
        return HexFormat.of().formatHex(hmac(key, message));
    }

    private static byte[] hmac(SecretKeySpec key, byte[] message) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(key);
            return mac.doFinal(message);
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
