package com.mycompany.myshop.systemtest.configuration;

import com.mycompany.myshop.testkit.dsl.port.ChannelMode;
import com.mycompany.myshop.testkit.dsl.port.ExternalSystemMode;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class Configuration {
    private final String myShopUiBaseUrl;
    private final String myShopApiBaseUrl;
    private final String erpBaseUrl;
    private final String clockBaseUrl;
    private final String taxBaseUrl;
    private final String paymentBaseUrl;
    private final String carrierBaseUrl;
    private final String emailBaseUrl;
    private final String keycloakBaseUrl;
    private final ExternalSystemMode externalSystemMode;
    private final ChannelMode channelMode;
    /** The stack's Kafka broker as the host reaches it (its EXTERNAL listener), e.g. localhost:9192. */
    private final String kafkaBootstrapServers;
}
