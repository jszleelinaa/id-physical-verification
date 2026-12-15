package com.idverify.config;

import io.lettuce.core.ReadFrom;
import org.apache.commons.pool2.impl.GenericObjectPoolConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConfiguration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.connection.RedisPassword;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.RedisStaticMasterReplicaConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.connection.lettuce.LettucePoolingClientConfiguration;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.serializer.StringRedisSerializer;

@Configuration
@EnableConfigurationProperties(RedisTopologyProperties.class)
public class RedisConfig {

    private static final Logger log = LoggerFactory.getLogger(RedisConfig.class);

    @Bean
    public LettuceConnectionFactory redisConnectionFactory(RedisTopologyProperties props) {
        RedisConfiguration redisConfiguration = buildRedisConfiguration(props);
        LettuceClientConfiguration clientConfiguration = buildClientConfiguration(props);

        LettuceConnectionFactory factory = new LettuceConnectionFactory(redisConfiguration, clientConfiguration);
        // Disable connection sharing when using pooling to prevent pool contention with blocking stream reads.
        factory.setShareNativeConnection(false);
        return factory;
    }

    RedisConfiguration buildRedisConfiguration(RedisTopologyProperties props) {
        String mode = props.getMode() != null ? props.getMode().trim().toLowerCase() : "master-replica";
        RedisTopologyProperties.Node master = props.getMaster();

        if ("standalone".equals(mode)) {
            RedisStandaloneConfiguration standalone = new RedisStandaloneConfiguration(master.getHost(), master.getPort());
            standalone.setDatabase(props.getDatabase());
            if (props.getPassword() != null && !props.getPassword().isEmpty()) {
                standalone.setPassword(RedisPassword.of(props.getPassword()));
            }
            log.info("Configured Redis in standalone mode: {}:{}", master.getHost(), master.getPort());
            return standalone;
        }

        RedisStaticMasterReplicaConfiguration masterReplicaConfig =
                new RedisStaticMasterReplicaConfiguration(master.getHost(), master.getPort());
        masterReplicaConfig.setDatabase(props.getDatabase());
        if (props.getPassword() != null && !props.getPassword().isEmpty()) {
            masterReplicaConfig.setPassword(RedisPassword.of(props.getPassword()));
        }

        if (props.getReplicas() != null) {
            for (RedisTopologyProperties.Node replica : props.getReplicas()) {
                masterReplicaConfig.addNode(replica.getHost(), replica.getPort());
            }
        }

        log.info("Configured Redis in master-replica mode: master={}:{}, replicas={}, readFromMasterOnly={}",
                master.getHost(),
                master.getPort(),
                props.getReplicas() != null ? props.getReplicas().size() : 0,
                props.isReadFromMasterOnly());
        return masterReplicaConfig;
    }

    LettuceClientConfiguration buildClientConfiguration(RedisTopologyProperties props) {
        GenericObjectPoolConfig<?> poolConfig = new GenericObjectPoolConfig<>();
        poolConfig.setMaxTotal(props.getPool().getMaxActive());
        poolConfig.setMaxIdle(props.getPool().getMaxIdle());
        poolConfig.setMinIdle(props.getPool().getMinIdle());
        poolConfig.setMaxWait(props.getPool().getMaxWait());

        // AP must read and write strictly from Master even though 2 Slaves exist in the topology.
        ReadFrom readFrom = props.isReadFromMasterOnly() ? ReadFrom.MASTER : ReadFrom.REPLICA_PREFERRED;

        return LettucePoolingClientConfiguration.builder()
                .commandTimeout(props.getCommandTimeout())
                .shutdownTimeout(props.getShutdownTimeout())
                .readFrom(readFrom)
                .poolConfig(poolConfig)
                .build();
    }

    @Bean
    public StringRedisTemplate stringRedisTemplate(RedisConnectionFactory connectionFactory) {
        return new StringRedisTemplate(connectionFactory);
    }

    @Bean
    public RedisTemplate<String, String> redisTemplate(RedisConnectionFactory connectionFactory) {
        RedisTemplate<String, String> template = new RedisTemplate<>();
        template.setConnectionFactory(connectionFactory);
        StringRedisSerializer serializer = new StringRedisSerializer();
        template.setKeySerializer(serializer);
        template.setValueSerializer(serializer);
        template.setHashKeySerializer(serializer);
        template.setHashValueSerializer(serializer);
        template.afterPropertiesSet();
        return template;
    }
}
