package com.idverify.verification.domain;

import java.time.Instant;

/**
 * Job state persisted as JSON in Redis. PII is held only in D'Amo-encrypted fields.
 * {@code version} is the optimistic-lock counter checked by the CAS script.
 */
public class IdVerificationRecord {

    private String jobId;
    private String transactionId;
    private String userId;
    private String sessionToken;
    private IdCardType idCardType;
    private String channelCode;
    private String deviceInfo;

    private VerificationStatus status;
    private NextAction nextAction;
    private ReasonCode reasonCode;
    private long version;

    private CopyCheckVerdict copyCheckVerdict;
    private Double copyCheckRealScore;
    private SpoofType spoofType;
    private Instant copyCheckPendingSince;
    private int copyCheckReconcileAttempts;
    private boolean copyCheckResent;

    private int ocrAttempts;
    private String encryptedOcrFields;
    private String encryptedConfirmedFields;
    private int confirmAttempts;

    private Instant registrationPendingSince;
    private int registrationReconcileAttempts;
    private String registrationId;

    private Instant createdAt;
    private Instant updatedAt;
    private Instant statusChangedAt;
    private Instant completedAt;

    public String getJobId() {
        return jobId;
    }

    public void setJobId(String jobId) {
        this.jobId = jobId;
    }

    public String getTransactionId() {
        return transactionId;
    }

    public void setTransactionId(String transactionId) {
        this.transactionId = transactionId;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getSessionToken() {
        return sessionToken;
    }

    public void setSessionToken(String sessionToken) {
        this.sessionToken = sessionToken;
    }

    public IdCardType getIdCardType() {
        return idCardType;
    }

    public void setIdCardType(IdCardType idCardType) {
        this.idCardType = idCardType;
    }

    public String getChannelCode() {
        return channelCode;
    }

    public void setChannelCode(String channelCode) {
        this.channelCode = channelCode;
    }

    public String getDeviceInfo() {
        return deviceInfo;
    }

    public void setDeviceInfo(String deviceInfo) {
        this.deviceInfo = deviceInfo;
    }

    public VerificationStatus getStatus() {
        return status;
    }

    public void setStatus(VerificationStatus status) {
        this.status = status;
    }

    public NextAction getNextAction() {
        return nextAction;
    }

    public void setNextAction(NextAction nextAction) {
        this.nextAction = nextAction;
    }

    public ReasonCode getReasonCode() {
        return reasonCode;
    }

    public void setReasonCode(ReasonCode reasonCode) {
        this.reasonCode = reasonCode;
    }

    public long getVersion() {
        return version;
    }

    public void setVersion(long version) {
        this.version = version;
    }

    public CopyCheckVerdict getCopyCheckVerdict() {
        return copyCheckVerdict;
    }

    public void setCopyCheckVerdict(CopyCheckVerdict copyCheckVerdict) {
        this.copyCheckVerdict = copyCheckVerdict;
    }

    public Double getCopyCheckRealScore() {
        return copyCheckRealScore;
    }

    public void setCopyCheckRealScore(Double copyCheckRealScore) {
        this.copyCheckRealScore = copyCheckRealScore;
    }

    public SpoofType getSpoofType() {
        return spoofType;
    }

    public void setSpoofType(SpoofType spoofType) {
        this.spoofType = spoofType;
    }

    public Instant getCopyCheckPendingSince() {
        return copyCheckPendingSince;
    }

    public void setCopyCheckPendingSince(Instant copyCheckPendingSince) {
        this.copyCheckPendingSince = copyCheckPendingSince;
    }

    public int getCopyCheckReconcileAttempts() {
        return copyCheckReconcileAttempts;
    }

    public void setCopyCheckReconcileAttempts(int copyCheckReconcileAttempts) {
        this.copyCheckReconcileAttempts = copyCheckReconcileAttempts;
    }

    public boolean isCopyCheckResent() {
        return copyCheckResent;
    }

    public void setCopyCheckResent(boolean copyCheckResent) {
        this.copyCheckResent = copyCheckResent;
    }

    public int getOcrAttempts() {
        return ocrAttempts;
    }

    public void setOcrAttempts(int ocrAttempts) {
        this.ocrAttempts = ocrAttempts;
    }

    public String getEncryptedOcrFields() {
        return encryptedOcrFields;
    }

    public void setEncryptedOcrFields(String encryptedOcrFields) {
        this.encryptedOcrFields = encryptedOcrFields;
    }

    public String getEncryptedConfirmedFields() {
        return encryptedConfirmedFields;
    }

    public void setEncryptedConfirmedFields(String encryptedConfirmedFields) {
        this.encryptedConfirmedFields = encryptedConfirmedFields;
    }

    public int getConfirmAttempts() {
        return confirmAttempts;
    }

    public void setConfirmAttempts(int confirmAttempts) {
        this.confirmAttempts = confirmAttempts;
    }

    public Instant getRegistrationPendingSince() {
        return registrationPendingSince;
    }

    public void setRegistrationPendingSince(Instant registrationPendingSince) {
        this.registrationPendingSince = registrationPendingSince;
    }

    public int getRegistrationReconcileAttempts() {
        return registrationReconcileAttempts;
    }

    public void setRegistrationReconcileAttempts(int registrationReconcileAttempts) {
        this.registrationReconcileAttempts = registrationReconcileAttempts;
    }

    public String getRegistrationId() {
        return registrationId;
    }

    public void setRegistrationId(String registrationId) {
        this.registrationId = registrationId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }

    public Instant getStatusChangedAt() {
        return statusChangedAt;
    }

    public void setStatusChangedAt(Instant statusChangedAt) {
        this.statusChangedAt = statusChangedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(Instant completedAt) {
        this.completedAt = completedAt;
    }

    /**
     * Drops all PII-bearing fields; called when the job reaches an outcome that no longer needs them.
     */
    public void clearSensitiveFields() {
        this.encryptedOcrFields = null;
        this.encryptedConfirmedFields = null;
    }
}
