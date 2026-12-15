package com.idverify.config;

import static org.assertj.core.api.Assertions.assertThat;

import io.lettuce.core.ReadFrom;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisConfiguration;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.RedisStaticMasterReplicaConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;

class RedisConfigTest {

    private final RedisConfig redisConfig = new RedisConfig();

    @Test
    void masterReplicaTopologyRegistersMasterAndTwoSlavesAndReadsFromMasterOnly() {
        RedisTopologyProperties props = new RedisTopologyProperties();
        props.setMode("master-replica");
        props.setReadFromMasterOnly(true);
        props.setMaster(new RedisTopologyProperties.Node("10.0.0.10", 6379));
        props.setReplicas(Arrays.asList(
                new RedisTopologyProperties.Node("10.0.0.11", 6380),
                new RedisTopologyProperties.Node("10.0.0.12", 6381)
        ));

        RedisConfiguration config = redisConfig.buildRedisConfiguration(props);
        LettuceClientConfiguration clientConfig = redisConfig.buildClientConfiguration(props);

        assertThat(config).isInstanceOf(RedisStaticMasterReplicaConfiguration.class);
        RedisStaticMasterReplicaConfiguration masterReplica = (RedisStaticMasterReplicaConfiguration) config;
        assertThat(masterReplica.getNodes())
                .extracting(n -> n.getHostName() + ":" + n.getPort())
                .containsExactly("10.0.0.10:6379", "10.0.0.11:6380", "10.0.0.12:6381");

        assertThat(clientConfig.getReadFrom()).isPresent();
        assertThat(clientConfig.getReadFrom().get()).isEqualTo(ReadFrom.MASTER);
    }

    @Test
    void standaloneModeCreatesStandaloneConfiguration() {
        RedisTopologyProperties props = new RedisTopologyProperties();
        props.setMode("standalone");
        props.setMaster(new RedisTopologyProperties.Node("localhost", 6379));

        RedisConfiguration config = redisConfig.buildRedisConfiguration(props);

        assertThat(config).isInstanceOf(RedisStandaloneConfiguration.class);
        RedisStandaloneConfiguration standalone = (RedisStandaloneConfiguration) config;
        assertThat(standalone.getHostName()).isEqualTo("localhost");
        assertThat(standalone.getPort()).isEqualTo(6379);
    }
}
