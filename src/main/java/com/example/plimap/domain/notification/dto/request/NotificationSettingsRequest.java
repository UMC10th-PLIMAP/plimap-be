package com.example.plimap.domain.notification.dto.request;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import java.util.Map;

public record NotificationSettingsRequest(
        @Schema(description = "좋아요·저장 푸시 설정. 생략하면 유지", example = "false") Boolean likeAndSaveEnabled,
        @Schema(description = "팔로우 푸시 설정. 생략하면 유지", example = "true") Boolean followEnabled,
        @Schema(description = "오늘의 곡 반응 푸시 설정. 생략하면 유지", example = "true") Boolean todaySongReactionEnabled,
        @JsonIgnore @Schema(hidden = true) boolean explicitNull) {

    public NotificationSettingsRequest(Boolean likeAndSaveEnabled, Boolean followEnabled, boolean explicitNull) {
        this(likeAndSaveEnabled, followEnabled, null, explicitNull);
    }

    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static NotificationSettingsRequest from(Map<String, Object> fields) {
        boolean nullValue = fields.containsKey("likeAndSaveEnabled") && fields.get("likeAndSaveEnabled") == null
                || fields.containsKey("followEnabled") && fields.get("followEnabled") == null
                || fields.containsKey("todaySongReactionEnabled") && fields.get("todaySongReactionEnabled") == null;
        return new NotificationSettingsRequest(booleanValue(fields.get("likeAndSaveEnabled")),
                booleanValue(fields.get("followEnabled")), booleanValue(fields.get("todaySongReactionEnabled")), nullValue);
    }

    private static Boolean booleanValue(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Boolean flag) {
            return flag;
        }
        throw new IllegalArgumentException("알림 설정은 boolean이어야 합니다.");
    }

    @JsonIgnore
    @AssertTrue(message = "변경할 알림 설정을 하나 이상 입력해 주세요.")
    public boolean isChangePresent() {
        return explicitNull || likeAndSaveEnabled != null || followEnabled != null || todaySongReactionEnabled != null;
    }

    @JsonIgnore
    @AssertTrue(message = "알림 설정은 null일 수 없습니다.")
    public boolean isNullAbsent() {
        return !explicitNull;
    }
}
