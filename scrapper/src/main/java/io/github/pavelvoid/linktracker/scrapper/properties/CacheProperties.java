package io.github.pavelvoid.linktracker.scrapper.properties;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "app.cache")
public class CacheProperties {
    private long ttl = 300000; // 5 минут
    private boolean enabled = true;

    private L1Properties l1 = new L1Properties();
    private L2Properties l2 = new L2Properties();
    private ClientTrackingProperties clientTracking = new ClientTrackingProperties();

    @Getter
    @Setter
    public static class L1Properties {
        private boolean enabled = true;
        private int ttlMinutes = 5;
        private int maxSize = 1000;
    }

    @Getter
    @Setter
    public static class L2Properties {
        private boolean enabled = true;
        private int ttlMinutes = 10;
    }

    @Getter
    @Setter
    public static class ClientTrackingProperties {
        private boolean enabled = true;
        private String prefix = "userLinks::";
    }
}
