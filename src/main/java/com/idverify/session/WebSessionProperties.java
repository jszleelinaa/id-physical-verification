package com.idverify.session;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "web-session")
public class WebSessionProperties {

    /**
     * Must be at least as long as {@code id-verification.storage.state-ttl} so the key outlives the job.
     */
    private Duration ttl = Duration.ofMinutes(40);
    private String keyPrefix = "id-verify:session:";
    private int tokenBytes = 32;
    private int minRsaKeyBits = 2048;

    public Duration getTtl() {
        return ttl;
    }

    public void setTtl(Duration ttl) {
        this.ttl = ttl;
    }

    public String getKeyPrefix() {
        return keyPrefix;
    }

    public void setKeyPrefix(String keyPrefix) {
        this.keyPrefix = keyPrefix;
    }

    public int getTokenBytes() {
        return tokenBytes;
    }

    public void setTokenBytes(int tokenBytes) {
        this.tokenBytes = tokenBytes;
    }

    public int getMinRsaKeyBits() {
        return minRsaKeyBits;
    }

    public void setMinRsaKeyBits(int minRsaKeyBits) {
        this.minRsaKeyBits = minRsaKeyBits;
    }
}
