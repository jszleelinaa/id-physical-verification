package com.idverify.verification.domain;

/**
 * Machine-readable reason attached to a job state, with the default guidance message shown to the user.
 */
public enum ReasonCode {
    COPY_CHECK_RESULT_CONFIRMING("결과 확인 중입니다. 잠시만 기다려 주세요."),
    COPY_SUSPECTED("사본으로 의심되는 신분증입니다. 실물 신분증을 다시 촬영해 주세요."),
    COPY_CHECK_UNDETERMINED("신분증 실물 여부를 판단할 수 없습니다. 다시 촬영해 주세요."),
    COPY_CHECK_REQUEST_REJECTED("촬영 이미지를 처리할 수 없습니다. 다시 촬영해 주세요."),
    COPY_CHECK_UNRESOLVED("사본 판별 결과를 확인하지 못했습니다. 다시 시도해 주세요."),
    IMAGE_EXPIRED("촬영 이미지가 만료되었습니다. 다시 촬영해 주세요."),
    SESSION_EXPIRED("세션이 만료되었습니다. 처음부터 다시 진행해 주세요."),
    OCR_EXTRACTION_FAILED("신분증 정보를 읽지 못했습니다. 다시 촬영해 주세요."),
    OCR_LOW_CONFIDENCE("신분증 정보가 선명하지 않습니다. 다시 촬영해 주세요."),
    OCR_REQUIRED_FIELD_MISSING("신분증 필수 정보를 읽지 못했습니다. 다시 촬영해 주세요."),
    ID_CARD_TYPE_MISMATCH("선택한 신분증 종류와 촬영한 신분증이 다릅니다. 다시 촬영해 주세요."),
    OCR_REQUEST_REJECTED("촬영 이미지를 처리할 수 없습니다. 다시 촬영해 주세요."),
    OCR_COMMUNICATION_ERROR("일시적인 오류로 신분증 정보를 읽지 못했습니다. 다시 시도해 주세요."),
    AUTHENTICITY_FAKE("신분증 진위 확인에 실패했습니다."),
    AUTHENTICITY_CHECK_COMMUNICATION_ERROR("진위 확인 중 일시적인 오류가 발생했습니다. 다시 시도해 주세요."),
    REGISTRATION_CONFIRMING("등록 확인 중입니다. 잠시만 기다려 주세요."),
    REGISTRATION_REJECTED("실물 인증 등록에 실패했습니다."),
    REGISTRATION_UNRESOLVED("등록 결과를 확인하지 못했습니다. 고객센터로 문의해 주세요."),
    SYSTEM_ERROR("일시적인 시스템 오류가 발생했습니다.");

    private final String defaultMessage;

    ReasonCode(String defaultMessage) {
        this.defaultMessage = defaultMessage;
    }

    public String getDefaultMessage() {
        return defaultMessage;
    }
}
