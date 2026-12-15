package com.idverify.verification.repository;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.idverify.exception.ErrorCode;
import com.idverify.exception.RedisQueueException;
import com.idverify.verification.config.IdVerificationProperties;
import com.idverify.verification.domain.IdVerificationRecord;
import java.util.Optional;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

/**
 * Stores ID verification states and D'Amo-encrypted temporary images in Redis (Master).
 */
@Repository
public class IdVerificationStateRepository {

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final IdVerificationProperties properties;

    public IdVerificationStateRepository(
            StringRedisTemplate redisTemplate,
            ObjectMapper objectMapper,
            IdVerificationProperties properties) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    public void saveRecord(IdVerificationRecord record) {
        try {
            String json = objectMapper.writeValueAsString(record);
            redisTemplate.opsForValue().set(
                    stateKey(record.getVerificationId()),
                    json,
                    properties.getStorage().getStateTtl()
            );
        } catch (JsonProcessingException ex) {
            throw new RedisQueueException(
                    ErrorCode.QUEUE_SERIALIZATION_FAILED,
                    "Failed to serialize IdVerificationRecord for " + record.getVerificationId(),
                    ex);
        }
    }

    public Optional<IdVerificationRecord> findRecord(String verificationId) {
        String json = redisTemplate.opsForValue().get(stateKey(verificationId));
        if (json == null || json.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(objectMapper.readValue(json, IdVerificationRecord.class));
        } catch (JsonProcessingException ex) {
            throw new RedisQueueException(
                    ErrorCode.QUEUE_SERIALIZATION_FAILED,
                    "Failed to deserialize IdVerificationRecord for " + verificationId,
                    ex);
        }
    }

    public void saveEncryptedImage(String verificationId, String encryptedImage) {
        redisTemplate.opsForValue().set(
                imageKey(verificationId),
                encryptedImage,
                properties.getStorage().getImageTtl()
        );
    }

    public Optional<String> findEncryptedImage(String verificationId) {
        String value = redisTemplate.opsForValue().get(imageKey(verificationId));
        return (value == null || value.isBlank()) ? Optional.empty() : Optional.of(value);
    }

    public void deleteEncryptedImage(String verificationId) {
        redisTemplate.delete(imageKey(verificationId));
    }

    private String stateKey(String verificationId) {
        return properties.getStorage().getStateKeyPrefix() + verificationId;
    }

    private String imageKey(String verificationId) {
        return properties.getStorage().getImageKeyPrefix() + verificationId;
    }
}
